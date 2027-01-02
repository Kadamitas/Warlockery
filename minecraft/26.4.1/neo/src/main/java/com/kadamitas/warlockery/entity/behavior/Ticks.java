package com.kadamitas.warlockery.entity.behavior;

import java.util.UUID;

/** Absolute deadlines advance offline. Loaded tick counters advance only while a mob ticks. */
public final class Ticks {

    /**
     * The furthest ahead a stored deadline may point. A deadline beyond this survived an unload of
     * unbounded length and would leave the entity inert, so it is pulled back to the horizon.
     */
    public static final long MAX_FUTURE_HORIZON_TICKS = 20_000L;

    private Ticks() {
    }

    public static boolean isNight(final long dayTime) {
        final long time = Math.floorMod(dayTime, 24_000L);
        return time >= 13_000L && time <= 23_000L;
    }

    public static boolean isDay(final long dayTime) {
        return !isNight(dayTime);
    }

    /** Whether an absolute deadline has arrived. */
    public static boolean due(final long deadline, final long now) {
        return now >= deadline;
    }

    /** Addition that saturates rather than wrapping, for deadlines built from stored offsets. */
    public static long saturatingAdd(final long left, final long right) {
        final long sum = left + right;
        if (((left ^ sum) & (right ^ sum)) < 0) {
            return left > 0 ? Long.MAX_VALUE : Long.MIN_VALUE;
        }
        return sum;
    }

    /** Pulls a stored deadline back inside the horizon, so a long unload cannot strand it. */
    public static long clampDeadline(final long deadline, final long now, final long horizonTicks) {
        if (deadline <= now) {
            return now;
        }
        return Math.min(deadline, saturatingAdd(now, horizonTicks));
    }

    public static long clampDeadline(final long deadline, final long now) {
        return clampDeadline(deadline, now, MAX_FUTURE_HORIZON_TICKS);
    }

    /** Advances a loaded countdown by one tick, never below zero. */
    public static int decrementLoaded(final int remaining) {
        return Math.max(0, remaining - 1);
    }

    /** Brings a persisted countdown back into range, so hand-edited or corrupt data cannot stick. */
    public static int clampRemaining(final int stored, final int maximum) {
        return Math.clamp(stored, 0, maximum);
    }

    /**
     * A deterministic per-entity offset in {@code [0, span)}, for staggering cadence across a crowd
     * without ever consulting absolute world time.
     *
     * <p>The committed families use two different hashes, {@code msb ^ lsb} and {@code lsb} alone.
     * This is the mixing variant. Adopting it changes only which tick within a period an entity
     * fires on, never whether it fires, so it is safe to switch to but is not bit compatible with a
     * family that persisted a schedule derived from the other variant.</p>
     */
    public static int stableOffset(final UUID identity, final int span) {
        if (span <= 0) {
            return 0;
        }
        final long bits = identity.getMostSignificantBits() ^ identity.getLeastSignificantBits();
        return (int) Math.floorMod(bits, span);
    }
}
