package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

/** Survey before placing anything, so the new wall never becomes the next column's terrain. */
final class VillageWallSurvey {
    private static final int FOUNDATION_DEPTH = 64;
    private final Set<BlockPos> streets = new HashSet<>();
    private final ServerLevel level;
    private final Map<BlockPos, Optional<Ground>> columns = new HashMap<>();
    private final Map<BlockPos, List<AABB>> occupied = new HashMap<>();

    VillageWallSurvey(final ServerLevel level, final int x0, final int z0, final int x1, final int z1,
                      final List<BoundingBox> roads) {
        this.level = level;
        for (BoundingBox box : roads) {
            for (int x = Math.max(x0, box.minX()); x <= Math.min(x1, box.maxX()); x++) {
                for (int z = Math.max(z0, box.minZ()); z <= Math.min(z1, box.maxZ()); z++) {
                    streets.add(new BlockPos(x, 0, z));
                }
            }
        }
        final AABB area = new AABB(x0, level.getMinY(), z0, x1 + 1, level.getMaxY(), z1 + 1);
        for (final Entity entity : level.getEntities((Entity) null, area, Entity::isAlive)) {
            final AABB box = entity.getBoundingBox();
            for (int x = (int) Math.floor(box.minX); x < box.maxX; x++) {
                for (int z = (int) Math.floor(box.minZ); z < box.maxZ; z++) {
                    occupied.computeIfAbsent(new BlockPos(x, 0, z), ignored -> new ArrayList<>()).add(box);
                }
            }
        }
    }

    static boolean loaded(final ServerLevel level, final int x0, final int z0, final int x1, final int z1) {
        if (!level.getWorldBorder().isWithinBounds(new BlockPos(x0, 0, z0))
            || !level.getWorldBorder().isWithinBounds(new BlockPos(x1, 0, z1))) return false;
        for (int x = x0 >> 4; x <= x1 >> 4; x++) {
            for (int z = z0 >> 4; z <= z1 >> 4; z++) {
                if (level.getChunkSource().getChunkNow(x, z) == null) return false;
            }
        }
        return true;
    }

    Optional<Ground> at(final BlockPos column) {
        return columns.computeIfAbsent(column, this::read);
    }

    private Optional<Ground> read(final BlockPos column) {
        if (level.getChunkSource().getChunkNow(column.getX() >> 4, column.getZ() >> 4) == null) return Optional.empty();
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
        if (y <= level.getMinY() || y + 10 > level.getMaxY()) return Optional.empty();
        BlockState base = level.getBlockState(column.above(y - 1));
        if (base.is(Blocks.SNOW)) {
            y--;
            base = level.getBlockState(column.above(y - 1));
        }
        if (base.hasBlockEntity() || base.is(Blocks.FARMLAND)
            || !MagicBlockProtection.accessible(level, column.above(y), null)) return Optional.empty();
        final boolean road = base.is(Blocks.DIRT_PATH) || streets.contains(column)
            && (base.is(Blocks.SMOOTH_SANDSTONE) || base.is(Blocks.CUT_SANDSTONE)
                || base.is(Blocks.GRAVEL) || base.is(BlockTags.PLANKS));
        // The water surface sets the minimum walk height. Masonry starts at the bed.
        int bed = y;
        // A template can leave its pavement suspended above a channel. Retain the road
        // surface and carry its load separately from the masonry on top of it.
        if (road) {
            bed--;
            base = level.getBlockState(column.above(bed - 1));
        }
        while (water(base) || road && base.isAir()) {
            if (bed <= level.getMinY() + 1 || y - bed >= FOUNDATION_DEPTH) return Optional.empty();
            bed--;
            base = level.getBlockState(column.above(bed - 1));
        }
        final int foot = road ? y : bed;
        // Only build above bare terrain. A roof, bridge, planted crop, log, pool lining, etc.
        // is not ground, even when it is the highest motion-blocking block in this column.
        if (!(road && bed == y - 1) && !base.is(Blocks.GRASS_BLOCK) && !base.is(Blocks.PODZOL)
            && !base.is(Blocks.MYCELIUM) && !base.is(BlockTags.DIRT) && !base.is(BlockTags.SAND)
            && !base.is(Blocks.SANDSTONE) && !base.is(Blocks.RED_SANDSTONE)
            && !base.is(BlockTags.BASE_STONE_OVERWORLD) && !base.is(Blocks.GRAVEL)
            && !base.is(Blocks.SNOW_BLOCK) && !base.is(Blocks.CLAY) && !base.is(Blocks.TERRACOTTA)
            && !base.is(BlockTags.BADLANDS_TERRACOTTA) && !base.is(Blocks.ICE)
            && !base.is(Blocks.PACKED_ICE) && !base.is(Blocks.MUD)
            && !base.is(Blocks.MOSS_BLOCK) && !base.is(Blocks.DEEPSLATE)) return Optional.empty();
        if (base.hasBlockEntity() || !base.getFluidState().isEmpty()) return Optional.empty();
        int limit = Math.min(y + FOUNDATION_DEPTH, level.getMaxY() + 1);
        for (AABB box : occupied.getOrDefault(column, List.of())) {
            if (box.maxY > bed) limit = Math.min(limit, (int) Math.floor(box.minY));
        }
        // Above the canopy the heightmap already guarantees air.
        int scan = Math.min(limit, level.getHeight(Heightmap.Types.WORLD_SURFACE, column.getX(), column.getZ()));
        for (int h = y; h < scan; h++) {
            final BlockState state = level.getBlockState(column.above(h));
            if (!canClear(state) || !state.isAir()
                && SettlementFortificationRuntime.isProtectedBlock(level, column.above(h))) {
                limit = h;
                break;
            }
        }
        return limit - y < 4 ? Optional.empty() : Optional.of(new Ground(bed, foot, y, limit, road));
    }

    static boolean water(BlockState state) {
        return state.is(Blocks.WATER) || state.is(Blocks.SEAGRASS) || state.is(Blocks.TALL_SEAGRASS)
            || state.is(Blocks.KELP) || state.is(Blocks.KELP_PLANT);
    }

    static boolean canClear(final BlockState state) {
        if (state.isAir()) return true;
        if (state.hasBlockEntity() || !state.getFluidState().isEmpty()) return false;
        return state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS)
            || state.is(Blocks.FERN) || state.is(Blocks.LARGE_FERN) || state.is(Blocks.SNOW)
            || state.is(Blocks.DEAD_BUSH) || state.is(Blocks.SHORT_DRY_GRASS) || state.is(Blocks.TALL_DRY_GRASS)
            || state.is(Blocks.LEAF_LITTER) || state.is(Blocks.WILDFLOWERS) || state.is(Blocks.PINK_PETALS)
            || state.is(BlockTags.SMALL_FLOWERS)
            || state.is(BlockTags.LEAVES) && state.hasProperty(LeavesBlock.PERSISTENT)
                && !state.getValue(LeavesBlock.PERSISTENT);
    }

    record Ground(int bed, int foot, int y, int limit, boolean road) {
        boolean wet() { return foot < y; }

        boolean accepts(final int top) {
            return top >= y && top < limit;
        }
    }
}
