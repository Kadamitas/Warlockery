package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.item.UtilityDecision;

public final class UtilityDeviceRules {
    private UtilityDeviceRules() {
    }

    public static UtilityDecision bloodCrucible(final boolean vampire, final boolean blood) {
        if (!vampire) {
            return UtilityDecision.failure("vampire_required");
        }
        return blood ? UtilityDecision.success("fed") : UtilityDecision.failure("missing_blood");
    }

    public static UtilityDecision coffin(final boolean vampire, final boolean daytime) {
        if (!vampire) {
            return UtilityDecision.failure("vampire_required");
        }
        return daytime ? UtilityDecision.success("nightfall") : UtilityDecision.failure("already_night");
    }

    public static UtilityDecision leechChest(final boolean vial, final boolean victim) {
        if (!vial) {
            return UtilityDecision.failure("missing_vial");
        }
        return victim ? UtilityDecision.success("sampled") : UtilityDecision.failure("missing_victim");
    }

    public static UtilityDecision garlicWard(final boolean vampire) {
        return vampire
            ? UtilityDecision.failure("vampire_burned")
            : UtilityDecision.success("warding");
    }

    public static UtilityDecision mirror(final boolean mirrorTool) {
        return mirrorTool ? UtilityDecision.success("bound") : UtilityDecision.failure("missing_mirror");
    }

    public static UtilityDecision spiritPortal(final boolean destination) {
        return destination ? UtilityDecision.success("travelled") : UtilityDecision.failure("missing_destination");
    }

    public static UtilityDecision trentEffigy(final boolean offering) {
        return offering ? UtilityDecision.success("awakened") : UtilityDecision.failure("missing_sapling");
    }

    public static boolean harmsDisease(final boolean living, final boolean immune) {
        return living && !immune;
    }

    public static boolean trapsInPit(final boolean living, final boolean sneaking) {
        return living && !sneaking;
    }

    static final int MAX_PAIR_DISTANCE = 16;
    static final int REPLICATION_POWER = 2_000;

    static boolean canPair(final double distance, final boolean sameDimension, final boolean exitClear) {
        return sameDimension && exitClear && distance > 0.0 && distance <= MAX_PAIR_DISTANCE;
    }

    static double fairnessScore(
        final float health,
        final float maximumHealth,
        final float absorption,
        final int armor
    ) {
        final double vitality = maximumHealth <= 0.0F ? 0.0 : health / maximumHealth;
        return vitality * 20.0 + absorption + armor * 0.5;
    }

    static String direction(final double horizontal, final double vertical) {
        if (Math.abs(horizontal) > Math.abs(vertical)) {
            return horizontal < 0.0 ? "west" : "east";
        }
        return vertical < 0.0 ? "north" : "south";
    }
}
