package com.kadamitas.warlockery.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

final class SlipperEffectsTest {
    @Test
    void icyCornersAreFlooredAfterHalfBlockOffsets() {
        final List<BlockPos> samples = IntStream.range(0, 4)
            .mapToObj(corner -> SlipperEffects.footSample(-0.25, 64.75, -1.5, corner)).toList();
        assertEquals(List.of(
            new BlockPos(-1, 63, -2), new BlockPos(0, 63, -2),
            new BlockPos(-1, 63, -1), new BlockPos(0, 63, -1)), samples);
        assertEquals(new BlockPos(2, -2, 6), SlipperEffects.footSample(2.5, -0.1, 6.5, 0));
    }

    @Test
    void seepingRequiresGroundOnTheWorldSecond() {
        assertFalse(SlipperEffects.seepingPulse(19, true));
        assertFalse(SlipperEffects.seepingPulse(20, false));
        assertTrue(SlipperEffects.seepingPulse(20, true));
        assertFalse(SlipperEffects.seepingPulse(21, true));
        assertTrue(SlipperEffects.seepingPulse(40, true));
    }

    @Test
    void oneGrowthPassVisitsEveryColumnOnceIncludingCorners() {
        final BlockPos center = new BlockPos(-17, 66, 41);
        final List<BlockPos> visited = new ArrayList<>();
        SlipperEffects.forEachGrowthTarget(center, visited::add);
        assertEquals(147, visited.size());
        assertEquals(147, new HashSet<>(visited).size());
        assertEquals(center.offset(-3, -1, -3), visited.getFirst());
        assertEquals(center.offset(-3, 1, -3), visited.get(2));
        assertEquals(center.offset(3, 1, 3), visited.getLast());
        assertTrue(visited.stream().allMatch(pos -> Math.abs(pos.getX() - center.getX()) <= 3
            && Math.abs(pos.getY() - center.getY()) <= 1 && Math.abs(pos.getZ() - center.getZ()) <= 3));
    }
}
