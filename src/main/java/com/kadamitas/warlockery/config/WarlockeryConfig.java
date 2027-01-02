package com.kadamitas.warlockery.config;

import net.minecraftforge.common.ForgeConfigSpec;

public final class WarlockeryConfig {
    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.BooleanValue ARM_PILLAGERS;
    private static final ForgeConfigSpec.IntValue PILLAGER_SCAN_INTERVAL;
    private static final ForgeConfigSpec.BooleanValue HOBGOBLIN_ENCLAVES;
    private static final ForgeConfigSpec.IntValue HOBGOBLIN_ENCLAVE_INTERVAL;
    private static final ForgeConfigSpec.DoubleValue HOBGOBLIN_ENCLAVE_CHANCE;
    private static final ForgeConfigSpec.IntValue HOBGOBLIN_PATRON_SPAWN_CHANCE;
    private static final ForgeConfigSpec.ConfigValue<String> WICKER_SPAWNER_MOBS;
    private static final ForgeConfigSpec.IntValue WORLD_GEN_FREQUENCY;
    private static final ForgeConfigSpec.BooleanValue GENERATE_COVENS;
    private static final ForgeConfigSpec.BooleanValue GENERATE_WICKER_MEN;
    private static final ForgeConfigSpec.BooleanValue GENERATE_SHACKS;
    private static final ForgeConfigSpec.BooleanValue GENERATE_GOBLIN_HUTS;
    private static final ForgeConfigSpec.BooleanValue SILVER_HUNTS;
    private static final ForgeConfigSpec.IntValue SILVER_HUNT_INTERVAL;
    private static final ForgeConfigSpec.DoubleValue SILVER_HUNT_CHANCE;
    private static final ForgeConfigSpec.BooleanValue SETTLEMENT_FORTIFICATIONS;
    private static final ForgeConfigSpec.BooleanValue VILLAGE_ASSAULTS;
    private static final ForgeConfigSpec.DoubleValue VILLAGE_ASSAULT_FREQUENCY;

    private static final ForgeConfigSpec.BooleanValue VOLATILITY_BLOCK_DAMAGE;
    private static final ForgeConfigSpec.IntValue DISEASE_REMOVAL_CHANCE;
    private static final ForgeConfigSpec.BooleanValue DOUBLE_FUME_FILTER_CHANCE;

    static {
        final ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("worldEvents");
        ARM_PILLAGERS = builder
            .comment("Allows nearby pillagers to equip silver weapons when they encounter werewolves.")
            .define("armPillagersAgainstWerewolves", true);
        PILLAGER_SCAN_INTERVAL = builder
            .comment("Ticks between checks for pillagers and werewolves near a player.")
            .defineInRange("pillagerScanIntervalTicks", 200, 20, Integer.MAX_VALUE);
        HOBGOBLIN_ENCLAVES = builder
            .comment("Allows encounters with traveling Hobgoblin caravans in the wilderness.")
            .define("enableHobgoblinEnclaves", true);
        HOBGOBLIN_ENCLAVE_INTERVAL = builder
            .comment("Ticks between attempts to spawn a traveling Hobgoblin caravan.")
            .defineInRange("hobgoblinEnclaveAttemptIntervalTicks", 2_400, 20, Integer.MAX_VALUE);
        HOBGOBLIN_ENCLAVE_CHANCE = builder
            .comment("Chance from 0.0 to 1.0 for each eligible Hobgoblin caravan encounter.")
            .defineInRange("hobgoblinEnclaveChance", 0.1D, 0.0D, 1.0D);
        HOBGOBLIN_PATRON_SPAWN_CHANCE = builder
            .comment("Chance per 10,000 five-second pulses at a statue with 15 or more worshippers. Set to 0 to disable.")
            .defineInRange("hobgoblinPatronSpawnChance", 10, 0, 100);
        WORLD_GEN_FREQUENCY = builder
            .comment("One wilderness landmark candidate per square of this many chunks plus eight on each side.")
            .defineInRange("worldGenFrequency", 12, 1, 64);
        GENERATE_COVENS = builder.define("generateCovens", true);
        GENERATE_WICKER_MEN = builder.define("generateWickerMen", true);
        GENERATE_SHACKS = builder.define("generateShacks", true);
        GENERATE_GOBLIN_HUTS = builder.define("generateGoblinHuts", true);
        WICKER_SPAWNER_MOBS = builder
            .comment("Comma-separated entity IDs for wicker spawners. Repeat an ID to increase its weight.")
            .define("wickerSpawnerMobs", "minecraft:zombie,minecraft:zombie,minecraft:skeleton");
        SILVER_HUNTS = builder
            .comment("Allows rare full-moon battles between werewolves and silver-equipped hunters.")
            .define("enableSilverHunts", true);
        SILVER_HUNT_INTERVAL = builder
            .comment("Ticks between attempts to begin a full-moon silver hunt.")
            .defineInRange("silverHuntAttemptIntervalTicks", 1_200, 20, Integer.MAX_VALUE);
        SILVER_HUNT_CHANCE = builder
            .comment("Chance from 0.0 to 1.0 for each eligible full-moon silver hunt attempt.")
            .defineInRange("silverHuntChance", 1.0D / 14.0D, 0.0D, 1.0D);
        SETTLEMENT_FORTIFICATIONS = builder
            .comment("Allows villages to construct walls, gates and patrol stairs and recruit guards.")
            .define("enableSettlementFortifications", true);
        VILLAGE_ASSAULTS = builder
            .comment("Allows goblin, vampire, and werewolf assaults against defended settlements.")
            .define("enableVillageAssaults", true);
        VILLAGE_ASSAULT_FREQUENCY = builder
            .comment("Scales the randomized delay between settlement assaults. Lower values make assaults more frequent.")
            .defineInRange("villageAssaultDelayMultiplier", 1.0D, 0.25D, 16.0D);
        VOLATILITY_BLOCK_DAMAGE = builder
            .comment("Allows Volatility explosions to break blocks where other protections permit it.")
            .define("allowVolatilityPotionBlockDamage", true);
        DISEASE_REMOVAL_CHANCE = builder
            .comment("Each disease patch has a one in N chance of disappearing every 15 ticks. Set to 0 to disable decay.")
            .defineInRange("diseaseBlockRemovalChance", 10, 0, Integer.MAX_VALUE);
        DOUBLE_FUME_FILTER_CHANCE = builder
            .comment("Doubles the bonus chance of collecting fumes from a filtered oven funnel.")
            .define("doubleFumeFilterChance", false);
        builder.pop();
        SPEC = builder.build();
    }

