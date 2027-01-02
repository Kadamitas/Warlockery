package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.BoundStatueData;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MangrovePropaguleBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** The plot limits starts, not branches. A search never walks through leaves to a second tree. */
record HobgoblinCanopy(HobgoblinTree tree, List<BlockPos> logs, List<BlockPos> extras) {
    static final int REACH = 10;
    private static final int HEIGHT = 48;
    private static final int MAX_CONNECTED = 512;

    static @Nullable HobgoblinCanopy find(final ServerLevel level, final HobgoblinTree family,
                                          final BlockPos root, final BlockPos stem, final List<BlockPos> feet) {
        // Some trunks bend or fork on a diagonal. Follow only the same species of unstripped timber.
        final var logs = new LinkedHashSet<BlockPos>();
        final var neighbors = new ArrayList<BlockPos>();
        final var queue = new ArrayDeque<BlockPos>();
        queue.add(stem);
        logs.add(stem);
        while (!queue.isEmpty()) {
            final BlockPos pos = queue.remove();
            if (pos.getY() == root.getY() && !feet.contains(pos)) neighbors.add(pos);
            if (!level.hasChunksAt(pos.offset(-1, 0, -1), pos.offset(1, 0, 1))) return null;
            for (final BlockPos next : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
                if (next.getY() < root.getY() || logs.contains(next) || !level.getBlockState(next).is(family.log())) continue;
                if (logs.size() >= MAX_CONNECTED || !inBounds(root, next)) return null;
                final var fixed = next.immutable();
                logs.add(fixed);
                queue.add(fixed);
            }
        }
        // Crowns can touch across the boundary. Split at the nearest trunk along the wood,
        // giving the other tree the tie. All four feet of a giant count as one trunk.
        if (!neighbors.isEmpty()) {
            final var seen = new HashSet<BlockPos>(neighbors);
            queue.addAll(neighbors);
            seen.addAll(feet);
            queue.addAll(feet);
            logs.removeAll(neighbors);
            while (!queue.isEmpty()) {
                final BlockPos pos = queue.remove();
                final boolean ours = logs.contains(pos);
                for (final var next : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
                    if (!logs.contains(next) || !seen.add(next.immutable())) continue;
                    if (!ours) logs.remove(next);
                    queue.add(next.immutable());
                }
            }
        }
        if (logs.size() < 2 || logs.size() > BoundStatueData.MAX_QUARRY_MANA) return null;

        boolean crown = false;
        boolean azalea = false;
        final var extras = new LinkedHashSet<BlockPos>();
        for (final BlockPos log : logs) {
            for (final Direction direction : Direction.values()) {
                final var pos = log.relative(direction);
                final var state = level.getBlockState(pos);
                crown |= family.foliage(state);
                azalea |= family.log() == Blocks.OAK_LOG && HobgoblinTree.AZALEA.foliage(state);
                if (additional(family, state) && pos.getY() >= root.getY()) extras.add(pos);
            }
        }
        if (!crown && !azalea) return null;
        final var tree = azalea && family == HobgoblinTree.OAK ? HobgoblinTree.AZALEA : family;
        // Nether caps do not decay, and mangrove roots can block the next propagule.
        // Only attached blocks are included. Leave the soil and other decorations intact.
        queue.addAll(extras);
        while (!queue.isEmpty()) {
            final var pos = queue.remove();
            if (!level.hasChunksAt(pos.offset(-1, 0, -1), pos.offset(1, 0, 1))) return null;
            for (final Direction direction : Direction.values()) {
                final var next = pos.relative(direction);
                if (!inBounds(root, next) || extras.contains(next)
                    || !additional(tree, level.getBlockState(next))) continue;
                if (extras.size() >= MAX_CONNECTED) return null;
                extras.add(next);
                queue.add(next);
            }
        }
        if (tree == HobgoblinTree.MANGROVE) {
            // Leaves themselves do not drop propagules. Pick mature hanging ones before decay.
            for (final var log : logs) {
                for (final var pos : BlockPos.betweenClosed(log.offset(-3, -3, -3), log.offset(3, 1, 3))) {
                    if (pos.getY() < root.getY() || !level.isLoaded(pos)) continue;
                    final var state = level.getBlockState(pos);
                    if (state.is(Blocks.MANGROVE_PROPAGULE) && state.getValue(MangrovePropaguleBlock.HANGING)
                        && state.getValue(MangrovePropaguleBlock.AGE) == MangrovePropaguleBlock.MAX_AGE
                        && tree.foliage(level.getBlockState(pos.above()))) {
                        extras.add(pos.immutable());
                    }
                }
            }
        }
        final var ordered = new ArrayList<>(logs);
        ordered.sort(Comparator.comparingInt((BlockPos pos) -> pos.getY()).reversed());
        return new HobgoblinCanopy(tree, ordered, List.copyOf(extras));
    }

    private static boolean additional(final HobgoblinTree tree, final BlockState state) {
        if (tree.fungus()) return tree.foliage(state) || state.is(Blocks.SHROOMLIGHT);
        return tree == HobgoblinTree.MANGROVE && state.is(Blocks.MANGROVE_ROOTS);
    }

    private static boolean inBounds(final BlockPos root, final BlockPos pos) {
        return pos.getY() >= root.getY() && pos.getY() - root.getY() < HEIGHT
            && Math.abs(pos.getX() - root.getX()) <= REACH && Math.abs(pos.getZ() - root.getZ()) <= REACH;
    }
}
