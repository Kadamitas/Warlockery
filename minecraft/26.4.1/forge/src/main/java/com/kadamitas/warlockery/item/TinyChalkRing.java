package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.glyph.ConnectedGlyphBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;

/** The hollow eight-mark rings used by the dropped-stone rites. */
final class TinyChalkRing {
    private TinyChalkRing() {}

    static boolean matches(final ServerLevel level, final BlockPos center, final Block chalk) {
        if (!level.hasChunkAt(center) || level.getBlockState(center).getBlock() instanceof ConnectedGlyphBlock) {
            return false;
        }
        for (final BlockPos offset : VeilWaystoneRules.bindingRing()) {
            final BlockPos mark = center.offset(offset);
            if (!level.hasChunkAt(mark) || !level.getBlockState(mark).is(chalk)) return false;
        }
        return true;
    }

    static void spend(final ServerLevel level, final BlockPos center, final Block chalk) {
        for (final BlockPos offset : VeilWaystoneRules.bindingRing()) {
            final BlockPos mark = center.offset(offset);
            if (level.getBlockState(mark).is(chalk) && level.removeBlock(mark, false)) {
                level.sendParticles(ParticleTypes.POOF, mark.getX() + 0.5, mark.getY() + 0.1,
                    mark.getZ() + 0.5, 4, 0.15, 0.1, 0.15, 0.01);
            }
        }
    }
}
