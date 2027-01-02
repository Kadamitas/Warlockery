package com.kadamitas.warlockery.client;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** The library owns its cursor so browsing other books never moves the original bookmark. */
final class ManualLibraryPanel {
    private final ManualLibrary library;
    private final Runnable redraw;
    private final Consumer<ManualLibrary.Page> open;
    private List<ManualLibrary.Page> results = List.of();
    private List<FormattedCharSequence> preview = List.of();
    private ItemStack cover = ItemStack.EMPTY;
    private String query = "";
    private int selected;
    private int offset;

    ManualLibraryPanel(Player player, Runnable redraw, Consumer<ManualLibrary.Page> open) {
        library = new ManualLibrary(player);
        this.redraw = redraw;
        this.open = open;
    }

    void search(String value) {
        query = value;
        selected = offset = 0;
        results = library.search(value);
    }

    boolean tick() {
        if (!library.loading()) return false;
        library.advance();
        if (query.isBlank()) return false;
        var next = library.search(query);
        if (next.equals(results)) return !library.loading() && results.isEmpty();
        if (selected > 0) selected = Math.max(0, next.indexOf(results.get(selected)));
        results = next;
        return true;
    }

    void move(int delta) {
        if (selected + delta < 0 || selected + delta >= results.size()) return;
        selected += delta;
        redraw.run();
    }

    void openSelected() {
        if (!results.isEmpty()) open.accept(results.get(selected));
    }

    Component heading() {
        return Component.translatable("screen.warlockery.manual.results", results.size());
    }

    void addWidgets(ManualLayout layout, Font font, Consumer<Button> add, Runnable clear, Runnable back) {
        var controls = layout.chapterControls();
        control(add, controls.get(0), "previous_chapter", () -> move(-1), selected > 0);
        control(add, controls.get(1), "clear_search", clear, !query.isEmpty());
        control(add, controls.get(2), "next_chapter", () -> move(1), selected + 1 < results.size());
        var bottom = layout.controls();
        var start = bottom.getFirst();
        var end = bottom.get(1);
        control(add, new ManualLayout.Bounds(start.x(), start.y(), end.right() - start.x(), start.height()),
            "open_page", this::openSelected, !results.isEmpty());
        control(add, bottom.getLast(), "back", back, true);

        // Only lay out visible rows. Short queries can match hundreds of long, translated titles.
        int width = layout.navigationWidth() - 2 * layout.textInset();
        // Reserve room for the series name and the individual volume on narrow screens.
        int rowHeight = (query.isBlank() ? 2 : 3) * ManualTypography.TITLE_LINE_HEIGHT + 8;
        int step = rowHeight + ManualNavigation.GAP;
        int visible = Math.max(1, (layout.sectionListHeight() + ManualNavigation.GAP) / step);
        offset = Math.clamp(offset, Math.max(0, selected - visible + 1), selected);
        for (int i = offset; i < Math.min(results.size(), offset + visible); i++) {
            int index = i;
            var page = results.get(i);
            int room = width - (width >= 100 ? 26 : 8);
            var label = ManualTypography.readable(Component.literal(page.volume));
            if (font.split(label, room).size() > 2) {
                // Keep the distinctive part of the title visible. The tooltip always has the full name.
                var subtitle = page.volume.replaceFirst("^Warlockery[\\s\\u00a0]*[:：]\\s*", "");
                label = fit(font, subtitle, room);
            }
            if (!query.isBlank()) label = fit(font, page.title, room).append("\n").append(label);
            var button = new ManualNavigationButton(font, layout.navigationLeft() + layout.textInset(),
                layout.sectionListTop() + (i - offset) * step, width, label, i, selected == i, b -> {
                    selected = index;
                    openSelected();
                });
            button.setTooltip(Tooltip.create(Component.literal(page.title + "\n" + page.volume)));
            add.accept(button);
        }
        int contentWidth = bottom.getLast().right() - start.x();
        Component text = results.isEmpty() ? Component.translatable("screen.warlockery.manual.search_help")
            : excerpt(results.get(selected), query);
        preview = font.split(ManualTypography.readable(text), contentWidth);
        if (!results.isEmpty()) {
            var book = results.get(selected).book;
            cover = BuiltInRegistries.ITEM.get(Identifier.fromNamespaceAndPath("warlockery", book.id()))
                .map(item -> new ItemStack(item.value())).orElse(ItemStack.EMPTY);
        }
    }

