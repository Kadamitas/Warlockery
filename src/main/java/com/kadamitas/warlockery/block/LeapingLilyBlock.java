package com.kadamitas.warlockery.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class LeapingLilyBlock extends MagicalPlantBlock {
    private static final VoxelShape PAD = Block.box(1, 0, 1, 15, 1.5, 15);

    LeapingLilyBlock(final BlockBehaviour.Properties properties) {
        super(MagicalPlantBlockFactory.Behavior.LEAPING_LILY, properties);
    }

    @Override
    protected boolean canSurvive(final BlockState state, final LevelReader level, final BlockPos pos) {
        final BlockState floor = level.getBlockState(pos.below());
        return level.isEmptyBlock(pos.above()) && (floor.is(Blocks.WATER) && floor.getFluidState().isSource()
            || floor.isSolidRender());
    }

    @Override
    protected VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos,
                                  final CollisionContext context) {
        return PAD;
    }

    @Override
    protected VoxelShape getCollisionShape(final BlockState state, final BlockGetter level, final BlockPos pos,
                                           final CollisionContext context) {
        return PAD;
    }

    @Override
    public void stepOn(final Level level, final BlockPos pos, final BlockState state, final Entity entity) {
        if (!level.isClientSide()) boost(entity);
        super.stepOn(level, pos, state, entity);
    }
}
