package com.kadamitas.warlockery.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

final class ManualReferenceButton extends Button {
    ManualReferenceButton(final int x, final int y, final int width, final Component label, final OnPress action) {
        this(x, y, width, ManualTypography.BODY_LINE_HEIGHT, label, action);
    }

    ManualReferenceButton(final int x, final int y, final int width, final int height,
                          final Component label, final OnPress action) {
        super(x, y, Math.max(1, width), height, label, action, DEFAULT_NARRATION);
    }

    @Override
    protected void extractContents(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY, final float partialTick) {
        if (isHoveredOrFocused()) {
            final int underline = getY() + (getHeight() == 16 ? 16 : 9);
            graphics.fill(getX(), underline, getX() + getWidth(), underline + 2, 0xFF174B9A);
        }
    }
}
