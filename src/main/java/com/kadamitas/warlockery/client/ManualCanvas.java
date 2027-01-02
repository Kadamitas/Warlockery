package com.kadamitas.warlockery.client;

import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Pixel coordinates in a 192 by 96 miniature. All item models come from the active client. */
final class ManualCanvas {
    private final GuiGraphicsExtractor g;
    private final Font font;
    private final Map<String, ItemStack> icons;
    private boolean mirrorRects;

    ManualCanvas(GuiGraphicsExtractor g, Font font, Map<String, ItemStack> icons) {
        this.g = g;
        this.font = font;
        this.icons = icons;
    }

    static float clamp(float t) { return Math.clamp(t, 0F, 1F); }

    static int lerp(int a, int b, float t) { return a + Math.round((b - a) * clamp(t)); }

    static float ease(float t) {
        float u = clamp(t);
        return u * u * (3 - 2 * u);
    }

    private static int ink(int color) {
        return (color >>> 24) == 0 ? color | 0xFF000000 : color;
    }

    void rect(int x, int y, int w, int h, int color) {
        // A negative pose scale reverses the vertices and the GUI culls the whole sprite.
        if (mirrorRects) x = -x - w;
        if (w > 0 && h > 0) g.fill(x, y, x + w, y + h, ink(color));
    }

    void box(int x, int y, int w, int h, int color) {
        if (w > 0 && h > 0) g.outline(x, y, w, h, ink(color));
    }

    void line(int x, int y, int endX, int endY, int color) {
        int dx = Math.abs(endX - x), dy = -Math.abs(endY - y);
        int sx = x < endX ? 1 : -1, sy = y < endY ? 1 : -1;
        int error = dx + dy;
        while (true) {
            if (x == endX || y == endY) {
                rect(Math.min(x,endX), Math.min(y,endY), Math.abs(endX-x)+1, Math.abs(endY-y)+1, color);
                break;
            }
            rect(x, y, 1, 1, color);
            int twice = 2 * error;
            if (twice >= dy) { error += dy; x += sx; }
            if (twice <= dx) { error += dx; y += sy; }
        }
    }

    void arrow(int x, int y, int endX, int endY, int color) {
        line(x, y, endX, endY, color);
        double theta = Math.atan2(endY-y, endX-x);
        for (int d : new int[]{-1, 1}) {
            line(endX, endY, endX - (int) Math.round(5 * Math.cos(theta + d * .66)),
                endY - (int) Math.round(5 * Math.sin(theta + d * .66)), color);
        }
    }

    void disk(int x, int y, int radius, int color) {
        for (int i = -radius; i <= radius; i++) {
            int side = (int) Math.sqrt(radius * radius - i * i);
            rect(x - side, y + i, 2 * side + 1, 1, color);
        }
    }

    void ring(int x, int y, int radius, int color) {
        for (int i = -radius; i <= radius; i++) {
            int side = (int) Math.sqrt(radius * radius - i * i);
            if (side < Math.abs(i)) continue;
            rect(x + side, y + i, 1, 1, color);
            rect(x - side, y + i, 1, 1, color);
            rect(x + i, y - side, 1, 1, color);
            rect(x + i, y + side, 1, 1, color);
        }
    }

    void spark(int x, int y, int color) {
        rect(x, y - 2, 1, 5, color);
        rect(x - 2, y, 5, 1, color);
    }

    void particles(int x, int y, float t, int color) {
        for (int i = 0; i < 7; i++) {
            float p = (t + .43F * i) % 1F;
            int px = x + Math.round((float) Math.sin(i * 5 + p * 3) * (6 + p * 7));
            int py = y - Math.round(p * 17);
            if (p > .25F && p < .54F) spark(px, py, color);
            else rect(px, py, 1, 1, color);
        }
    }

    private static final String POTION_ICON = "potion/";
    static final String WATER_BOTTLE = potionIcon("minecraft:water");

    static String potionIcon(String id) {
        return POTION_ICON + id;
    }

    private static ItemStack lookup(String name) {
        if (name.startsWith(POTION_ICON)) {
            return BuiltInRegistries.POTION.get(Identifier.parse(name.substring(POTION_ICON.length())))
                .map(potion -> net.minecraft.world.item.alchemy.PotionContents.createItemStack(net.minecraft.world.item.Items.POTION, potion))
                .orElse(ItemStack.EMPTY);
        }
        Identifier id = name.contains(":") ? Identifier.parse(name) : Identifier.fromNamespaceAndPath("warlockery", name);
        return BuiltInRegistries.ITEM.get(id).map(item -> new ItemStack(item.value())).orElse(ItemStack.EMPTY);
    }

