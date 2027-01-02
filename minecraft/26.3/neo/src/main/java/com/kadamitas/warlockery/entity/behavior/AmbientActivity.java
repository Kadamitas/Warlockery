package com.kadamitas.warlockery.entity.behavior;

import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import org.jspecify.annotations.Nullable;

enum AmbientActivity {
    WINTER_HEARTH(0, 400, 18, 24_000),
    SHINY_CURIOSITY(2, 240, 10, 3_600),
    NIGHT_PERCH(3, 300, 8, 3_600),
    POND_REST(4, 300, 8, 3_600),
    HAUNTED_BELL(5, 400, 14, 6_000),
    STORM_ROD(6, 300, 8, 3_600),
    HAY_REST(9, 400, 12, 6_000),
    VILLAGE_WATCH(10, 300, 10, 3_600),
    FAMILIAR_HOME(11, 300, 8, 3_600),
    THORN_GARDEN(12, 300, 8, 3_600),
    MIRROR_GAZE(13, 300, 10, 3_600),
    MOON_GAZE(14, 300, 8, 3_600);

    // Keep the original stagger and roll for each activity even when entries are removed.
    private final int seed;
    private final int interval;
    private final int chance;
    final int cooldown;
    final String cooldownKey;

    AmbientActivity(int seed, int interval, int chance, int cooldown) {
        this.seed = seed;
        this.interval = interval;
        this.chance = chance;
        this.cooldown = cooldown;
        this.cooldownKey = "WarlockeryAmbientCooldown" + name();
    }

    boolean due(int tickCount, int entityId, long gameTime) {
        if (Math.floorMod(tickCount + entityId * 17 + seed * 31, interval) != 0) {
            return false;
        }
        final long mixed = gameTime * 31L + entityId * 0x9E3779B9L + seed * 0xC2B2AE35L;
        return Math.floorMod(mixed ^ mixed >>> 16, chance) == 0;
    }

    static @Nullable AmbientActivity forKind(CreatureKind kind) {
        return switch (kind) {
            case DEMON, HELLHOUND, EMBERHORN_ARCHFIEND, ABYSSAL_REGENT -> WINTER_HEARTH;
            case IMP, STONEBROKER, FORGEWARDEN -> SHINY_CURIOSITY;
            case OWL -> NIGHT_PERCH;
            case TOAD -> POND_REST;
            case POLTERGEIST -> HAUNTED_BELL;
            case STORM_SIMIAN -> STORM_ROD;
            case PALE_STEED, NIGHTMARE -> HAY_REST;
            case IRONBOUND_SENTINEL, WEREWOLF_HUNTER -> VILLAGE_WATCH;
            case CAT, FAMILIAR -> FAMILIAR_HOME;
            case BRAMBLE_COLOSSUS -> THORN_GARDEN;
            case GLASS_DOPPELGANGER -> MIRROR_GAZE;
            case THORNED_PURSUER, WEREWOLF -> MOON_GAZE;
            default -> null;
        };
    }
}
