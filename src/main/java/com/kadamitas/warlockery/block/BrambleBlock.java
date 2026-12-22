package com.kadamitas.warlockery.block;

import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

final class BrambleBlock extends MagicalPlantBlock {
    static final BooleanProperty WILD = BooleanProperty.create("wild");

    BrambleBlock(final BlockBehaviour.Properties properties) {
        super(MagicalPlantBlockFactory.Behavior.ENDER_BRAMBLE, properties);
        registerDefaultState(defaultBlockState().setValue(WILD, false));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WILD);
    }

    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context) {
        return defaultBlockState().setValue(WILD, context.isSecondaryUseActive());
    }
}
