package com.kadamitas.warlockery.block;

import net.minecraft.core.BlockPos;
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

public final class WitchlightBlock extends Block {
    private static final VoxelShape GLOBE = Block.box(6.4, 6.4, 6.4, 9.6, 9.6, 9.6);

    public WitchlightBlock(final Properties properties) {
        super(properties.noCollision().noOcclusion().instabreak().noLootTable().lightLevel(_ -> 14));
    }

    @Override
    protected VoxelShape getShape(
        final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context
    ) {
        return GLOBE;
    }

    @Override
    public void animateTick(final BlockState state, final Level level, final BlockPos pos, final RandomSource random) {
        if (random.nextInt(3) != 0) {
            // Keep the flame at the witchlight's cap, clear of the four lenses.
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
