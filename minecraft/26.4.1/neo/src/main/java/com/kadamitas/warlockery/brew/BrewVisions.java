package com.kadamitas.warlockery.brew;

import static com.kadamitas.warlockery.brew.BrewMarkerKind.INSANITY;
import static com.kadamitas.warlockery.brew.BrewMarkerKind.WAKING_NIGHTMARE;

import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import com.kadamitas.warlockery.entity.spectral.SpectralSteedEntity;
import com.kadamitas.warlockery.registry.ModEntities;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Real waking nightmares and private, harmless apparitions use the same spawn search. */
final class BrewVisions {
    private final List<Illusion> illusions = new ArrayList<>();

    static void affect(ServerLevel level, LivingEntity victim) {
        if (level.getGameTime() % 20 == 3 && !level.dimension().equals(SpiritWorldRuntime.SPIRIT_WORLD)
            && BrewMarkerState.isActive(victim, WAKING_NIGHTMARE)) {
            int rank = BrewMarkerState.strength(victim, WAKING_NIGHTMARE);
            if (level.getRandom().nextInt(rank > 3 ? 30 : rank > 1 ? 60 : 180) == 0) nightmare(level, victim);
        }
        if (victim instanceof ServerPlayer player && BrewMarkerState.remainingTicks(player, INSANITY) % 20 == 13) {
            BrewWorldData.get(level).visions.hallucinate(level, player, BrewMarkerState.strength(player, INSANITY));
        }
    }

    // The old spawn helper rolled X and Z separately and skipped the inner band on each axis.
    private static int offset(RandomSource random, int min, int max) {
        int roll = random.nextInt((max - min) * 2 + 1);
        return roll - max + (roll > max - min ? 2 * min : 0);
    }

    private static @Nullable Vec3 location(ServerLevel level, LivingEntity target, int min, int max) {
        var random = level.getRandom();
        BlockPos feet = target.blockPosition().offset(offset(random, min, max), 0, offset(random, min, max));
        if (!level.hasChunkAt(feet) || !level.getWorldBorder().isWithinBounds(feet)) return null;
        int limit = Math.min(feet.getY() + 8, level.getMaxY() - 1);
        while (feet.getY() < limit && !level.isEmptyBlock(feet)) feet = feet.above();
        while (feet.getY() > level.getMinY() && level.isEmptyBlock(feet.below())) feet = feet.below();
        if (feet.getY() <= level.getMinY() || !level.isEmptyBlock(feet) || !level.isEmptyBlock(feet.above())) return null;
        return Vec3.atBottomCenterOf(feet).add(0, 0.05, 0);
    }

    private static void nightmare(ServerLevel level, LivingEntity victim) {
        var type = ModEntities.ALL.get("nightmare").get();
        String tag = BrewNightmare.wakingTag(victim);
        if (!level.getEntities(type, AABB.ofSize(victim.position(), 32, 16, 32),
            entity -> entity.isAlive() && entity.entityTags().contains(tag)).isEmpty()) return;
        Vec3 pos = location(level, victim, 2, 6);
        if (pos == null || !(type.create(level, EntitySpawnReason.EVENT) instanceof SpectralSteedEntity mob)) return;
        BrewNightmare.haunt(mob, victim);
        mob.snapTo(pos.x, pos.y, pos.z);
        if (!level.noCollision(mob)) return;
        mob.addTag(tag);
        level.addFreshEntity(mob);
    }

