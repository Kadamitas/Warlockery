package com.kadamitas.warlockery.brew;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.kadamitas.warlockery.brew.BrewWorldData.ExpiredCellAction;
import org.junit.jupiter.api.Test;

final class BrewWorldDataTest {
    @Test
    void unloadedCellsRemainPendingUntilTheirChunkReturns() {
        assertEquals(
            ExpiredCellAction.RETAIN,
            ExpiredCellAction.decide(false, false)
        );
    }

    @Test
    void unchangedTemporaryCellsRestore() {
        assertEquals(
            ExpiredCellAction.RESTORE,
            ExpiredCellAction.decide(true, true)
        );
    }

    @Test
    void playerEditedCellsAreNeverOverwritten() {
        assertEquals(
            ExpiredCellAction.DROP,
            ExpiredCellAction.decide(true, false)
        );
    }
}
