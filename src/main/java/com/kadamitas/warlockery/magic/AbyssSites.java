package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.block.entity.RefillingChestBlockEntity;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

/** Optional rooms in the void outside the maze. Each has exactly one doorway into a passage. */
final class AbyssSites {
    private enum Kind {
        CHAPEL("ingredient_spectral_dust"),
        RELIQUARY("ingredient_golden_thread"),
        PRISON("ingredient_tormented_twine");

        final String offering;
        Kind(String offering) {
            this.offering = offering;
        }
    }

    static final int REACH = 14;
    private static final int HALF_WIDTH = 5;
    private static final int ROOF = 8;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private final ServerLevel level;
    private final BlockPos door;
    private final Direction outward;
    private final Kind kind;
    private final Block stone = ModBlocks.ALL.get("abyssal_stone").get();
    private final Block force = ModBlocks.ALL.get("force").get();

    private AbyssSites(ServerLevel level, BlockPos door, Direction outward, Kind kind) {
        this.level = level;
        this.door = door;
        this.outward = outward;
        this.kind = kind;
    }

    static void add(ServerLevel level, BlockPos base, int slot, int levels, boolean[][] open) {
        var floors = new ArrayList<Integer>();
        for (int n = 0; n < levels; n++) floors.add(n);
        Collections.shuffle(floors, new Random(level.getSeed() ^ 0x67C15D92L));
        int index = floors.indexOf(slot);
        if (index >= Kind.values().length) return;
        Kind kind = Kind.values()[index];
        var ends = new ArrayList<AbyssSites>();
        var bends = new ArrayList<AbyssSites>();
        for (Direction outward : List.of(Direction.EAST, Direction.WEST)) {
            int edge = outward == Direction.WEST ? 0 : open.length - 1;
            int x = edge - outward.getStepX();
            for (int z = 9; z <= 53; z += 2) {
                // Avoid the arrival, portal, and existing treasure rooms.
                if (z >= 23 && z <= 39 || !open[x][z]) continue;
                int paths = (open[x][z - 1] ? 1 : 0) + (open[x][z + 1] ? 1 : 0)
                    + (open[x - outward.getStepX()][z] ? 1 : 0);
                if (paths == 0) continue;
                (paths == 1 ? ends : bends).add(new AbyssSites(level, base.offset(edge, 0, z), outward, kind));
            }
        }
        Random random = new Random(level.getSeed() ^ base.asLong() ^ 0x8D1741L);
        Collections.shuffle(ends, random);
        Collections.shuffle(bends, random);
        ends.addAll(bends);
        for (AbyssSites site : ends) {
            if (!site.clear()) continue;
            site.build();
            return;
        }
    }

    private BlockPos at(int depth, int side, int y) {
        return door.relative(outward, depth).relative(outward.getClockWise(), side).above(y);
    }

    private boolean clear() {
        for (int y = 0; y <= 5; y++) {
            if (!level.getBlockState(door.above(y)).is(force)) return false;
        }
        BlockPos low = at(1, -HALF_WIDTH - 1, -5);
        BlockPos high = at(REACH + 1, HALF_WIDTH + 1, ROOF + 1);
        if (!level.isInWorldBounds(low) || !level.isInWorldBounds(high)
            || !level.getWorldBorder().isWithinBounds(low) || !level.getWorldBorder().isWithinBounds(high)) return false;
        for (BlockPos pos : BlockPos.betweenClosed(low, high)) {
            if (!level.isEmptyBlock(pos) || level.getBlockEntity(pos) != null) return false;
        }
        return level.getEntities((Entity) null, AABB.encapsulatingFullBlocks(low, high), e -> true).isEmpty();
    }

    private boolean walk(int d, int side) {
        int a = Math.abs(side);
        if (d == REACH || a == HALF_WIDTH) return false;
        if (d <= 2) return a == 0;
        return switch (kind) {
            case CHAPEL -> a <= 2 || d == 5 || d == 6 || d == 9 || d == 10;
            case RELIQUARY -> a + Math.abs(d - 8) <= 7 && !(a <= 1 && Math.abs(d - 8) <= 1);
            case PRISON -> a <= 1 || d >= 4 && d <= 6 || d >= 10 && d <= 12;
        };
    }

