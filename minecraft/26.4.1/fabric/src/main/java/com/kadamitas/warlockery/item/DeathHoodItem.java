package com.kadamitas.warlockery.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

public final class DeathHoodItem extends Item {
    private static final String DISABLED = "DeathGazeDisabled";

    public DeathHoodItem(final Properties properties) {
        super(properties);
    }

    static boolean gazeEnabled(final ItemStack hood) {
        return !hood.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBooleanOr(DISABLED, false);
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        if (!player.isShiftKeyDown()) return super.use(level, player, hand);
        if (!level.isClientSide()) {
            final var hood = player.getItemInHand(hand);
            final boolean disable = gazeEnabled(hood);
            CustomData.update(DataComponents.CUSTOM_DATA, hood, tag -> tag.putBoolean(DISABLED, disable));
            player.sendOverlayMessage(Component.translatable(disable
                ? "message.warlockery.death_gaze.off" : "message.warlockery.death_gaze.on"));
        }
        return InteractionResult.SUCCESS;
    }
}
