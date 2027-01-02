package com.kadamitas.warlockery.entity.goblin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class HollowCrownTest {
    private static final BlockPos CENTER = new BlockPos(-31, 76, 16);
    private static final BlockPos HEART = CENTER.north(2).above();

    @Test
    void acceptsAllFourRimsAndBothStatueFacings() {
        final var blocks = rings(1);
        for (final Direction side : Direction.Plane.HORIZONTAL) {
            final BlockPos statue = CENTER.relative(side, 2).above();
            for (final Direction facing : new Direction[] {side, side.getOpposite()}) {
                final var found = HollowCrown.inspect(statue, facing, p -> !blocks.contains(p), blocks::contains);
                assertEquals(new HollowCrown(CENTER, 1), found.orElseThrow());
            }
        }
        assertTrue(HollowCrown.inspect(HEART.east(), Direction.SOUTH,
            p -> !blocks.contains(p), blocks::contains).isEmpty());
        assertTrue(HollowCrown.inspect(HEART, Direction.WEST,
            p -> !blocks.contains(p), blocks::contains).isEmpty());
    }

    @Test
    void onlyCompleteConsecutiveRingsExpandTheFootprint() {
        final var blocks = rings(5);
        assertEquals(160, blocks.size());
        final int[] widths = {16, 32, 48, 64, 96};
        for (int layers = 5; layers >= 1; layers--) {
            final var result = HollowCrown.inspect(HEART, Direction.SOUTH,
                p -> !blocks.contains(p), blocks::contains).orElseThrow();
            assertEquals(layers, result.layers());
            assertEquals(widths[layers - 1], result.maxWidth());
            blocks.remove(CENTER.offset(layers + 1, layers - 1, layers + 1));
        }
        assertTrue(HollowCrown.inspect(HEART, Direction.SOUTH,
            p -> !blocks.contains(p), blocks::contains).isEmpty());
    }

    @Test
    void refusesABlockedOpeningOrUnobservedBaseCellAndNeverSkipsABrokenLayer() {
        final var blocks = rings(5);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                final var obstruction = CENTER.offset(x, 0, z);
                assertTrue(HollowCrown.inspect(HEART, Direction.SOUTH,
                    p -> !p.equals(obstruction) && !blocks.contains(p), blocks::contains).isEmpty());
            }
        }
        for (final BlockPos missing : rings(1)) {
            assertTrue(HollowCrown.inspect(HEART, Direction.SOUTH, p -> !blocks.contains(p),
                p -> !missing.equals(p) && blocks.contains(p)).isEmpty());
        }
        blocks.remove(CENTER.offset(0, 1, 3));
        assertEquals(1, HollowCrown.inspect(HEART, Direction.SOUTH,
            p -> !blocks.contains(p), blocks::contains).orElseThrow().layers());
    }

    private static Set<BlockPos> rings(final int count) {
        final Set<BlockPos> blocks = new HashSet<>();
        for (int dy = 0; dy < count; dy++) {
            final int radius = 2 + dy;
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) == radius) blocks.add(CENTER.offset(x, dy, z));
                }
            }
        }
        return blocks;
    }
}
