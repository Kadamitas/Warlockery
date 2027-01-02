package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.world.VillageWallSurvey.Ground;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;

/** One waterfront per new district. Survey the river before placing even the first pier. */
final class VillageRiverPort {
    private static final int SEARCH = 44;
    private static final int MAX_PLANS = 6;
    private static final int MAX_SPAN = 38;
    private static final int MIN_SPAN = 11;
    private static final int DRY = Integer.MIN_VALUE;

    /** Origin is the first water block. Local Z crosses the river, X follows the bank. */
    record Channel(BlockPos origin, Direction across, int span) {
        BlockPos at(int x, int y, int z) {
            return origin.atY(y).relative(across, z).relative(across.getCounterClockWise(), x);
        }

        int water() { return origin.getY(); }
        int end(boolean far, int inland) { return far ? span - 1 + inland : -inland; }
    }

    record Site(Channel river, int deck, int first, int last, boolean violet) {
        int pavement(int z) {
            return deck + Math.min(0, Math.min(z + 3, river.span() + 2 - z));
        }
    }

    private final ServerLevel level;
    private final Map<Long, Integer> heights = new HashMap<>();
    private record Approach(BlockPos gate, Direction face, int score) {}
    private final Map<Channel, Approach> candidates = new HashMap<>();

    private VillageRiverPort(ServerLevel level) { this.level = level; }

    static Optional<Site> place(ServerLevel level, BlockPos center, List<BlockPos> gates, List<BoundingBox> roads) {
        if (gates.isEmpty()) return Optional.empty();
        var survey = new VillageRiverPort(level);
        // VillageRamparts records the three adjacent gate blocks in walking order.
        for (int n = 1; n < gates.size(); n += 3) survey.near(gates.get(n));
        if (survey.candidates.isEmpty()) return Optional.empty();
        var choices = new ArrayList<>(survey.candidates.keySet());
        choices.sort(Comparator.comparingInt((Channel c) -> survey.candidates.get(c).score())
            .thenComparingLong(c -> c.origin().asLong()).thenComparing(Channel::across));
        // Include the outermost cottage eaves, not the entire district search radius.
        var xs = new IntSummaryStatistics();
        var zs = new IntSummaryStatistics();
        for (Channel channel : choices) {
            for (BlockPos edge : List.of(channel.origin(), channel.origin().relative(channel.across(), channel.span()))) {
                xs.accept(edge.getX());
                zs.accept(edge.getZ());
            }
        }
        int margin = 30;
        var ground = new VillageWallSurvey(level, xs.getMin() - margin, zs.getMin() - margin,
            xs.getMax() + margin, zs.getMax() + margin, roads);
        boolean violet = new java.util.Random(level.getSeed() ^ net.minecraft.util.Mth.getSeed(center)).nextBoolean();
        int attempts = 0;
        for (Channel channel : choices) {
            var site = survey.fit(channel, ground, violet);
            if (site == null) continue;
            Set<BlockPos> path = survey.route(site, ground, survey.candidates.get(channel));
            if (!path.isEmpty() && new RiverBridge(level, ground, site).build(path)) {
                markTrail(level, ground, path);
                return Optional.of(site);
            }
            if (++attempts >= MAX_PLANS) break;
        }
        return Optional.empty();
    }

    private void near(BlockPos gate) {
        var state = level.getBlockState(gate);
        if (!(state.getBlock() instanceof FenceGateBlock)) return;
        var face = state.getValue(FenceGateBlock.FACING);
        // Probe a coarse grid on each side of the wall. Follow water only, never request a chunk.
        for (int side = -SEARCH; side <= SEARCH; side += 4) {
            for (int out = -SEARCH; out <= SEARCH; out += 4) {
                BlockPos p = gate.relative(face.getClockWise(), side).relative(face, out);
                int y = surface(p);
                if (y == DRY) continue;
                for (Direction d : List.of(Direction.EAST, Direction.SOUTH)) {
                    sample(gate, face, p, y, d);
                    BlockPos adjacent = p.relative(d.getClockWise(), 2);
                    if (surface(adjacent) == y) sample(gate, face, adjacent, y, d);
                }
            }
        }
    }

    private void sample(BlockPos gate, Direction face, BlockPos p, int y, Direction d) {
        int start = 0, end = 0;
        while (start > -MAX_SPAN && surface(p.relative(d, start - 1)) == y) start--;
        while (end - start < MAX_SPAN && surface(p.relative(d, end + 1)) == y) end++;
        int span = end - start + 1;
        if (span < MIN_SPAN || span > MAX_SPAN) return;
        Channel c = new Channel(p.atY(y).relative(d, start), d, span);
        int distance = Math.min(gate.distManhattan(c.at(0, y, -13)),
            gate.distManhattan(c.at(0, y, span + 12)));
        if (distance > 52) return;
        int score = 3 * distance + Math.abs(span - 25) + (d.getAxis() == face.getAxis() ? 0 : 12);
        candidates.merge(c, new Approach(gate, face, score), (a, b) -> a.score() <= b.score() ? a : b);
    }

