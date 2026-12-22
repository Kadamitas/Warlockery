package com.kadamitas.warlockery.entity.behavior;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

final class ScanEnvelopeCoverageTest {
    private static final int[] CAPS = {1, 2, 3, 7, 16, 32, 64, 128, 256, 1_000};
    private static final int[] CURSORS = {0, 1, 5, 61, 137, 999, 12_345, Integer.MAX_VALUE, -1, -7,
        Integer.MIN_VALUE};

    private static Stream<Arguments> shapes() {
        return Stream.of(Arguments.of(0, 0), Arguments.of(3, 1), Arguments.of(8, 3));
    }

    @ParameterizedTest(name = "horizontal={0}, vertical={1}")
    @MethodSource("shapes")
    void scansCoverTheBoxWithoutLosingTheNearAnchor(final int horizontal, final int vertical) {
        final ScanEnvelope envelope = ScanEnvelope.of(horizontal, vertical);
        assertEquals(horizontal, envelope.horizontalRadius());
        assertEquals(vertical, envelope.verticalRadius());
        assertOrderedBox(envelope);
        assertAll(IntStream.of(CAPS).mapToObj(cap -> () -> assertCoverage(envelope, cap)));
    }

    private static void assertOrderedBox(final ScanEnvelope envelope) {
        final int horizontal = envelope.horizontalRadius();
        final int vertical = envelope.verticalRadius();
        final int width = 2 * horizontal + 1;
        assertEquals(width * width * (2 * vertical + 1), envelope.size());
        assertEquals(envelope.size(), new HashSet<>(envelope.offsets()).size());
        assertEquals(BlockPos.ZERO, envelope.offsets().getFirst());
        int previous = -1;
        for (final BlockPos offset : envelope.offsets()) {
            assertTrue(Math.abs(offset.getX()) <= horizontal && Math.abs(offset.getZ()) <= horizontal
                && Math.abs(offset.getY()) <= vertical, () -> "Out of bounds: " + offset);
            final int distance = offset.getX() * offset.getX() + offset.getY() * offset.getY()
                + offset.getZ() * offset.getZ();
            assertTrue(distance >= previous, () -> "Out of order: " + offset);
            previous = distance;
        }
    }

    private static void assertCoverage(final ScanEnvelope envelope, final int cap) {
        final int anchorSize = Math.min(cap / 2, envelope.size());
        assertEquals(anchorSize, envelope.anchorSize(cap), "anchor for cap=" + cap);
        final List<BlockPos> anchor = envelope.offsets().subList(0, anchorSize);
        final int scans = envelope.scansToCover(cap);
        for (final int start : CURSORS) {
            final String input = "cap=" + cap + ", cursor=" + start;
            final List<BlockPos> first = envelope.window(cap, start);
            final Set<BlockPos> seen = new HashSet<>(first);
            assertEquals(Math.min(cap, envelope.size()), first.size(), "window size " + input);
            assertEquals(first.size(), seen.size(), "duplicate offsets " + input);
            assertTrue(seen.containsAll(anchor), "missing anchor " + input);
            int cursor = start;
            for (int scan = 1; scan < scans; scan++) {
                cursor = envelope.advanceCursor(cap, cursor);
                final List<BlockPos> window = envelope.window(cap, cursor);
                if (anchorSize > 0) {
                    assertEquals(BlockPos.ZERO, window.getFirst(), input);
                }
                seen.addAll(window);
            }
            assertEquals(envelope.size(), seen.size(), "coverage after " + scans + " scans " + input);
            assertTrue(seen.containsAll(envelope.offsets()), "incomplete box " + input);
        }
    }

    @Test
    void identicalShapesShareOneImmutableEnvelope() {
        final ScanEnvelope envelope = ScanEnvelope.of(5, 2);
        assertSame(envelope, ScanEnvelope.of(5, 2));
        assertNotEquals(envelope, ScanEnvelope.of(5, 3));
        assertThrows(UnsupportedOperationException.class, () -> envelope.offsets().add(BlockPos.ZERO));
    }

    @Test
    void nonPositiveBudgetsCannotCoverEvenOnePosition() {
        final ScanEnvelope envelope = ScanEnvelope.of(0, 0);
        assertThrows(IllegalArgumentException.class, () -> envelope.scansToCover(0));
        assertThrows(IllegalArgumentException.class, () -> envelope.scansToCover(-1));
    }

    @Test
    void anOversizedBudgetCompletesInOneScanAndResetsTheCursor() {
        final ScanEnvelope envelope = ScanEnvelope.of(1, 0);
        assertEquals(1, envelope.scansToCover(1_000));
        assertEquals(0, envelope.advanceCursor(1_000, 7));
    }

    @Test
    void seedingSpreadsEntitiesAcrossTheTailWithoutLeavingIt() {
        final ScanEnvelope envelope = ScanEnvelope.of(6, 3);
        final Set<Integer> seeds = new HashSet<>();
        for (int id = 0; id < 200; id++) {
            seeds.add(envelope.seedCursor(new UUID(0, id), 128));
        }
        assertTrue(seeds.size() > 1);
        assertTrue(seeds.stream().allMatch(seed -> seed >= 0 && seed < envelope.tailSize(128)));
    }
}
