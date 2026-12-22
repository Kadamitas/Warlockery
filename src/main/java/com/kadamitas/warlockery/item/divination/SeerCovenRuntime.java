package com.kadamitas.warlockery.item.divination;

import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.coven.CircleMageEntity;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.item.CovenRosterData;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import org.jspecify.annotations.Nullable;

public final class SeerCovenRuntime {
    public static final int PARTICIPANT_RADIUS = 8;

    private SeerCovenRuntime() {
    }

    public static boolean isGoldenCircleCenter(final Level level, final BlockPos position) {
        return level.getBlockState(position).is(ModBlocks.ALL.get("circle").get());
    }

    public static CallResult call(final ServerLevel destination, final BlockPos center, final Player player) {
        final List<UUID> members = members(destination, player);
        int arrivedCount = 0;
        for (int index = 0; index < members.size(); index++) {
            if (summon(destination, player, members.get(index), center, index, members.size())) arrivedCount++;
        }
        destination.playSound(
            null,
            center,
            arrivedCount == 0 ? SoundEvents.AMETHYST_BLOCK_RESONATE : SoundEvents.AMETHYST_BLOCK_CHIME,
            SoundSource.PLAYERS,
            0.8F,
            arrivedCount == 0 ? 0.7F : 1.15F
        );
        final CallResult result = new CallResult(arrivedCount);
        final Component feedback = result.calledMages() > 0
            ? Component.translatable(result.feedbackKey(), result.calledMages())
            : Component.translatable(result.feedbackKey());
        player.sendSystemMessage(feedback.copy().withStyle(
            result.calledMages() > 0 ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GRAY
        ));
        return result;
    }

    /**
     * The participants a rite cast by {@code caster} may draw on: every living player standing in the circle,
     * plus that caster's own Circle Mages.
     *
     * <p>Players are counted whoever they are, because gathering people is the point of a coven rite. Mages
     * are attributed strictly, because borrowing a coven is not. One query per kind, with the ownership test
     * folded into the entity filter, since site inspection runs this once per visible ritual on every screen
     * open.</p>
     */
    public static int countParticipants(
        final ServerLevel level,
        final BlockPos center,
        final int radius,
        final @Nullable UUID caster
    ) {
        final AABB area = new AABB(center).inflate(radius);
        final int players = level.getEntitiesOfClass(Player.class, area, Player::isAlive).size();
        final Optional<UUID> owner = Optional.ofNullable(caster);
        final int mages = level.getEntitiesOfClass(
            Mob.class, area, mage -> answersTo(mage, owner)
        ).size();
        return players + SeerCovenRules.cappedCoven(mages);
    }

    private static boolean answersTo(final Entity entity, final Optional<UUID> caster) {
        final CreatureKind kind = entity instanceof ArcaneCreature creature ? creature.creatureKind() : null;
        return entity.isAlive()
            && SeerCovenRules.countsForCaster(kind, CreatureBehaviorState.owner(entity), caster);
    }

    /**
     * Reads the capped roster directly. The previous all-loaded-entity scan across every level is
     * gone: a loaded bound Mage idempotently self-repairs its own membership once after load
     * through {@code CircleMageRuntime}, so counting never traverses the world.
     */
    public static int countOwnedMages(final ServerLevel level, final Player player) {
        return CovenRosterData.get(level).count(player.getUUID());
    }

    public static void register(final ServerLevel level, final Player owner, final Mob mage) {
        CovenRosterData.get(level).register(owner.getUUID(), mage.getUUID());
    }

    public static void handleDeath(final LivingDeathEvent event) {
        if (event.getEntity() instanceof ArcaneCreature creature
            && creature.creatureKind() == CreatureKind.CIRCLE_MAGE
            && event.getEntity().level() instanceof ServerLevel level) {
            CovenRosterData.get(level).unregister(event.getEntity().getUUID());
        }
    }

    public static boolean isBoundCircleMage(final Entity entity) {
        final CreatureKind kind = entity instanceof ArcaneCreature creature ? creature.creatureKind() : null;
        return entity.isAlive()
            && SeerCovenRules.isCircleMageParticipant(kind, CreatureBehaviorState.owner(entity).isPresent());
    }

    private static List<UUID> members(final ServerLevel level, final Player player) {
        return CovenRosterData.get(level).members(player.getUUID()).stream().sorted().toList();
    }

    static void callMember(final ServerLevel level, final Player player, final int index) {
        if (index < 0 || index >= CovenRosterData.MAX_PER_OWNER) return;
        final var roster = CovenRosterData.get(level);
        final List<UUID> members = roster.callingOrder(player, index);
        if (index >= members.size() && index != 0) return;
        if (!members.isEmpty() && roster.ownerOf(members.get(index)).filter(player.getUUID()::equals).isEmpty()) return;
        if (members.isEmpty() || !summon(level, player, members.get(index),
            nearestCauldron(level, player), index, members.size())) {
            player.sendSystemMessage(Component.translatable(SeerCovenRules.feedbackKey(0)).withStyle(ChatFormatting.GRAY));
        }
    }

