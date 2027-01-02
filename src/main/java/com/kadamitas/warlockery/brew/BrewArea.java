package com.kadamitas.warlockery.brew;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;

public final class BrewArea {
    private BrewArea() {
    }

    public static Stream<BlockPos> sphere(final BlockPos center, final int radius) {
        final int safeRadius = Math.clamp(radius, 0, 12);
        final long radiusSquared = (long) safeRadius * safeRadius;
        return BlockPos.betweenClosedStream(
            center.offset(-safeRadius, -safeRadius, -safeRadius),
            center.offset(safeRadius, safeRadius, safeRadius)
        ).filter(pos -> pos.distSqr(center) <= radiusSquared).map(BlockPos::immutable);
    }

    /** Block spells use a strict interior. Felling and pruning use the inclusive sphere above. */
    static Stream<BlockPos> innerSphere(final BlockPos center, final int radius) {
        if (radius <= 1) {
            return Stream.of(center);
        }
        return sphere(center, radius).filter(pos -> pos.distSqr(center) < (long) radius * radius - 1);
    }

    /** Keep repeated spans at the center and diagonals. Each pass can give crops another dose. */
    public static Stream<BlockPos> circle(final BlockPos center, final int radius) {
        if (radius <= 1) {
            return Stream.of(center);
        }
        return scan(center, radius - 1, false);
    }

    /** Expanding ritual waves use the endpoints of the same spans, including repeated axes. */
    public static Stream<BlockPos> rim(final BlockPos center, final int radius) {
        return scan(center, radius, true);
    }

    private static Stream<BlockPos> scan(final BlockPos center, int edge, final boolean rim) {
        final Stream.Builder<BlockPos> cells = Stream.builder();
        int error = 1 - edge;
        int offset = 0;
        while (edge >= offset) {
            row(cells, center, rim, edge, offset);
            row(cells, center, rim, offset, edge);
            row(cells, center, rim, edge, -offset);
            row(cells, center, rim, offset, -edge);
            offset++;
            if (error < 0) {
                error += 2 * offset + 1;
            } else {
                edge--;
                error += 2 * (offset - edge + 1);
            }
        }
        return cells.build();
    }

    private static void row(
        final Stream.Builder<BlockPos> cells, final BlockPos center, final boolean rim, final int extent, final int dz
    ) {
        if (rim) {
            cells.add(center.offset(extent, 0, dz));
            cells.add(center.offset(-extent, 0, dz));
            return;
        }
        for (int dx = -extent; dx <= extent; dx++) {
            cells.add(center.offset(dx, 0, dz));
        }
    }

    public static List<BlockPos> connected(
        final BlockPos origin,
        final int limit,
        final Predicate<BlockPos> accepted
    ) {
        if (limit <= 0 || !accepted.test(origin)) {
            return List.of();
        }
        final ArrayDeque<BlockPos> pending = new ArrayDeque<>();
        final Set<BlockPos> visited = new HashSet<>();
        final List<BlockPos> result = new ArrayList<>(Math.min(limit, 256));
        pending.add(origin.immutable());
        visited.add(origin.immutable());
        while (!pending.isEmpty() && result.size() < limit) {
            final BlockPos current = pending.removeFirst();
            if (!accepted.test(current)) {
                continue;
            }
            result.add(current);
            neighbours(current).filter(visited::add).forEach(pending::addLast);
        }
        return List.copyOf(result);
    }

    private static Stream<BlockPos> neighbours(final BlockPos center) {
        return BlockPos.betweenClosedStream(center.offset(-1, -1, -1), center.offset(1, 1, 1))
            .filter(pos -> !pos.equals(center))
            .map(BlockPos::immutable);
    }
}
