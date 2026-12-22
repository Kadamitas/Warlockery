package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.menu.DollShelfMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

public final class DollShelfScreen extends AbstractContainerScreen<DollShelfMenu> {
    private static final Identifier SHELF = MachineScreenArt.sprite("shelf");
    private static final Identifier CUBBY = MachineScreenArt.sprite("cubby");
    private static final Identifier STITCH = MachineScreenArt.sprite("stitch");

    public DollShelfScreen(final DollShelfMenu menu, final Inventory inventory, final Component title) {
        super(menu, inventory, title, DollShelfMenu.SCREEN_WIDTH, DollShelfMenu.SCREEN_HEIGHT);
    }

    @Override
    public void extractBackground(
        final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY, final float partialTick
    ) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        MachineScreenArt.panel(graphics, SHELF, leftPos, topPos, imageHeight);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, STITCH, leftPos + 31, topPos + 43, 16, 16);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, STITCH, leftPos + 129, topPos + 43, 16, 16);
        for (int i = 0; i < DollShelfMenu.SHELF_SLOTS; i++) {
            final var slot = menu.getSlot(i);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, CUBBY, leftPos + slot.x - 1, topPos + slot.y - 1, 18, 18);
        }
    }

    @Override
    protected void extractLabels(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY) {
        MachineScreenArt.centered(graphics, font, title, 7, 0xFFFFE8AE, 96);
        int occupied = 0;
        for (int i = 0; i < DollShelfMenu.SHELF_SLOTS; i++) {
            if (menu.getSlot(i).hasItem()) {
                occupied++;
            }
        }
        MachineScreenArt.centered(graphics, font, Component.literal(occupied + " / " + DollShelfMenu.SHELF_SLOTS),
            87, 0xFFFFE8AE, 150);
        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFF404040, false);
    }
}
