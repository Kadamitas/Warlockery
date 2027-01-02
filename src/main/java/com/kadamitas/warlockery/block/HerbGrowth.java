package com.kadamitas.warlockery.block;

/** Growth limits are independent of the eight crop states retained for old saves. */
enum HerbGrowth {
    ARTICHOKE(4, false), BELLADONNA(4, false), DREAMROOT(4, true), GARLIC(5, false),
    MANDRAKE(4, false), SNOWBELL(4, false), WOLFSBANE(7, true), WORMWOOD(4, false);

    final int maturity;
    final boolean singleStageMeal;

    HerbGrowth(final int maturity, final boolean singleStageMeal) {
        this.maturity = maturity;
        this.singleStageMeal = singleStageMeal;
    }

    static HerbGrowth forCrop(final String id) {
        return switch (id) {
            case "artichoke" -> ARTICHOKE;
            case "belladonna" -> BELLADONNA;
            case "dreamroot" -> DREAMROOT;
            case "garlicplant" -> GARLIC;
            case "mandrake" -> MANDRAKE;
            case "snowbell" -> SNOWBELL;
            case "wolfsbane" -> WOLFSBANE;
            case "wormwood" -> WORMWOOD;
            default -> throw new IllegalArgumentException("Unknown herb " + id);
        };
    }

    boolean eligibleAge(final int age) {
        return age >= 0 && age < maturity;
    }
}
