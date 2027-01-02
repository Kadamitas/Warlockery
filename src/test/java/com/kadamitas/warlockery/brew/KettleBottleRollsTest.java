package com.kadamitas.warlockery.brew;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class KettleBottleRollsTest {
    @Test
    void manualCollectionSubstitutesTheCollectorAndNeverRollsBonusesAgain() {
        final var batch = new KettleBottleRolls();
        batch.record(1_020, 2);
        batch.record(2_534, 0);
        batch.afterBatch(4);
        final var restored = new KettleBottleRolls();
        restored.load(batch.save());
        assertEquals(-2, restored.collect(4, 0, 0));
        assertEquals(1, restored.collect(1, 35, 0));
        assertEquals(0, restored.collect(1, 35, 0));
    }

    @Test
    void withdrawingWithAHopperLeavesTheBrewersBonusAndConsumesTheRoll() {
        final var batch = new KettleBottleRolls();
        batch.record(1_020, 2);
        batch.record(6_534, 0);
        batch.afterBatch(4);
        assertEquals(1, batch.collect(3, 35, 0));
        assertEquals(0, batch.collect(3, 35, 0));
        assertEquals(2, KettleBottleRolls.copies(2_424, 25, 25));
        assertEquals(0, KettleBottleRolls.copies(2_525, 25, 25));
    }
}
