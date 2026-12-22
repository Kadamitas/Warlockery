package com.kadamitas.warlockery.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.Difficulty;
import org.junit.jupiter.api.Test;

final class GoblinRaidRulesTest {
    @Test
    void raidsEscalateAcrossThreeDistinctWaves() {
        assertEquals(3, VillageAssaultRules.waveSize(VillageAssaultRules.AssaultKind.GOBLIN, 1));
        assertEquals(5, VillageAssaultRules.waveSize(VillageAssaultRules.AssaultKind.GOBLIN, 2));
        assertEquals(7, VillageAssaultRules.waveSize(VillageAssaultRules.AssaultKind.GOBLIN, 3));
        assertThrows(IllegalArgumentException.class, () -> VillageAssaultRules.waveSize(VillageAssaultRules.AssaultKind.GOBLIN, 0));
        assertThrows(IllegalArgumentException.class, () -> VillageAssaultRules.waveSize(VillageAssaultRules.AssaultKind.GOBLIN, 4));
    }

    @Test
    void raidAttemptsUseTheRarerOneToThreeHourWindow() {
        assertEquals(72_000L, VillageAssaultRules.MINIMUM_DELAY_TICKS);
        assertEquals(216_000L, VillageAssaultRules.MAXIMUM_DELAY_TICKS);
        for (final long roll : new long[]{Long.MIN_VALUE, -1L, 0L, 1L, Long.MAX_VALUE}) {
            final long delay = VillageAssaultRules.nextDelay(roll);
            assertTrue(delay >= VillageAssaultRules.MINIMUM_DELAY_TICKS);
            assertTrue(delay <= VillageAssaultRules.MAXIMUM_DELAY_TICKS);
        }
    }

    @Test
    void raidsRequireARealVillageCooldownAndNonPeacefulDifficulty() {
        assertTrue(VillageAssaultRules.canStart(Difficulty.NORMAL,
            VillageAssaultRules.SettlementKind.HUMAN, false, 24_000L, 24_000L, false, false));
        assertFalse(VillageAssaultRules.canStart(Difficulty.PEACEFUL,
            VillageAssaultRules.SettlementKind.HUMAN, false, 24_000L, 24_000L, false, false));
        assertFalse(VillageAssaultRules.canStart(Difficulty.NORMAL,
            null, false, 24_000L, 24_000L, false, false));
        assertFalse(VillageAssaultRules.canStart(Difficulty.NORMAL,
            VillageAssaultRules.SettlementKind.HUMAN, true, 24_000L, 24_000L, false, false));
        assertFalse(VillageAssaultRules.canStart(Difficulty.NORMAL,
            VillageAssaultRules.SettlementKind.HUMAN, false, 23_999L, 24_000L, false, false));
    }
}