    private void hallucinate(ServerLevel level, ServerPlayer player, int rank) {
        RandomSource random = level.getRandom();
        if (random.nextInt(rank >= 2 ? 25 : rank == 1 ? 30 : 35) != 0) {
            // One in three cues requested "mob.enderman.idle". In 1.7.10 the registered
            // key was "mob.endermen.idle", so that roll was silent on the stock client.
            if (rank >= 3 && random.nextInt(20) == 0 && random.nextInt(3) != 1) {
                sound(player, player.position(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS);
            }
            return;
        }
        EntityType<? extends PathfinderMob> type = switch (random.nextInt(3)) {
            case 0 -> EntityTypes.CREEPER;
            case 1 -> EntityTypes.SPIDER;
            default -> EntityTypes.ZOMBIE;
        };
        Vec3 pos = location(level, player, 4, 9);
        if (pos == null) return;
        Illusion body = new Illusion(player, type);
        body.snapTo(pos.x, pos.y, pos.z, 0, 0);
        body.setOnGround(true);
        illusions.add(body);
        player.connection.send(new ClientboundAddEntityPacket(body.getId(), body.getUUID(), pos.x, pos.y, pos.z,
            0, 0, type, 0, Vec3.ZERO, 0));
    }

    private static void sound(ServerPlayer player, Vec3 position, SoundEvent sound, SoundSource source) {
        player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound),
            source, position.x, position.y, position.z, 1, 1, player.getRandom().nextLong()));
    }

    void tick(ServerLevel level) {
        illusions.removeIf(illusion -> illusion.finished(level));
    }

    // The three disguises used the same ordinary walking AI. Run just navigation and movement
    // off-world so even the creeper has no attack, collision pushes, drops or block triggers.
    private static final class Illusion extends PathfinderMob {
        private static final EntityDimensions SIZE = EntityDimensions.scalable(0.6F, 1.8F);
        private final ServerPlayer victim;
        private int remaining = 20;

        Illusion(ServerPlayer victim, EntityType<? extends PathfinderMob> appearance) {
            super(appearance, victim.level());
            this.victim = victim;
            refreshDimensions();
            setSilent(true);
            getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.25);
            getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(16);
            goalSelector.addGoal(1, new FloatGoal(this));
            goalSelector.addGoal(2, new MeleeAttackGoal(this, 1, false) {
                @Override public boolean canContinueToUse() { return !mob.getNavigation().isDone(); }
                @Override protected void checkAndPerformAttack(LivingEntity target) { }
            });
            goalSelector.addGoal(3, new RandomStrollGoal(this, 0.8));
            goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8));
            goalSelector.addGoal(5, new RandomLookAroundGoal(this));
        }

        @Override public LivingEntity getTarget() { return victim; }
        @Override protected EntityDimensions getDefaultDimensions(Pose pose) { return SIZE; }
        @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
        @Override protected void checkFallDamage(boolean ground, BlockState state, BlockPos pos) { }

        private void approach() {
            Vec3 before = position();
            float yaw = getYRot(), pitch = getXRot(), head = getYHeadRot();
            tickCount++;
            setOldPosAndRot();
            updateFluidInteraction();
            serverAiStep();
            if (isJumping()) {
                final var fluids = getFluidInteraction().getFluidsToJumpIn(onGround() ? getFluidJumpThreshold() : 0.0);
                if (!fluids.isEmpty()) jumpInLiquid(fluids);
                else if (onGround()) jumpFromGround();
            }
            travel(new Vec3(xxa * 0.98F, yya, zza * 0.98F));
            clearMovementThisTick();
            if (position().distanceToSqr(before) > 1.0E-8 || yaw != getYRot() || pitch != getXRot()) {
                victim.connection.send(ClientboundEntityPositionSyncPacket.of(this));
            }
            if (head != getYHeadRot()) {
                victim.connection.send(new ClientboundRotateHeadPacket(this, (byte) (getYHeadRot() * 256 / 360)));
            }
        }

        boolean finished(ServerLevel level) {
            if (victim.isRemoved() || victim.level() != level) return true;
            if (victim.isAlive() && distanceToSqr(victim) <= 128 * 128 && level.hasChunkAt(blockPosition())) {
                approach();
                // Existing visions outlive the brew. Roll decay, then sound, even on the last tick.
                var random = level.getRandom();
                if (random.nextInt(15) == 0) remaining--;
                if (random.nextInt(40) == 0 && distanceToSqr(victim) < 64) {
                    if (getType() == EntityTypes.SPIDER) sound(victim, position(), SoundEvents.SPIDER_AMBIENT, SoundSource.HOSTILE);
                    if (getType() == EntityTypes.ZOMBIE) sound(victim, position(), SoundEvents.ZOMBIE_AMBIENT, SoundSource.HOSTILE);
                }
                if (remaining > 0) return false;
            }
            victim.connection.send(new ClientboundRemoveEntitiesPacket(getId()));
            return true;
        }
    }
}
