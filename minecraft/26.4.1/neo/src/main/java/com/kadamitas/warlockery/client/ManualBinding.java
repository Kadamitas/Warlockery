package com.kadamitas.warlockery.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Painted behind the book's live text and controls. All measurements are in scaled GUI pixels. */
final class ManualBinding {
    static final int INK = 0xFF352720;
    static final int WINE = 0xFF7C2529;
    static final int GOLD = 0xFFAA7737;
    static final int LEATHER = 0xFF182824;
    static final int PAPER = 0xFFF8EDD3;
    static final int LINK = 0x0B615F;
    private static final FontDescription.Resource DISPLAY =
        new FontDescription.Resource(Identifier.fromNamespaceAndPath("warlockery", "manual_title"));

    private ManualBinding() {}

    static void draw(GuiGraphicsExtractor g, ManualLayout l) {
        int x = l.left(), y = l.top(), r = l.right(), b = l.bottom();
        g.fill(x + 2, y + 4, r + 2, b + 4, 0x730E0905);
        g.fill(x, y, r, b, LEATHER);
        g.outline(x + 2, y + 2, r - x - 4, b - y - 4, 0xFFB68C4D);
        int edge = Math.min(7, l.pageInset());
        int left = x + edge, right = r - edge;
        int top = y + 7, bottom = b - 7;
        g.fill(left, top, right, bottom + 2, 0xFF886239);
        g.fill(left, top, right, bottom + 1, 0xFFE1C494);
        g.fillGradient(left, top, right, bottom, 0xFFFFF5DD, 0xFFF3E4C6);
        for (int side : new int[]{-1, 1}) {
            int outside = side < 0 ? left : right - 1;
            for (int i = 0; i < edge - 1; ++i) {
                int px = outside - side * i;
                g.fill(px, top + 1, px + 1, bottom, i % 2 == 0 ? 0xFFC9A779 : 0xFFF2D8AE);
            }
            for (int vertical : new int[]{-1, 1}) {
                // Stepped brass corners, like the cover of the bound edition.
                int cx = side < 0 ? x + 2 : r - 3, cy = vertical < 0 ? y + 2 : b - 3;
                for (int step = 0; step < 3; ++step) {
                    int len = 13 - step * 4;
                    int px = cx - side * step * 2, py = cy - vertical * step * 2;
                    g.fill(Math.min(px, px - side * len), py, Math.max(px, px - side * len) + 1, py + 1, GOLD);
                    g.fill(px, Math.min(py, py - vertical * len), px + 1, Math.max(py, py - vertical * len) + 1, GOLD);
                }
            }
        }
        if (l.navigationWidth() == 0) return;
        int spine = l.spine();
        int half = l.gutter() / 2;
        g.fill(spine - half, top, spine + half, bottom, 0x22835A35);
        g.fill(spine - half / 2, top, spine + half / 2, bottom, 0x45815836);
        g.fill(spine - 1, top, spine + 1, bottom, 0xFF93613B);
        g.fill(spine + 1, top, spine + 2, bottom, 0xFFFAE9C4);
        if (half >= 7) {
            g.fill(spine - 5, y, spine + 5, top + 23, WINE);
            for (int i = 0; i < 5; ++i) {
                g.fill(spine - 5, top + 23 + i, spine - i, top + 24 + i, WINE);
                g.fill(spine + i, top + 23 + i, spine + 5, top + 24 + i, WINE);
            }
            diamond(g, spine, top + 13, 2, 0xFFE3B86A);
        }
    }

    static void diamond(GuiGraphicsExtractor g, int cx, int cy, int radius, int color) {
        for (int i = -radius; i <= radius; i++) {
            int w = radius - Math.abs(i);
            g.fill(cx - w, cy + i, cx + w + 1, cy + i + 1, color);
        }
    }

    /** Printer’s ornament for the empty foot of a short index. */
    static void moon(GuiGraphicsExtractor g, int cx, int cy) {
        // Draw a crescent a row at a time so the paper shows through the cutout.
        for (int y = -10; y <= 10; ++y) {
            int edge = (int) Math.round(Math.sqrt(100 - y * y));
            int cut = 81 - (y + 3) * (y + 3);
            int end = cut < 0 ? edge : Math.min(edge, 5 - (int) Math.round(Math.sqrt(cut)));
            if (end >= -edge) g.fill(cx - edge, cy + y, cx + end + 1, cy + y + 1, GOLD);
        }
        star(g, cx + 8, cy - 5, 4, WINE);
        star(g, cx + 1, cy - 1, 2, GOLD);
        for (int sign : new int[]{-1, 1}) {
            star(g, cx + sign * 21, cy, 4, GOLD);
            int start = cx + sign * 29, end = cx + sign * 43;
            g.fill(Math.min(start, end), cy, Math.max(start, end) + 1, cy + 1, 0xFFBE965F);
            diamond(g, end, cy, 1, WINE);
        }
    }

