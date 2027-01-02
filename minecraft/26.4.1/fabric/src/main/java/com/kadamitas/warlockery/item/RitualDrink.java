package com.kadamitas.warlockery.item;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;

final class RitualDrink {
    private RitualDrink() {
    }

    static Item create(final Item.Properties properties, final Holder<MobEffect> effect, final int ticks, final int amplifier) {
        return new Item(configure(properties, new MobEffectInstance(effect, ticks, amplifier)));
    }

    static Item.Properties configure(final Item.Properties properties, final MobEffectInstance... effects) {
        final Consumable.Builder drink = Consumable.builder()
            .consumeSeconds(1.6F)
            .animation(ItemUseAnimation.DRINK)
            .sound(SoundEvents.GENERIC_DRINK)
            .hasConsumeParticles(false);
        for (final MobEffectInstance effect : effects) {
            drink.onConsume(new ApplyStatusEffectsConsumeEffect(effect));
        }
        return properties.component(DataComponents.CONSUMABLE, drink.build());
    }
}
