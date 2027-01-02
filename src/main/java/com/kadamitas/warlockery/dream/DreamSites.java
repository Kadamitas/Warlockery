package com.kadamitas.warlockery.dream;

import com.kadamitas.warlockery.registry.ModBlocks;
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
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/** Cotton patches and small ruins confined to newly generated Spirit World chunks. */
public final class DreamSites {
    enum Site { GARDEN, WELL, OBSERVATORY }

    private static final Map<ServerLevel, Set<ChunkPos>> PENDING = new WeakHashMap<>();
    private static final int SPACING = 4;
    private static final int RADIUS = 4;
    private static final int HEIGHT = 7;
    private static final int UPDATE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    private DreamSites() {}

    // One candidate per four-by-four region. A spare row and column separate adjacent regions.
    static boolean candidate(final long seed, final ChunkPos pos) {
        int x = Math.floorDiv(pos.x(), SPACING);
        int z = Math.floorDiv(pos.z(), SPACING);
        Random random = new Random(seed ^ (x * 341873128712L + z * 132897987541L + 0xDEEA7L));
        return pos.x() == x * SPACING + random.nextInt(SPACING - 1)
            && pos.z() == z * SPACING + random.nextInt(SPACING - 1);
    }

    /** Called only for new chunks. Never read terrain from a loader's chunk callback. */
    public static void queue(final ServerLevel level, final ChunkPos pos) {
        if (!SpiritWorldRuntime.isSpiritWorld(level)) return;
        synchronized (PENDING) {
            PENDING.computeIfAbsent(level, ignored -> new LinkedHashSet<>()).add(pos);
        }
    }

    static void tick(final ServerLevel level) {
        for (int attempts = 0, sites = 0; attempts < 32 && sites < 3; attempts++) {
            final ChunkPos pos;
            synchronized (PENDING) {
                Set<ChunkPos> queue = PENDING.get(level);
                if (queue == null || queue.isEmpty()) return;
                var it = queue.iterator();
                pos = it.next();
                it.remove();
            }
            LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
            if (chunk == null || chunk.getInhabitedTime() > 100) continue;
            scatterCotton(level, pos, new Random(level.getSeed() ^ (pos.x() * 341873128712L + pos.z() * 132897987541L + 0xC0770L)));
            if (!candidate(level.getSeed(), pos)) continue;
            sites++;
            if (chunk.getAllReferences().keySet().stream().anyMatch(s -> s.step() == GenerationStep.Decoration.SURFACE_STRUCTURES)
                || chunk.getAllStarts().keySet().stream().anyMatch(s -> s.step() == GenerationStep.Decoration.SURFACE_STRUCTURES)) continue;
            Random random = new Random(level.getSeed() ^ (pos.x() * 73244475L + pos.z() * 1631603531L) ^ 0x51A17L);
            Site site = Site.values()[random.nextInt(Site.values().length)];
            Direction front = Direction.from2DDataValue(random.nextInt(4));
            // Try a small shift around a tree or a ledge without crossing a chunk edge.
            for (int i = 0; i < 3; i++) {
                int x = pos.getMinBlockX() + 6 + random.nextInt(4);
                int z = pos.getMinBlockZ() + 6 + random.nextInt(4);
                if (place(level, chunk, x, z, front, site)) return;
            }
        }
    }