    void item(String name, int x, int y) { item(name, x, y, 16); }

    void item(String name, int x, int y, int size) {
        if (name == null || name.isEmpty() || size < 1) return;
        ItemStack stack = icons.computeIfAbsent(name, ManualCanvas::lookup);
        if (stack.isEmpty()) return;
        g.pose().pushMatrix();
        g.pose().translate(x - size / 2F, y - size / 2F);
        g.pose().scale(size / 16F, size / 16F);
        g.fakeItem(stack, 0, 0);
        g.pose().popMatrix();
    }

    void travel(String name, int x1, int y1, int x2, int y2, float t) {
        float u = ease(t);
        item(name, lerp(x1, x2, u), lerp(y1, y2, u) - Math.round(40 * u * (1-u)));
    }

    void label(Component text, int x, int y, int width, int color) {
        var label = ManualTypography.readable(text);
        int pixels = font.width(label);
        float scale = Math.min(1, (float) width / Math.max(1, pixels));
        g.pose().pushMatrix();
        g.pose().translate(x - Math.round(pixels * scale / 2), y);
        g.pose().scale(scale, scale);
        g.text(font, label, 0, 0, ink(color), false);
        g.pose().popMatrix();
    }

    /** A woodland clearing at dusk, with a strip of level ground for demonstrations. */
    void background(float phase) {
        g.fillGradient(0, 0, 192, 72, 0xFF132039, 0xFF786484);
        disk(23, 16, 11, 0x16FFDE98);
        disk(23, 16, 8, 0xFFFFE6A9);
        disk(26, 14, 7, 0xFF23304B);
        for (int i = 0; i < 25; i++) {
            int x = (i * 89 + 11) % 192, y = (i * i * 7 + 5) % 40;
            if (Math.abs(x - 23) < 12) continue;
            if ((i + (int) (phase * 11)) % 11 == 0) spark(x, y, 0xFFE7AB);
            else rect(x, y, 1, 1, i % 2 == 0 ? 0xFDEACC : 0x9F9EBE);
        }
        for (int i = 0; i <= 24; i++) {
            int y = 46 + (int) (7 * Math.sin(i * .48)) + (i * 11 % 7);
            rect(i * 8, y, 8, 73 - y, 0x414565);
        }
        for (int i = 0; i < 14; i++) {
            int x = i * 15 - 2, y = 30 + (i * 27 % 23);
            pine(x, y, 5, 0x24394C);
        }
        rect(0, 61, 192, 13, 0x203D43);
        pine(5, 11, 9, 0x132C34);
        pine(182, 8, 9, 0x132C34);
        pine(165, 28, 6, 0x183339);
        rect(0, 73, 192, 23, 0x172D32);
        rect(0, 73, 192, 4, 0x3D7056);
        rect(0, 73, 192, 1, 0x90AE68);
        for (int i = 0; i < 24; i++) {
            int x = i * 8 + i * 3 % 7;
            rect(x, 76, 3, 1 + i * 11 % 4, 0x315644);
            rect(x + 2, 82 + i * 7 % 11, 4, 2, 0x243D3D);
            if (x < 29 || x > 165) {
                rect(x, 69, 1, 5, 0x71A86B);
                rect(x - 1, 68, 3, 2, i % 2 == 0 ? 0xDBA3DC : 0xF7BE62);
            }
        }
    }

    private void pine(int x, int y, int tier, int color) {
        rect(x-1, y, 3, 73-y, color);
        for (int i=0; i<6; i++) {
            int w = (i+1) * tier / 3;
            rect(x-w, y+i*tier, w*2+1, tier, color);
        }
    }

    // The Warlock's Hat and Robes use violet cloth with a gold band.
    private static final int OUTLINE = 0x181120, VIOLET = 0x4C3765, FOLD = 0x2A1E38;
    private static final int CLOTH = 0x674C85, LILAC = 0x9379B3, TRIM = 0xF9B840, GLINT = 0xFFE381;

    void warlock(int x, int feet, boolean right, float arm) {
        warlock(x, feet, right, arm, false);
    }