    private static void control(Consumer<Button> add, ManualLayout.Bounds bounds, String key,
                                Runnable action, boolean enabled) {
        var button = new ManualControl(Component.translatable("screen.warlockery.manual." + key),
            b -> action.run(), bounds.x(), bounds.y(), bounds.width(), bounds.height());
        button.active = enabled;
        add.accept(button);
    }

    private static net.minecraft.network.chat.MutableComponent fit(Font font, String value, int width) {
        var text = ManualTypography.readable(Component.literal(value));
        if (font.width(text) <= width) return text;
        int limit = Math.max(1, width - font.width(ManualTypography.readable(Component.literal("…"))));
        return ManualTypography.readable(Component.literal(font.substrByWidth(text, limit).getString(Component.STRING_SIZE_LIMIT) + "…"));
    }

    private static Component excerpt(ManualLibrary.Page page, String query) {
        String body = page.text().strip();
        String term = query.strip();
        var text = Component.literal(page.volume + "  ·  " + page.chapter).withColor(ManualBinding.WINE)
            .append("\n\n");
        int match = -1;
        if (!term.isEmpty()) {
            for (int i = 0; i <= body.length() - term.length(); i++) {
                if (body.regionMatches(true, i, term, 0, term.length())) {
                    match = i;
                    break;
                }
            }
        }
        // Show the opening for title matches, or the passage containing a text-only match.
        if (match < 0 || page.title.toLowerCase(java.util.Locale.ROOT).contains(ManualNavigation.normalize(term))) {
            int paragraph = body.indexOf("\n\n", 120);
            return text.append(Component.literal(paragraph < 0 ? body : body.substring(0, paragraph)).withColor(ManualBinding.INK));
        }
        int start = Math.max(0, match - 58);
        if (start > 0) {
            int space = body.indexOf(' ', start);
            if (space >= 0 && space < match) start = space + 1;
            if (Character.isLowSurrogate(body.charAt(start))) start--;
        }
        int after = match + term.length();
        int end = body.indexOf("\n\n", after);
        if (end < 0) end = body.length();
        return text.append(Component.literal((start > 0 ? "…" : "") + body.substring(start, match)).withColor(ManualBinding.INK))
            .append(Component.literal(body.substring(match, after)).withColor(ManualBinding.WINE))
            .append(Component.literal(body.substring(after, end)).withColor(ManualBinding.INK));
    }

    void draw(GuiGraphicsExtractor g, Font font, ManualLayout layout, int x, int width) {
        Component title = results.isEmpty()
            ? Component.translatable("screen.warlockery.manual." + (library.loading() ? "searching" : "no_results"))
            : Component.literal(results.get(selected).title);
        ManualBinding.title(g, font, title, x, layout.top() + 17, width);
        ManualBinding.rule(g, x, layout.top() + 34, width);
        if (results.isEmpty() && library.loading()) return;
        int y = layout.bodyTextTop();
        for (var line : preview) {
            if (y + ManualTypography.BODY_LINE_HEIGHT > layout.bodyTextBottom()) break;
            g.text(font, line, x, y, ManualBinding.INK, false);
            y += ManualTypography.BODY_LINE_HEIGHT;
        }
        if (results.isEmpty()) return;
        ManualBinding.seal(g, cover, x, y, width, layout.bodyTextBottom() - y);
        var position = ManualTypography.readable(Component.literal((selected + 1) + " / " + results.size()));
        g.text(font, position, x + (width - font.width(position)) / 2, layout.controlTop() - 13,
            ManualBinding.WINE, false);
    }
}
