package com.kadamitas.warlockery.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** The brew controls height. Unlike desert cacti these grow against walls on any firm base. */
public final class BrewCactusBlock extends CactusBlock {
    public BrewCactusBlock(final BlockBehaviour.Properties properties) {
        super(properties.mapColor(MapColor.PLANT).strength(0.4F).sound(SoundType.WOOL)
            .noLootTable().noOcclusion().pushReaction(PushReaction.DESTROY));
    }

    @Override
    protected boolean canSurvive(final BlockState state, final LevelReader level, final BlockPos pos) {
        return !level.getBlockState(pos.below()).canBeReplaced();
    }
}
