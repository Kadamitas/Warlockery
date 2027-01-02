package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.item.ArchfiendsUrnItem;
import com.kadamitas.warlockery.item.ArchfiendsUrnState;
import com.kadamitas.warlockery.item.SpecialCraftDisplays;
import com.kadamitas.warlockery.item.SpecialCraftDisplays.Example;
import com.kadamitas.warlockery.item.SympatheticVialItem;
import com.kadamitas.warlockery.item.manual.ManualProfile;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.ItemLore;

/** The same read-only examples as the recipe viewer, available even when no viewer is installed. */
final class ManualCraftScreen extends Screen {
    private static final String LABEL = "screen.warlockery.manual.";
    private final Screen parent;
    private final ManualCraftGuide guide;
    private final List<Example> examples;
    private final List<ItemStack> materials = new ArrayList<>();
    private final List<Component> labels = new ArrayList<>();
    private ManualLayout layout;
    private int page;
    private Component instructions;

    static boolean supports(ManualProfile book, String section) {
        return ManualCraftGuide.forPage(book, section) != null;
    }

    static void open(ManualProfile book, String section, Screen parent) {
        var guide = ManualCraftGuide.forPage(book, section);
        var client = Minecraft.getInstance();
        if (guide == null || client.player == null || client.level == null) return;
        var examples = SpecialCraftDisplays.examples(guide.recipeId());
        if (examples.isEmpty()) {
            client.player.sendOverlayMessage(Component.translatable("screen.warlockery.machine.invalid"));
            return;
        }
        client.gui.setScreen(new ManualCraftScreen(parent, guide, examples));
    }

    private ManualCraftScreen(Screen parent, ManualCraftGuide guide, List<Example> examples) {
        super(ManualCraftGuide.button());
        this.parent = parent;
        this.guide = guide;
        this.examples = examples;
        // H on a particular contract, doll or weave should open its own example first.
        int start = 0;
        for (int i = 0; i < examples.size(); i++) {
            var example = examples.get(i);
            if (id(example.output()).equals(guide.focus())
                || guide.recipeId().equals("copy_biome_note")
                    && example.inputs().stream().anyMatch(input -> id(input).equals(guide.focus()))) {
                start = i;
                break;
            }
        }
        select(start);
    }

