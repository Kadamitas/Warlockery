package com.kadamitas.warlockery.item;

import static com.kadamitas.warlockery.transformation.WerewolfShape.HUMAN;
import static com.kadamitas.warlockery.transformation.WerewolfShape.WOLF;
import static com.kadamitas.warlockery.transformation.WerewolfShape.WOLFMAN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class MoonCharmRulesTest {
    @Test
    void strongerWolvesShiftEarlierInTheSameDraw() {
        assertEquals(60, MoonCharmRules.DRAW_TICKS);
        assertEquals(1, MoonCharmRules.triggerRemaining(0));
        assertEquals(1, MoonCharmRules.triggerRemaining(1));
        assertEquals(4, MoonCharmRules.triggerRemaining(2));
        assertEquals(16, MoonCharmRules.triggerRemaining(5));
        assertEquals(36, MoonCharmRules.triggerRemaining(10));
    }

    @Test
    void blockedAndUntrainedAttemptsDoNotChangeShape() {
        assertTrue(MoonCharmRules.shift(1, false, HUMAN, false).isEmpty());
        assertTrue(MoonCharmRules.shift(10, true, WOLF, true).isEmpty());
    }

    @Test
    void crouchingBeforeWolfmanUnlockStillTogglesOrdinaryWolf() {
        assertEquals(WOLF, MoonCharmRules.shift(2, false, HUMAN, true).orElseThrow());
        assertEquals(HUMAN, MoonCharmRules.shift(4, false, WOLF, true).orElseThrow());
    }

    @Test
    void fullyTrainedWolvesCanSwitchBetweenAllThreeForms() {
        assertEquals(WOLF, MoonCharmRules.shift(5, false, HUMAN, false).orElseThrow());
        assertEquals(HUMAN, MoonCharmRules.shift(5, false, WOLF, false).orElseThrow());
        assertEquals(WOLFMAN, MoonCharmRules.shift(5, false, HUMAN, true).orElseThrow());
        assertEquals(WOLFMAN, MoonCharmRules.shift(5, false, WOLF, true).orElseThrow());
        assertEquals(WOLF, MoonCharmRules.shift(5, false, WOLFMAN, false).orElseThrow());
        assertEquals(HUMAN, MoonCharmRules.shift(5, false, WOLFMAN, true).orElseThrow());
    }
}
