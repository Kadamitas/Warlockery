package com.kadamitas.warlockery.entity.goblin;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class HobgoblinMiningTest {
    @Test
    void dustRollUsesBothPickAndOre() {
        assertEquals(0.01, GoblinPickRules.dustChance(false, false));
        assertEquals(0.02, GoblinPickRules.dustChance(true, false));
        assertEquals(0.05, GoblinPickRules.dustChance(false, true));
        assertEquals(0.08, GoblinPickRules.dustChance(true, true));
    }
}
