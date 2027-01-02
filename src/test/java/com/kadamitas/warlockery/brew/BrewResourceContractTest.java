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
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

final class BrewResourceContractTest {
    private static final Set<String> CLASSIC = Set.of(
        "vines", "webs", "thorns", "ink", "sprouting", "erosion", "raising", "grotesque", "love", "frost",
        "depths", "infection", "sleeping", "flowing_spirit", "wasting", "bats", "substitution", "revealing",
        "solidify_dirt", "solidify_stone", "solidify_sand", "solidify_sandstone", "solidify_erosion",
        "cursed_leaping", "frogs_tongue", "bodega"
    );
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
        final boolean classic = CLASSIC.contains(kind.id());
        if (classic) {
            assertEquals(6, recipe.inputs().stream().mapToInt(MachineRecipeDefinition.Input::count).sum(), itemId);
            final int power = switch (kind.id()) {
                case "raising", "grotesque" -> 500;
                case "frost" -> 1000;
                default -> kind.id().startsWith("solidify_") ? 2000 : 0;
            };
            assertEquals(power, recipe.altarPower(), itemId);
        } else {
            assertTrue(recipe.inputs().stream().map(MachineRecipeDefinition.Input::ingredient)
                .anyMatch(ingredient -> ingredient.startsWith("#c:") || ingredient.startsWith("#minecraft:")), itemId);
        }
        assertEquals(classic ? 1000 : 250, recipe.fluid().orElseThrow().amount(), itemId);
        assertEquals("warlockery:" + itemId, recipe.outputs().getFirst().item(), itemId);
        assertEquals(classic ? 3 : 1, recipe.outputs().getFirst().count(), itemId);
        assertTrue(kind.hasPotionEffects() || !kind.behaviors().isEmpty(), itemId);
    }

    @Test
    void frogsTongueUsesWebsInTheKettleAndSlimeInTheCauldron() throws java.io.IOException {
        final var tongue = ACQUISITION_RECIPES.get("kettle_brew_frogs_tongue");
        assertEquals(Set.of("minecraft:red_mushroom", "minecraft:wheat", "warlockery:brew_webs",
            "warlockery:ingredient_artichoke", "minecraft:slime_ball", "warlockery:ingredient_toe_of_frog"),
            tongue.inputs().stream().map(MachineRecipeDefinition.Input::ingredient).collect(Collectors.toSet()));
        final var component = JsonParser.parseString(java.nio.file.Files.readString(
            RECIPES.resolveSibling("custom_brew_component/effect/frogs_tongue.json"))).getAsJsonObject();
        assertEquals("minecraft:slime_ball", component.get("ingredient").getAsString());
        assertEquals("frogs_tongue", component.get("source_brew").getAsString());
        assertEquals(150, component.get("altar_power").getAsInt());
    }

    @Test
    void ingredientBottlesRequireTheMatchingFinishedBrew() {
        final var conversions = JsonFixtureLoader.load(RECIPES, MachineRecipeDefinition.CODEC).stream()
            .filter(fixture -> fixture.id().startsWith("kettle_ingredient_brew_")).toList();
        assertEquals(12, conversions.size());
        for (final var fixture : conversions) {
            final var recipe = fixture.value();
            final var output = recipe.outputs().getFirst();
            final var kind = BrewFactory.legacyKind(output.item().substring("warlockery:".length())).orElseThrow();
            assertEquals(1, output.count(), fixture.id());
            assertEquals(List.of(new MachineRecipeDefinition.Input("warlockery:" + BrewFactory.itemId(kind), 1)),
                recipe.inputs(), fixture.id());
        }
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
