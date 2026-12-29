package com.kadamitas.warlockery.block.entity;

import com.kadamitas.warlockery.block.AltarNatureRules;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.util.GameTestAltars;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/** Checks 16 simultaneous live tables and compares the two traversal methods on the same loaded world. */
public final class AltarScanProfile {
    private static final int VOLUME = 29 * 29 * 29;

    public static void run(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var tables = new ArrayList<BlockPos>();
        for (int i = 0; i < 16; i++) {
            final var point = new BlockPos(2 + (i % 4) * 6, 3, 2 + (i / 4) * 6);
            GameTestAltars.place(helper, point);
            helper.setBlock(point.above(), ModBlocks.ALL.get("paradox_egg").get());
            helper.setBlock(point.west(), Blocks.OAK_LOG);
            tables.add(point);
        }
        final var center = helper.absolutePos(new BlockPos(15, 4, 15));
        final var border = new BlockPos((center.getX()+8) & ~15, center.getY(), (center.getZ()+8) & ~15);
        // Warm both paths. Timings are diagnostic only and vary by JVM and machine.
        reference(level, border);
        final var warm = new AltarGardenScan(border);
        warm.advance(level, VOLUME);
        compare(helper, border, 1);
        compare(helper, border, 16);

        final var distant = border.offset(160000, 0, -160000);
        if (!level.hasChunkAt(distant)) {
            final var absent = new AltarGardenScan(distant);
            absent.advance(level, VOLUME);
            helper.assertTrue(!level.hasChunkAt(distant), "scanning loaded a distant chunk");
            helper.assertValueEqual(absent.result().capacity(false), 0, "unloaded terrain supplies no power");
        }
        helper.runAfterDelay(155L, () -> {
            for (BlockPos point : tables) {
                var part = helper.getBlockEntity(point, AltarBlockEntity.class);
                helper.assertTrue(part.isMultiblockValid(), "six blocks must form a table");
                helper.assertTrue(part.getCapacity() >= 1000 && part.getPower() > 0, "no table starves");
            }
            // Remove a core while the staggered refresh is in flight.
            var part = helper.getBlockEntity(tables.getFirst(), AltarBlockEntity.class);
            var core = part.powerSource();
            var other = part == core ? helper.getBlockEntity(tables.getFirst().east(), AltarBlockEntity.class) : part;
            level.setBlockAndUpdate(core.getBlockPos(), Blocks.AIR.defaultBlockState());
            helper.runAfterDelay(40L, () -> {
                helper.assertTrue(core.isRemoved(), "removed core still attached");
                helper.assertTrue(!other.isMultiblockValid(), "broken table still valid");
                helper.assertValueEqual(other.availablePower(), 0, "stale refresh restored a broken reservoir");
                helper.succeed();
            });
        });
    }

    private static void compare(final GameTestHelper helper, final BlockPos border, final int count) {
        final var level = helper.getLevel();
        List<BlockPos> origins = new ArrayList<>();
        for (int i = 0; i < count; i++) origins.add(border.offset((i % 4) * 4, 0, (i / 4) * 4));
        long start = System.nanoTime();
        List<AltarNatureRules.Tally> original = origins.stream().map(origin -> reference(level, origin)).toList();
        long baseline = System.nanoTime() - start;
        List<AltarGardenScan> scans = origins.stream().map(AltarGardenScan::new).toList();
        var jobs = new ArrayDeque<>(scans);
        int total = 0, peak = 0, slices = 0;
        long peakTime = 0, totalTime = 0;
        while (!jobs.isEmpty()) {
            start = System.nanoTime();
            int used = 0;
            while (used < AltarGardenScan.TICK_BUDGET && !jobs.isEmpty()) {
                var job = jobs.removeFirst();
                used += job.advance(level, Math.min(512, AltarGardenScan.TICK_BUDGET - used));
                if (!job.finished()) jobs.addLast(job);
            }
            long duration = System.nanoTime() - start;
            peakTime = Math.max(peakTime, duration);
            totalTime += duration;
            peak = Math.max(peak, used);
            total += used;
            slices++;
        }
        helper.assertValueEqual(total, count * VOLUME, "garden volume");
        helper.assertTrue(peak <= AltarGardenScan.TICK_BUDGET, "per-level visit budget");
        for (int i=0; i<count; i++) {
            for (boolean egg : new boolean[] {false, true}) {
                helper.assertValueEqual(scans.get(i).result().capacity(egg), original.get(i).capacity(egg), "garden tally");
            }
        }
        System.out.printf(java.util.Locale.ROOT,
            "Altar scan cores=%d originalVisits=%d budgetPeak=%d batches=%d originalMs=%.3f batchPeakMs=%.3f sumMs=%.3f%n",
            count, total, peak, slices, baseline/1e6, peakTime/1e6, totalTime/1e6);
    }

    private static AltarNatureRules.Tally reference(final ServerLevel level, final BlockPos origin) {
        final var tally = new AltarNatureRules.Tally();
        for (BlockPos p : BlockPos.betweenClosed(origin.offset(-14,-14,-14), origin.offset(14,14,14))) {
            if (level.hasChunkAt(p)) tally.add(level.getBlockState(p));
        }
        return tally;
    }
}
