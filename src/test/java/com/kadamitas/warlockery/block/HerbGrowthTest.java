package com.kadamitas.warlockery.block;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class HerbGrowthTest {
    @Test
    void ordinaryHerbsGainMultipleStagesFromBoneMeal() {
        assertProfile("artichoke", HerbGrowth.ARTICHOKE, 4, false);
        assertProfile("garlicplant", HerbGrowth.GARLIC, 5, false);
        assertProfile("wormwood", HerbGrowth.WORMWOOD, 4, false);
        assertProfile("belladonna", HerbGrowth.BELLADONNA, 4, false);
        assertProfile("mandrake", HerbGrowth.MANDRAKE, 4, false);
        assertProfile("snowbell", HerbGrowth.SNOWBELL, 4, false);
    }

    @Test
    void slowHerbsGainOneStageFromBoneMeal() {
        assertProfile("dreamroot", HerbGrowth.DREAMROOT, 4, true);
        assertProfile("wolfsbane", HerbGrowth.WOLFSBANE, 7, true);
    }

    private static void assertProfile(String crop, HerbGrowth expected, int maturity, boolean singleStageMeal) {
        HerbGrowth growth = HerbGrowth.forCrop(crop);
        assertEquals(expected, growth, crop);
        assertEquals(maturity, growth.maturity, crop);
        assertEquals(singleStageMeal, growth.singleStageMeal, crop);
        for (int age = -1; age <= 8; age++) {
            assertEquals(age >= 0 && age < maturity, growth.eligibleAge(age), crop + " at age " + age);
        }
    }
}
