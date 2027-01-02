package com.kadamitas.warlockery.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Keep vanilla button input, focus, tooltips and narration, but use the book's inks. */
final class ManualControl extends Button {
    ManualControl(Component label, OnPress action, int x, int y, int width, int height) {
        super(x, y, width, height, label, action, DEFAULT_NARRATION);
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        boolean hot = active && isHoveredOrFocused();
        int border = hot ? ManualBinding.WINE : ManualBinding.GOLD;
        g.fill(x, y, x + w, y + h, hot ? ManualBinding.WINE : active ? 0xFFEAD5AD : 0x44CCAF86);
        g.outline(x, y, w, h, active ? border : 0xFFA89576);
        var font = Minecraft.getInstance().font;
        var text = ManualTypography.readable(getMessage(), hot ? ManualBinding.PAPER :
            active ? ManualBinding.WINE : 0xFF73654E);
        int length = font.width(text);
        if (active && w - length > 32) {
            int gold = hot ? 0xFFE8C27C : ManualBinding.GOLD;
            ManualBinding.diamond(g, x + 7, y + h / 2, 1, gold);
            ManualBinding.diamond(g, x + w - 8, y + h / 2, 1, gold);
        }
        float scale = Math.min(1F, (float) (w - 4) / Math.max(length, 1));
        g.pose().pushMatrix();
        g.pose().translate(x + Math.round((w - length * scale) / 2), y + Math.round((h - 9 * scale) / 2));
        g.pose().scale(scale, scale);
        g.text(font, text, 0, 0, -1, false);
        g.pose().popMatrix();
    }
}
