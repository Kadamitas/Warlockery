package com.kadamitas.warlockery.client;

import static com.kadamitas.warlockery.client.ManualStructure.*;
import static com.kadamitas.warlockery.client.ManualStructure.Part.*;
import static org.junit.jupiter.api.Assertions.*;

import com.kadamitas.warlockery.item.manual.ManualProfile;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class ManualStructureTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void everyGuideIsReachableAndFirstProjectsHaveDistinctBuilds() {
        var reachable = EnumSet.noneOf(ManualStructure.class);
        for (var book : ManualProfile.profiles()) {
            for (String section : book.sections()) {
                var structure = ManualStructure.forPage(book, section);
                if (structure != null) reachable.add(structure);
            }
        }
        assertEquals(EnumSet.allOf(ManualStructure.class), reachable);
        assertEquals(ALTAR, ManualStructure.forPage(ManualProfile.find("ingredient_book_distilling").orElseThrow(), "first_project"));
        assertEquals(CAULDRON, ManualStructure.forPage(ManualProfile.find("cauldronbook").orElseThrow(), "first_project"));
        assertEquals(ALTAR, ManualStructure.forPage(ManualProfile.find("ingredient_book_distilling").orElseThrow(), "power"));
        assertEquals(CAULDRON, ManualStructure.forPage(ManualProfile.find("cauldronbook").orElseThrow(), "machines"));
        assertEquals(FUNNELS, ManualStructure.forPage(ManualProfile.find("ingredient_book_oven").orElseThrow(), "oven"));
        assertNull(ManualStructure.forPage(ManualProfile.find("ingredient_book_villages").orElseThrow(), "first_project"));
    }

    @Test
    void allStepsRotateWithoutDuplicatingOrLosingBlocks() {
        for (var structure : ManualStructure.values()) {
            for (int step = 1; step <= structure.steps.size(); step++) {
                var occupied = new HashSet<List<Integer>>();
                for (var cell : structure.visible(step)) {
                    assertTrue(occupied.add(List.of(cell.x(), cell.y(), cell.z())), structure + " " + cell);
                    assertEquals(cell, cell.turn(1).turn(1).turn(1).turn(1));
                    assertEquals(cell.turn(1).turn(1), cell.turn(2));
                    assertEquals(cell.turn(1).turn(2), cell.turn(3));
                }
                for (int rotation = 0; rotation < 4; rotation++) {
                    new ManualStructureDiagram(structure, step, rotation, false);
                    new ManualStructureDiagram(structure, step, rotation, true);
                }
            }
        }
    }

    @Test
    void altarAndCauldronAreBuiltInUsableOrder() {
        assertEquals(3, ALTAR.visible(1).size());
        assertEquals(Map.of(STONE, 6), ALTAR.materials());
        for (int x = -1; x <= 1; x++) for (int z = 0; z <= 1; z++) {
            assertTrue(ALTAR.visible(2).contains(new Cell(STONE, x, 0, z)));
        }
        // The two opposite half-medallions must meet in the middle in every view.
        int[] facings = {0, 0, 1, 3, 2, 2};
        for (int turn = 0; turn < 4; turn++) {
            int index = 0;
            for (var block : ALTAR.visible(2)) {
                assertEquals((facings[index++] + turn) % 4, ManualStructureDiagram.altarTurns(block, turn));
            }
        }
        assertEquals(List.of(new Cell(NETHERRACK, 0, 0, 0), new Cell(POT, 0, 2, 0)), CAULDRON.visible(2));
        assertTrue(CAULDRON.visible(3).contains(new Cell(PASTE, 0, 2, 0)));
        assertTrue(CAULDRON.visible(4).contains(new Cell(FLAME, 0, 1, 0)));
        assertTrue(CAULDRON.visible(5).contains(new Cell(WATER, 0, 2, 0)));
        assertEquals(3, CAULDRON.materials().get(WATER));
        assertEquals(3, FUNNELS.materials().get(FUNNEL));
    }

    @Test
    void quarryHasTheDeliveryChestClearRowAndExactDigArea() {
        var cells = QUARRY.visible(3);
        assertTrue(cells.contains(new Cell(STATUE, 0, 0, 0)));
        assertTrue(cells.contains(new Cell(CHEST, -3, 0, 1)));
        assertEquals(49, cells.stream().filter(c -> c.part() == PIT).count());
        for (int x = -3; x <= 3; x++) {
            if (x != -3) assertTrue(cells.contains(new Cell(GROUND, x, 0, 1)));
            for (int z = 2; z <= 8; z++) assertTrue(cells.contains(new Cell(PIT, x, 0, z)));
        }
        assertTrue(SMELTER.visible(4).containsAll(List.of(new Cell(CHEST, -3, 0, 1),
            new Cell(FURNACE, -4, 0, 1), new Cell(CHEST, -4, 1, 1), new Cell(BARREL, -4, -1, 1))));
    }

    @Test
    void copperShaftStaysOpenAndEachUpgradeAddsOneHigherWiderRim() {
        assertEquals(Map.of(COPPER, 16, IRON, 24, GOLD, 32, EMERALD, 40, DIAMOND, 48, STATUE, 1),
            CROWN.materials());
        assertEquals(CROWN.visible(1), CORNERS.visible(1));
        assertTrue(CORNERS.visible(3).containsAll(List.of(new Cell(STATUE, 0, 1, -2),
            new Cell(POST, -8, 0, -8), new Cell(POST, 7, 0, -8), new Cell(POST, -8, 0, 7),
            new Cell(POST, 7, 0, 7), new Cell(CHEST, -8, 0, -9))));
        for (var cell : CROWN.visible(5)) {
            if (cell.part() != STATUE) {
                assertEquals(cell.y() + 2, Math.max(Math.abs(cell.x()), Math.abs(cell.z())));
            }
        }
    }

    @Test
    void cauldronAndRitualRingsUseDifferentMarkCountsAndCenters() {
        assertEquals(Map.of(RUNED, 1, WHITE, 12, BLUE, 24), BREWING.materials());
        assertEquals(Map.of(HEART, 1, WHITE, 16), BINDING.materials());
        assertEquals(Map.of(HEART, 1, BLUE, 16), BROILING.materials());
    }
}
