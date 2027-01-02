package com.kadamitas.warlockery.item;

import java.util.Optional;
import net.minecraft.core.Position;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SplashPotionItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;

public final class SunGrenadeItem extends SplashPotionItem {
    public SunGrenadeItem(final Properties properties) {
        super(properties.dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.THROWN_POTION)
            .stacksTo(16).rarity(Rarity.UNCOMMON)
            .component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true).component(
            DataComponents.POTION_CONTENTS,
            new PotionContents(Optional.empty(), Optional.of(0xFFEFA3), java.util.List.of(), Optional.empty())
        ));
    }

    @Override
    public Component getName(final ItemStack stack) {
        return Component.translatable("item.warlockery.sungrenade");
    }

    @Override
    protected AbstractThrownPotion createPotion(
        final ServerLevel level,
        final LivingEntity owner,
        final ItemStack stack
    ) {
        return new SunCharge(level, owner, stack);
    }

    @Override
    protected AbstractThrownPotion createPotion(
        final Level level,
        final Position position,
        final ItemStack stack
    ) {
        return new SunCharge(level, position.x(), position.y(), position.z(), stack);
    }
}
