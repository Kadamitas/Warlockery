package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.block.entity.RelicBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Moving details are drawn on the client. The block itself keeps its normal baked model. */
public interface AnimatedRelic extends EntityBlock {
    @Override
    default RelicBlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
        return new RelicBlockEntity(pos, state);
    }
}
