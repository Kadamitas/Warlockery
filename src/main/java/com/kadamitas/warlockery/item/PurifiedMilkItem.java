package com.kadamitas.warlockery.item;

import java.util.Collection;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.level.Level;

public final class PurifiedMilkItem extends Item {
    static final int STACK_SIZE = 64;

    public PurifiedMilkItem(final Properties properties) {
        super(properties
            .stacksTo(STACK_SIZE)
            .usingConvertsTo(Items.GLASS_BOTTLE)
            .component(
                DataComponents.CONSUMABLE,
                Consumable.builder()
                    .consumeSeconds(1.6F)
                    .animation(ItemUseAnimation.DRINK)
                    .sound(SoundEvents.GENERIC_DRINK)
                    .hasConsumeParticles(false)
                    .build()
            ));
    }

    @Override
    public ItemStack finishUsingItem(final ItemStack stack, final Level level, final LivingEntity consumer) {
        if (!level.isClientSide()) {
            selectEffect(consumer.getActiveEffects(), level.getRandom()).ifPresent(consumer::removeEffect);
        }
        return super.finishUsingItem(stack, level, consumer);
    }

    static Optional<Holder<MobEffect>> selectEffect(final Collection<MobEffectInstance> effects, final RandomSource random) {
        if (effects.isEmpty() || random.nextInt(2) != 0) {
            return Optional.empty();
        }
        return effects.stream().skip(random.nextInt(effects.size())).findFirst().map(MobEffectInstance::getEffect);
    }
}