    private int surface(BlockPos p) {
        return heights.computeIfAbsent(p.atY(0).asLong(), key -> {
            if (!level.getWorldBorder().isWithinBounds(p)) return DRY;
            var chunk = level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4);
            if (chunk == null) return DRY;
            int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ());
            if (y < level.getMinY() || y + 40 > level.getMaxY()) return DRY;
            var top = chunk.getBlockState(p.atY(y));
            return VillageWallSurvey.water(top) && top.getFluidState().isSource() ? y : DRY;
        });
    }

    @Nullable
    private Site fit(Channel c, VillageWallSurvey terrain, boolean violet) {
        // Five clear lanes under the arch. On a bend, either end may narrow to three.
        int mid = c.span() / 2;
        for (int x = -7; x <= 7; x++) {
            int open = 0, widest = 0;
            for (int z = mid - 2; z <= mid + 2; z++) {
                open = surface(c.at(x, 0, z)) == c.water() ? open + 1 : 0;
                widest = Math.max(open, widest);
            }
            if (widest < (Math.abs(x) <= 4 ? 5 : 3)) return null;
        }
        int minDeck = c.water() + 9;
        for (boolean far : List.of(false, true)) {
            for (int d = 1; d <= 9; d++) {
                for (int x = -2; x <= 2; x++) {
                    Ground g = terrain.at(c.at(x, 0, c.end(far, d))).orElse(null);
                    if (g == null || g.road() || d >= 4 && g.wet()) return null;
                    minDeck = Math.max(minDeck, g.y() + Math.max(0, d - 3));
                }
            }
        }
        if (minDeck > c.water() + 15) return null;
        int desired = Math.max(minDeck, c.water() + Math.min(c.span() / 2, 14));
        for (int deck = desired; deck >= minDeck; deck--) {
            int a = landing(c, terrain, deck, false);
            if (a < 0) continue;
            int b = landing(c, terrain, deck, true);
            if (b >= 0) return new Site(c, deck, c.end(false, a), c.end(true, b), violet);
        }
        return null;
    }

    /** Each straight flight stops where all three lanes can step onto dry, uncovered ground. */
    private int landing(Channel c, VillageWallSurvey terrain, int deck, boolean far) {
        for (int d = 9; d <= 18; d++) {
            int step = deck - (d - 3);
            boolean reaches = true;
            for (int x = -2; x <= 2; x++) {
                var g = terrain.at(c.at(x, 0, c.end(far, d))).orElse(null);
                if (g == null || g.road() || g.wet() || g.y() > step || !g.accepts(step + 3)) return -1;
                if (Math.abs(x) == 2) continue;
                var toe = c.at(x, 0, c.end(far, d + 1));
                var next = terrain.at(toe).orElse(null);
                if (next == null || !passable(toe, next) || next.y() < step || next.y() > step + 1) reaches = false;
            }
            if (reaches) return d;
        }
        return -1;
    }

    // The heightmap ignores leaves. Unlike the deck, the approach keeps its existing vegetation.
    private boolean passable(BlockPos column, Ground ground) {
        if (ground.wet()) return false;
        for (int h = 0; h < 3; h++) {
            BlockPos p = column.atY(ground.y() + h);
            if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()) return false;
        }
        return true;
    }

    private record Step(BlockPos p, int length, int cost, @Nullable Step previous) {}

    /** Stay on this bank. Do not route the approach through the tower or the stairs themselves. */
    private Set<BlockPos> route(Site site, VillageWallSurvey terrain, Approach entry) {
        Channel c = site.river();
        BlockPos outside = entry.gate().relative(entry.face()).atY(0);
        BlockPos inside = entry.gate().relative(entry.face(), -4).atY(0);
        var open = new PriorityQueue<>(Comparator.comparingInt(Step::cost).thenComparingInt(Step::length)
            .thenComparingLong(step -> step.p().asLong()));
        var visited = new HashSet<BlockPos>();
        for (int z : new int[]{site.first() - 1, site.last() + 1}) {
            var p = c.at(0, 0, z);
            open.add(new Step(p, 0, 0, null));
        }
        while (!open.isEmpty() && visited.size() < 512) {
            Step step = open.remove();
            if (!visited.add(step.p())) continue;
            if (step.p().equals(inside) || step.p().equals(outside)) {
                var route = new HashSet<BlockPos>();
                for (Step at = step; at != null; at = at.previous()) route.add(at.p());
                return route;
            }
            if (step.length() >= 64) continue;
            int y = terrain.at(step.p()).orElseThrow().y();
            for (Direction face : Direction.Plane.HORIZONTAL) {
                BlockPos p = step.p().relative(face);
                if (visited.contains(p)) continue;
                int z = c.across().getAxis() == Direction.Axis.X ? p.getX() - c.origin().getX() : p.getZ() - c.origin().getZ();
                int x = c.across().getAxis() == Direction.Axis.X ? p.getZ() - c.origin().getZ() : p.getX() - c.origin().getX();
                if (z >= site.first() && z <= site.last() && Math.abs(x) <= 2) continue;
                if (Math.abs(x) <= 6 && (Math.abs(z + 3) <= 6 || Math.abs(z - c.span() - 2) <= 6)) continue;
                Ground g = terrain.at(p).orElse(null);
                if (g == null || Math.abs(g.y() - y) > 1 || !passable(p, g)) continue;
                int distance = Math.min(p.distManhattan(outside), p.distManhattan(inside));
                open.add(new Step(p, step.length() + 1, step.length() + 1 + distance, step));
            }
        }
        return Set.of();
    }

    private static void markTrail(ServerLevel level, VillageWallSurvey terrain, Set<BlockPos> path) {
        for (BlockPos column : path) {
            BlockPos feet = column.atY(terrain.at(column).orElseThrow().y());
            BlockPos soil = feet.below();
            if (level.getBlockState(soil).is(Blocks.GRASS_BLOCK)
                && level.getBlockState(feet).isAir()
                && RiverWorks.naturalBase(level, soil)
                && !SettlementFortificationRuntime.isProtectedBlock(level, soil)) {
                level.setBlock(soil, Blocks.DIRT_PATH.defaultBlockState(),
                    Block.UPDATE_CLIENTS);
            }
        }
    }
}
