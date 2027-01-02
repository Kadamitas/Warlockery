package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.redstone.Orientation;

public final class ShadedGlassBlock extends TransparentBlock {
    private final boolean paired;

    public ShadedGlassBlock(final BlockBehaviour.Properties properties) {
        super(properties);
        paired = false;
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.POWERED, false));
    }

    public ShadedGlassBlock(final BlockBehaviour.Properties properties, final boolean active) {
        super(properties);
        paired = true;
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.POWERED, active));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(BlockStateProperties.POWERED);
    }

    @Override
    protected void onPlace(
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final BlockState oldState,
        final boolean movedByPiston
    ) {
        syncPower(state, level, pos);
    }

    @Override
    protected void neighborChanged(
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final Block neighbor,
        final Orientation orientation,
        final boolean movedByPiston
    ) {
        syncPower(state, level, pos);
    }

    @Override
    protected boolean propagatesSkylightDown(final BlockState state) {
        return !state.getValue(BlockStateProperties.POWERED);
    }

    @Override
    protected int getLightDampening(final BlockState state) {
        return state.getValue(BlockStateProperties.POWERED) ? 15 : 0;
    }

    private void syncPower(final BlockState state, final Level level, final BlockPos pos) {
        if (level.isClientSide()) {
            return;
        }
        final boolean powered = level.hasNeighborSignal(pos);
        if (powered != state.getValue(BlockStateProperties.POWERED)) {
            final BlockState next = paired
                ? ModBlocks.ALL.get(powered ? "shadedglass_active" : "shadedglass").get().defaultBlockState()
                : state.setValue(BlockStateProperties.POWERED, powered);
            level.setBlockAndUpdate(pos, next);
        }
    }
}
