package com.kadamitas.warlockery.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.kadamitas.warlockery.item.divination.DivinationRules;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class ItemParityTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void scryingIncludesTheBoundaryButNeverAnotherDimension() {
        final var world = Identifier.withDefaultNamespace("overworld");
        final var target = new WaystoneState.Location(world, new BlockPos(90, 120, 0));
        assertTrue(DivinationRules.inSight(world, Vec3.ZERO, target));
        assertFalse(DivinationRules.inSight(world, new Vec3(0, 0, 1), target));
        assertFalse(DivinationRules.inSight(Identifier.withDefaultNamespace("the_nether"), Vec3.ZERO, target));
    }

    @Test
    void ordinaryAndLocalizedRubyChantsUseTheSamePrefix() {
        assertTrue(HomewardSlippersItem.matchesChant("THERE’S NO PLACE LIKE HOME!"));
        assertTrue(HomewardSlippersItem.matchesChant("Theres no place like home..."));
        assertTrue(HomewardSlippersItem.matchesChant("无处如家"));
        assertFalse(HomewardSlippersItem.matchesChant("I said there's no place like home"));
    }

    @Test
    void everyRubySlippersExampleWorksInOrdinaryChat() throws IOException {
        final var languages = Path.of("src/main/resources/assets/warlockery/lang");
        final String key = "manual.warlockery.motion.gear_chant";
        try (var files = Files.list(languages)) {
            final var translations = files.filter(path -> path.toString().endsWith(".json")).toList();
            assertFalse(translations.isEmpty());
            for (var file : translations) {
                final var entries = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                assertTrue(entries.has(key), () -> file + " is missing " + key);
                final String phrase = entries.get(key).getAsString();
                assertTrue(HomewardSlippersItem.matchesChant(phrase), () -> file + " | " + phrase);
            }
        }
    }

    @Test
    void quicklimeDistinguishesSlimesAndInjuries() {
        assertEquals(4.0F, QuicklimeItem.damage(true, false));
        assertEquals(4.0F, QuicklimeItem.damage(true, true));
        assertEquals(0.5F, QuicklimeItem.damage(false, true));
        assertEquals(0.1F, QuicklimeItem.damage(false, false));
    }

    @Test
    void ordinaryKillsKnifeAndLootingHaveDistinctOdds() {
        assertEquals(0.33F, ArthanaHarvestRuntime.animalChance(false, 3, 0.33F, 0.75F));
        assertEquals(0.75F, ArthanaHarvestRuntime.animalChance(true, 0, 0.33F, 0.75F));
        assertEquals(1.0F, ArthanaHarvestRuntime.animalChance(true, 1, 0.33F, 0.75F));
        assertEquals(0.20F, ArthanaHarvestRuntime.animalChance(false, 0, 0.20F, 0.50F));
        assertEquals(1.0F, ArthanaHarvestRuntime.animalChance(true, 1, 0.20F, 0.50F));
        assertEquals(0.12F, ArthanaHarvestRuntime.scaled(0.04F, 2));
    }
}
