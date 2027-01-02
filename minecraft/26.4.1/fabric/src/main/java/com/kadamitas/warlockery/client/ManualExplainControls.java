package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.mixin.client.ManualSlotAccessor;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public final class ManualExplainControls {
    static final KeyMapping EXPLAIN = new KeyMapping(
        "key.warlockery.explain_item", InputConstants.Type.KEYBOARD, InputConstants.KEY_H, KeyMapping.Category.INVENTORY
    );

    static void register() {
        KeyMappingHelper.registerKeyMapping(EXPLAIN);
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?>)) return;
            ScreenKeyboardEvents.allowKeyPress(screen).register((parent, event) ->
                !EXPLAIN.matches(event) || event.hasControlDown() || event.hasAltDown() || !explain(parent));
            ScreenMouseEvents.allowMouseClick(screen).register((parent, event) ->
                !EXPLAIN.matchesMouse(event) || event.hasControlDown() || event.hasAltDown() || !explain(parent));
        });
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> addHint(stack, lines));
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
        final var slot = ((ManualSlotAccessor) container).warlockery$hoveredSlot();
        return overlayHover.apply(slot == null ? ItemStack.EMPTY : slot.slot().getItem());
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
