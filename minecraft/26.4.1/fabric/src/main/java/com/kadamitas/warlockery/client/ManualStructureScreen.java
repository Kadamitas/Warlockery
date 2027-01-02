package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.client.ManualStructure.Part;
import com.kadamitas.warlockery.item.manual.ManualProfile;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** A read-only, page-sized construction guide. Returning keeps the original book and its history. */
final class ManualStructureScreen extends Screen {
    private static final String KEY = "screen.warlockery.manual.structure.";
    private static final String MANUAL = "screen.warlockery.manual.";

    private final Screen parent;
    private final ManualStructure structure;
    private final Map<Part, ItemStack> icons = new LinkedHashMap<>();
    private final Map<Part, Component> labels = new LinkedHashMap<>();
    private final ItemStack emblem;
    private int rotation;
    private boolean topDown;
    private int step;
    private ManualLayout layout;
    private ManualStructureDiagram diagram;
    private ManualControl previous;
    private ManualControl next;
    private ManualControl overview;

    static boolean supports(ManualProfile book, String section) {
        return ManualStructure.forPage(book, section) != null;
    }

    static void open(ManualProfile book, String section, Screen parent) {
        var structure = ManualStructure.forPage(book, section);
        if (structure != null) Minecraft.getInstance().gui.setScreen(new ManualStructureScreen(structure, parent));
    }

    private ManualStructureScreen(ManualStructure structure, Screen parent) {
        super(Component.translatable(structure.title));
        this.structure = structure;
        this.parent = parent;
        this.step = structure.steps.size();
        structure.materials().forEach((part, count) -> {
            ItemStack icon = item(part);
            icons.put(part, icon);
            // A single piece of chalk can draw many marks.
            labels.put(part, switch (part) {
                case BLUE -> Component.translatable("overlay.warlockery.cauldron.chalk.infernal", count);
                case WHITE -> Component.translatable("overlay.warlockery.cauldron.chalk.ritual", count);
                default -> Component.translatable("manual.warlockery.entry.amount", count, icon.getHoverName());
            });
        });
        Part icon = switch (structure) {
            case ALTAR -> Part.STONE;
            case CAULDRON, BREWING -> Part.RUNED;
            case QUARRY, CROWN, CORNERS -> Part.STATUE;
            case SMELTER -> Part.FURNACE;
            case FUNNELS -> Part.OVEN;
            case BINDING, BROILING -> Part.HEART;
        };
        emblem = icons.computeIfAbsent(icon, ManualStructureScreen::item);
    }

    private static ItemStack item(Part part) {
        return BuiltInRegistries.ITEM.get(Identifier.parse(part.item))
            .map(item -> new ItemStack(item.value())).orElse(ItemStack.EMPTY);
    }

    @Override
    protected void init() {
        layout = ManualLayout.calculate(width, height);
        int y = layout.bottom() - 31;
        int left = layout.navigationLeft() + layout.textInset();
        int w = layout.navigationWidth() - layout.textInset() * 2;
        int half = (w - 4) / 2;
        previous = button(MANUAL + "previous", left, y - 22, half, () -> select(step - 1));
        next = button(MANUAL + "next", left + half + 4, y - 22, half, () -> select(step + 1));
        overview = button(KEY + "overview", left, y, half,
            () -> select(step == structure.steps.size() ? 1 : structure.steps.size()));
        button(MANUAL + "back", left + half + 4, y, half, this::onClose);

        int right = layout.contentLeft() + layout.textInset();
        int third = (layout.contentWidth() - layout.textInset() * 2 - 8) / 3;
        button(KEY + "rotate_left", right, y, third, () -> rotate(3));
        addRenderableWidget(new ManualControl(viewLabel(), button -> {
            topDown = !topDown;
            button.setMessage(viewLabel());
            refresh();
        }, right + third + 4, y, third, 18));
        button(KEY + "rotate_right", right + 2 * (third + 4), y, third, () -> rotate(1));
        refresh();
    }

    private ManualControl button(String key, int x, int y, int width, Runnable action) {
        return addRenderableWidget(new ManualControl(Component.translatable(key), button -> action.run(),
            x, y, width, 18));
    }

    private Component viewLabel() {
        return Component.translatable(KEY + (topDown ? "angle" : "top"));
    }

    private void rotate(int turns) {
        rotation = (rotation + turns) % 4;
        refresh();
    }

