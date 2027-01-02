package com.kadamitas.warlockery.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** Enlarges the current illustration without opening another manual or changing the reading position. */
final class ManualTheatreScreen extends Screen {
    private final ManualScreen parent;
    private final ManualPlayback playback;
    private ManualLayout page;
    private int controls;

    ManualTheatreScreen(ManualScreen parent, Component title, ManualPlayback playback) {
        super(title);
        this.parent = parent;
        this.playback = playback;
    }

    @Override
    protected void init() {
        page = ManualLayout.calculate(width, height).withoutNavigation();
        int left = page.left() + 16, w = page.width() - 32;
        boolean narrow = w < 500;
        controls = page.bottom() - (narrow ? 53 : 32);
        int cell = (w + 4) / (narrow ? 3 : 6);
        button("previous", () -> playback.move(-1), left, controls, cell);
        add(playback.playLabel(), playback::pauseOrPlay, left + cell, controls, cell);
        button("next", () -> playback.move(1), left + cell * 2, controls, cell);
        int second = narrow ? left : left + cell * 3;
        int y = controls + (narrow ? 21 : 0);
        button("replay", playback::restart, second, y, cell);
        add(playback.autoplayLabel(), playback::toggleAutoplay, second + cell, y, cell);
        add(Component.translatable("screen.warlockery.manual.back"), this::onClose, second + cell * 2, y, cell);
    }

    private void button(String key, Runnable action, int x, int y, int cell) {
        add(ManualMotion.text(key), action, x, y, cell);
    }

    private void add(Component label, Runnable action, int x, int y, int cell) {
        addRenderableWidget(new ManualControl(label, b -> {
            action.run();
            if (Minecraft.getInstance().gui.screen() == this) rebuildWidgets();
        }, x, y, cell - 4, 18));
    }

    @Override
    public void tick() {
        super.tick();
        playback.tick();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        switch (event.key()) {
            case InputConstants.KEY_LEFT -> playback.move(-1);
            case InputConstants.KEY_RIGHT -> playback.move(1);
            case InputConstants.KEY_SPACE -> playback.pauseOrPlay();
            default -> { return super.keyPressed(event); }
        }
        rebuildWidgets();
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        ManualBinding.draw(g, page);
        int left = page.left()+16, w = page.width()-32;
        ManualBinding.title(g, font, title, left, page.top()+16, w);
        int top = page.top()+40;
        int span = Math.min(w - 4, (controls - top - 40) * 2);
        span = Math.max(2, span / 2 * 2);
        playback.frame(g, font, (width - span) / 2, top, span);
        var status = ManualTypography.readable(playback.status(), ManualBinding.WINE);
        int baseline = top + span / 2 + 9;
        g.text(font, status, (width - font.width(status)) / 2, baseline, -1, false);
        playback.caption(g, font, left, baseline+11, w, controls - baseline - 12);
        super.extractRenderState(g, mouseX, mouseY, partial);
    }

    @Override
    public void onClose() { Minecraft.getInstance().gui.setScreen(parent); }

    @Override
    public boolean isPauseScreen() { return false; }
}