    private static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
    }

    String recipeId() {
        return guide.recipeId();
    }

    int size() {
        return examples.size();
    }

    Example selected() {
        return examples.get(page);
    }

    private void select(int index) {
        page = Math.floorMod(index, size());
        materials.clear();
        for (var ingredient : selected().inputs()) {
            if (ingredient.isEmpty()) continue;
            var match = materials.stream().filter(stack -> ItemStack.isSameItemSameComponents(stack, ingredient)).findFirst();
            if (match.isPresent()) match.get().grow(ingredient.getCount());
            else materials.add(ingredient.copy());
        }
        labels.clear();
        for (var stack : materials) {
            var label = Component.translatable("manual.warlockery.entry.amount", stack.getCount(), stack.getHoverName());
            detail(stack).ifPresent(value -> label.append("\n").append(value.copy().withColor(ManualBinding.WINE)));
            labels.add(label);
        }
        var output = selected().output();
        var caption = Component.empty();
        detail(output).ifPresent(value -> caption.append(value.copy().withColor(ManualBinding.WINE)).append("\n"));
        caption.append(guide.tip(id(output)));
        // The relative order of the two vials matters even though the rest of the grid is free.
        if (selected().shapeless() && !id(output).equals("blood_link_doll")) {
            caption.append("\n\n").append(Component.translatable("manual.warlockery.crafting.shapeless"));
        }
        instructions = caption;
    }

    @Override
    protected void init() {
        layout = ManualLayout.calculate(width, height);
        int x = layout.contentLeft() + layout.textInset();
        int w = layout.contentWidth() - 2 * layout.textInset();
        int y = layout.bottom() - 32;
        int button = (w - 8) / 3;
        if (size() > 1) {
            addRenderableWidget(new ManualControl(Component.translatable(LABEL + "previous"),
                b -> select(page - 1), x, y, button, 18));
            addRenderableWidget(new ManualControl(Component.translatable(LABEL + "next"),
                b -> select(page + 1), x + button + 4, y, button, 18));
        }
        addRenderableWidget(new ManualControl(Component.translatable(LABEL + "back"),
            b -> onClose(), size() > 1 ? x + w - button : x, y, size() > 1 ? button : w, 18));
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_LEFT || event.key() == InputConstants.KEY_RIGHT) {
            select(page + (event.key() == InputConstants.KEY_LEFT ? -1 : 1));
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (dy != 0 && (layout.overContent(x, y) || layout.overNavigation(x, y))) {
            select(page + (dy > 0 ? -1 : 1));
            return true;
        }
        return super.mouseScrolled(x, y, dx, dy);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        final int mouseX = g.mouseX();
        final int mouseY = g.mouseY();
        ManualBinding.draw(g, layout);
        int inset = layout.textInset();
        int left = layout.navigationLeft() + inset;
        int x = layout.contentLeft() + inset;
        int w = layout.contentWidth() - 2 * inset;
        int listWidth = layout.navigationWidth() - 2 * inset;
        int top = layout.top() + 42;
        var output = selected().output();
        heading(g, Component.translatable("manual.warlockery.entry.ingredients"), left, listWidth);
        heading(g, output.getHoverName(), x, w);

        int row = Math.min(38, (layout.bottom() - top - 40) / materials.size());
        for (int i = 0; i < materials.size(); i++) {
            var stack = materials.get(i);
            int y = top + i * row;
            if (mouseX >= left && mouseX < left + listWidth && mouseY >= y && mouseY < y + row) {
                g.fill(left - 2, y, left + listWidth + 2, y + row, 0x337A451F);
                tooltip(g, stack, mouseX, mouseY);
            }
            g.fakeItem(stack, left, y + (row - 16) / 2);
            fit(g, labels.get(i), left + 20, y, listWidth - 20, row - 1, false);
        }
        if (size() > 1) {
            fit(g, Component.translatable(LABEL + "page", page + 1, size()), left,
                layout.bottom() - 32, listWidth, 18, true);
        }

        int height = layout.bottom() - 40 - top;
        int columns = selected().width(), rows = selected().height();
        int cell = Math.clamp(Math.min((w - 38) / (columns + 1), (height - 56) / rows), 19, 34);
        int gridWidth = columns * cell;
        int gap = Math.min(44, (w - gridWidth - cell) / 2);
        int gridX = x + (w - gridWidth - cell - gap) / 2;
        int gridY = top + Math.max(0, (height - rows * cell - (selected().shapeless() ? 112 : 64)) / 3);
        for (int slot = 0; slot < selected().inputs().size(); slot++) {
            int column = slot % columns, line = slot / columns;
            var stack = selected().inputs().get(slot);
            slot(g, stack, gridX + column * cell, gridY + line * cell, cell, false, mouseX, mouseY);
        }
        int arrow = gridX + gridWidth + 4;
        int middle = gridY + rows * cell / 2;
        g.fill(arrow, middle - 1, arrow + gap - 9, middle + 1, ManualBinding.WINE);
        for (int i = 0; i < 6; i++) {
            g.fill(arrow + gap - 13 + i, middle - 5 + i, arrow + gap - 12 + i, middle + 6 - i, ManualBinding.WINE);
        }
        slot(g, output, gridX + gridWidth + gap, middle - cell / 2, cell, true, mouseX, mouseY);
        int caption = gridY + rows * cell + 7;
        ManualBinding.rule(g, x, caption - 3, w);
        fit(g, instructions, x, caption, w, layout.bottom() - 39 - caption, true);
        super.extractRenderState(g);
    }

    private void heading(GuiGraphicsExtractor g, Component text, int x, int w) {
        ManualBinding.title(g, font, text, x, layout.top() + 17, w);
        ManualBinding.rule(g, x, layout.top() + 34, w);
    }

    private void slot(GuiGraphicsExtractor g, ItemStack stack, int x, int y, int cell, boolean result, int mx, int my) {
        boolean hot = !stack.isEmpty() && mx >= x && mx < x + cell && my >= y && my < y + cell;
        g.fill(x + 1, y + 1, x + cell - 1, y + cell - 1, hot ? 0xFFEAC792 : result ? 0xFFEBD6A3 : 0xFFEFE0BE);
        g.outline(x, y, cell, cell, hot || result ? ManualBinding.WINE : ManualBinding.GOLD);
        if (stack.isEmpty()) return;
        int inset = (cell - 16) / 2;
        g.fakeItem(stack, x + inset, y + inset);
        if (hot) tooltip(g, stack, mx, my);
    }

    private static Optional<Component> detail(ItemStack stack) {
        if (stack.getItem() instanceof SympatheticVialItem) {
            return stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().stream().findFirst();
        }
        if (stack.getItem() instanceof ArchfiendsUrnItem) {
            return Optional.of(Component.translatable("tooltip.warlockery.urn.capacity", ArchfiendsUrnState.capacity(stack)));
        }
        var effects = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).getAllEffects().iterator();
        if (effects.hasNext()) {
            var effect = effects.next();
            var name = PotionContents.getPotionDescription(effect.getEffect(), effect.getAmplifier());
            return Optional.of(effect.endsWithin(20) ? name : Component.translatable("potion.withDuration",
                name, MobEffectUtil.formatDuration(effect, 1, 20)));
        }
        return SpecialCraftDisplays.detail(stack);
    }

    private void tooltip(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        var extra = SpecialCraftDisplays.detail(stack);
        if (extra.isEmpty()) {
            g.setTooltipForNextFrame(font, stack, x, y);
            return;
        }
        var lines = new ArrayList<>(Screen.getTooltipFromItem(Minecraft.getInstance(), stack));
        lines.add(extra.get().copy().withStyle(ChatFormatting.GOLD));
        g.setTooltipForNextFrame(font, lines, Optional.empty(), x, y);
    }

    /** Fit wrapped text inside a row on both the compact and full-size pages. */
    private void fit(GuiGraphicsExtractor g, Component text, int x, int y, int width, int height, boolean center) {
        var value = ManualTypography.readable(text, ManualBinding.INK);
        int limit = Math.max(1, width);
        var lines = font.split(value, limit);
        while (lines.size() * 11 * (double) width / limit > height && limit < 3 * width) {
            limit += Math.max(4, limit / 10);
            lines = font.split(value, limit);
        }
        float scale = Math.min(width / (float) limit, height / (float) Math.max(1, 11 * lines.size()));
        g.pose().pushMatrix();
        g.pose().translate(x, y + Math.round((height - lines.size() * 11 * scale) / 2));
        g.pose().scale(scale, scale);
        for (int i = 0; i < lines.size(); i++) {
            var line = lines.get(i);
            g.text(font, line, center ? (limit - font.width(line)) / 2 : 0, i * 11, -1, false);
        }
        g.pose().popMatrix();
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
