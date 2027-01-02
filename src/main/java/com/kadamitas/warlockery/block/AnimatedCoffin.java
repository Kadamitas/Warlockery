package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.block.entity.CoffinBlockEntity;
import com.kadamitas.warlockery.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

public interface AnimatedCoffin extends EntityBlock {
    @Override
    default CoffinBlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
        return new CoffinBlockEntity(pos, state);
    }

    @Override
    default <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
        final Level level, final BlockState state, final BlockEntityType<T> type
    ) {
        return level.isClientSide() && type == ModBlockEntities.COFFIN.get()
            ? (world, pos, block, entity) -> ((CoffinBlockEntity) entity).tickLid(world, block)
            : null;
    }
}
