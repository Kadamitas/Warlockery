package com.kadamitas.warlockery.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The miniature and the expanded view share a playhead. Only the visible screen advances it. */
final class ManualPlayback {
    private static final List<Component> CHALK_STEPS = List.of(
        ManualMotion.text("cast.gold"), ManualMotion.text("cast.ring"), ManualMotion.text("gear_circle"));
    private static boolean autoplay = true;
    private final ManualMotion motion;
    private final Map<String, ItemStack> icons = new HashMap<>();
    private boolean playing = autoplay;
    private int step;
    private int ticks;
    private int x, y, width, height;

    ManualPlayback(ManualMotion motion) {
        this.motion = motion;
    }

    int step() { return step; }
    boolean playing() { return playing; }
    int count() { return motion.captions().size(); }
    Component caption() { return motion.captions().get(step); }
    Component status() { return Component.translatable("manual.warlockery.motion.step", step + 1, count()); }
    Component playLabel() { return ManualMotion.text(playing ? "pause" : "play"); }
    Component autoplayLabel() {
        return ManualMotion.text("motion").copy().append(" · ").append(ManualMotion.text(autoplay ? "on" : "off"));
    }

    // Leave a short hold on the completed action. Long captions get extra reading time.
    int duration() {
        // Allow a launch and at least one tick at each of the 40 outer marks before the hold.
        if (CHALK_STEPS.contains(caption())) return 78;
        int reading = Math.clamp(31 + caption().getString().length() / 4, 38, 66);
        return step == motion.extendedStep() ? Math.max(reading, motion.minimumTicks()) : reading;
    }

    void tick() {
        if (playing && ++ticks >= duration()) {
            step = (step + 1) % count();
            ticks = 0;
        }
    }

    void pauseOrPlay() { playing = !playing; }

    void toggleAutoplay() { playing = autoplay = !autoplay; }

    void restart() {
        step = ticks = 0;
        playing = true;
    }

    void move(int delta) {
        playing = false;
        step = Math.floorMod(step + delta, count());
        ticks = duration() * 4 / 5;
    }

    int addInline(ManualLayout layout, int tallestRow, Consumer<Button> add, Runnable open) {
        int available = layout.navigationWidth() - 2 * layout.textInset();
        int left = layout.navigationLeft() + layout.textInset();
        width = Math.min(available - 6, 192);
        width -= width % 2;
        x = left + (available - width) / 2;
        y = layout.sectionListTop() + 4;
        height = width / 2;
        int required = height + 63;
        if (width < 148 || required + Math.max(65, tallestRow) > layout.sectionListHeight()) {
            height = 0;
            add.accept(new ManualControl(ManualMotion.text("watch"), b -> open.run(),
                left, layout.sectionListTop(), available, 17));
            return 21;
        }
        var zoom = new ManualControl(ManualMotion.text("expand"), b -> open.run(),
            left + (available + 4) / 2, y + height + 36, (available - 4) / 2, 17);
        add.accept(zoom);
        add.accept(new ManualControl(playLabel(), b -> {
            pauseOrPlay();
            b.setMessage(playLabel());
        }, left, y + height + 36, (available - 4) / 2, 17));
        var hit = new ExpandButton(x, y, width, height, open);
        hit.setTooltip(Tooltip.create(ManualMotion.text("expand")));
        add.accept(hit);
        return required;
    }

    private static final class ExpandButton extends Button {
        ExpandButton(int x, int y, int width, int height, Runnable open) {
            super(x, y, width, height, ManualMotion.text("expand"), b -> open.run(), DEFAULT_NARRATION);
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float partial) {
            if (isHoveredOrFocused()) g.outline(getX(), getY(), getWidth(), getHeight(), 0xFFFFD47C);
        }
    }

    boolean inline() { return height > 0; }

    void drawInline(GuiGraphicsExtractor g, Font font) {
        if (!inline()) return;
        frame(g, font, x, y, width);
        caption(g, font, x, y + height + 9, width, 24);
    }

    void caption(GuiGraphicsExtractor g, Font font, int left, int top, int w, int h) {
        var words = ManualTypography.readable(caption(), ManualBinding.INK);
        float scale = 1;
        var lines = font.split(words, w);
        while (lines.size() * 11 * scale > h && scale > .45F) {
            scale -= .05F;
            lines = font.split(words, (int)(w / scale));
        }
        g.pose().pushMatrix();
        g.pose().translate(left + w / 2F, top + Math.round((h - lines.size() * 11 * scale) / 2));
        g.pose().scale(scale, scale);
        int lineY = 0;
        for (var line : lines) {
            g.text(font, line, -font.width(line)/2, lineY, -1, false);
            lineY += 11;
        }
        g.pose().popMatrix();
    }

    void frame(GuiGraphicsExtractor g, Font font, int left, int top, int w) {
        int h = w / 2;
        g.fill(left - 3, top - 3, left + w + 3, top + h + 3, ManualBinding.LEATHER);
        g.outline(left - 2, top - 2, w + 4, h + 4, ManualBinding.GOLD);
        g.enableScissor(left, top, left + w, top + h);
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(w / 192F, h / 96F);
        try {
            var canvas = new ManualCanvas(g, font, icons);
            float t = (float) ticks / duration();
            canvas.background((step + t) / count());
            motion.renderer().draw(canvas, step, Math.min(1F, t * 1.3F));
        } finally {
            g.pose().popMatrix();
            g.disableScissor();
        }
        for (int i=0; i<count(); ++i) {
            int px = left + i * w / count();
            int end = left + (i+1) * w / count() - 1;
            g.fill(px, top+h+4, end, top+h+6, i == step ? ManualBinding.WINE : 0xFFCEAB73);
        }
    }
}