    private static void scatterCotton(final ServerLevel level, final ChunkPos pos, final Random random) {
        final int minX = pos.getMinBlockX(), minZ = pos.getMinBlockZ();
        final var biome = level.getBiome(new BlockPos(minX,
            level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, minX, minZ), minZ));
        if (!biome.is(BiomeTags.IS_JUNGLE) && (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER)
            || biome.is(BiomeTags.IS_BEACH) || biome.is(BiomeTags.IS_MOUNTAIN)
            || biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP))) return;
        if (random.nextInt(4) == 0) return;

        // One attempt per chunk. The old flower generator scattered 64 points from a single random height.
        final int x = minX + random.nextInt(16), z = minZ + random.nextInt(16);
        final int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        final int y = level.getMinY() + random.nextInt(surface - level.getMinY() + 32);
        final BlockState cotton = ModBlocks.ALL.get("somniancotton").get().defaultBlockState();
        for (int i = 0; i < 64; ++i) {
            final BlockPos at = new BlockPos(x + random.nextInt(8) - random.nextInt(8),
                y + random.nextInt(4) - random.nextInt(4), z + random.nextInt(8) - random.nextInt(8));
            if (at.getX() < minX || at.getX() >= minX + 16 || at.getZ() < minZ || at.getZ() >= minZ + 16
                || !level.isInWorldBounds(at) || !level.isEmptyBlock(at)) continue;
            final BlockState soil = level.getBlockState(at.below());
            if (soil.is(BlockTags.DIRT) || soil.is(BlockTags.GRASS_BLOCKS) || soil.is(Blocks.FARMLAND)) {
                level.setBlock(at, cotton, UPDATE);
            }
        }
    }

    private static boolean natural(final BlockState state) {
        return !state.hasBlockEntity() && state.getFluidState().isEmpty()
            && (state.is(BlockTags.DIRT) || state.is(BlockTags.GRASS_BLOCKS)
                || state.is(BlockTags.SAND) || state.is(BlockTags.BADLANDS_TERRACOTTA)
                || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(Blocks.SANDSTONE)
                || state.is(Blocks.GRAVEL) || state.is(Blocks.SNOW_BLOCK));
    }

    private static boolean floor(final int x, final int z) {
        return x * x + z * z <= 18;
    }

    private static boolean place(final ServerLevel level, final LevelChunk chunk, final int x, final int z,
        final Direction front, final Site site) {
        if (!SpiritWorldRuntime.isSpiritWorld(level)) return false;
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        int[][] heights = new int[9][9];
        for (int i = -RADIUS; i <= RADIUS; i++) for (int j = -RADIUS; j <= RADIUS; j++) {
            if (!floor(i, j)) continue;
            int height = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + i, z + j) - 1;
            BlockPos ground = new BlockPos(x + i, height, z + j);
            if (chunk.getBlockState(ground).is(Blocks.SNOW)) ground = ground.below();
            if (!natural(chunk.getBlockState(ground)) || !natural(chunk.getBlockState(ground.below()))) return false;
            min = Math.min(min, ground.getY());
            max = Math.max(max, ground.getY());
            if (max - min > 2) return false;
            heights[i + RADIUS][j + RADIUS] = ground.getY();
        }
        int y = (min + max) >> 1;
        BlockPos center = new BlockPos(x, y, z);
        if (y + HEIGHT >= level.getMaxY() || y <= level.getMinY() + 1) return false;
        if (!level.getEntities((Entity) null, new AABB(center).inflate(6, HEIGHT, 6), Entity::isAlive).isEmpty()) return false;
        for (int i = -RADIUS; i <= RADIUS; i++) for (int j = -RADIUS; j <= RADIUS; j++) {
            if (!floor(i, j)) continue;
            int bed = heights[i + RADIUS][j + RADIUS];
            for (int k = bed + 1; k <= y + HEIGHT + 1; k++) {
                BlockState air = chunk.getBlockState(new BlockPos(x + i, k, z + j));
                if (!air.isAir() && !air.is(Blocks.SHORT_GRASS) && !air.is(Blocks.TALL_GRASS)
                    && !air.is(Blocks.FERN) && !air.is(Blocks.SNOW)) return false;
            }
        }
        // A one-block cut or fill is enough on every accepted slope. The native subsoil remains intact.
        for (int i = -RADIUS; i <= RADIUS; i++) for (int j = -RADIUS; j <= RADIUS; j++) {
            if (!floor(i, j)) continue;
            int bed = heights[i + RADIUS][j + RADIUS];
            for (int k = Math.max(y + 2, bed + 2); k > y; k--) {
                BlockPos pos = new BlockPos(x + i, k, z + j);
                if (!chunk.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), UPDATE);
            }
        }
        Footprint plan = new Footprint(level, center, front);
        for (int i = -RADIUS; i <= RADIUS; i++) for (int j = -RADIUS; j <= RADIUS; j++) {
            if (!floor(i, j)) continue;
            int r = i * i + j * j;
            Block paving = switch (site) {
                case GARDEN -> Math.abs(i) == 1 || i == 0 && j % 2 == 0
                    ? Blocks.MOSSY_STONE_BRICKS : Blocks.MOSS_BLOCK;
                case WELL -> r < 6 ? Blocks.CHISELED_TUFF_BRICKS : r < 13 ? Blocks.TUFF_BRICKS : Blocks.MOSS_BLOCK;
                case OBSERVATORY -> i == 0 || j == 0 ? Blocks.CALCITE
                    : r < 12 ? Blocks.DEEPSLATE_TILES : Blocks.CRACKED_DEEPSLATE_BRICKS;
            };
            plan.put(i, 0, j, paving);
        }
        switch (site) {
            case GARDEN -> plan.garden();
            case WELL -> plan.well();
            case OBSERVATORY -> plan.observatory();
        }
        return true;
    }

    private record Footprint(ServerLevel level, BlockPos center, Direction front) {
        private BlockPos at(int x, int y, int z) {
            return center.relative(front, z).relative(front.getCounterClockWise(), x).above(y);
        }

        private void put(int x, int y, int z, Block block) {
            level.setBlock(at(x, y, z), block.defaultBlockState(), UPDATE);
        }

        private void garden() {
            BlockState blossom = Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState()
                .setValue(BlockStateProperties.PERSISTENT, true);
            for (int sign : new int[]{-1, 1}) {
                for (int z = -2; z <= 2; z++) {
                    if (z != sign) put(sign * 3, 1, z, Blocks.MOSSY_STONE_BRICK_SLAB);
                }
                for (int h = 1; h <= 4; h++) put(sign * 2, h, -2, h == 1 ? Blocks.CHISELED_TUFF : Blocks.CALCITE);
                put(sign * 2, 1, 2, Blocks.MOSSY_STONE_BRICKS);
                if (sign == 1) put(2, 2, 2, Blocks.CALCITE);
                put(sign * 2, 1, sign, ModBlocks.ALL.get("somniancotton").get());
                put(sign, 4, -2, Blocks.CALCITE);
                level.setBlock(at(sign * 2, 5, -2), blossom, UPDATE);
                level.setBlock(at(sign, 5, -2), blossom, UPDATE);
                level.setBlock(at(sign * 3, 4, -2), blossom, UPDATE);
                put(sign * 3, 3, -2, Blocks.HANGING_ROOTS);
                put(sign * 2, 1, 0, Blocks.AZURE_BLUET);
            }
            put(0, 4, -2, Blocks.OCHRE_FROGLIGHT);
            put(0, 5, -2, Blocks.MOSS_BLOCK);
            put(-2, 2, 2, Blocks.LANTERN);
        }

        private void well() {
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
                if (i != 0 || j != 0) put(i, 1, j, i * j == 0 ? Blocks.CALCITE : Blocks.CHISELED_TUFF);
            }
            for (int sign : new int[]{-1, 1}) {
                put(2 * sign, 1, 0, Blocks.TUFF_BRICKS);
                put(2 * sign, 2, 0, Blocks.CHISELED_TUFF_BRICKS);
                put(2 * sign, 3, 0, Blocks.POLISHED_TUFF);
                put(2 * sign, 4, 0, Blocks.DARK_PRISMARINE);
                put(sign, 4, 0, Blocks.DARK_PRISMARINE);
                put(2 * sign, 5, 0, Blocks.PRISMARINE_BRICK_SLAB);
                put(0, 1, 2 * sign, Blocks.TUFF_BRICK_SLAB);
            }
            put(0, 4, 0, Blocks.SEA_LANTERN);
            put(0, 5, 0, Blocks.AMETHYST_CLUSTER);
            // Last so the source is completely contained when the fluid schedules its first update.
            put(0, 1, 0, ModBlocks.ALL.get("spiritflowing").get());
        }

        private void observatory() {
            Block copper = Blocks.CUT_COPPER.waxed().oxidized();
            for (int i = -2; i <= 2; i++) put(i, 1, -2, Blocks.CHISELED_DEEPSLATE);
            // Broken armillary ring, with the missing stones fallen forward onto the compass floor.
            for (int sign : new int[]{-1, 1}) {
                put(2 * sign, 2, -2, copper);
                put(3 * sign, 2, -2, copper);
                put(3 * sign, 3, -2, copper);
            }
            put(-3, 4, -2, copper);
            put(-3, 5, -2, copper);
            put(-2, 5, -2, copper);
            put(-2, 6, -2, copper);
            for (int i = -1; i <= 1; i++) put(i, 6, -2, i == 0 ? Blocks.SEA_LANTERN : copper);
            put(2, 1, -1, copper);
            put(3, 1, 0, copper);
            put(3, 1, 1, Blocks.CALCITE);
            put(0, 1, 0, Blocks.CHISELED_DEEPSLATE);
            put(0, 2, 0, Blocks.AMETHYST_BLOCK);
            put(0, 3, 0, Blocks.TINTED_GLASS);
            put(0, 4, 0, Blocks.AMETHYST_CLUSTER);
            put(-2, 1, 1, Blocks.BARREL);
            if (level.getBlockEntity(at(-2, 1, 1)) instanceof Container cache) {
                cache.setItem(4, new ItemStack(Items.SPYGLASS));
                cache.setItem(12, new ItemStack(Items.BREAD, 2));
                cache.setItem(14, new ItemStack(Items.TORCH, 6));
                cache.setChanged();
            }
        }
    }
}