    private void select(int index) {
        step = Math.clamp(index, 1, structure.steps.size());
        refresh();
    }

    private void refresh() {
        previous.active = step > 1;
        next.active = step < structure.steps.size();
        overview.setMessage(Component.translatable(KEY + (next.active ? "overview" : "first")));
        diagram = new ManualStructureDiagram(structure, step, rotation, topDown);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (dy != 0 && (layout.overNavigation(x, y) || layout.overContent(x, y))) {
            select(step + (dy > 0 ? -1 : 1));
            return true;
        }
        return super.mouseScrolled(x, y, dx, dy);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        final int mouseX = g.mouseX();
        final int mouseY = g.mouseY();
        ManualBinding.draw(g, layout);
        Part highlighted = drawSupplies(g, mouseX, mouseY);

        int x = layout.contentLeft() + layout.textInset();
        int w = layout.contentWidth() - layout.textInset() * 2;
        heading(g, title, x, w);
        var instruction = ManualTypography.readable(
            Component.translatable(KEY + structure.steps.get(step - 1).action()), ManualBinding.INK);
        var lines = font.split(instruction, w);
        int captionY = layout.bottom() - 39 - lines.size() * 11;
        int top = layout.top() + 43;
        diagram.draw(g, font, icons, x, top, w, captionY - top - 9, highlighted);
        ManualBinding.rule(g, x, captionY - 6, w);
        for (var line : lines) {
            g.text(font, line, x + (w - font.width(line)) / 2, captionY, -1, false);
            captionY += 11;
        }
        super.extractRenderState(g);
    }

    private void heading(GuiGraphicsExtractor g, Component title, int x, int w) {
        ManualBinding.title(g, font, title, x, layout.top() + 17, w);
        ManualBinding.rule(g, x, layout.top() + 34, w);
    }

    private Part drawSupplies(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int x = layout.navigationLeft() + layout.textInset();
        int w = layout.navigationWidth() - layout.textInset() * 2;
        heading(g, Component.translatable("manual.warlockery.entry.ingredients"), x, w);
        int y = layout.top() + 43;
        int row = Math.min(32, (layout.bottom() - 74 - y) / labels.size());
        Part highlighted = null;
        var current = structure.steps.get(step - 1).cells();
        for (var entry : labels.entrySet()) {
            Part part = entry.getKey();
            boolean hot = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + row;
            boolean active = current.stream().anyMatch(cell -> cell.part() == part);
            if (hot || active) {
                g.fill(x - 2, y, x + w + 2, y + row, hot ? 0x337A451F : 0x22AB721F);
                g.fill(x - 2, y, x, y + row, hot ? ManualBinding.WINE : ManualBinding.GOLD);
            }
            if (hot) {
                highlighted = part;
                g.setTooltipForNextFrame(entry.getValue(), mouseX, mouseY);
            }
            g.fakeItem(icons.get(part), x + 1, y + (row - 16) / 2);
            int textWidth = w - 21;
            Component label = ManualTypography.readable(entry.getValue(), active ? ManualBinding.WINE : ManualBinding.INK);
            float scale = font.width(label) <= textWidth ? 1 : Math.min(1, (row - 1) / 20F);
            var lines = font.split(label, (int) (textWidth / scale));
            while (lines.size() > 2 && scale > .55F) {
                scale *= .9F;
                lines = font.split(label, (int) (textWidth / scale));
            }
            int count = Math.min(2, lines.size());
            g.pose().pushMatrix();
            g.pose().translate(x + 21, y + Math.round((row - count * 10 * scale) / 2));
            g.pose().scale(scale, scale);
            for (int i = 0; i < count; ++i) g.text(font, lines.get(i), 0, 10 * i, -1, false);
            g.pose().popMatrix();
            y += row;
        }
        int space = layout.bottom() - 75 - y;
        if (w >= 138 && space >= 66) {
            ManualBinding.seal(g, emblem, x, y, w, space);
        } else if (w >= 90 && space >= 42) {
            ManualBinding.moon(g, x + w / 2, y + space / 2);
        }
        String key = structure == ManualStructure.CROWN ? "layer" : "step";
        ManualBinding.title(g, font, Component.translatable(KEY + key, step, structure.steps.size()),
            x, layout.bottom() - 69, w);
        return highlighted;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
