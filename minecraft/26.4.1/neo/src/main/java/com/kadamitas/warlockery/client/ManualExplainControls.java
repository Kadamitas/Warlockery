package com.kadamitas.warlockery.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.settings.KeyConflictContext;

public final class ManualExplainControls {
    static final KeyMapping EXPLAIN = new KeyMapping(
        "key.warlockery.explain_item", KeyConflictContext.GUI, InputConstants.Type.KEYBOARD,
        InputConstants.KEY_H, KeyMapping.Category.INVENTORY
    );

    static boolean keyPressed(final Screen screen, final net.minecraft.client.input.KeyEvent event) {
        return EXPLAIN.isActiveAndMatches(InputConstants.getKey(event)) && explain(screen);
    }

    static boolean mousePressed(final Screen screen, final int button) {
        return EXPLAIN.isActiveAndMatches(InputConstants.Type.MOUSE.getOrCreate(button)) && explain(screen);
    }

    private static volatile UnaryOperator<ItemStack> overlayHover = UnaryOperator.identity();

    private ManualExplainControls() {}

    /** An optional recipe viewer can replace the slot under the cursor or suppress the shortcut while typing. */
    public static void setOverlayHover(final UnaryOperator<ItemStack> resolver) {
        overlayHover = resolver;
    }

    private static ItemStack hoveredItem(final Screen screen) {
        if (!(screen instanceof AbstractContainerScreen<?> container)
            || screen.isInputCaptured() || !container.getMenu().getCarried().isEmpty()) {
            return ItemStack.EMPTY;
        }
        final var slot = container.getRawHoveredSlot();
        return overlayHover.apply(slot == null ? ItemStack.EMPTY : slot.getItem());
    }

    private static boolean explain(final Screen screen) {
        if (EXPLAIN.isUnbound() || InputConstants.isKeyDown(InputConstants.KEY_F3)) return false;
        final ItemStack stack = hoveredItem(screen);
        return !stack.isEmpty() && ManualScreen.explain(stack, screen);
    }

    static void addHint(final ItemStack stack, final List<Component> lines) {
        final Minecraft client = Minecraft.getInstance();
        // A viewer may render a copy of its ingredient. Ignore tooltips for other stacks, including search indexes.
        if (EXPLAIN.isUnbound() || stack.isEmpty() || client == null || !client.isSameThread() || client.player == null
            || !ItemStack.isSameItemSameComponents(hoveredItem(client.gui.screen()), stack)
            || ManualItemLookup.find(stack).isEmpty()) return;
        lines.add(Component.translatable("tooltip.warlockery.explain_item", EXPLAIN.getTranslatedKeyMessage())
            .withStyle(ChatFormatting.GRAY));
    }
}
