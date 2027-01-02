package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.magic.BranchAbyss;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class AbyssPortalBlock extends AbyssBlock {
    private static final VoxelShape FACE = Block.box(0, 0, 6, 16, 16, 10);

    public AbyssPortalBlock(final Properties properties) {
        super(properties.noCollision().noOcclusion().sound(BlockSoundSets.GLASS).lightLevel(state -> 11));
    }

    @Override
    protected VoxelShape getShape(final BlockState state, final BlockGetter level,
                                  final BlockPos pos, final CollisionContext context) {
        return FACE;
    }

    @Override
    protected void entityInside(final BlockState state, final Level level, final BlockPos pos,
                                final Entity entity, final InsideBlockEffectApplier effects, final boolean precise) {
        if (level instanceof ServerLevel server && entity instanceof ServerPlayer player) {
            BranchAbyss.touchPortal(server, player);
        }
    }

    @Override
    public void animateTick(final BlockState state, final Level level, final BlockPos pos, final RandomSource random) {
        if (random.nextInt(100) == 0) {
            level.playLocalSound(pos, SoundEvents.PORTAL_AMBIENT, SoundSource.BLOCKS, 0.5F,
                0.8F + random.nextFloat() * 0.4F, false);
        }
        for (int i = 0; i < 2; i++) {
            level.addParticle(ParticleTypes.FLAME, pos.getX() + random.nextFloat(), pos.getY() + random.nextFloat(),
                pos.getZ() + random.nextFloat(), 0, 0, 0);
        }
    }
}
