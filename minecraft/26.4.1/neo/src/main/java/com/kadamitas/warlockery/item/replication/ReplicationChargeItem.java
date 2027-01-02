package com.kadamitas.warlockery.item.replication;

import com.kadamitas.warlockery.item.SympatheticBinding;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.core.Position;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SplashPotionItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

public final class ReplicationChargeItem extends SplashPotionItem {
    public ReplicationChargeItem(final Properties properties) {
        super(properties.dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.THROWN_POTION)
            .stacksTo(16).rarity(Rarity.UNCOMMON).component(
            DataComponents.POTION_CONTENTS,
            new PotionContents(Optional.empty(), Optional.of(0xBFEFFF), List.of(), Optional.empty())
        ));
    }

    @Override
    public Component getName(final ItemStack stack) {
        return Component.translatable("item.warlockery.replication_charge");
    }

    @Override
    public boolean isFoil(final ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(final ItemStack stack, final TooltipContext context, final TooltipDisplay display,
        final Consumer<Component> lines, final TooltipFlag flag) {
        SympatheticBinding.read(stack).ifPresent(binding -> lines.accept(Component.literal(binding.targetName())));
    }

    @Override
    protected AbstractThrownPotion createPotion(
        final ServerLevel level,
        final LivingEntity owner,
        final ItemStack stack
    ) {
        return new ReplicationCharge(level, owner, stack);
    }

    @Override
    protected AbstractThrownPotion createPotion(
        final Level level,
        final Position position,
        final ItemStack stack
    ) {
        return new ReplicationCharge(level, position.x(), position.y(), position.z(), stack);
    }
}
