package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;

public final class HollowTearsLiquidBlock extends LiquidBlock {
    public HollowTearsLiquidBlock(
        final Supplier<? extends FlowingFluid> fluid,
        final BlockBehaviour.Properties properties
    ) {
        super(fluid, properties);
    }

    @Override
    protected void entityInside(
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final Entity entity,
        final InsideBlockEffectApplier effectApplier,
        final boolean isPrecise
    ) {
        if (level.isClientSide()) {
            return;
        }
        if (!(entity instanceof LivingEntity living)) {
            return;
        }
        final boolean inverted = living.typeHolder().is(net.minecraft.tags.EntityTypeTags.UNDEAD)
            || living.typeHolder().is(WarlockeryTags.EntityTypes.DEMONS);
        final var effect = inverted ? MobEffects.REGENERATION : MobEffects.WEAKNESS;
        if (!living.hasEffect(effect)) {
            living.addEffect(new MobEffectInstance(effect, 100, 1));
        }
    }
}
