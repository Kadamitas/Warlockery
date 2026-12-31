package com.kadamitas.warlockery.entity.goblin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class GoblinQuarryPlanTest {
    private static final BlockPos CENTER = new BlockPos(-37, 82, 51);

    @Test
    void stairsDescendOneBlockAtATimeAroundEveryWall() {
        for (int width = GoblinQuarryPlan.MIN_WIDTH; width <= GoblinQuarryPlan.MAX_WIDTH; width++) {
            final int edge = width - 1;
            final int lap = 4 * edge;
            final BlockPos nw = CENTER.offset(-width / 2, 0, -width / 2);
            final BlockPos se = nw.offset(edge, 0, edge);
            final Set<BlockPos> visited = new HashSet<>();
            BlockPos previous = GoblinQuarryPlan.step(CENTER, width, CENTER.getY());
            assertEquals(nw, previous);
            for (int depth = 1; depth <= lap; depth++) {
                final int y = CENTER.getY() - depth;
                final BlockPos step = GoblinQuarryPlan.step(CENTER, width, y);
                assertEquals(previous.getY() - 1, step.getY());
                assertEquals(1, horizontalDistance(previous, step));
                assertTrue(GoblinQuarryPlan.contains(CENTER, width, step));
                assertTrue(step.getX() == nw.getX() || step.getX() == se.getX()
                    || step.getZ() == nw.getZ() || step.getZ() == se.getZ());
                assertTrue(visited.add(step.above(depth)));

                final BlockPos opposite = GoblinQuarryPlan.step(CENTER, width, y - lap / 2);
                assertEquals(nw.getX() + se.getX(), step.getX() + opposite.getX());
                assertEquals(nw.getZ() + se.getZ(), step.getZ() + opposite.getZ());
                assertEquals(step.below(lap), GoblinQuarryPlan.step(CENTER, width, y - lap));
                previous = step;
            }
            assertEquals(nw.below(lap), previous);
        }
    }

    @Test
    void footprintExcludesTheRimAndOutsideCellsButHasNoFixedFloor() {
        for (int width : new int[] {7, 8, 95, 96}) {
            final BlockPos nw = CENTER.offset(-width / 2, 0, -width / 2);
            final BlockPos se = CENTER.offset((width - 1) / 2, 0, (width - 1) / 2);
            assertFalse(GoblinQuarryPlan.contains(CENTER, width, nw));
            assertFalse(GoblinQuarryPlan.contains(CENTER, width, CENTER.above()));
            for (int depth : new int[] {1, 512, 1024}) {
                final BlockPos first = nw.below(depth);
                final BlockPos last = se.below(depth);
                assertTrue(GoblinQuarryPlan.contains(CENTER, width, first));
                assertTrue(GoblinQuarryPlan.contains(CENTER, width, last));
                assertFalse(GoblinQuarryPlan.contains(CENTER, width, first.west()));
                assertFalse(GoblinQuarryPlan.contains(CENTER, width, first.north()));
                assertFalse(GoblinQuarryPlan.contains(CENTER, width, last.east()));
                assertFalse(GoblinQuarryPlan.contains(CENTER, width, last.south()));
                final int y = first.getY();
                final BlockPos step = GoblinQuarryPlan.step(CENTER, width, y);
                assertEquals(y, step.getY());
                assertTrue(GoblinQuarryPlan.contains(CENTER, width, step));
            }
        }
    }

    @Test
    void everyCutLeavesTheRemainingRoofConnectedToTheStair() {
        for (int width : new int[] {7, 8, 95, 96}) {
            final int edge = width - 1;
            for (int side = 0; side < 4; side++) {
                for (int offset : new int[] {1, edge / 2, edge - 1, edge}) {
                    checkCutOrder(width, CENTER.getY() - side * edge - offset);
                }
            }
        }
    }

    private static void checkCutOrder(final int width, final int y) {
        // Rebuild the roof in reverse. Each added block must touch a route back to the stair.
        final Set<BlockPos> connected = new HashSet<>();
        for (int i = width * width - 1; i >= 0; i--) {
            final BlockPos pos = GoblinQuarryPlan.cell(CENTER, width, y, i);
            assertEquals(y, pos.getY());
            assertTrue(GoblinQuarryPlan.contains(CENTER, width, pos));
            if (connected.isEmpty()) {
                assertEquals(GoblinQuarryPlan.step(CENTER, width, y), pos);
            } else {
                assertTrue(connected.contains(pos.north()) || connected.contains(pos.south())
                    || connected.contains(pos.east()) || connected.contains(pos.west()),
                    () -> "isolated roof block " + pos + " in width " + width);
            }
            assertTrue(connected.add(pos), () -> "duplicate cut at " + pos);
        }
    }

    private static int horizontalDistance(final BlockPos from, final BlockPos to) {
        return Math.abs(from.getX() - to.getX()) + Math.abs(from.getZ() - to.getZ());
    }
}