    void warlock(int x, int feet, boolean right, float arm, boolean crouching) {
        g.pose().pushMatrix();
        g.pose().translate(x, feet);
        mirrorRects = !right;

        // Leave the boots planted for the lessons that equip enchanted shoes.
        rect(-8, -1, 17, 2, 0x50101820);
        for (int boot = -5; boot <= 1; boot += 6) {
            rect(boot, -8, 4, 8, OUTLINE);
            rect(boot, -4, 4, 3, 0x663C32);
            rect(boot, -2, 5, 2, 0x44232B);
        }
        if (crouching) g.pose().translate(right ? 2 : -2, 4);
        int hem = crouching ? -8 : -5;
        rect(-7, -21, 13, 15, OUTLINE);
        rect(-8, -12, 15, hem + 13, OUTLINE);
        rect(-7, -12, 13, hem + 12, FOLD);
        rect(-6, -20, 11, hem + 20, VIOLET);
        rect(-5, -19, 5, hem + 19, CLOTH);
        rect(0, -12, 2, hem + 12, FOLD);
        rect(-6, hem - 1, 6, 1, TRIM);
        rect(2, hem - 1, 3, 1, 0xD3792B);
        rect(1, -19, 2, 6, TRIM);
        rect(-6, -14, 11, 3, 0x361727);
        rect(0, -14, 4, 3, TRIM);
        rect(1, -13, 2, 1, 0x89442B);
        rect(-8, -22, 9, 5, OUTLINE);
        rect(-7, -21, 8, 3, CLOTH);
        rect(-7, -21, 5, 1, LILAC);
        rect(-6, -20, 7, 1, TRIM);
        warlockHead();
        castingSleeve(arm);
        mirrorRects = false;
        g.pose().popMatrix();
    }

    private void warlockHead() {
        // Cropped hair, an exposed ear and a close beard along the jaw.
        rect(-6, -32, 13, 11, OUTLINE);
        rect(-4, -30, 10, 8, 0xC67D52);
        rect(-1, -29, 7, 6, 0xFFCB89);
        rect(-5, -30, 5, 6, 0x402833);
        rect(-5, -29, 3, 2, 0x754335);
        rect(-2, -30, 4, 2, 0x573030);
        rect(-4, -26, 3, 3, 0xEEA46A);
        rect(-3, -25, 1, 1, 0xB46747);
        rect(2, -28, 4, 1, 0x65332E);
        rect(4, -27, 2, 2, OUTLINE);
        rect(6, -25, 2, 2, 0xEBA46B);
        rect(0, -25, 2, 4, 0x542E2B);
        rect(1, -23, 6, 3, 0x47262B);
        rect(2, -22, 2, 1, 0x865039);
        rect(5, -22, 2, 1, 0xDB8959);
        rect(3, -20, 3, 1, OUTLINE);

        // Folded crown, gold hatband and brim.
        rect(-6, -44, 6, 3, OUTLINE);
        rect(-4, -42, 7, 4, OUTLINE);
        rect(-5, -39, 10, 5, OUTLINE);
        rect(-7, -36, 13, 5, OUTLINE);
        rect(-5, -43, 4, 1, LILAC);
        rect(-3, -42, 4, 4, CLOTH);
        rect(-4, -39, 7, 4, VIOLET);
        rect(-4, -39, 3, 3, CLOTH);
        rect(-6, -36, 11, 3, FOLD);
        rect(-6, -36, 8, 2, CLOTH);
        rect(-5, -35, 10, 2, 0xD3792B);
        rect(-5, -35, 7, 1, TRIM);
        rect(1, -35, 3, 2, GLINT);
        rect(-10, -33, 20, 3, OUTLINE);
        rect(-9, -33, 18, 1, CLOTH);
        rect(-8, -33, 5, 1, LILAC);
        rect(-9, -32, 17, 1, FOLD);
    }

    private void castingSleeve(float arm) {
        // Hand position is shared with the moving items drawn by each lesson.
        int dx = lerp(5, 15, arm), dy = lerp(-10, -20, arm);
        int cuffX = dx - 3, cuffY = dy - 1;
        for (int i = 0; i < 4; i++) {
            int ax = lerp(-3, cuffX, i / 3F), ay = lerp(-17, cuffY, i / 3F);
            rect(ax - 3, ay - 2, 6, 6, OUTLINE);
            rect(ax - 2, ay - 2, 5, 4, CLOTH);
            rect(ax - 2, ay - 2, 4, 1, LILAC);
        }
        rect(cuffX, cuffY - 2, 2, 5, TRIM);
        rect(cuffX, cuffY - 2, 2, 1, GLINT);
        rect(dx - 1, dy - 1, 4, 4, 0xC97E51);
        rect(dx - 1, dy - 1, 4, 2, 0xFFCB89);
    }
}
