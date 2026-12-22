package com.kadamitas.warlockery.transformation;

import java.util.List;

public final class VampireSustenanceRules {
    private static final List<Integer> CAPACITIES = List.of(
        0, 750, 1_000, 1_250, 1_500, 1_750, 2_000, 2_250, 2_500, 3_250, 3_500
    );
    public static final int NEUTRAL_FOOD_LEVEL = 17;
    public static final int REGENERATION_INTERVAL_TICKS = 80;

    private VampireSustenanceRules() {
    }

    public static int capacity(final int level) {
        if (level < 0 || level >= CAPACITIES.size()) {
            throw new IllegalArgumentException("Vampire level must be between 0 and 10");
        }
        return CAPACITIES.get(level);
    }

    public static List<Integer> capacities() {
        return CAPACITIES;
    }

    public static boolean updateSanguine(
        final boolean vampire,
        final boolean latched,
        final int blood,
        final int maximumBlood
    ) {
        if (!vampire || maximumBlood <= 0) {
            return false;
        }
        final int reserve = Math.clamp(blood, 0, maximumBlood);
        return latched ? (long) reserve * 10L >= (long) maximumBlood * 9L : reserve == maximumBlood;
    }

    public static Status status(final int blood, final int maximumBlood, final boolean sanguine) {
        if (blood <= 0 || maximumBlood <= 0) {
            return Status.STARVED;
        }
        return sanguine ? Status.SANGUINE : Status.SATED;
    }

    public static boolean shouldRegenerate(
        final boolean naturalRegeneration,
        final boolean sanguine,
        final boolean hurt,
        final long tickCount
    ) {
        return naturalRegeneration && sanguine && hurt && tickCount % REGENERATION_INTERVAL_TICKS == 0;
    }

    public static int regenerationBloodCost(final int maximumBlood) {
        return Math.max(1, Math.ceilDiv(Math.max(0, maximumBlood), 100));
    }

    public enum Status {
        STARVED,
        SATED,
        SANGUINE
    }
}
