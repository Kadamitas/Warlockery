package com.kadamitas.warlockery.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class DollRulesTest {
    @Test
    void collectingASampleUsesTheWrappedHeadAngleAndStealth() {
        assertEquals(0.3, DollRules.sampleChance(350, 5, false, true), 0.0001);
        assertEquals(0.6, DollRules.sampleChance(-15, 10, true, false), 0.0001);
        assertEquals(0.01, DollRules.sampleChance(45, 0, false, false), 0.0001);
        assertEquals(0.1, DollRules.sampleChance(0, 180, true, false), 0.0001);
        assertEquals(0.2, DollRules.sampleChance(0, 180, true, true), 0.0001);
    }

    @Test
    void shoveScalesInWholeSecondsOfTheFourSecondDraw() {
        assertEquals(0, DollRules.shoveStrength(61));
        assertEquals(1, DollRules.shoveStrength(60));
        assertEquals(3, DollRules.shoveStrength(1));
        assertEquals(4, DollRules.shoveStrength(0));
    }

    @Test
    void starvationCanTriggerBeforeTheHitIsLethal() {
        assertFalse(DollRules.needsHungerGuard(3.1F, 1.0F));
        assertTrue(DollRules.needsHungerGuard(3.0F, 1.0F));
        assertFalse(DollRules.needsHungerGuard(2.0F, 0.0F));
    }

    @Test
    void emergencyRepairUsesTheOriginalFlooredThreshold() {
        assertFalse(DollRules.needsEmergencyRepair(0, 0));
        assertFalse(DollRules.needsEmergencyRepair(89, 100));
        assertTrue(DollRules.needsEmergencyRepair(90, 100));
        assertTrue(DollRules.needsEmergencyRepair(53, 59));
    }

    @Test
    void empoweredHexesRequireTwoDistinctGuards() {
        assertFalse(DollRules.hasRequiredGuards(1, 2));
        assertTrue(DollRules.hasRequiredGuards(2, 2));
        assertThrows(IllegalArgumentException.class, () -> DollRules.hasRequiredGuards(2, 0));
    }

    @Test
    void corruptionCapsTargetsAndDollGuardIntercepts() {
        assertEquals(10, DollRules.corruptionPlan(false, 14, 10).dollsToDamage());
        assertEquals(new DollRules.CorruptionPlan(true, 0), DollRules.corruptionPlan(true, 14, 10));
        assertFalse(DollRules.corruptionPlan(true, 0, 10).intercepted());
    }

    @Test
    void mendingRepairsWithoutGoingBelowZero() {
        assertFalse(DollRules.needsRepair(0, 100));
        assertTrue(DollRules.needsRepair(10, 100));
        assertEquals(8, DollRules.repairedDamage(10));
        assertEquals(0, DollRules.repairedDamage(1));
    }

    @Test
    void lethalProtectionRestoresTheFullExistingMaximumWithoutExtraHearts() {
        assertFalse(DollRules.isLethal(5.0F, 4.0F));
        assertTrue(DollRules.isLethal(5.0F, 5.0F));
        assertEquals(20.0F, DollRules.restoredHealth(20.0F));
        assertEquals(30.0F, DollRules.restoredHealth(30.0F));
        assertEquals(6.0F, DollRules.restoredHealth(6.0F));
        assertEquals(1.0F, DollRules.restoredHealth(0.0F));
    }

    @Test
    void hexActionsCycleBackToPrick() {
        assertEquals(DollHexAction.SHOVE, DollHexAction.PRICK.next());
        assertEquals(DollHexAction.IGNITE, DollHexAction.SHOVE.next());
        assertEquals(DollHexAction.DROWN, DollHexAction.IGNITE.next());
        assertEquals(DollHexAction.PRICK, DollHexAction.DROWN.next());
    }
}
