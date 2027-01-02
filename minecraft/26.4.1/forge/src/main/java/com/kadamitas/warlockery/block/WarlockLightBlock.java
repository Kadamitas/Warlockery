package com.kadamitas.warlockery.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class WarlockLightBlock extends Block {
    public static final BooleanProperty TEMPORARY = BooleanProperty.create("temporary");
    private static final VoxelShape GLOBE = Block.box(6.4, 6.4, 6.4, 9.6, 9.6, 9.6);

    public WarlockLightBlock(final Properties properties) {
        super(properties.noCollision().noOcclusion().instabreak().noLootTable().lightLevel(_ -> 14));
        registerDefaultState(defaultBlockState().setValue(TEMPORARY, false));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TEMPORARY);
    }

    @Override
    protected RenderShape getRenderShape(final BlockState state) {
        return state.getValue(TEMPORARY) ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }

    @Override
    protected void tick(final BlockState state, final ServerLevel level, final BlockPos pos, final RandomSource random) {
        // A grenade can disappear on chunk unload. Its light must never outlive the charge.
        if (state.getValue(TEMPORARY)) level.removeBlock(pos, false);
    }

    @Override
    protected VoxelShape getShape(
        final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context
    ) {
        return state.getValue(TEMPORARY) ? Shapes.empty() : GLOBE;
    }

    @Override
    public void animateTick(final BlockState state, final Level level, final BlockPos pos, final RandomSource random) {
        if (!state.getValue(TEMPORARY) && random.nextInt(3) != 0) {
            // Keep the flame at the warlocklight's cap, clear of the four lenses.
            level.addParticle(ParticleTypes.SMALL_FLAME, pos.getX() + 0.5, pos.getY() + 0.69,
                pos.getZ() + 0.5, 0.0, 0.003, 0.0);
        }
    }

    @Override
    protected ItemStack getCloneItemStack(
        final LevelReader level, final BlockPos pos, final BlockState state, final boolean includeData
    ) {
        return ItemStack.EMPTY;
    }
}
