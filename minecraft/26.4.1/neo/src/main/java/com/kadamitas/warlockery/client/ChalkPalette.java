package com.kadamitas.warlockery.client;

/** The circle book and placed chalk use the same four inks. */
final class ChalkPalette {
    private ChalkPalette() {}

    static int color(final String id) {
        return switch (id) {
            case "circle", "circleglyphgolden" -> 0xFFFFD75C;
            case "circleglyphinfernal" -> 0xFF428BFF;
            case "circleglyph_veil" -> 0xFFC584FF;
            default -> 0xFFFFFFFF;
        };
    }
}
