package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.world.SettlementFortificationData.Layout;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/** One pass over the four-block-thick rectangular walls saved before terrain-following foundations. */
final class VillageWallRepair {
    private static final int WIDTH = 4;
    private static final int OLD_DEPTH = 12;
    private static final int MAX_FOUNDATION = 64;
    private final ServerLevel level;
    private final VillageStyle style;
    private final Layout layout;
    private final List<BlockPos> patrol;
    private final Set<BlockPos> gates = new HashSet<>();

    private VillageWallRepair(ServerLevel level, BlockPos center, Layout layout, List<BlockPos> patrol) {
        this.patrol = patrol;
        this.level = level;
        this.style = VillageStyle.at(level, center);
        this.layout = layout;
        for (BlockPos gate : layout.gates()) gates.add(gate.atY(0));
    }

    static boolean repair(ServerLevel level, BlockPos center, Layout layout) {
        if (layout.kind() != VillageAssaultRules.SettlementKind.HUMAN
            || !center.equals(layout.center()) || layout.gates().isEmpty()) return true;
        // Gates lie on the outside edge. Patrol feet (including all sentries) were two blocks in.
        var patrol = new ArrayList<>(layout.patrol());
        patrol.addAll(layout.sentries());
        var outline = new ArrayList<>(layout.gates());
        outline.add(center);
        for (BlockPos p : patrol) {
            outline.add(p.offset(-2, 0, -2));
            outline.add(p.offset(2, 0, 2));
        }
        var bounds = BoundingBox.encapsulatingPositions(outline).orElseThrow();
        int west = bounds.minX(), east = bounds.maxX(), north = bounds.minZ(), south = bounds.maxZ();
        int radius = layout.radius();
        if (radius > SettlementFortificationRules.MAX_DISTRICT_REACH || west < center.getX() - radius || east > center.getX() + radius
            || north < center.getZ() - radius || south > center.getZ() + radius
            || east - west < 12 || south - north < 12) return true;
        if (!VillageWallSurvey.loaded(level, west - 1, north - 1, east + 1, south + 1)) return false;
        var repair = new VillageWallRepair(level, center, layout, patrol);
        repair.edge(new BlockPos(west, 0, north), Direction.NORTH, east - west);
        repair.edge(new BlockPos(east, 0, north), Direction.EAST, south - north);
        repair.edge(new BlockPos(east, 0, south), Direction.SOUTH, east - west);
        repair.edge(new BlockPos(west, 0, south), Direction.WEST, south - north);
        repair.joinCorner(new BlockPos(west, 0, north), Direction.NORTH);
        repair.joinCorner(new BlockPos(east, 0, north), Direction.EAST);
        repair.joinCorner(new BlockPos(east, 0, south), Direction.SOUTH);
        repair.joinCorner(new BlockPos(west, 0, south), Direction.WEST);
        return true;
    }

    private boolean anchored(BlockPos origin, Direction face) {
        for (BlockPos gate : layout.gates()) {
            if (!aligned(origin, gate, face)) continue;
            BlockState state = level.getBlockState(gate);
            if (state.is(style.gate().getBlock()) && state.getValue(FenceGateBlock.FACING) == face) return true;
        }
        for (BlockPos feet : patrol) {
            BlockPos outer = feet.below().relative(face, 2);
            if (aligned(origin, outer, face) && matches(outer, true) && matches(feet.below(), false)) return true;
        }
        return false;
    }

    private static boolean aligned(BlockPos a, BlockPos b, Direction face) {
        return face.getAxis() == Direction.Axis.X ? a.getX() == b.getX() : a.getZ() == b.getZ();
    }

    private void edge(BlockPos origin, Direction face, int length) {
        Direction along = face.getClockWise();
        Direction inward = face.getOpposite();
        boolean confirmed = anchored(origin, face);
        corner(origin, along, inward, confirmed);
        if (!confirmed) return;
        for (int depth = 0; depth < WIDTH; depth++) {
            BlockPos previous = null;
            int last = 0;
            // Each end of a corner also belongs to a straight run. Include its surviving
            // courses as anchors so a gap at the seam can be closed from both sides.
            for (int i = 1; i < length; i++) {
                BlockPos edge = origin.relative(along, i);
                if (gates.contains(edge)) {
                    previous = null;
                    continue;
                }
                BlockPos column = edge.relative(inward, depth);
                int top = surface(column);
                for (int y = Math.min(layout.deckY(), top); y >= top - 4; y--) {
                    BlockPos deck = column.atY(y);
                    if (!matches(deck, depth == 0)) continue;
                    support(deck);
                    int distance = i - last;
                    if (previous != null && distance > 1
                        && Math.abs(y - previous.getY()) <= distance) {
                        bridge(previous, along, distance, y, depth);
                    }
                    previous = deck;
                    last = i;
                    break;
                }
            }
        }
    }

