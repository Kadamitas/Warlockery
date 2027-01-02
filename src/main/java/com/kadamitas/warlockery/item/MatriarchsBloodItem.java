package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.transformation.SupernaturalAdvancement;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

final class MatriarchsBloodItem extends Item {
    MatriarchsBloodItem(final Properties properties) {
        super(RitualDrink.configure(properties));
    }

    @Override
    public ItemStack finishUsingItem(final ItemStack stack, final Level level, final LivingEntity consumer) {
        if (consumer instanceof ServerPlayer player && !SupernaturalAdvancement.drinkMatriarchsBlood(player)) {
            player.sendSystemMessage(Component.translatable("message.warlockery.creature.transformation_blocked",
                player.getDisplayName()));
            return stack;
        }
        return super.finishUsingItem(stack, level, consumer);
    }
}
