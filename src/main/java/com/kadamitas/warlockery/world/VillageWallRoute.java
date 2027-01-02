package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.world.VillageWallSurvey.Ground;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jspecify.annotations.Nullable;

/** Find a closed, four-connected course through the clear terrain surrounding a village. */
final class VillageWallRoute {
    static final int PREFERRED = 10;
    private static final int MIN = 5;
    private static final int MAX = SettlementFortificationRules.SURVEY_MARGIN;
    record Post(BlockPos column, Direction face, boolean corner, Ground ground, int cost) {}
    private record Path(Post post, int cost, @Nullable Path previous) {}

    private final VillageWallSurvey terrain;
    private final List<Side> sides;

    VillageWallRoute(VillageWallSurvey terrain, int x0, int z0, int x1, int z1) {
        this.terrain = terrain;
        sides = List.of(new Side(x0, z0, Direction.NORTH, x1 - x0),
            new Side(x1, z0, Direction.EAST, z1 - z0),
            new Side(x1, z1, Direction.SOUTH, x1 - x0),
            new Side(x0, z1, Direction.WEST, z1 - z0));
    }

    List<Post> trace() {
        // A corner lies on the diagonal shared by the adjacent sides. A route is usable only
        // when the fourth side returns to the very same starting column.
        for (int distance = 0; distance <= MAX - MIN; distance++) {
            int offset = PREFERRED + (distance % 2 == 0 ? distance / 2 : -(distance + 1) / 2);
            if (offset < MIN || offset > MAX) continue;
            Post first = sides.getFirst().start(offset);
            if (first == null) continue;
            Path[] corners = new Path[MAX + 1];
            corners[offset] = new Path(first, 0, null);
            for (Side side : sides) corners = side.cross(corners);
            if (corners[offset] == null) continue;
            List<Post> ring = new ArrayList<>();
            // The final node duplicates the first. Use the outgoing face at each corner.
            for (Path link = corners[offset].previous(); link != null; link = link.previous()) {
                ring.add(link.post());
            }
            Collections.reverse(ring);
            return ring;
        }
        return List.of();
    }

    private final class Side {
        private final int length;
        private final Post[][] rows;

        Side(int x, int z, Direction face, int length) {
            this.length = length;
            rows = new Post[length + MAX * 2 + 1][MAX + 1];
            BlockPos origin = new BlockPos(x, 0, z);
            for (int along = -MAX; along <= length + MAX; along++) {
                final BlockPos base = origin.relative(face.getClockWise(), along);
                for (int offset = MIN; offset <= MAX; offset++) {
                    // Keeping each face inside its own quadrant prevents intersecting doglegs.
                    if (along < -offset || along > length + offset) continue;
                    BlockPos p = base.relative(face, offset);
                    boolean corner = along == -offset || along == length + offset;
                    Direction outward = along == length + offset ? face.getClockWise() : face;
                    rows[along + MAX][offset] = sample(p, outward, corner, offset);
                }
            }
        }

        private @Nullable Post start(int offset) {
            return rows[MAX - offset][offset];
        }

        // Advance one column at a time. Two sweeps across the permitted offsets allow a
        // detour in either direction. Each step pays for its own foundation and grade.
        Path[] cross(Path[] entries) {
            Path[] ends = new Path[MAX + 1];
            Path[] previous = new Path[MAX + 1];
            for (int along = -MAX; along <= length + MAX; along++) {
                final Post[] row = rows[along + MAX];
                final Path[] current = new Path[MAX + 1];
                for (int d = MIN; d <= MAX; d++) {
                    if (row[d] == null) continue;
                    if (along == -d) current[d] = entries[d];
                    else if (along == length + d) ends[d] = advance(null, previous[d], row[d], 0);
                    else current[d] = advance(null, previous[d], row[d], 0);
                }
                // A lateral step must not double back through a shared corner.
                for (int d = MIN + 1; d <= MAX; d++) {
                    current[d] = lateral(current[d], current[d - 1], row[d]);
                }
                for (int d = MAX - 1; d >= MIN; d--) {
                    current[d] = lateral(current[d], current[d + 1], row[d]);
                }
                previous = current;
            }
            return ends;
        }
    }

    private static @Nullable Path lateral(@Nullable Path existing, @Nullable Path from, @Nullable Post to) {
        if (to == null || to.corner() || from == null || from.post().corner()) return existing;
        return advance(existing, from, to, 24);
    }

    private static @Nullable Path advance(@Nullable Path existing, @Nullable Path from, Post to, int turn) {
        if (from == null) return existing;
        int rise = Math.abs(to.ground().y() - from.post().ground().y());
        int cost = from.cost() + to.cost() + turn + 4 * rise + 8 * Math.max(0, rise - 2);
        return existing == null || cost < existing.cost() ? new Path(to, cost, from) : existing;
    }

    private @Nullable Post sample(BlockPos p, Direction face, boolean corner, int offset) {
        Ground outer = terrain.at(p).orElse(null);
        if (outer == null || !outer.accepts(outer.y() + 8)) return null;
        int cost = 9 + Math.abs(PREFERRED - offset) * 2 + (outer.wet() ? 6 + outer.y() - outer.foot() : 0);
        for (int depth = 1; depth < 4; depth++) {
            Ground g = terrain.at(p.relative(face.getOpposite(), depth)).orElse(null);
            if (g == null || !g.accepts(g.y() + 8)) cost += 32;
            else cost += Math.max(0, Math.abs(outer.y() - g.y()) - 1) * 2;
        }
        return new Post(p, face, corner, outer, cost);
    }
}