    private static BlockPos nearestCauldron(final ServerLevel level, final Player player) {
        BlockPos nearest = player.blockPosition();
        double best = 81;
        // Only inspect already-loaded block entities, once per responding member.
        for (int x = (player.getBlockX() - 9) >> 4; x <= (player.getBlockX() + 9) >> 4; x++) {
            for (int z = (player.getBlockZ() - 9) >> 4; z <= (player.getBlockZ() + 9) >> 4; z++) {
                final var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (final BlockPos pos : chunk.getBlockEntitiesPos()) {
                    final double distance = player.distanceToSqr(Vec3.atBottomCenterOf(pos));
                    if (distance <= best && chunk.getBlockState(pos).is(ModBlocks.ALL.get("cauldron").get())) {
                        best = distance;
                        nearest = pos;
                    }
                }
            }
        }
        return nearest;
    }

    private static boolean summon(final ServerLevel level, final Player player, final UUID id,
                                  final BlockPos center, final int index, final int total) {
        final UUID owner = player.getUUID();
        CircleMageEntity mage = null;
        for (final ServerLevel other : level.getServer().getAllLevels()) {
            final Entity found = other.getEntity(id);
            if (found == null) continue;
            if (!(found instanceof CircleMageEntity body) || !body.isAlive()
                || !CreatureBehaviorState.isOwnedBy(body, owner)
                || body.isPassenger() || body.isVehicle() || body.isLeashed()) return false;
            mage = body;
            break;
        }

        final boolean arriving = mage == null;
        if (arriving) {
            final var roster = CovenRosterData.get(level);
            if (roster.visiting(id)) return false;
            final var saved = roster.body(owner, id);
            if (saved.isEmpty() || !(ModEntities.ALL.get("circle_mage").get()
                .create(level, EntitySpawnReason.LOAD) instanceof CircleMageEntity body)) return false;
            body.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved.get()));
            if (!body.getUUID().equals(id) || !body.isAlive() || !CreatureBehaviorState.isOwnedBy(body, owner)) return false;
            mage = body;
        }
        final var position = landing(level, mage, center, index, total);
        if (position == null) return false;
        if (arriving) {
            mage.snapTo(position);
            mage.setDeltaMovement(Vec3.ZERO);
            mage.resetFallDistance();
            mage.setPersistenceRequired();
            if (!level.addFreshEntity(mage)) return false;
        } else {
            final var moved = gather(mage, level, position);
            if (!(moved instanceof CircleMageEntity visitor)) return false;
            mage = visitor;
        }
        mage.onSeerRecall(level, center);
        level.sendParticles(ParticleTypes.PORTAL, position.x, position.y + 0.6, position.z, 24, 0.4, 0.8, 0.4, 0.2);
        level.playSound(null, mage.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.6F, 1.0F);
        return true;
    }

    private static @Nullable Vec3 landing(final ServerLevel level, final CircleMageEntity mage,
                                          final BlockPos center, final int index, final int total) {
        final Vec3 preferred = SeerCovenRules.gatheringPosition(center, index, total);
        return BlockPos.betweenClosedStream(center.offset(-3, -3, -3), center.offset(3, 3, 3))
            .filter(pos -> level.isLoaded(pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.getBlockState(pos.below()).entityCanStandOn(level, pos.below(), mage)
                && level.getFluidState(pos).isEmpty() && level.getFluidState(pos.above()).isEmpty())
            .map(Vec3::atBottomCenterOf)
            .sorted(Comparator.comparingDouble(preferred::distanceToSqr))
            .filter(point -> {
                final var bounds = mage.getBoundingBox().move(point.subtract(mage.position()));
                return level.noCollision(mage, bounds)
                    && level.getEntities(mage, bounds, entity -> entity.isAlive() && !entity.isSpectator()
                        && entity instanceof net.minecraft.world.entity.LivingEntity).isEmpty();
            })
            .findFirst().orElse(null);
    }

    /**
     * Returns the entity that actually arrived, or null when the teleport produced none. Across
     * dimensions {@code Entity.teleport} replaces the instance, so callers must use the returned
     * entity and never the original.
     */
    public static @org.jspecify.annotations.Nullable Entity gatherForRecall(
        final Mob mage,
        final ServerLevel destination,
        final Vec3 position
    ) {
        return gather(mage, destination, position);
    }

    private static @org.jspecify.annotations.Nullable Entity gather(
        final Mob mage,
        final ServerLevel destination,
        final Vec3 position
    ) {
        mage.setTarget(null);
        mage.getNavigation().stop();
        mage.setPersistenceRequired();
        final Entity arrived = mage.teleport(new TeleportTransition(
            destination,
            position,
            Vec3.ZERO,
            mage.getYRot(),
            mage.getXRot(),
            TeleportTransition.DO_NOTHING
        ));
        destination.sendParticles(
            ParticleTypes.ENCHANT,
            position.x(),
            position.y() + 0.6,
            position.z(),
            10,
            0.35,
            0.5,
            0.35,
            0.02
        );
        // Deliberately propagated: the javadoc forbids callers from using the original, so
        // silently substituting it here would hand back the very instance that must not be used.
        return arrived;
    }

    public record CallResult(int calledMages) {
        public CallResult {
            if (calledMages < 0) {
                throw new IllegalArgumentException("Called mage count cannot be negative");
            }
        }

        public String feedbackKey() {
            return SeerCovenRules.feedbackKey(calledMages);
        }
    }
}
