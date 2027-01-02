package com.kadamitas.warlockery.block;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

final class AltarNatureRulesTest {
    @Test
    void naturalSourceUsesFullValueUntilItsOwnLimit() {
        final var sapling = new AltarNatureRules.Source(4, 20);
        assertEquals(0, sapling.contribution(0));
        assertEquals(64, sapling.contribution(16));
        assertEquals(80, sapling.contribution(20));
        assertEquals(80, sapling.contribution(64));
        assertEquals(0, new AltarNatureRules.Source(0, 20).contribution(1));
    }
}
