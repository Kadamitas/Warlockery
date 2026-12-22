package com.kadamitas.warlockery.brew;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.kadamitas.warlockery.crafting.MachineRecipeDefinition;
import com.kadamitas.warlockery.registry.ContentCatalog;
import com.kadamitas.warlockery.testutil.JsonFixtureLoader;
import com.mojang.serialization.JsonOps;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

final class BrewResourceContractTest {
    private static final Path RECIPES = Path.of(
        "src", "main", "resources", "data", "warlockery", "warlockery_machine"
    );
    private static final Map<String, MachineRecipeDefinition> ACQUISITION_RECIPES = JsonFixtureLoader.load(
        RECIPES, MachineRecipeDefinition.CODEC
    ).stream().filter(fixture -> fixture.id().startsWith("kettle_brew_"))
        .collect(Collectors.toUnmodifiableMap(JsonFixtureLoader.Fixture::id, JsonFixtureLoader.Fixture::value));

    @Test
    void registeredItemIdsResolveToTheirBrew() {
        for (final BrewKind kind : BrewKind.builtIns()) {
            final String itemId = BrewFactory.itemId(kind);
            assertEquals(kind, BrewFactory.requireKind(itemId), itemId);
            assertTrue(ContentCatalog.BREWS.contains(itemId), itemId);
        }
    }

    @Test
    void kettleRecipesMatchTheBrewCatalog() {
        final var expected = BrewKind.builtIns().stream()
            .map(kind -> "kettle_" + BrewFactory.itemId(kind))
            .collect(Collectors.toSet());
        assertEquals(expected, ACQUISITION_RECIPES.keySet());
    }

    @Test
    void packagedBrewRecipesResolveToTheirDeclaredOutput() {
        BrewKind.builtIns().forEach(BrewResourceContractTest::recipeContract);
    }

    private static void recipeContract(final BrewKind kind) {
        final String itemId = BrewFactory.itemId(kind);
        final MachineRecipeDefinition recipe = ACQUISITION_RECIPES.get("kettle_" + itemId);
        assertNotNull(recipe, itemId);
        assertEquals("kettle", recipe.machine(), itemId);
        assertTrue(recipe.fluid().isPresent(), itemId);
        assertEquals("#minecraft:water", recipe.fluid().orElseThrow().ingredient(), itemId);
        assertTrue(recipe.inputs().stream().map(MachineRecipeDefinition.Input::ingredient)
            .anyMatch(ingredient -> ingredient.startsWith("#c:") || ingredient.startsWith("#minecraft:")), itemId);
        assertEquals("warlockery:" + itemId, recipe.outputs().getFirst().item(), itemId);
        assertEquals(1, recipe.outputs().getFirst().count(), itemId);
        assertTrue(kind.hasPotionEffects() || !kind.behaviors().isEmpty(), itemId);
    }

    @Test
    void behaviorIdentifiersRoundTripAndRejectUnknownValues() {
        assertTrue(BrewBehavior.find("missing_behavior").isEmpty());
        assertTrue(BrewBehavior.CODEC.parse(JsonOps.INSTANCE,
            new com.google.gson.JsonPrimitive("missing_behavior")).error().isPresent());
        for (final BrewBehavior behavior : BrewBehavior.values()) {
            assertEquals(behavior, BrewBehavior.find(behavior.id()).orElseThrow());
            final var encoded = BrewBehavior.CODEC.encodeStart(JsonOps.INSTANCE, behavior).getOrThrow();
            assertEquals(behavior, BrewBehavior.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow());
        }
    }

    @Test
    void codecDecodesRegistryIdDurationAndAmplifier() {
        final var json = JsonParser.parseString("""
            {
              "effect": "minecraft:regeneration",
              "duration": 900,
              "amplifier": 2
            }
            """);
        final BrewEffectSpec decoded = BrewEffectSpec.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
        assertEquals(new BrewEffectSpec("minecraft:regeneration", 900, 2), decoded);
    }

    @Test
    void definitionRejectsInvalidRegistryIdsAndRanges() {
        assertThrows(IllegalArgumentException.class, () -> new BrewEffectSpec("Bad Id", 20, 0));
        assertThrows(IllegalArgumentException.class, () -> new BrewEffectSpec("minecraft:speed", 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new BrewEffectSpec("minecraft:speed", 20, 256));
    }
}
