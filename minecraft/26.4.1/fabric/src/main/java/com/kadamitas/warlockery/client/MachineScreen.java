package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.compat.viewer.RecipeViewerNavigation;
import com.kadamitas.warlockery.crafting.MachineStatus;
import com.kadamitas.warlockery.menu.MachineMenu;
import com.kadamitas.warlockery.menu.MachineUiLayout.SlotRole;
import java.util.ArrayList;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class MachineScreen extends AbstractContainerScreen<MachineMenu> {
    private static final WidgetSprites RECIPES = new WidgetSprites(
        MachineScreenArt.sprite("recipes"), MachineScreenArt.sprite("recipes_highlighted")
    );
    private final MachineScreenArt art;
    private int workingTicks;
    private int labelWidth;

    public MachineScreen(final MachineMenu menu, final Inventory inventory, final Component title) {
        super(menu, inventory, title, menu.layout().width(), menu.layout().height());
        art = new MachineScreenArt(menu.layout().kind());
    }

    @Override
    protected void updateSlotWidgets() {
        // SlotGroup hit-tests its entire bounding box, even between inactive slots.
        // Keep storage indices intact and omit the offscreen slots from the client group.
        final var widgets = new ArrayList<SlotWidget>(menu.slots.size());
        for (final var slot : menu.slots) {
            if (slot.isActive()) {
                widgets.add(new SlotWidget(slot, minecraft, imageWidth, leftPos, topPos, SlotWidget.defaultTooltip(minecraft)));
            }
        }
        setSlotWidgets(widgets);
    }

    @Override
    protected void init() {
        super.init();
        final Component label = Component.translatable("screen.warlockery.machine.recipes");
        labelWidth = Math.min(54, font.width(label)) + 4;
        // Keep the original book footprint. The text alongside it is part of the same target.
        final ImageButton book = new ImageButton(leftPos + imageWidth - 22 - labelWidth, topPos + 3,
            18 + labelWidth, 16, RECIPES, _ -> showRecipes(), label) {
            @Override public void extractContents(final GuiGraphicsExtractor graphics) {
                final boolean hover = isHovered() || isFocused();
                graphics.blitSprite(GuiPipeline.TEXTURED, RECIPES.get(active, hover), getX() + labelWidth, getY(), 18, 16);
                MachineGuideScreen.fit(graphics, font, label, getX(), getY() + 5, labelWidth - 4,
                    hover ? 0xFFFFFFFF : art.accent());
            }
        };
        book.setTooltip(Tooltip.create(label));
        addRenderableWidget(book);
    }

    private void showRecipes() {
        if (!menu.getCarried().isEmpty()) return;
        if (!RecipeViewerNavigation.openMachine(menu.kind())) {
            minecraft.gui.setScreen(new MachineGuideScreen(this, art.accent()));
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        workingTicks = menu.status() == MachineStatus.PROCESSING ? workingTicks + 1 : 0;
    }

    @Override
    public void extractBackground(final GuiGraphicsExtractor graphics) {
        super.extractBackground(graphics);
        art.machine(graphics, menu, leftPos, topPos, workingTicks);
    }

    @Override
    protected void extractLabels(final GuiGraphicsExtractor graphics) {
        MachineGuideScreen.fit(graphics, font, title, 8, 8, imageWidth - 36 - labelWidth, 0xFFF5EDF9);
        final MachineStatus status = menu.status();
        final int progress = menu.progressPercent();
        final boolean showProgress = status == MachineStatus.PROCESSING || progress > 0;
        final Component message = status == MachineStatus.PROCESSING
            ? Component.translatable("overlay.warlockery.machine.processing", progress)
            : Component.translatable("screen.warlockery.machine." + status.id());
        final int color = switch (status) {
            case EMPTY -> 0xFFD1CAE1;
            case INVALID, OUTPUT_BLOCKED -> 0xFFFF9487;
            case READY, PROCESSING -> art.accent();
            default -> 0xFFFFCE79;
        };
        final int statusY = menu.layout().statusY();
        art.resources(graphics, font, menu);
        MachineScreenArt.centered(graphics, font, message, statusY + (showProgress ? 0 : 4), color, imageWidth - 18);
        if (showProgress) {
            art.progress(graphics, statusY + 9, progress);
        }
        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFF404040, false);
    }

    @Override
    public void extractRenderState(final GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        final int mouseX = graphics.mouseX(), mouseY = graphics.mouseY();
        final var hovered = getHoveredSlot();
        final var hoveredSlot = hovered == null ? null : hovered.slot();
        if (!menu.getCarried().isEmpty()) {
            return;
        }
        final int x = mouseX - leftPos;
        final int y = mouseY - topPos;
        final Component hint;
        if (hoveredSlot != null) {
            if (hoveredSlot.hasItem() || hoveredSlot.index >= menu.layout().slots().size()) {
                return;
            }
            hint = slotHint(menu.layout().slots().get(hoveredSlot.index).role());
        } else if (x >= 8 && x < imageWidth - 8 && y >= menu.layout().statusY() && y < menu.layout().statusY() + 16) {
            hint = statusHint();
        } else {
            hint = art.resourceTooltip(menu, x, y);
        }
        if (!hint.getString().isEmpty()) {
            graphics.setTooltipForNextFrame(font, font.split(hint, 200), mouseX, mouseY);
        }
    }

    private static Component slotHint(final SlotRole role) {
        return switch (role) {
            case JAR -> Component.translatable("item.warlockery.ingredient_clay_jar");
            case FUEL -> Component.translatable("screen.warlockery.machine.fuel");
            case PRIMARY_OUTPUT, FUME_OUTPUT, ASH_OUTPUT, OUTPUT -> Component.translatable("screen.warlockery.machine.output");
            case MATERIAL, INGREDIENT, REFINING_INPUT -> Component.translatable("screen.warlockery.machine.material");
            case FIBRE -> Component.translatable("screen.warlockery.machine.fibre");
            case MODIFIER -> Component.translatable("screen.warlockery.machine.modifier");
            case OFFERING -> Component.translatable("screen.warlockery.machine.offering");
            case UNUSED -> Component.empty();
        };
    }

    private Component statusHint() {
        return switch (menu.status()) {
            case EMPTY -> Component.translatable("screen.warlockery.machine.empty");
            case INVALID, INCOMPLETE, NO_ALTAR_POWER, NO_FAMILIAR, NO_IGNITION ->
                Component.translatable("overlay.warlockery.machine." + menu.status().id());
            case NO_HEAT, NO_FUEL, OUTPUT_BLOCKED, READY ->
                Component.translatable("overlay.warlockery.cauldron." + menu.status().id());
            case PROCESSING -> Component.translatable("overlay.warlockery.machine.processing", menu.progressPercent());
        };
    }
}
