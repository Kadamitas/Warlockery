package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.util.EnumLookup;
import com.kadamitas.warlockery.util.StringIdentified;
import java.util.Optional;

public enum MagicPath implements StringIdentified {
    IMP("imp", 80, 4, 8, 10),
    INFERNAL("infernal", 160, 1, 1, 0),
    GRAVE("grave", 120, 4, 10, 5),
    LIGHT("light", 120, 1, 5, 3),
    OTHERWHERE("otherwhere", 160, 1, 2, 1),
    OVERWORLD("overworld", 140, 12, 2, 2),
    SKY("sky", 120, 8, 10, 8);

    private static final EnumLookup<MagicPath> LOOKUP = EnumLookup.create("magic path", values());

    private final String id;
    private final int maximumReserve;
    private final int selfCost;
    private final int targetCost;
    private final int worldCost;

    MagicPath(String id, int maximumReserve, int selfCost, int targetCost, int worldCost) {
        this.id = id;
        this.maximumReserve = maximumReserve;
        this.selfCost = selfCost;
        this.targetCost = targetCost;
        this.worldCost = worldCost;
    }

    public int cost(final MagicPathRules.ActionKind action) {
        return switch (action) {
            case SELF -> selfCost;
            case TARGET -> targetCost;
            case WORLD -> worldCost;
        };
    }

    public String id() {
        return id;
    }

    public int maximumReserve() {
        return maximumReserve;
    }

    public static Optional<MagicPath> find(final String id) {
        return LOOKUP.find(id);
    }

    public static MagicPath require(final String id) {
        return find(id).orElseThrow(() -> new IllegalArgumentException("Unknown magic path: " + id));
    }
}
