package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.brew.custom.CustomBrewCloudRuntime;
import com.kadamitas.warlockery.brew.custom.CustomBrewDelivery;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.redstone.Orientation;
import org.jspecify.annotations.Nullable;

/** Ordinary coloured water flows normally. Only effect-bearing cells follow the brew flow rules. */
public final class BrewLiquidBlock extends LiquidBlock {
    public static final BooleanProperty INFUSED = BooleanProperty.create("infused");

    public BrewLiquidBlock(final Supplier<? extends FlowingFluid> fluid, final Properties properties) {
        super(fluid, properties);
        registerDefaultState(defaultBlockState().setValue(INFUSED, false));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(INFUSED);
    }

    @Override
    public ItemStack pickupBlock(
        final @Nullable LivingEntity user, final LevelAccessor level, final BlockPos pos, final BlockState state
    ) {
        return state.getValue(INFUSED) ? ItemStack.EMPTY : super.pickupBlock(user, level, pos, state);
    }

    @Override
    protected void entityInside(
        final BlockState state, final Level level, final BlockPos pos, final Entity entity,
        final InsideBlockEffectApplier effects, final boolean precise
    ) {
        if (state.getValue(INFUSED)) {
            CustomBrewCloudRuntime.touch(level, pos, entity, CustomBrewDelivery.LIQUID);
        } else {
            super.entityInside(state, level, pos, entity, effects, precise);
        }
    }

    @Override
    protected void onPlace(
        final BlockState state, final Level level, final BlockPos pos, final BlockState oldState, final boolean moved
    ) {
        if (state.getValue(INFUSED)) {
            level.scheduleTick(pos, this, 40);
        } else {
            super.onPlace(state, level, pos, oldState, moved);
        }
    }

    @Override
    protected void neighborChanged(
        final BlockState state, final Level level, final BlockPos pos, final Block neighbor,
        final @Nullable Orientation orientation, final boolean moved
    ) {
        if (!state.getValue(INFUSED)) {
            super.neighborChanged(state, level, pos, neighbor, orientation, moved);
        }
    }

    @Override
    protected BlockState updateShape(
        final BlockState state, final LevelReader level, final ScheduledTickAccess ticks, final BlockPos pos,
        final Direction side, final BlockPos otherPos, final BlockState other, final RandomSource random
    ) {
        return state.getValue(INFUSED) ? state : super.updateShape(state, level, ticks, pos, side, otherPos, other, random);
    }

    @Override
    protected void tick(final BlockState state, final ServerLevel level, final BlockPos pos, final RandomSource random) {
        if (state.getValue(INFUSED)) {
            CustomBrewCloudRuntime.checkCell(level, pos, state, CustomBrewDelivery.LIQUID);
        } else {
            super.tick(state, level, pos, random);
        }
    }
}
