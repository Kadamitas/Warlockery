package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.entity.RefillingChestBlockEntity;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.mojang.serialization.Codec;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/** Six shared labyrinths. A saved bit records each site, including old elevated mazes. */
final class BranchLabyrinth extends SavedData {
    private static final int LEVELS = 6;
    private static final int WIDTH = 63;
    private static final int DEPTH = 64;
    private static final int FIRST_FLOOR = 10;
    private static final int ELEVATED_FLOOR = 150;
    private static final int SPACING = 15;
    private static final String CACHE = "warlockery_abyss_cache";
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final SavedDataType<BranchLabyrinth> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "abyss_labyrinths"),
        () -> new BranchLabyrinth(0),
        Codec.INT.fieldOf("generated").codec().xmap(BranchLabyrinth::new, maze -> maze.generated),
        DataFixTypes.SAVED_DATA_COMMAND_STORAGE
    );

    private int generated;

    private BranchLabyrinth(final int generated) {
        this.generated = generated;
    }

    private static BlockPos oldOrigin(final int slot) {
        return new BlockPos(-32, ELEVATED_FLOOR + slot * SPACING, 0);
    }

    static BlockPos gate(final BlockPos entry) {
        return entry.south(60);
    }

    static boolean oldGate(final BlockPos gate) {
        return gate.getX() == -1 && gate.getZ() == 62 && gate.getY() > ELEVATED_FLOOR;
    }

    static @Nullable BlockPos landing(final ServerLevel level) {
        final var state = level.getDataStorage().computeIfAbsent(TYPE);
        final int first = level.getRandom().nextInt(LEVELS);
        BlockPos arrival = null;
        for (int i = 0; i < LEVELS; i++) {
            final BlockPos base = state.prepare(level, (first + i) % LEVELS);
            if (base == null || arrival != null) continue;
            final BlockPos entry = base.offset(31, 1, 2);
            if (safeEntry(level, entry)) arrival = entry;
        }
        return arrival;
    }

    private @Nullable BlockPos prepare(final ServerLevel level, final int slot) {
        // Bits 0..5 belong to the first Abyss saves. Their gates and caches remain exactly where they were.
        if ((generated & (1 << slot)) != 0) return oldOrigin(slot);
        final int low = 1 << (slot + LEVELS);
        final int high = 1 << (slot + 2 * LEVELS);
        final BlockPos original = new BlockPos(-23, FIRST_FLOOR + slot * SPACING, 6);
        final BlockPos fallback = new BlockPos(-23, ELEVATED_FLOOR + slot * SPACING, 6);
        if ((generated & low) != 0) return original;
        if ((generated & high) != 0) return fallback;
        // Older saves can have Nether terrain or builds at the original coordinates. Never clear either.
        final boolean fits = emptyVolume(level, original);
        if (!fits && !emptyVolume(level, fallback)) return null;
        final BlockPos base = fits ? original : fallback;
        build(level, base, slot);
        generated |= fits ? low : high;
        setDirty();
        return base;
    }

    static boolean safeEntry(final ServerLevel level, final BlockPos entry) {
        final var exit = gate(entry);
        if (!oldGate(exit) && !level.getBlockState(exit).is(ModBlocks.ALL.get("abyssal_portal").get())) return false;
        for (BlockPos pos : BlockPos.betweenClosed(entry.offset(-1, 0, -1), entry.offset(1, 2, 1))) {
            if (!passable(level, pos)) return false;
        }
        return hasRoute(level, entry, exit);
    }

    private static boolean emptyVolume(final ServerLevel level, final BlockPos base) {
        // Include a margin so neighboring blocks, hanging entities and existing builds stay untouched.
        final BlockPos low = base.offset(-1, -2, -1);
        final BlockPos high = base.offset(WIDTH, 6, DEPTH);
        for (BlockPos corner : List.of(low, high)) {
            if (!level.isInWorldBounds(corner) || !level.getWorldBorder().isWithinBounds(corner)) return false;
        }
        for (BlockPos pos : BlockPos.betweenClosed(low, high)) {
            if (!level.isEmptyBlock(pos) || level.getBlockEntity(pos) != null) return false;
        }
        return level.getEntities((Entity) null, AABB.encapsulatingFullBlocks(low, high), entity -> true).isEmpty();
    }

    private static List<BlockPos> chests(final ServerLevel level, final BlockPos base) {
        final Random random = new Random(level.getSeed() ^ base.asLong());
        return List.of(base.offset(3, 0, 26 + random.nextInt(11)), base.offset(59, 0, 26 + random.nextInt(11)),
            base.offset(31, 0, 31));
    }

    private static void build(final ServerLevel level, final BlockPos base, final int slot) {
        final Random random = new Random(level.getSeed() ^ base.asLong() ^ 0x2DAEC1L);
        final Block wall = ModBlocks.ALL.get("force").get();
        final Block stone = ModBlocks.ALL.get("abyssal_stone").get();
        final Block chestBlock = ModBlocks.ALL.get("refillingchest").get();
        final boolean[][] open = new boolean[WIDTH][DEPTH];
        // Randomized depth-first traversal connects all 31 by 31 cells with single-width passages.
        final ArrayDeque<BlockPos> stack = new ArrayDeque<>();
        stack.push(new BlockPos(1, 0, 1));
        open[1][1] = true;
        final var steps = new ArrayList<>(List.of(Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST));
        while (!stack.isEmpty()) {
            final BlockPos cell = stack.peek();
            Collections.shuffle(steps, random);
            boolean moved = false;
            for (Direction direction : steps) {
                final BlockPos next = cell.relative(direction, 2);
                final int x = next.getX();
                final int z = next.getZ();
                if (x <= 0 || z <= 0 || x >= 62 || z >= 62 || open[x][z]) continue;
                open[(cell.getX() + x) / 2][(cell.getZ() + z) / 2] = true;
                open[x][z] = true;
                stack.push(next);
                moved = true;
                break;
            }
            if (!moved) stack.pop();
        }
        room(open, 31, 4, 3);
        room(open, 31, 58, 3);
        final var caches = chests(level, base);
        for (BlockPos cache : caches) {
            final BlockPos local = cache.subtract(base);
            room(open, local.getX(), local.getZ(), local.getX() == 31 ? 3 : 2);
        }
        for (int x = 28; x <= 34; x++) {
            open[x][62] = true;
            open[x][63] = true;
        }
        for (int x = 0; x < WIDTH; x++) {
            for (int z = 0; z < DEPTH; z++) {
                final BlockPos floor = base.offset(x, 0, z);
                if (z == 63 && !open[x][z]) continue;
                if (!open[x][z]) {
                    for (int h = 0; h < 6; h++) place(level, floor.above(h), wall);
                    continue;
                }
                place(level, floor.below(), stone);
                place(level, floor.above(5), wall);
                if (caches.contains(floor)) {
                    if (place(level, floor, chestBlock)
                        && level.getBlockEntity(floor) instanceof RefillingChestBlockEntity chest) {
                        RefillingChestBlockEntity.serverTick(level, floor, chest.getBlockState(), chest);
                    }
                } else {
                    place(level, floor, random.nextInt(100) == 0 ? Blocks.MYCELIUM : stone);
                }
            }
        }
        final BlockPos portal = base.offset(31, 1, 62);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = 0; dy < 3; dy++) {
                place(level, portal.offset(dx, dy, 0),
                    dx == 0 && dy < 2 ? ModBlocks.ALL.get("abyssal_portal").get() : stone);
            }
        }
        AbyssSites.add(level, base, slot, LEVELS, open);
    }

    private static void room(final boolean[][] open, final int cx, final int cz, final int radius) {
        for (int x = cx - radius; x <= cx + radius; x++) {
            for (int z = cz - radius; z <= cz + radius; z++) open[x][z] = true;
        }
    }

    private static boolean place(final ServerLevel level, final BlockPos pos, final Block block) {
        return level.isEmptyBlock(pos) && level.setBlock(pos, block.defaultBlockState(), FLAGS);
    }

    static void refillOldCaches(final ServerLevel level) {
        if (level.getGameTime() % 1_200 != 0) return;
        final int generated = level.getDataStorage().computeIfAbsent(TYPE).generated;
        for (int slot = 0; slot < LEVELS; slot++) {
            if ((generated & (1 << slot)) == 0) continue;
            for (BlockPos pos : chests(level, oldOrigin(slot))) {
                if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof ChestBlockEntity chest)) continue;
                final CompoundTag data = chest.components().getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
                if (data.getLongOr(CACHE, Long.MAX_VALUE) <= level.getGameTime()
                    && chest.getLootTable() == null && chest.isEmpty()) stock(level, chest);
            }
        }
    }

    private static void stock(final ServerLevel level, final ChestBlockEntity chest) {
        RefillingChestBlockEntity.stock(level, chest);
        final CompoundTag tag = chest.components().getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.putLong(CACHE, level.getGameTime() + 72_000L);
        chest.setComponents(DataComponentMap.builder().addAll(chest.components())
            .set(DataComponents.CUSTOM_DATA, CustomData.of(tag)).build());
        chest.setChanged();
    }

    private static boolean passable(final ServerLevel level, final BlockPos pos) {
        final var state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && !state.is(Blocks.LAVA)
            && !state.is(Blocks.FIRE) && !state.is(Blocks.SOUL_FIRE);
    }

    static boolean hasRoute(final ServerLevel level, final BlockPos foot, final BlockPos gate) {
        final BlockPos base = gate.offset(-31, 0, -62);
        final BlockPos start = new BlockPos(foot.getX(), gate.getY(), foot.getZ());
        final ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        // A visitor in a side room still has a route. Counting only the central grid would
        // incorrectly allow the damaged-maze emergency escape from an intact room.
        final boolean[][] visited = new boolean[WIDTH + 2 * AbyssSites.REACH][DEPTH];
        queue.add(start);
        while (!queue.isEmpty()) {
            final BlockPos pos = queue.removeFirst();
            final int x = pos.getX() - base.getX() + AbyssSites.REACH;
            final int z = pos.getZ() - base.getZ();
            if (x < 0 || x >= visited.length || z < 0 || z >= DEPTH || visited[x][z]) continue;
            visited[x][z] = true;
            if (!level.getWorldBorder().isWithinBounds(pos) || !passable(level, pos)
                || !passable(level, pos.above()) || level.isEmptyBlock(pos.below())) continue;
            if (pos.equals(gate)) return true;
            for (Direction side : Direction.Plane.HORIZONTAL) queue.add(pos.relative(side));
        }
        return false;
    }
}
