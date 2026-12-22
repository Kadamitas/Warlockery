package com.kadamitas.warlockery.entity.behavior;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;

/**
 * A collision view for one candidate. Check {@link #ready()} before scanning and
 * {@link #withinContract()} after shape queries, which can request neighboring blocks.
 */
public final class HaloReadCache implements BlockGetter {
    private final ServerLevel level;
    private final BlockPos min;
    private final BlockPos max;
    private final int budget;
    private final Predicate<ServerLevel> chargeRead;
    private final boolean fullScan;
    private final boolean ready;
    private final Map<BlockPos, BlockState> cache = new HashMap<>();
    private int reads;
    private boolean rejected;

    public HaloReadCache(ServerLevel level, AABB halo, int budget) {
        this(level, halo, budget, ignored -> true);
    }

    /** Charge the level quota only for a cache miss that fits the local budget. */
    public HaloReadCache(ServerLevel level, AABB halo, int budget, Predicate<ServerLevel> chargeRead) {
        this(level, min(halo), max(halo), budget, chargeRead, false);
    }

    /** Require budget for every block in the halo and recheck chunk loading on each lookup. */
    public static HaloReadCache forFullScan(ServerLevel level, AABB halo, int budget) {
        return forFullScan(level, min(halo), max(halo), budget);
    }

    public static HaloReadCache forFullScan(ServerLevel level, BlockPos min, BlockPos max, int budget) {
        return new HaloReadCache(level, min, max, budget, ignored -> true, true);
    }

    private HaloReadCache(ServerLevel level, BlockPos min, BlockPos max, int budget,
                          Predicate<ServerLevel> chargeRead, boolean fullScan) {
        this.level = level;
        this.min = min.immutable();
        this.max = max.immutable();
        this.budget = budget;
        this.chargeRead = chargeRead;
        this.fullScan = fullScan;
        this.ready = (!fullScan || volume() <= budget) && haloLoaded();
    }

    private static BlockPos min(AABB halo) {
        return BlockPos.containing(halo.minX, halo.minY, halo.minZ);
    }

    private static BlockPos max(AABB halo) {
        return BlockPos.containing(halo.maxX, halo.maxY, halo.maxZ);
    }

    private long volume() {
        return (long) (max.getX() - min.getX() + 1) * (max.getY() - min.getY() + 1)
            * (max.getZ() - min.getZ() + 1);
    }

    // Each candidate spans at most two chunks per axis, so the four corners cover all chunks.
    private boolean haloLoaded() {
        return level.hasChunkAt(min) && level.hasChunkAt(max)
            && level.hasChunkAt(new BlockPos(min.getX(), min.getY(), max.getZ()))
            && level.hasChunkAt(new BlockPos(max.getX(), max.getY(), min.getZ()));
    }

    public boolean ready() {
        return ready;
    }

    public boolean withinContract() {
        return !rejected;
    }

    public int actualReads() {
        return reads;
    }

    @Override
    public BlockState getBlockState(BlockPos position) {
        if (!ready || (fullScan && !haloLoaded())
            || position.getX() < min.getX() || position.getX() > max.getX()
            || position.getY() < min.getY() || position.getY() > max.getY()
            || position.getZ() < min.getZ() || position.getZ() > max.getZ()) {
            return reject();
        }
        BlockState cached = cache.get(position);
        if (cached != null) {
            return cached;
        }
        if (reads >= budget || !chargeRead.test(level)) {
            return reject();
        }
        BlockPos key = position.immutable();
        reads++;
        BlockState state = level.getBlockState(key);
        cache.put(key, state);
        return state;
    }

    private BlockState reject() {
        rejected = true;
        return Blocks.VOID_AIR.defaultBlockState();
    }

    @Override
    public FluidState getFluidState(BlockPos position) {
        return getBlockState(position).getFluidState();
    }

    @Override
    public BlockEntity getBlockEntity(BlockPos position) {
        rejected = true;
        return null;
    }

    @Override
    public int getHeight() {
        return level.getHeight();
    }

    @Override
    public int getMinY() {
        return level.getMinY();
    }
}