    private void build() {
        // The protected deck and force envelope stay continuous even if every ornament is removed.
        // Only the two clear blocks over a walkable deck can connect to the maze.
        for (int d = 1; d <= REACH; d++) {
            for (int side = -HALF_WIDTH; side <= HALF_WIDTH; side++) {
                if (walk(d, side)) {
                    put(d, side, -1, stone);
                    put(d, side, 0, stone);
                    put(d, side, ROOF, force);
                    if (d == 1) for (int y = 4; y < ROOF; y++) put(d, side, y, force);
                } else {
                    boolean column = kind != Kind.PRISON && (d == 3 || d == 7 || d == 11 || d == REACH
                        || kind == Kind.RELIQUARY && Math.abs(side) <= 1);
                    for (int y = 0; y <= ROOF; y++) put(d, side, y, column ? stone : force);
                }
            }
        }
        put(1, 0, 3, Blocks.SOUL_LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
        switch (kind) {
            case CHAPEL -> chapel();
            case RELIQUARY -> reliquary();
            case PRISON -> prison();
        }
        BlockPos prize = at(12, 0, 0);
        put(12, 0, 0, ModBlocks.ALL.get("refillingchest").get());
        if (level.getBlockEntity(prize) instanceof RefillingChestBlockEntity chest) {
            // The offering is placed once. Subsequent refills use the labyrinth's usual supply rules.
            chest.setItem(13, new ItemStack(ModItems.ALL.get(kind.offering).get()));
            RefillingChestBlockEntity.serverTick(level, prize, chest.getBlockState(), chest);
        }
        // Open the single throat last. The original maze generator has just placed these four blocks.
        level.setBlock(door, stone.defaultBlockState(), FLAGS);
        level.setBlock(door.above(), Blocks.AIR.defaultBlockState(), FLAGS);
        level.setBlock(door.above(2), Blocks.AIR.defaultBlockState(), FLAGS);
        level.setBlock(door.above(3), Blocks.AIR.defaultBlockState(), FLAGS);
    }

    private void chapel() {
        // Broken pointed vaults, side chapels and a backlit rose above the offering.
        for (int d : new int[]{3, 7, 11}) {
            for (int side = -2; side <= 2; side++) {
                if (d == 7 && side < 1) continue;
                int y = 7 - Math.abs(side);
                put(d, side, y, Blocks.DEEPSLATE_TILES);
                if (side != 0) put(d, side, y - 1, Blocks.CRACKED_DEEPSLATE_BRICKS);
            }
        }
        for (int sign : new int[]{-1, 1}) {
            for (int d : new int[]{5, 10}) lamp(d, 3 * sign, 3);
        }
        for (int a = -2; a <= 2; a++) for (int y = 3; y <= 7; y++) {
            int r = Math.abs(a) + Math.abs(y - 5);
            if (r > 3) continue;
            Block glass = r == 0 ? Blocks.PEARLESCENT_FROGLIGHT : r == 3 ? Blocks.CHISELED_DEEPSLATE
                : r == 1 ? Blocks.STAINED_GLASS.cyan() : Blocks.STAINED_GLASS.purple();
            put(13, a, y, glass);
        }
    }

    private void reliquary() {
        // Two aisles wrap around a sealed plinth, beneath concentric bands of crystal.
        for (int d = 3; d <= 13; d++) for (int a = -4; a <= 4; a++) {
            if (!walk(d, a)) continue;
            int ring = Math.abs(d - 8) + Math.abs(a);
            if (ring == 6) put(d, a, 6, Blocks.SMOOTH_BASALT);
            if (ring == 4) put(d, a, 5, Blocks.AMETHYST_BLOCK);
            if (ring == 2) put(d, a, 4, Blocks.PEARLESCENT_FROGLIGHT);
        }
        for (int sign : new int[]{-1, 1}) {
            for (int d : new int[]{6, 10}) {
                put(d, 2 * sign, 4, Blocks.CALCITE);
                put(d, 2 * sign, 3, Blocks.AMETHYST_CLUSTER.defaultBlockState()
                    .setValue(BlockStateProperties.FACING, Direction.DOWN));
            }
        }
        lamp(12, 0, 4);
    }

    private void prison() {
        // The deck hangs over the void. Paired open cages occupy the landings beside the crossing.
        for (int d : new int[]{5, 11}) for (int sign : new int[]{-1, 1}) {
            int side = 3 * sign;
            for (int v = -1; v <= 1; v++) for (int u = -1; u <= 1; u++) {
                put(d + v, side + u, 5, Blocks.POLISHED_BLACKSTONE_BRICKS);
                if (Math.abs(v) + Math.abs(u) == 2) {
                    for (int y = 3; y <= 4; y++) put(d + v, side + u, y, Blocks.IRON_BARS);
                    for (int y = 6; y < ROOF; y++) put(d + v, side + u, y, Blocks.IRON_CHAIN);
                    for (int y = -4; y <= -2; y++) put(d + v, side + u, y, Blocks.IRON_CHAIN);
                }
            }
            put(d, side, 4, Blocks.SOUL_LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
        }
        lamp(8, 0, 5);
    }

    private void lamp(int d, int side, int y) {
        for (int h = y + 1; h < ROOF; h++) put(d, side, h, Blocks.IRON_CHAIN);
        put(d, side, y, Blocks.SOUL_LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
    }

    private void put(int d, int side, int y, Block block) {
        put(d, side, y, block.defaultBlockState());
    }

    private void put(int d, int side, int y, BlockState state) {
        level.setBlock(at(d, side, y), state, FLAGS);
    }
}
