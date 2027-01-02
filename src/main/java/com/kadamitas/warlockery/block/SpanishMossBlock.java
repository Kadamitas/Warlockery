package com.kadamitas.warlockery.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

final class SpanishMossBlock extends VineBlock {
    SpanishMossBlock(final BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected void randomTick(final BlockState state, final ServerLevel level, final BlockPos pos,
                              final RandomSource random) {
        super.randomTick(state, level, pos, random);
        final BlockState current = level.getBlockState(pos);
        if (current.is(this)) super.randomTick(current, level, pos, random);
    }
}