    private int surface(BlockPos p) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ()) - 1;
    }

    private boolean matches(BlockPos p, boolean outer) {
        if (level.getBlockState(p) != (outer ? style.trim() : style.planks())
            || level.getBlockState(p.below()) != style.trim()) return false;
        BlockState core = level.getBlockState(p.below(2));
        if (core != style.trim() && core != style.wall()) return false;
        if (!outer) return true;
        BlockState cap = level.getBlockState(p.above());
        return cap == style.wall() || cap == style.slab();
    }

    private void corner(BlockPos origin, Direction along, Direction inward, boolean confirmed) {
        BlockPos shaft = origin.relative(along).relative(inward);
        // The ladder reaches a gallery five above the walk. Its roof peak is eight higher.
        int peak = surface(shaft);
        int deckY = peak;
        for (int y = peak; y >= peak - 1; y--) {
            if (level.getBlockState(shaft.atY(y)) != style.roof()
                || !level.getBlockState(shaft.atY(y - 8)).is(Blocks.LADDER)
                || !level.getBlockState(shaft.atY(y - 12)).is(Blocks.LADDER)) continue;
            deckY = y - 13;
            for (int i = -2; i <= 2; i += 4) {
                for (int j = -2; j <= 2; j += 4) {
                    BlockPos post = shaft.atY(deckY).relative(along, i).relative(inward, j);
                    if (level.getBlockState(post) == style.trim() && level.getBlockState(post.above()) == style.log()
                        && level.getBlockState(post.above(5)) == style.trim()) support(post);
                }
            }
            break;
        }
        if (deckY == peak && (!confirmed || !matches(shaft.atY(deckY), false)
            || !matches(origin.atY(deckY), true))) return;
        for (int i = 0; i < WIDTH; i++) {
            for (int j = 0; j < WIDTH; j++) {
                BlockPos deck = origin.atY(deckY).relative(along, i).relative(inward, j);
                if (matches(deck, i == 0 || j == 0)) support(deck);
            }
        }
    }

    // Where the outside turn itself failed, look for surviving parapets on both arms.
    // Keep clear of tower masonry, stairs and gates. Never infer a turn from one arm alone.
    private void joinCorner(BlockPos corner, Direction face) {
        if (!anchored(corner, face) || !anchored(corner, face.getCounterClockWise())) return;
        Direction a = face.getOpposite(), b = face.getClockWise();
        BlockPos left = endPost(corner, a), right = endPost(corner, b);
        if (left == null || right == null) return;
        int turn = corner.distManhattan(left.atY(0));
        int size = turn + corner.distManhattan(right.atY(0));
        if (Math.abs(left.getY() - right.getY()) > size) return;
        Map<BlockPos, BlockState> plan = new LinkedHashMap<>();
        for (int i = 1; i < size; i++) {
            int y = left.getY() + Math.round((right.getY() - left.getY()) * i / (float) size);
            BlockPos deck = (i < turn ? corner.relative(a, turn - i) : corner.relative(b, i - turn)).atY(y);
            if (!clearCrossing(deck, i < turn ? b : a) || !missingCourse(deck, plan)) return;
            plan.put(deck.below(), style.trim());
            plan.put(deck, style.trim());
            plan.put(deck.above(), i == turn || i % 2 == 0 ? style.wall() : style.slab());
        }
        place(plan);
    }

    private @Nullable BlockPos endPost(BlockPos corner, Direction along) {
        for (int step = 0; step <= WIDTH * 3; step++) {
            BlockPos column = corner.relative(along, step);
            if (gates.contains(column)) return null;
            int top = surface(column);
            for (int y = Math.min(top, layout.deckY()); y >= top - 4; y--) {
                if (matches(column.atY(y), true)) return step == 0 ? null : column.atY(y);
            }
        }
        return null;
    }

    private void support(BlockPos deck) {
        // An intact bottom trim course distinguishes a suspended footing from a door or tunnel.
        BlockPos foot = deck;
        for (int i = 0; i < OLD_DEPTH; i++) {
            BlockState below = level.getBlockState(foot.below());
            if (below != style.trim() && below != style.wall()) break;
            foot = foot.below();
        }
        if (deck.getY() - foot.getY() < 5 || level.getBlockState(foot) != style.trim()) return;
        BlockState below = level.getBlockState(foot.below());
        if (!below.isAir() && !below.is(Blocks.WATER)) return;
        Map<BlockPos, BlockState> plan = new LinkedHashMap<>();
        if (foundation(foot.below(), plan)) place(plan);
    }

    /**
     * Reconstruct one continuous strip between two original courses. There is no fixed
     * width cutoff. Every missing column must explain why the old survey skipped it.
     * Check the whole span before placing so a building halfway along cannot be boxed in.
     */
    private void bridge(BlockPos from, Direction along, int distance, int endY, int depth) {
        Direction inward = along.getClockWise();
        int[] heights = new int[distance + 1];
        heights[0] = from.getY();
        heights[distance] = endY;
        int last = 0;
        for (int i = 1; i <= distance; i++) {
            BlockPos edge = from.relative(along, i).relative(inward, -depth).atY(0);
            int y = i == distance ? endY : Integer.MIN_VALUE;
            // An adjacent surviving walk is a better height reference than a straight line
            // across a ravine. A conflicting or unwalkable pair of anchors rules out repair.
            for (int d = 0; d < WIDTH; d++) {
                if (d == depth) continue;
                BlockPos column = edge.relative(inward, d);
                int top = surface(column);
                for (int h = Math.min(top, layout.deckY()); h >= top - 4; h--) {
                    if (!matches(column.atY(h), d == 0)) continue;
                    if (y != Integer.MIN_VALUE && y != h) return;
                    y = h;
                    break;
                }
            }
            if (y == Integer.MIN_VALUE) continue;
            if (Math.abs(y - heights[last]) > i - last) return;
            for (int j = last + 1; j <= i; j++) {
                heights[j] = heights[last] + Math.round((y - heights[last]) * (j - last) / (float) (i - last));
            }
            last = i;
        }

        boolean outer = depth == 0;
        Map<BlockPos, BlockState> plan = new LinkedHashMap<>();
        for (int step = 1; step < distance; step++) {
            BlockPos deck = from.relative(along, step).atY(heights[step]);
            BlockPos edge = deck.relative(inward, -depth);
            if (!clearCrossing(edge, inward) || !missingCourse(deck, plan)) return;
            plan.put(deck.below(), style.trim());
            plan.put(deck, outer ? style.trim() : style.planks());
            if (outer) plan.put(deck.above(), step % 2 == 0 ? style.wall() : style.slab());
        }
        place(plan);
    }

    private boolean clearCrossing(BlockPos edge, Direction inward) {
        if (gates.contains(edge.atY(0))) return false;
        // Inspect the other three strips and a buffer on either side, including underneath
        // a roof. Protect occupied buildings, roads, rail lines and unregistered entrances.
        for (int d = -1; d <= WIDTH; d++) {
            BlockPos deck = edge.relative(inward, d);
            if (d >= 0 && d <= WIDTH && (matches(deck, d == 0) || d > 0 && matches(deck, true))) continue;
            if (d == WIDTH && stairLanding(deck, inward.getOpposite())) continue;
            boolean canopy = false;
            int top = Math.max(level.getHeight(Heightmap.Types.WORLD_SURFACE, deck.getX(), deck.getZ()) - 1,
                deck.getY() + 3);
            if (top > deck.getY() + 16 || top > level.getMaxY()) return false;
            for (int y = top; y >= Math.max(level.getMinY(), deck.getY() - MAX_FOUNDATION); y--) {
                BlockPos p = deck.atY(y);
                BlockState state = level.getBlockState(p);
                if (state.isAir() || VillageWallSurvey.water(state)) continue;
                if (vegetation(state)) {
                    canopy |= state.is(BlockTags.LEAVES);
                    continue;
                }
                // An intact tree just outside the belt can overhang it. Never remove its trunk.
                if (canopy && state.is(BlockTags.LOGS)) continue;
                if (!natural(state) || state.is(Blocks.GRAVEL) && !level.getBlockState(p.above()).is(Blocks.WATER)
                    || SettlementFortificationRuntime.isProtectedBlock(level, p)) return false;
                break;
            }
        }
        return true;
    }

    // The old builder joined two outward-facing stairs to the inner edge of the walk.
    // Only recognize a pair flush with intact decking, and never write to the stairs.
    private boolean stairLanding(BlockPos landing, Direction outward) {
        if (layout.stairs() == 0) return false;
        BlockState step = style.stairs().setValue(StairBlock.FACING, outward);
        if (level.getBlockState(landing) != step || !matches(landing.relative(outward), false)) return false;
        for (Direction side : List.of(outward.getClockWise(), outward.getCounterClockWise())) {
            BlockPos other = landing.relative(side);
            if (level.getBlockState(other) == step && matches(other.relative(outward), false)) return true;
        }
        return false;
    }

    private boolean missingCourse(BlockPos deck, Map<BlockPos, BlockState> plan) {
        if (surface(deck) > deck.getY() + 3 || deck.getY() + 3 > level.getMaxY()) return false;
        BlockPos top = deck.above(3);
        BlockPos p = top;
        boolean rejectedPlant = false;
        while (p.getY() > level.getMinY() && deck.getY() - p.getY() < MAX_FOUNDATION) {
            BlockState state = level.getBlockState(p);
            if (!state.isAir() && !VillageWallSurvey.water(state) && !vegetation(state)) break;
            if (state.is(Blocks.LEAF_LITTER) || state.is(Blocks.WILDFLOWERS)
                || state.is(Blocks.PINK_PETALS) || state.is(BlockTags.LEAVES)) rejectedPlant = true;
            if (!MagicBlockProtection.mayReplace(level, p, null)
                || SettlementFortificationRuntime.isProtectedBlock(level, p)) return false;
            if (p.getY() < deck.getY()) plan.put(p, style.wall());
            else if (!state.isAir()) plan.put(p, Blocks.AIR.defaultBlockState());
            p = p.below();
        }
        int height = deck.getY() - p.getY() - 1;
        if (height < 4 || height > MAX_FOUNDATION || !rejectedPlant && height <= OLD_DEPTH) return false;
        BlockState base = level.getBlockState(p);
        if (!natural(base) || !base.isFaceSturdy(level, p, Direction.UP)
            || SettlementFortificationRuntime.isProtectedBlock(level, p)) return false;
        // A ravine lip may consist of just grass and a layer of dirt. Leave those blocks
        // intact and preflight a pier down to the bed in the same plan as the wall.
        BlockPos below = p.below();
        BlockState lower = level.getBlockState(below);
        if (soil(base) && soil(lower)) {
            below = below.below();
            lower = level.getBlockState(below);
        }
        if (lower.isAir() || lower.is(Blocks.WATER)) {
            if (!foundation(below, plan)) return false;
        } else if (!lower.isFaceSturdy(level, below, Direction.UP)) return false;
        if (!level.getEntities((Entity) null, AABB.encapsulatingFullBlocks(p.above(), top), Entity::isAlive).isEmpty()) {
            return false;
        }
        plan.put(p.above(), style.trim());
        return true;
    }

    private static boolean vegetation(BlockState state) {
        if (state.is(BlockTags.LEAVES)) {
            return state.hasProperty(LeavesBlock.PERSISTENT) && !state.getValue(LeavesBlock.PERSISTENT);
        }
        return state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS) || state.is(Blocks.FERN)
            || state.is(Blocks.LARGE_FERN) || state.is(Blocks.SNOW) || state.is(Blocks.DEAD_BUSH)
            || state.is(BlockTags.SMALL_FLOWERS)
            || state.is(Blocks.LEAF_LITTER) || state.is(Blocks.WILDFLOWERS) || state.is(Blocks.PINK_PETALS);
    }

    private boolean foundation(BlockPos top, Map<BlockPos, BlockState> plan) {
        BlockPos p = top;
        while (p.getY() >= level.getMinY() && top.getY() - p.getY() <= MAX_FOUNDATION) {
            BlockState state = level.getBlockState(p);
            if (!state.isAir() && !state.is(Blocks.WATER)) {
                if (p.equals(top) || !natural(state) || !state.isFaceSturdy(level, p, Direction.UP)
                    || state.is(Blocks.GRAVEL) && !level.getBlockState(p.above()).is(Blocks.WATER)
                    || SettlementFortificationRuntime.isProtectedBlock(level, p)) return false;
                AABB area = AABB.encapsulatingFullBlocks(p.above(), top);
                if (!level.getEntities((Entity) null, area, Entity::isAlive).isEmpty()) return false;
                plan.put(p.above(), style.trim());
                return true;
            }
            if (!MagicBlockProtection.mayReplace(level, p, null)
                || SettlementFortificationRuntime.isProtectedBlock(level, p)) return false;
            plan.put(p, style.wall());
            p = p.below();
        }
        return false;
    }

    private static boolean soil(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.COARSE_DIRT)
            || state.is(Blocks.ROOTED_DIRT) || state.is(Blocks.PODZOL) || state.is(Blocks.MYCELIUM);
    }

    private static boolean natural(BlockState state) {
        return !state.is(Blocks.DIRT_PATH) && !state.is(Blocks.FARMLAND) && (state.is(BlockTags.DIRT)
            || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.PODZOL) || state.is(Blocks.MYCELIUM)
            || state.is(Blocks.ICE) || state.is(Blocks.PACKED_ICE) || state.is(Blocks.SNOW_BLOCK)
            || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.SAND)
            || state.is(Blocks.SANDSTONE) || state.is(Blocks.RED_SANDSTONE) || state.is(Blocks.GRAVEL)
            || state.is(Blocks.CLAY) || state.is(Blocks.TERRACOTTA) || state.is(BlockTags.BADLANDS_TERRACOTTA));
    }

    private void place(Map<BlockPos, BlockState> plan) {
        plan.forEach((p, state) -> level.setBlock(p, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
    }
}
