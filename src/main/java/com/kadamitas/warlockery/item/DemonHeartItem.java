package com.kadamitas.warlockery.item;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

public final class DemonHeartItem extends BlockItem {
    public DemonHeartItem(final Block block, final Properties properties) {
        super(block, properties.rarity(Rarity.RARE).component(DataComponents.CONSUMABLE, Consumable.builder()
            .consumeSeconds(1.6F).animation(ItemUseAnimation.EAT).sound(SoundEvents.GENERIC_EAT)
            .hasConsumeParticles(true).build()));
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        if (context.getPlayer() == null || context.getPlayer().isSecondaryUseActive()) return super.useOn(context);
        return use(context.getLevel(), context.getPlayer(), context.getHand());
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        return player.isSecondaryUseActive() ? InteractionResult.PASS : super.use(level, player, hand);
    }

    @Override
    public ItemStack finishUsingItem(final ItemStack stack, final Level level, final LivingEntity consumer) {
        if (consumer instanceof Player player && player.isSecondaryUseActive()) return stack;
        final var result = super.finishUsingItem(stack, level, consumer);
        if (!level.isClientSide()) {
            for (var effect : List.of(
                new MobEffectInstance(MobEffects.HEALTH_BOOST, 2400, 4),
                new MobEffectInstance(MobEffects.REGENERATION, 2400, 1),
                new MobEffectInstance(MobEffects.STRENGTH, 2400, 2),
                new MobEffectInstance(MobEffects.SPEED, 2400, 2),
                new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 2400, 2),
                new MobEffectInstance(MobEffects.NAUSEA, 2400),
                new MobEffectInstance(MobEffects.HUNGER, 3600, 1)
            )) consumer.addEffect(effect);
            consumer.igniteForSeconds(2640.0F);
        }
        return result;
    }
}
