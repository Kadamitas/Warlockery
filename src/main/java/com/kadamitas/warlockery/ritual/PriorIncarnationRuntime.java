package com.kadamitas.warlockery.ritual;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

public final class PriorIncarnationRuntime {
    private static final String OWNER = "WarlockeryPriorOwner";
    private static final String DEATH_TIME = "WarlockeryPriorDeathTime";

    private PriorIncarnationRuntime() {}

    static boolean allowed(final ServerLevel level) {
        return !level.getGameRules().get(GameRules.KEEP_INVENTORY);
    }

    public static void handleDrops(final LivingDropsEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) mark(player, event.getDrops());
    }

    static void mark(final ServerPlayer player, final Collection<ItemEntity> drops) {
        final ServerLevel level = player.level();
        if (!allowed(level) || drops.isEmpty()) return;
        final long deathTime = level.getGameTime();
        drops.forEach(drop -> {
            drop.getPersistentData().putString(OWNER, player.getUUID().toString());
            drop.getPersistentData().putLong(DEATH_TIME, deathTime);
        });
        PriorIncarnationData.get(level).record(player.getUUID(), level.dimension().identifier(),
            player.position(), deathTime);
    }

    public static void handleExpiration(final ItemExpireEvent event) {
        if (event.getExtraLife() <= 0) remember(event.getEntity());
    }

    /** Only a natural expiry archives the stack. Picking it up or destroying it cannot produce a second copy. */
    public static void remember(final ItemEntity drop) {
        if (!(drop.level() instanceof ServerLevel level) || drop.getItem().isEmpty()) return;
        final var tag = drop.getPersistentData();
        if (!tag.contains(OWNER)) return;
        final UUID id;
        try {
            id = UUID.fromString(tag.getStringOr(OWNER, ""));
        } catch (IllegalArgumentException malformed) {
            return;
        }
        if (level.getPlayerByUUID(id) == null && level.getServer().getPlayerList().getPlayer(id) == null) return;
        final PriorIncarnationData data = PriorIncarnationData.get(level);
        data.find(id).filter(record -> record.deathTime() == tag.getLongOr(DEATH_TIME, Long.MIN_VALUE))
            .ifPresent(record -> {
                final List<ItemStack> stacks = new ArrayList<>(record.stacks());
                stacks.add(drop.getItem().copy());
                data.store(record, stacks);
                tag.remove(OWNER);
                tag.remove(DEATH_TIME);
            });
    }

    private static Optional<PriorIncarnationData.DeathRecord> archived(
        final ServerLevel level, final BlockPos center, final UUID player, final int range
    ) {
        return PriorIncarnationData.get(level).find(player).filter(record -> !record.stacks().isEmpty()
            && record.point().orElseGet(() -> Vec3.atLowerCornerOf(BlockPos.of(record.position())))
                .distanceToSqr(center.getX(), center.getY(), center.getZ()) <= (double) range * range);
    }

    public static int countRecoverable(final ServerLevel level, final UUID player) {
        return PriorIncarnationData.get(level).find(player).map(record -> record.stacks().size()).orElse(0);
    }

    public static int countRecoverable(final ServerLevel level, final BlockPos center, final UUID player, final int range) {
        return archived(level, center, player, range).map(record -> record.stacks().size()).orElse(0);
    }

    static RecoveryReport recoverNearby(final ServerLevel level, final BlockPos center, final int radius) {
        int items = 0, stacks = 0;
        for (final ServerPlayer player : RitualInfusions.players(level, center, radius)) {
            final RecoveryReport report = recover(level, center, player.getUUID(), 16);
            items += report.items();
            stacks += report.stacks();
        }
        if (stacks > 0) {
            RitualInfusions.burst(level, center);
        } else {
            level.sendParticles(ParticleTypes.SMOKE, center.getX(), center.getY(), center.getZ(), 16, 0.5, 1, 0.5, 0);
            level.playSound(null, center, SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.PLAYERS, 1, 1);
        }
        return new RecoveryReport(stacks, items);
    }

    public static RecoveryReport recover(final ServerLevel level, final BlockPos center, final UUID id) {
        return recover(level, center, id, Integer.MAX_VALUE);
    }

    public static RecoveryReport recover(final ServerLevel level, final BlockPos center, final UUID id, final int range) {
        final var player = level.getPlayerByUUID(id);
        if (player == null || !allowed(level)) return RecoveryReport.EMPTY;
        final var record = archived(level, center, id, range).orElse(null);
        if (record == null) return RecoveryReport.EMPTY;
        final PriorIncarnationData data = PriorIncarnationData.get(level);
        final List<ItemStack> retained = new ArrayList<>();
        data.clear(id);
        int items = 0;
        for (final ItemStack stack : record.stacks()) {
            final var restored = new ItemEntity(level, center.getX(), center.getY(), center.getZ(), stack.copy());
            if (level.addFreshEntity(restored)) items += stack.getCount();
            else retained.add(stack);
        }
        if (!retained.isEmpty()) data.store(record, retained);
        if (items > 0) {
            final var skeleton = EntityTypes.SKELETON.create(level, EntitySpawnReason.TRIGGERED);
            if (skeleton != null) {
                skeleton.snapTo(center.getX(), center.getY(), center.getZ(), 0, 0);
                skeleton.setCustomName(Component.literal(player.getName().getString()));
                level.addFreshEntity(skeleton);
            }
        }
        return new RecoveryReport(record.stacks().size() - retained.size(), items);
    }

    public record RecoveryReport(int stacks, int items) {
        public static final RecoveryReport EMPTY = new RecoveryReport(0, 0);

        public RecoveryReport {
            if (stacks < 0 || items < 0) throw new IllegalArgumentException("Recovery counts must be nonnegative");
        }

        public boolean recoveredAnything() {
            return stacks > 0 && items > 0;
        }
    }
}
