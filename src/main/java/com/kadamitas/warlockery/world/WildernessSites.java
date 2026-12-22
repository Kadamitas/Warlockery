package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.config.WarlockeryConfig;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/** New chunks only. The load callback must not access neighboring chunks or edit terrain. */
public final class WildernessSites {
    enum Kind {
        COVEN(5, 3), WICKER(3, 7), SHACK(3, 5), GOBLIN_HUT(3, 5);

        final int radius, height;

        Kind(int radius, int height) {
            this.radius = radius;
            this.height = height;
        }
    }

    private static final Map<ServerLevel, Set<ChunkPos>> PENDING = new WeakHashMap<>();
    private static final Direction[] FACES = {Direction.SOUTH, Direction.WEST, Direction.NORTH, Direction.EAST};

    private WildernessSites() {}

    static boolean candidate(long seed, int x, int z, int frequency) {
        int spacing = frequency + 8;
        int rx = Math.floorDiv(x, spacing), rz = Math.floorDiv(z, spacing);
        Random random = new Random(seed + rx * 341873128712L + rz * 132897987541L + 10387312L);
        return x == rx * spacing + random.nextInt(frequency)
            && z == rz * spacing + random.nextInt(frequency);
    }

    public static void queue(ServerLevel level, ChunkPos pos) {
        if (level.dimension() != Level.OVERWORLD
            || !candidate(level.getSeed(), pos.x(), pos.z(), WarlockeryConfig.worldGenFrequency())) return;
        synchronized (PENDING) {
            PENDING.computeIfAbsent(level, ignored -> new LinkedHashSet<>()).add(pos);
        }
    }

    static void tick(ServerLevel level) {
        for (int i = 0; i < 4; i++) {
            ChunkPos pos;
            synchronized (PENDING) {
                Set<ChunkPos> queued = PENDING.get(level);
                if (queued == null || queued.isEmpty()) return;
                var it = queued.iterator();
                pos = it.next();
                it.remove();
            }
            var chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
            if (chunk == null || chunk.getInhabitedTime() > 200
                || chunk.getAllReferences().keySet().stream().anyMatch(s -> s.step() == GenerationStep.Decoration.SURFACE_STRUCTURES)
                || chunk.getAllStarts().keySet().stream().anyMatch(s -> s.step() == GenerationStep.Decoration.SURFACE_STRUCTURES)) continue;
            var choices = new ArrayList<Kind>();
            if (WarlockeryConfig.generateWickerMen()) choices.add(Kind.WICKER);
            if (WarlockeryConfig.generateCovens()) choices.add(Kind.COVEN);
            if (WarlockeryConfig.generateShacks()) choices.add(Kind.SHACK);
            if (WarlockeryConfig.generateGoblinHuts()) choices.add(Kind.GOBLIN_HUT);
            var random = new Random(level.getSeed() ^ pos.pack());
            Collections.shuffle(choices, random);
            var center = new BlockPos(pos.getMinBlockX() + 7, 0, pos.getMinBlockZ() + 7);
            for (Kind choice : choices) {
                if (place(level, center, choice, FACES[random.nextInt(4)])) break;
            }
        }
    }

    private static boolean ground(BlockState state) {
        return state.getFluidState().isEmpty() && !state.hasBlockEntity()
            && (state.is(BlockTags.DIRT) || state.is(BlockTags.GRASS_BLOCKS)
                || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(BlockTags.BADLANDS_TERRACOTTA) || state.is(Blocks.GRAVEL)
                || state.is(Blocks.SANDSTONE) || state.is(Blocks.SNOW_BLOCK));
    }

    static boolean place(ServerLevel level, BlockPos column, Kind kind, Direction front) {
        int r = kind.radius;
        int x = column.getX(), z = column.getZ();
        if (!VillageWallSurvey.loaded(level, x - r - 1, z - r - 1, x + r + 1, z + r + 1)) return false;
        var biome = level.getBiome(new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z));
        if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER) || biome.is(BiomeTags.IS_BEACH)
            || biome.is(BiomeTags.IS_MOUNTAIN) || biome.is(BiomeTags.IS_JUNGLE)
            || biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP)) return false;
        // Average the natural ground, then check every cut and support before moving a block.
        var beds = new ArrayList<BlockPos>();
        int sum = 0;
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            BlockPos bed = new BlockPos(x + dx, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                x + dx, z + dz) - 1, z + dz);
            if (level.getBlockState(bed).is(Blocks.SNOW)) bed = bed.below();
            if (!ground(level.getBlockState(bed)) || !ground(level.getBlockState(bed.below()))) return false;
            beds.add(bed);
            sum += bed.getY();
        }
        int y = Math.floorDiv(sum, beds.size());
        if (y < level.getMinY() + 2 || y + kind.height > level.getMaxY()) return false;
        var center = new BlockPos(x, y + 1, z);
        if (!level.getEntities((Entity)null, new AABB(center).inflate(r, kind.height, r), Entity::isAlive).isEmpty()) return false;
        for (BlockPos bed : beds) {
            if (Math.abs(bed.getY() - y) > 2) return false;
            for (int h = Math.min(y - 1, bed.getY()); h <= y + kind.height; h++) {
                BlockPos pos = new BlockPos(bed.getX(), h, bed.getZ());
                BlockState state = level.getBlockState(pos);
                if (!(h <= bed.getY() ? ground(state) : VillageWallSurvey.canClear(state))
                    || !state.isAir() && SettlementFortificationRuntime.isProtectedBlock(level, pos)) return false;
            }
        }
        boolean dry = biome.is(Biomes.DESERT) || biome.is(BiomeTags.IS_BADLANDS);
        for (BlockPos bed : beds) {
            BlockPos top = new BlockPos(bed.getX(), y, bed.getZ());
            BlockState cap = level.getBlockState(bed);
            for (int h = bed.getY(); h < y; h++) {
                level.setBlock(new BlockPos(bed.getX(), h, bed.getZ()),
                    (dry ? Blocks.SANDSTONE : Blocks.DIRT).defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            level.setBlock(top, cap, Block.UPDATE_CLIENTS);
            for (int h = 1; h <= kind.height; h++) {
                if (!level.isEmptyBlock(top.above(h))) level.setBlock(top.above(h), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        var site = new WildernessBuildings(level, center, front);
        switch (kind) {
            case COVEN -> site.coven(dry);
            case WICKER -> site.wicker(dry);
            case SHACK -> site.shack(false);
            case GOBLIN_HUT -> site.shack(true);
        }
        return true;
    }
}
