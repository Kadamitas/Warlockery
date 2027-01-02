package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyEntity;
import com.kadamitas.warlockery.item.AbyssalBanishment;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Travel requests are consumed on the twenty-tick pulse, never while a block collision is in progress. */
public final class BranchAbyss {
    private static final String PORTAL = "BranchAbyssPortal";
    private static final String REGENT = "BranchAbyssRegent";
    private static final String PENDING = "BranchAbyssPending";
    private static final String GATE = "BranchAbyssGate";
    private static final String CROUCH = "BranchAbyssCrouch";

    private BranchAbyss() {}

    static boolean summon(final ServerLevel level, final ServerPlayer player) {
        final var abyss = level.getServer().getLevel(AbyssalBanishment.DIMENSION);
        if (abyss == null || !player.canTeleport(level, abyss)) return false;
        final CompoundTag data = data(player);
        if (data.contains(PENDING)) return false;
        final BlockPos arrival = BranchLabyrinth.landing(abyss);
        if (arrival == null) return false;
        data.putLong(PENDING, arrival.asLong());
        return true;
    }

    public static void touchPortal(final ServerLevel level, final ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.isPassenger() || player.isVehicle()) return;
        if (level.dimension().equals(AbyssalBanishment.DIMENSION)) {
            data(player).putBoolean(PORTAL, true);
        } else {
            summon(level, player);
        }
    }

    /** The Regent's attackers and nearby players share one floor and one second encounter. */
    public static void challenge(final ServerLevel level, final InfernalHierarchyEntity regent,
                                 final Set<UUID> attackers) {
        if (level.dimension().equals(AbyssalBanishment.DIMENSION) || !regent.isAlive()) return;
        final var abyss = level.getServer().getLevel(AbyssalBanishment.DIMENSION);
        if (abyss == null) return;
        final AABB area = new AABB(regent.position(), regent.position()).inflate(16, 32, 16);
        BlockPos landing = null;
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator() || player.hasInfiniteMaterials()
                || !player.canTeleport(level, abyss)
                || !(area.intersects(player.getBoundingBox()) || attackers.contains(player.getUUID()))) continue;
            if (landing == null) {
                landing = BranchLabyrinth.landing(abyss);
                if (landing == null) return;
            }
            final CompoundTag data = data(player);
            data.putLong(PENDING, landing.asLong());
            data.putBoolean(REGENT, true);
        }
        if (landing != null) {
            level.sendParticles(ParticleTypes.PORTAL, regent.getX(), regent.getY() + 1, regent.getZ(), 16, 0.5, 1, 0.5, 0);
            level.playSound(null, regent.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1, 1);
            regent.discard();
        }
    }

    private static void encounter(final ServerLevel level, final BlockPos entry) {
        final BlockPos center = entry.offset(1, 0, 28);
        final var type = ModEntities.ALL.get("abyssal_regent").get();
        final AABB room = new AABB(center).inflate(33, 4, 33);
        // Load the middle chamber before checking for an encounter left by an earlier party.
        level.getChunkAt(center);
        if (!level.getEntitiesOfClass(InfernalHierarchyEntity.class, room,
                mob -> mob.isAlive() && mob.getType() == type).isEmpty()) return;
        if (type.create(level, EntitySpawnReason.TRIGGERED) instanceof InfernalHierarchyEntity regent) {
            regent.snapTo(center.getX(), center.getY(), center.getZ(), 0, 0);
            regent.setPersistenceRequired();
            regent.setHealth(regent.getMaxHealth() * 0.5F);
            level.addFreshEntity(regent);
        }
    }

    static void tick(final ServerLevel level) {
        final boolean abyss = level.dimension().equals(AbyssalBanishment.DIMENSION);
        if (abyss) BranchLabyrinth.refillOldCaches(level);
        if (level.players().isEmpty()) return;
        final boolean pulse = level.getGameTime() % 20 == 0;
        if (!pulse && !abyss) return;
        // A transition removes a player from the live list.
        for (ServerPlayer player : List.copyOf(level.players())) {
            final CompoundTag data = existingData(player);
            if (data == null || !player.isAlive() || player.isRemoved()) continue;
            if (abyss) {
                if (data.contains(GATE) || data.contains(PORTAL)) gate(level, player, data, pulse);
            } else if (data.contains(PENDING)) {
                final BlockPos pos = BlockPos.of(data.getLongOr(PENDING, 0));
                final boolean encounter = data.getBooleanOr(REGENT, false);
                data.remove(PENDING);
                data.remove(REGENT);
                final ServerLevel dest = level.getServer().getLevel(AbyssalBanishment.DIMENSION);
                if (dest != null && !player.isSpectator() && enter(dest, player, pos, data) && encounter) {
                    encounter(dest, pos);
                }
            } else {
                data.remove(GATE);
                data.remove(PORTAL);
                data.remove(CROUCH);
            }
        }
    }

    private static CompoundTag data(final ServerPlayer player) {
        return MagicPathState.root(com.kadamitas.warlockery.data.WarlockeryEntityData.get(player), true).orElseThrow();
    }

    private static @Nullable CompoundTag existingData(final ServerPlayer player) {
        return MagicPathState.root(com.kadamitas.warlockery.data.WarlockeryEntityData.get(player), false).orElse(null);
    }

    private static boolean enter(final ServerLevel abyss, final ServerPlayer player, final BlockPos pos,
                                 final CompoundTag data) {
        if (!player.canTeleport(player.level(), abyss) || !BranchLabyrinth.safeEntry(abyss, pos)) return false;
        final BlockPos gate = BranchLabyrinth.gate(pos);
        final Vec3 arrival = BranchLabyrinth.oldGate(gate) ? Vec3.atBottomCenterOf(pos)
            : new Vec3(pos.getX(), pos.getY() + 1, pos.getZ());
        final TeleportTransition transition = new TeleportTransition(abyss, arrival,
            Vec3.ZERO, player.getYRot(), player.getXRot(), TeleportTransition.PLAY_PORTAL_SOUND);
        if (!travel(player, transition)) return false;
        player.sendSystemMessage(Component.translatable("message.warlockery.abyss.arrival"));
        data.putLong(GATE, gate.asLong());
        data.remove(CROUCH);
        data.remove(PORTAL);
        return true;
    }

    private static void gate(final ServerLevel level, final ServerPlayer player, final CompoundTag data,
                             final boolean pulse) {
        boolean emergency = false;
        if (data.contains(GATE)) {
            final BlockPos gate = BlockPos.of(data.getLongOr(GATE, 0));
            final boolean old = BranchLabyrinth.oldGate(gate);
            if (old && level.getGameTime() % 4 == 0 && player.distanceToSqr(Vec3.atBottomCenterOf(gate)) < 32 * 32) {
                level.sendParticles(player, ParticleTypes.PORTAL, true, false, gate.getX() + 0.5, gate.getY() + 1,
                    gate.getZ() + 0.5, 20, 0.25, 0.6, 0.25, 0.1);
            }
            final int held = player.isShiftKeyDown() ? data.getIntOr(CROUCH, 0) + 1 : 0;
            if (held > 0) data.putInt(CROUCH, held);
            else data.remove(CROUCH);
            // An edited or damaged save must never strand a player. Sneaking cannot skip an intact route.
            emergency = held > 0 && held % 60 == 0
                && ((!old && !level.getBlockState(gate).is(ModBlocks.ALL.get("abyssal_portal").get()))
                    || !BranchLabyrinth.hasRoute(level, player.blockPosition(), gate));
            if (new AABB(gate).expandTowards(0, 1, 0).intersects(player.getBoundingBox())
                && (old || level.getBlockState(gate).is(ModBlocks.ALL.get("abyssal_portal").get()))) {
                touchPortal(level, player);
            }
        }
        if (!emergency && (!pulse || !data.contains(PORTAL))) return;
        data.remove(PORTAL);
        if (!emergency && (player.isPassenger() || player.isVehicle())) return;
        if (!emergency && level.getRandom().nextDouble() < 0.05) {
            final BlockPos again = BranchLabyrinth.landing(level);
            if (again != null && enter(level, player, again, data)) return;
        }
        var home = player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.PLAY_PORTAL_SOUND);
        if (!home.newLevel().dimension().equals(Level.OVERWORLD)) {
            home = TeleportTransition.createDefault(player, TeleportTransition.PLAY_PORTAL_SOUND);
        }
        if (!home.newLevel().dimension().equals(AbyssalBanishment.DIMENSION) && travel(player, home)) {
            data.remove(GATE);
            data.remove(CROUCH);
        }
    }

    private static boolean travel(final ServerPlayer player, final TeleportTransition transition) {
        final ServerLevel from = (ServerLevel) player.level();
        from.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1, player.getZ(), 16, 0.5, 1, 0.5, 0);
        from.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1, 1);
        player.stopRiding();
        if (player.teleport(transition) == null) return false;
        player.fallDistance = 0;
        transition.newLevel().sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1, player.getZ(),
            16, 0.5, 1, 0.5, 0);
        return true;
    }
}
