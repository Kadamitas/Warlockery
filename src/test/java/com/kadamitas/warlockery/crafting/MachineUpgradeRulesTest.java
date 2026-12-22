package com.kadamitas.warlockery.crafting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kadamitas.warlockery.crafting.MachineUpgradeRules.Funnel;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

final class MachineUpgradeRulesTest {
    private static final Path DATA = Path.of("src", "main", "resources", "data", "warlockery");

    @Test
    void absentUpgradeLeavesNormalSpeedAndYield() {
        assertEquals(new MachineUpgradeRules.Upgrade(180, 30),
            MachineUpgradeRules.combine(Funnel.NONE, Funnel.NONE, Funnel.NONE, false));
    }

    @Test
    void bothSideFunnelsSpeedCookingButFiltersCaptureMoreOften() {
        assertEquals(new MachineUpgradeRules.Upgrade(160, 55),
            MachineUpgradeRules.combine(Funnel.BASIC, Funnel.NONE, Funnel.NONE, false));
        assertEquals(new MachineUpgradeRules.Upgrade(160, 60),
            MachineUpgradeRules.combine(Funnel.FILTERED, Funnel.NONE, Funnel.NONE, false));
    }

    @Test
    void topFunnelAddsSpeedOnlyAndEnhancedFilteringIsCapped() {
        assertEquals(new MachineUpgradeRules.Upgrade(120, 90),
            MachineUpgradeRules.combine(Funnel.FILTERED, Funnel.FILTERED, Funnel.FILTERED, false));
        assertEquals(new MachineUpgradeRules.Upgrade(120, 100),
            MachineUpgradeRules.combine(Funnel.FILTERED, Funnel.FILTERED, Funnel.FILTERED, true));
    }

    @Test
    void dataPacksCanExtendFunnelsAndFumeOutputs() throws IOException {
        final String basic = Files.readString(DATA.resolve("tags/block/machine_upgrades/fume_funnels.json"));
        final String filtered = Files.readString(DATA.resolve("tags/block/machine_upgrades/filtered_fume_funnels.json"));
        final String fumes = Files.readString(DATA.resolve("tags/item/alchemical_fumes.json"));
        assertTrue(basic.contains("#warlockery:machine_upgrades/filtered_fume_funnels"));
        assertTrue(filtered.contains("warlockery:filteredfumefunnel"));
        assertTrue(fumes.contains("warlockery:ingredient_foul_fume"));
    }
}
