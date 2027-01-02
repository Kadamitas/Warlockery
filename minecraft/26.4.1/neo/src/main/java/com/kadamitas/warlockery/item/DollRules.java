package com.kadamitas.warlockery.item;

public final class DollRules {
    public static final int DURABILITY_REPAIRED_PER_CHARGE = 2;

    static final int MAX_CORRUPTION_TARGETS = 10;

    private DollRules() {
    }

    static double sampleChance(final float collector, final float target, final boolean sneaking,
                               final boolean invisible) {
        final double difference = Math.abs(target - collector) % 360.0;
        if (difference < 45.0 || difference > 315.0) return sneaking ? 0.6 : 0.3;
        return (sneaking ? 0.1 : 0.01) + (invisible ? 0.1 : 0.0);
    }

    static int shoveStrength(final int remaining) {
        return Math.clamp((80 - remaining) / 20, 0, 4);
    }

    public static boolean isLethal(final float health, final float finalDamage) {
        return finalDamage >= health;
    }

    /** A lethal guard restores the full existing maximum; it never adds temporary or extra hearts. */
    public static float restoredHealth(final float maximumHealth) {
        return Math.max(1.0F, maximumHealth);
    }

    public static boolean needsRepair(final int damage, final int maxDamage) {
        return maxDamage > 0 && damage > 0;
    }

    static boolean needsEmergencyRepair(final int damage, final int maxDamage) {
        return needsRepair(damage, maxDamage) && damage >= (int) (maxDamage * 0.9F);
    }

    static boolean needsHungerGuard(final float health, final float damage) {
        return damage > 0.0F && health - damage <= 2.0F;
    }

    public static int repairedDamage(final int damage) {
        return Math.max(0, damage - DURABILITY_REPAIRED_PER_CHARGE);
    }

    static boolean hasRequiredGuards(final int available, final int required) {
        if (available < 0 || required < 1) {
            throw new IllegalArgumentException("Hex guard counts must be nonnegative and require at least one doll");
        }
        return available >= required;
    }

    static CorruptionPlan corruptionPlan(
        final boolean guarded,
        final int availableProtectionDolls,
        final int maximumTargets
    ) {
        if (availableProtectionDolls < 0 || maximumTargets < 0) {
            throw new IllegalArgumentException("Corruption counts must be nonnegative");
        }
        final boolean intercepted = guarded && availableProtectionDolls > 0 && maximumTargets > 0;
        return new CorruptionPlan(
            intercepted,
            intercepted ? 0 : Math.min(availableProtectionDolls, maximumTargets)
        );
    }

    static int destructionWear(final boolean damageable, final int maximumDamage) {
        if (maximumDamage < 0) {
            throw new IllegalArgumentException("Maximum damage must be nonnegative");
        }
        return damageable ? Math.max(1, maximumDamage) : 1;
    }

    record CorruptionPlan(boolean intercepted, int dollsToDamage) {
    }
}
