package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.block.entity.RefillingChestBlockEntity;
import com.kadamitas.warlockery.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

public final class RefillingChestBlock extends ChestBlock {
    public RefillingChestBlock(final Properties properties) {
        super(() -> ModBlockEntities.REFILLING_CHEST.get(), SoundEvents.CHEST_OPEN, SoundEvents.CHEST_CLOSE,
            AbyssBlock.protectedProperties(properties).sound(BlockSoundSets.WOOD).noOcclusion());
    }

    @Override
    protected RenderShape getRenderShape(final BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
        return new RefillingChestBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
        final Level level, final BlockState state, final BlockEntityType<T> type
    ) {
        return level.isClientSide()
            ? createTickerHelper(type, ModBlockEntities.REFILLING_CHEST.get(), RefillingChestBlockEntity::lidAnimateTick)
            : createTickerHelper(type, ModBlockEntities.REFILLING_CHEST.get(), RefillingChestBlockEntity::serverTick);
    }
}
