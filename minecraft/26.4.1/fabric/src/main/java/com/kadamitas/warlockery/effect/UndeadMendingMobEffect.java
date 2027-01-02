package com.kadamitas.warlockery.effect;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

public final class UndeadMendingMobEffect extends MobEffect {
    public UndeadMendingMobEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xCD5CAB);
    }

    @Override
    public boolean applyEffectTick(final ServerLevel level, final LivingEntity entity, final int amplifier) {
        if (entity.typeHolder().is(EntityTypeTags.UNDEAD)) {
             final float missing = entity.getMaxHealth() - entity.getHealth();
             if (missing > 0) entity.heal(Math.min(1.0F, missing));
         }
         return true;
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(final int duration, final int amplifier) {
        final int interval = 50 >> amplifier;
         return interval <= 0 || duration % interval == 0;
    }
}
