package com.kadamitas.warlockery.client;

import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

final class ManualNavigationButton extends Button {
    private final Font font;
    private final List<FormattedCharSequence> lines;
    private final boolean selected;
    private final Component number;

    ManualNavigationButton(Font font, int x, int y, int width, Component label, int index,
                           boolean selected, OnPress onPress) {
        super(x, y, width, heightFor(font, label, width), label, onPress, DEFAULT_NARRATION);
        this.font = font;
        this.selected = selected;
        number = ManualTypography.readable(Component.literal(Integer.toString(index + 1)));
        lines = font.split(label, lineWidth(width));
    }

    private static int lineWidth(int width) {
        return Math.max(1, width - (width >= 100 ? 26 : 8));
    }

    static int heightFor(Font font, Component label, int width) {
        return Math.max(18, font.split(label, lineWidth(width)).size() * ManualTypography.TITLE_LINE_HEIGHT + 8);
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        boolean hot = isHoveredOrFocused();
        if (selected || hot) {
            g.fill(x, y, x + w, y + h, selected ? ManualBinding.WINE : 0xFFE8CFA3);
            g.fill(x, y, x + 2, y + h, ManualBinding.GOLD);
            if (hot) g.outline(x, y, w, h, selected ? 0xFFE6B85F : ManualBinding.GOLD);
        } else {
            g.fill(x, y + h - 1, x + w, y + h, 0x44AE844B);
        }
        if (w >= 100) {
            g.text(font, number, x + 17 - font.width(number), y + 5, selected ? 0xFFFFD990 : 0xFF895A28, false);
        }
        for (int i = 0; i < lines.size(); i++) {
            g.text(font, lines.get(i), x + (w >= 100 ? 22 : 4), y + 5 + i * ManualTypography.TITLE_LINE_HEIGHT,
                selected ? ManualBinding.PAPER : hot ? ManualBinding.WINE : ManualBinding.INK, false);
        }
    }
}
