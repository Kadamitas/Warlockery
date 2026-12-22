package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.block.entity.SentinelBarrierBlockEntity;
import com.kadamitas.warlockery.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public final class SentinelBarrierBlock extends Block implements EntityBlock {
    private static final VoxelShape WALL = Block.box(1, 1, 1, 15, 15, 15);

    public SentinelBarrierBlock(final Properties properties) {
        super(properties.strength(-1.0F, 1_000.0F).noLootTable().noOcclusion().dynamicShape()
            .pushReaction(PushReaction.IMMOVEABLE));
    }

    @Override
    public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
        return new SentinelBarrierBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
        final Level level, final BlockState state, final BlockEntityType<T> type
    ) {
        return !level.isClientSide() && type == ModBlockEntities.SENTINEL_BARRIER.get()
            ? (world, pos, block, entity) -> ((SentinelBarrierBlockEntity) entity).tick(world) : null;
    }

    @Override
    protected VoxelShape getCollisionShape(
        final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context
    ) {
        if (context instanceof EntityCollisionContext collision && collision.getEntity() instanceof Player player
            && (player.isCreative() && player.isShiftKeyDown()
                || level.getBlockEntity(pos) instanceof SentinelBarrierBlockEntity barrier
                    && (barrier.allowsPlayers() || barrier.belongsTo(player)))) {
            return Shapes.empty();
        }
        return WALL;
    }

    @Override
    protected ItemStack getCloneItemStack(
        final LevelReader level, final BlockPos pos, final BlockState state, final boolean includeData
    ) {
        return ItemStack.EMPTY;
    }
}
