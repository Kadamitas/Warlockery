package com.kadamitas.warlockery.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The reader faces north at placement. The three-block statue then faces south over the pit. */
final class ManualQuarryDiagram {
    private static final int INK = 0xFF463334;
    private static final int STONE = 0xFF899696;
    private static final int GROUND = 0xFFCAD09F;
    private static final int EARTH = 0xFF956446;
    private static final int ROWS = 9;
    private static final int COLUMNS = 7;
    private static final int LEGEND_ROWS = 5;

    private ManualQuarryDiagram() {}

    /** Reserve the pictogram row underneath the map, even when the text starts on the next page. */
    static int height(final ManualLayout layout) {
        final int available = layout.bodyTextBottom() - layout.bodyTextTop() - 27;
        return available < 59 || layout.contentWidth() < 170 ? 0 : Math.min(86, available);
    }

    static void draw(final GuiGraphicsExtractor graphics, final Font font, final ManualLayout layout,
                     final int textX, final int textWidth) {
        final int height = height(layout);
        if (height == 0) return;
        final int cell = (height - 5) / ROWS;
        final int top = layout.bodyTextTop() + 1;
        final int left = textX + 1;
        final int keyX = left + COLUMNS * cell + (textWidth > 215 ? 16 : 10);
        final int line = (height - 4) / LEGEND_ROWS;
        final int keyY = top + (line - 8) / 2;

        // The origin is the statue's middle block. The first dug row is z+2, the last is z+8.
        graphics.fill(left - 1, top - 1, left + COLUMNS * cell, top + ROWS * cell, INK);
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLUMNS; col++) {
                final int x = left + col * cell;
                final int y = top + row * cell;
                final int size = cell - 1;
                if (row == 0 && col >= 2 && col <= 4) {
                    statue(graphics, x, y, size);
                } else if (row == 1 && col == 0) {
                    chest(graphics, x, y, size);
                } else if (row < 2) {
                    graphics.fill(x, y, x + size, y + size, GROUND);
                } else {
                    pit(graphics, x, y, size);
                }
            }
        }

        // Keep the map north-up. Match each key's shape and color to a tile on the left.
        graphics.fill(keyX + 3, keyY, keyX + 5, keyY + 8, INK);
        graphics.fill(keyX + 2, keyY + 1, keyX + 6, keyY + 3, INK);
        graphics.fill(keyX, keyY + 3, keyX + 8, keyY + 4, INK);
        label(graphics, font, keyX, keyY, "manual.warlockery.quarry_map.north");
        for (int i = 1; i < LEGEND_ROWS; i++) {
            final int y = keyY + i * line;
            graphics.fill(keyX - 1, y - 1, keyX + 8, y + 8, INK);
        }
        statue(graphics, keyX, keyY + line, 7);
        chest(graphics, keyX, keyY + 2 * line, 7);
        graphics.fill(keyX, keyY + 3 * line, keyX + 7, keyY + 3 * line + 7, GROUND);
        pit(graphics, keyX, keyY + 4 * line, 7);
        label(graphics, font, keyX, keyY + line, "manual.warlockery.quarry_map.statue");
        label(graphics, font, keyX, keyY + 2 * line, "manual.warlockery.quarry_map.chest");
        label(graphics, font, keyX, keyY + 3 * line, "manual.warlockery.quarry_map.gap");
        label(graphics, font, keyX, keyY + 4 * line, "manual.warlockery.quarry_map.pit");
    }

    private static void statue(final GuiGraphicsExtractor g, final int x, final int y, final int size) {
        g.fill(x, y, x + size, y + size, STONE);
        g.fill(x, y, x + size, y + 1, 0xFFE0E6E0);
        g.fill(x + 1, y + 2, x + size - 1, y + size - 1, 0xFF506064);
    }

    private static void chest(final GuiGraphicsExtractor g, final int x, final int y, final int size) {
        g.fill(x, y, x + size, y + size, 0xFFE9A333);
        g.fill(x, y + 2, x + size, y + 3, INK);
        g.fill(x + size / 2, y + 1, x + size / 2 + 1, y + 4, 0xFFFFF0BA);
    }

    private static void pit(final GuiGraphicsExtractor g, final int x, final int y, final int size) {
        g.fill(x, y, x + size, y + size, EARTH);
        g.fill(x, y, x + size, y + 1, 0xFF6B4537);
        g.fill(x + 1, y + size - 1, x + size, y + size, 0xFFBA8763);
    }

    private static void label(final GuiGraphicsExtractor graphics, final Font font,
                              final int x, final int y, final String key) {
        graphics.text(font, ManualTypography.readable(Component.translatable(key), 0x482F28), x + 12, y, -1, false);
    }
}
