package com.kadamitas.warlockery.block.entity;

import com.kadamitas.warlockery.block.AltarNatureRules;
import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** A 29-block cube, visited in chunk order. Partial totals stay private until the cube is complete. */
final class AltarGardenScan {
    private static final int RADIUS = 14;
    private static final int HEIGHT = 2 * RADIUS + 1;
    static final int TICK_BUDGET = 4096;
    private static final int SLICE = 512;

    private final AltarNatureRules.Tally tally = new AltarNatureRules.Tally();
    private final BlockPos origin;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private int chunkX;
    private int chunkZ;
    private int offset;

    AltarGardenScan(final BlockPos origin) {
        this.origin = origin.immutable();
        chunkX = (origin.getX() - RADIUS) >> 4;
        chunkZ = (origin.getZ() - RADIUS) >> 4;
    }

    boolean finished() {
        return chunkZ > ((origin.getZ() + RADIUS) >> 4);
    }

    AltarNatureRules.Tally result() {
        if (!finished()) throw new IllegalStateException("Incomplete altar garden");
        return tally;
    }

    /** Charge the budget even for skipped cells. Never retain a chunk between ticks. */
    int advance(final ServerLevel level, final int allowance) {
        int used = 0;
        while (!finished() && used < allowance) {
            final int x0 = Math.max(origin.getX() - RADIUS, chunkX << 4);
            final int z0 = Math.max(origin.getZ() - RADIUS, chunkZ << 4);
            final int width = Math.min(origin.getX() + RADIUS, (chunkX << 4) + 15) - x0 + 1;
            final int depth = Math.min(origin.getZ() + RADIUS, (chunkZ << 4) + 15) - z0 + 1;
            final int volume = width * depth * HEIGHT;
            final int stop = offset + Math.min(volume - offset, allowance - used);
            final var chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
            if (chunk != null) {
                for (int index = offset; index < stop; index++) {
                    final int column = index / HEIGHT;
                    final int y = origin.getY() - RADIUS + index % HEIGHT;
                    if (y < level.getMinY() || y > level.getMaxY()) continue;
                    cursor.set(x0 + column % width, y, z0 + column / width);
                    tally.add(chunk.getBlockState(cursor));
                }
            }
            used += stop - offset;
            offset = stop;
            if (offset == volume) {
                offset = 0;
                if (++chunkX > ((origin.getX() + RADIUS) >> 4)) {
                    chunkX = (origin.getX() - RADIUS) >> 4;
                    chunkZ++;
                }
            }
        }
        return used;
    }

    // A level owns the work budget. Weak keys and weak owners avoid pinning a closed world.
    private record Job(WeakReference<AltarBlockEntity> owner, AltarGardenScan scan) {}
    private static final Map<ServerLevel, Queue> QUEUES = new WeakHashMap<>();

    private static synchronized Queue queue(final ServerLevel level) {
        return QUEUES.computeIfAbsent(level, ignored -> new Queue());
    }

    static AltarGardenScan start(final ServerLevel level, final AltarBlockEntity owner) {
        final var scan = new AltarGardenScan(owner.getBlockPos());
        queue(level).jobs.addLast(new Job(new WeakReference<>(owner), scan));
        return scan;
    }

    static void tick(final ServerLevel level, final long now) {
        queue(level).run(level, now);
    }

    private static final class Queue {
        private final ArrayDeque<Job> jobs = new ArrayDeque<>();
        private long lastTick = Long.MIN_VALUE;

        void run(final ServerLevel level, final long now) {
            if (lastTick == now) return;
            lastTick = now;
            int remaining = TICK_BUDGET;
            while (remaining > 0 && !jobs.isEmpty()) {
                final Job job = jobs.removeFirst();
                final AltarBlockEntity owner = job.owner.get();
                if (owner == null || !owner.acceptsScan(level, job.scan, now)) continue;
                remaining -= job.scan.advance(level, Math.min(SLICE, remaining));
                if (job.scan.finished()) owner.finishScan(job.scan);
                else jobs.addLast(job);
            }
        }
    }
}