    private static void star(GuiGraphicsExtractor g, int x, int y, int radius, int color) {
        diamond(g, x, y, radius / 2, color);
        g.fill(x - radius, y, x + radius + 1, y + 1, color);
        g.fill(x, y - radius, x + 1, y + radius + 1, color);
    }

    static void rule(GuiGraphicsExtractor g, int x, int y, int width) {
        int center = x + width / 2;
        if (width < 34) return;
        g.fill(x, y, center - 9, y + 1, 0xFFBE965F);
        g.fill(center + 10, y, x + width, y + 1, 0xFFBE965F);
        diamond(g, center, y, 4, GOLD);
        diamond(g, center, y, 3, PAPER);
        diamond(g, center, y, 1, WINE);
        diamond(g, center - 9, y, 1, GOLD);
        diamond(g, center + 9, y, 1, GOLD);
    }

    static void title(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int width) {
        var display = text.copy().withStyle(style -> style.withFont(DISPLAY).withColor(WINE));
        int size = font.width(display);
        if (size > width * 1.7F) {
            var heading = ManualTypography.readable(text, WINE);
            int wrap = Math.max(1, width);
            var lines = font.split(heading, wrap);
            // Long volume names still need their final words at compact GUI scales.
            while (lines.size() > 2 && wrap < font.width(heading)) {
                wrap += Math.max(8, wrap / 8);
                lines = font.split(heading, wrap);
            }
            float factor = (float) width / wrap;
            g.pose().pushMatrix();
            g.pose().translate(x, y - (lines.size() > 1 ? 5 : 0));
            g.pose().scale(factor, factor);
            for (int line = 0; line < lines.size(); ++line) {
                var value = lines.get(line);
                g.text(font, value, (wrap - font.width(value)) / 2, line * 11, -1, false);
            }
            g.pose().popMatrix();
            return;
        }
        float scale = Math.min(1.15F, (float) width / Math.max(1, size));
        g.pose().pushMatrix();
        g.pose().translate(x + Math.round((width - size * scale) / 2), y);
        g.pose().scale(scale, scale);
        g.text(font, display, 0, 0, -1, false);
        g.pose().popMatrix();
    }

    static void search(GuiGraphicsExtractor g, int x, int y, int width, boolean focused) {
        int ink = focused ? WINE : GOLD;
        g.fill(x, y, x + width, y + 18, 0x55D8BC89);
        g.outline(x, y, width, 18, ink);
        g.outline(x + 5, y + 5, 6, 6, ink);
        g.fill(x + 10, y + 10, x + 12, y + 12, ink);
        g.fill(x + 12, y + 12, x + 13, y + 14, ink);
    }

    /** The title page's device is the actual book item, including resource-pack replacements. */
    static void seal(GuiGraphicsExtractor g, ItemStack book, int x, int y, int width, int space) {
        if (space < 66 || width < 138 || book.isEmpty()) return;
        int cx = x + width / 2, cy = y + Math.min(62, space / 2);
        int wing = Math.min(86, width / 2 - 5);
        for (int d : new int[]{-1, 1}) {
            int a = cx + d * 38, b = cx + d * wing;
            g.fill(Math.min(a, b), cy, Math.max(a, b), cy + 1, GOLD);
            diamond(g, b, cy, 2, GOLD);
            diamond(g, cx + d * 35, cy, 2, WINE);
            for (int i = 1; i < 4; i++) {
                diamond(g, cx + d * (47 + i * 6), cy - 5, 1, GOLD);
                diamond(g, cx + d * (47 + i * 6), cy + 5, 1, GOLD);
            }
        }
        diamond(g, cx, cy, 29, GOLD);
        diamond(g, cx, cy, 28, PAPER);
        diamond(g, cx, cy, 25, LEATHER);
        g.fill(cx - 19, cy - 19, cx + 20, cy + 20, LEATHER);
        g.outline(cx - 18, cy - 18, 37, 37, 0xFFE3B86A);
        for (int d : new int[]{-1, 1}) {
            diamond(g, cx, cy + d * 21, 1, 0xFFE3B86A);
            diamond(g, cx + d * 21, cy, 1, 0xFFE3B86A);
        }
        g.pose().pushMatrix();
        g.pose().translate(cx - 14, cy - 14);
        g.pose().scale(1.75F, 1.75F);
        g.fakeItem(book, 0, 0);
        g.pose().popMatrix();
    }
}