    private WarlockeryConfig() {
    }

    public static boolean allowVolatilityPotionBlockDamage() {
        return VOLATILITY_BLOCK_DAMAGE.get();
    }

    public static int diseaseBlockRemovalChance() {
        return DISEASE_REMOVAL_CHANCE.get();
    }

    public static boolean doubleFumeFilterChance() {
        return DOUBLE_FUME_FILTER_CHANCE.get();
    }

    public static boolean armPillagers() {
        return ARM_PILLAGERS.get();
    }

    public static int pillagerScanInterval() {
        return PILLAGER_SCAN_INTERVAL.get();
    }

    /** Retain the saved enclave settings for traveling caravan encounters. */
    public static boolean hobgoblinEnclaves() {
        return HOBGOBLIN_ENCLAVES.get();
    }

    public static int hobgoblinEnclaveInterval() {
        return HOBGOBLIN_ENCLAVE_INTERVAL.get();
    }

    public static double hobgoblinEnclaveChance() {
        return HOBGOBLIN_ENCLAVE_CHANCE.get();
    }

    public static int hobgoblinPatronSpawnChance() {
        return HOBGOBLIN_PATRON_SPAWN_CHANCE.get();
    }

    public static int worldGenFrequency() { return WORLD_GEN_FREQUENCY.get(); }

    public static boolean generateCovens() { return GENERATE_COVENS.get(); }

    public static boolean generateWickerMen() { return GENERATE_WICKER_MEN.get(); }

    public static boolean generateShacks() { return GENERATE_SHACKS.get(); }

    public static boolean generateGoblinHuts() { return GENERATE_GOBLIN_HUTS.get(); }

    public static String wickerSpawnerMobs() {
        return WICKER_SPAWNER_MOBS.get();
    }

    public static boolean silverHunts() {
        return SILVER_HUNTS.get();
    }

    public static int silverHuntInterval() {
        return SILVER_HUNT_INTERVAL.get();
    }

    public static double silverHuntChance() {
        return SILVER_HUNT_CHANCE.get();
    }

    public static boolean settlementFortifications() {
        return SETTLEMENT_FORTIFICATIONS.get();
    }

    public static boolean villageAssaults() {
        return VILLAGE_ASSAULTS.get();
    }

    public static double villageAssaultFrequency() {
        return VILLAGE_ASSAULT_FREQUENCY.get();
    }
}
