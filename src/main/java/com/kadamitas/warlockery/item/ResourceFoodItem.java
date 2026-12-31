package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.magic.ImpContractRuntime;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.level.Level;

public final class ResourceFoodItem extends Item {
    private final Profile profile;

    public ResourceFoodItem(final Properties properties, final Profile profile) {
        super(configure(properties, profile));
        this.profile = profile;
    }

    @Override
    public ItemStack finishUsingItem(final ItemStack stack, final Level level, final LivingEntity consumer) {
        final ItemStack result = super.finishUsingItem(stack, level, consumer);
        if (profile == Profile.FROZEN_HEART && consumer instanceof ServerPlayer player) {
            ImpContractRuntime.clearTouchEffects(player);
        }
        return result;
    }

    private static Properties configure(final Properties properties, final Profile profile) {
        final Consumable.Builder consumable = Consumable.builder()
            .consumeSeconds(1.6F)
            .animation(ItemUseAnimation.EAT)
            .sound(SoundEvents.GENERIC_EAT)
            .hasConsumeParticles(true);
        final FoodProperties.Builder food = new FoodProperties.Builder()
            .nutrition(profile.nutrition()).saturationModifier(profile.saturation());
        if (profile == Profile.WORMY_APPLE || profile == Profile.FROZEN_HEART) {
            food.alwaysEdible();
            consumable.onConsume(new ApplyStatusEffectsConsumeEffect(profile == Profile.WORMY_APPLE
                ? new MobEffectInstance(MobEffects.POISON, 60)
                : new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20)));
        }
        return properties.food(food.build()).component(DataComponents.CONSUMABLE, consumable.build());
    }

    public enum Profile {
        ROWAN_BERRIES(1, 6.0F),
        FROZEN_HEART(0, 0.0F),
        WORMY_APPLE(0, 0.0F);

        private final int nutrition;
        private final float saturation;

        Profile(final int nutrition, final float saturation) {
            this.nutrition = nutrition;
            this.saturation = saturation;
        }

        public int nutrition() {
            return nutrition;
        }

        public float saturation() {
            return saturation;
        }
    }
}
