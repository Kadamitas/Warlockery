package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import com.kadamitas.warlockery.registry.ModItems;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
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

public final class SpiritLiquidBlock extends LiquidBlock {
    public SpiritLiquidBlock(final Supplier<? extends FlowingFluid> fluid, final BlockBehaviour.Properties properties) {
        super(fluid, properties);
    }

    @Override
    protected void onPlace(
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final BlockState oldState,
        final boolean movedByPiston
    ) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide() && state.getFluidState().isSource() && SpiritWorldRuntime.isSpiritWorld(level)) {
            SpiritPortalStructure.find(level, pos).ifPresent(layout -> SpiritPortalStructure.open(level, layout));
        }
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
        if (entity instanceof ItemEntity drop && drop.getItem().is(ModItems.ALL.get("ingredient_disturbed_cotton").get())) {
            drop.setItem(new ItemStack(ModBlocks.ALL.get("somniancotton").get(), drop.getItem().getCount()));
            return;
        }
        if (!(entity instanceof LivingEntity living)) {
            return;
        }
        final boolean inverted = living.typeHolder().is(net.minecraft.tags.EntityTypeTags.UNDEAD)
            || living.typeHolder().is(WarlockeryTags.EntityTypes.DEMONS)
            || living.typeHolder().is(WarlockeryTags.EntityTypes.NIGHTMARES);
        final var effect = inverted ? MobEffects.WEAKNESS : MobEffects.REGENERATION;
        if (!living.hasEffect(effect)) {
            living.addEffect(new MobEffectInstance(effect, inverted ? 300 : 100, 1));
        }
    }
}
