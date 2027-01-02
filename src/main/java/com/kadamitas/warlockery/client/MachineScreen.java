package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.compat.viewer.RecipeViewerNavigation;
import com.kadamitas.warlockery.crafting.MachineStatus;
import com.kadamitas.warlockery.menu.MachineMenu;
import com.kadamitas.warlockery.menu.MachineUiLayout.SlotRole;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class MachineScreen extends AbstractContainerScreen<MachineMenu> {
    private static final WidgetSprites RECIPES = new WidgetSprites(
        MachineScreenArt.sprite("recipes"), MachineScreenArt.sprite("recipes_highlighted")
    );
    private final MachineScreenArt art;
    private int workingTicks;

    public MachineScreen(final MachineMenu menu, final Inventory inventory, final Component title) {
        super(menu, inventory, title, menu.layout().width(), menu.layout().height());
        art = new MachineScreenArt(menu.layout().kind());
    }

    @Override
    protected void init() {
        super.init();
        if (RecipeViewerNavigation.available()) {
            final Component label = Component.translatable("screen.warlockery.machine.recipes");
            final ImageButton book = new ImageButton(leftPos + imageWidth - 22, topPos + 3, 18, 16,
                RECIPES, _ -> RecipeViewerNavigation.openMachine(menu.kind()), label);
            book.setTooltip(Tooltip.create(label));
            addRenderableWidget(book);
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        workingTicks = menu.status() == MachineStatus.PROCESSING ? workingTicks + 1 : 0;
    }

    @Override
    public void extractBackground(
        final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY, final float partialTick
    ) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        art.machine(graphics, menu, leftPos, topPos, workingTicks);
    }

    @Override
    protected void extractLabels(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY) {
        MachineScreenArt.centered(graphics, font, title, 8, art.accent(), 104);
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
    protected void extractTooltip(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY) {
        super.extractTooltip(graphics, mouseX, mouseY);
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
