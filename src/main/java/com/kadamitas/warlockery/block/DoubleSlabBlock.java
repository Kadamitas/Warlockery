package com.kadamitas.warlockery.block;

import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/** The historical double IDs place a complete slab, even when given directly by a command. */
public final class DoubleSlabBlock extends SlabBlock {
    public DoubleSlabBlock(final Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(TYPE, SlabType.DOUBLE));
    }

    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context) {
        return defaultBlockState();
    }
}
