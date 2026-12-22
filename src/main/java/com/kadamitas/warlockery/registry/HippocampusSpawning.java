package com.kadamitas.warlockery.registry;

import com.kadamitas.warlockery.entity.infernal.HellhoundEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;

final class HippocampusSpawning {
    private static final int MAX_DEPTH = 32;

    private HippocampusSpawning() {
    }

    static boolean canSpawn(
        final EntityType<HellhoundEntity> type,
        final ServerLevelAccessor level,
        final EntitySpawnReason reason,
        final BlockPos pos,
        final RandomSource random
    ) {
        if (level.getDifficulty() == Difficulty.PEACEFUL
            || !level.getFluidState(pos).is(FluidTags.WATER)
            || !level.getFluidState(pos.above()).is(FluidTags.WATER)
            || !level.getFluidState(pos.below()).is(FluidTags.WATER)) {
            return false;
        }
        if (EntitySpawnReason.isSpawner(reason)) {
            return true;
        }
        // Open ocean water is valid in daylight. Measure from the local surface to exclude deep caves.
        final int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
        return surface - pos.getY() <= MAX_DEPTH && level.getBiome(pos).is(BiomeTags.IS_OCEAN);
    }
}
