package com.kadamitas.warlockery.ritual.hex;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import java.util.EnumSet;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import com.kadamitas.warlockery.fabric.event.PlayerCloneContext;

public final class HexState {
    private static final HexKind[] KINDS = HexKind.values();
    private static final String ACTIVE_HEXES = "WarlockeryActiveHexes";

    private HexState() {
    }

    public static void apply(final LivingEntity target, final HexKind kind, final int durationTicks) {
        apply(target, kind, durationTicks, 1);
    }

    static void apply(final LivingEntity target, final HexKind kind, final int durationTicks, final int rank) {
        final CompoundTag active = activeTag(target, true).orElseThrow();
        final long now = target.level().getGameTime();
        final long expiration = durationTicks == Integer.MAX_VALUE ? Long.MAX_VALUE : now + Math.max(1, durationTicks);
        final long current = active.getLongOr(kind.id(), 0L);
        active.putLong(kind.id(), Math.max(expiration, current));
        final int old = current > now ? active.getIntOr(kind.id() + "_rank", 1) : 0;
        active.putInt(kind.id() + "_rank", Math.max(rank, old));
    }

    /** Old saves only recorded expiration times, so existing curses start at rank one. */
    public static int rank(final LivingEntity target, final HexKind kind) {
        final CompoundTag active = activeTag(target, false).orElse(null);
        if (active == null || active.getLongOr(kind.id(), 0L) <= target.level().getGameTime()) return 0;
        return Math.clamp(active.getIntOr(kind.id() + "_rank", 1), 1, 4);
    }

    static boolean hasStoredHexes(final CompoundTag data) {
        return data.contains(ACTIVE_HEXES);
    }

    public static boolean isActive(final LivingEntity target, final HexKind kind) {
        return remainingTicks(target, kind) > 0;
    }

    public static int remainingTicks(final LivingEntity target, final HexKind kind) {
        final CompoundTag active = activeTag(target, false).orElse(null);
        return active == null ? 0 : Math.clamp(active.getLongOr(kind.id(), 0L) - target.level().getGameTime(),
            0, Integer.MAX_VALUE);
    }

    public static Set<HexKind> active(final LivingEntity target) {
        final CompoundTag active = activeTag(target, false).orElse(null);
        if (active == null) return Set.of();
        final long now = target.level().getGameTime();
        final EnumSet<HexKind> kinds = EnumSet.noneOf(HexKind.class);
        for (HexKind kind : KINDS) {
            if (active.getLongOr(kind.id(), 0L) > now) {
                kinds.add(kind);
            }
        }
        return kinds;
    }

    static Set<HexKind> removeExpired(final LivingEntity target) {
        final CompoundTag active = activeTag(target, false).orElse(null);
        if (active == null) return Set.of();
        final long now = target.level().getGameTime();
        final EnumSet<HexKind> expired = EnumSet.noneOf(HexKind.class);
        for (HexKind kind : KINDS) {
            final long expiration = active.getLongOr(kind.id(), 0L);
            if (expiration > 0L && expiration <= now) {
                expired.add(kind);
                active.remove(kind.id());
                active.remove(kind.id() + "_rank");
            }
        }
        if (!expired.isEmpty() && active.isEmpty()) {
            WarlockeryEntityData.get(target).remove(ACTIVE_HEXES);
        }
        return expired;
    }

    public static void remove(final LivingEntity target, final HexKind kind) {
        activeTag(target, false).ifPresent(active -> {
            active.remove(kind.id());
            active.remove(kind.id() + "_rank");
            if (active.isEmpty()) {
                WarlockeryEntityData.get(target).remove(ACTIVE_HEXES);
            }
        });
    }

    public static void copyAfterClone(final PlayerCloneContext event) {
        for (final HexKind kind : KINDS) {
            if (kind == HexKind.HEAT_METAL) {
                continue;
            }
            final int remaining = remainingTicks(event.getOriginal(), kind);
            if (remaining > 0) {
                apply(event.getEntity(), kind, remaining, rank(event.getOriginal(), kind));
            }
        }
    }

    private static java.util.Optional<CompoundTag> activeTag(
        final LivingEntity target,
        final boolean create
    ) {
        final CompoundTag data = create ? WarlockeryEntityData.get(target) : WarlockeryEntityData.getIfPresent(target);
        if (data == null) {
            return java.util.Optional.empty();
        }
        final java.util.Optional<CompoundTag> existing = data.getCompound(ACTIVE_HEXES);
        if (existing.isPresent() || !create) {
            return existing;
        }
        final CompoundTag active = new CompoundTag();
        data.put(ACTIVE_HEXES, active);
        return java.util.Optional.of(active);
    }
}
