package com.kadamitas.warlockery.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class RestoredItemsDataTest {
    private static final Path DATA = Path.of("src/main/resources/data/warlockery");

    private static JsonObject resource(final String path) throws IOException {
        return JsonParser.parseString(Files.readString(DATA.resolve(path + ".json"))).getAsJsonObject();
    }

    @Test
    void herbalGrassRollKeepsTheWheatShareEmpty() throws IOException {
        final var pool = resource("loot_table/blocks/grass_herbs").getAsJsonArray("pools").get(0).getAsJsonObject();
        assertEquals(1, pool.get("rolls").getAsInt());
        final var conditions = pool.getAsJsonObject("condition").getAsJsonArray("terms");
        final var chances = conditions.asList().stream().map(element -> element.getAsJsonObject())
            .filter(term -> term.get("type").getAsString().equals("minecraft:random_chance")).toList();
        assertEquals(1, chances.size());
        assertEquals(0.125, chances.getFirst().get("chance").getAsDouble());
        final Map<String, Integer> weights = new HashMap<>();
        for (final var element : pool.getAsJsonArray("entries")) {
            final var entry = element.getAsJsonObject();
            final var key = entry.has("name") ? entry.get("name").getAsString() : entry.get("type").getAsString();
            weights.merge(key, entry.get("weight").getAsInt(), Integer::sum);
        }
        assertEquals(Map.of("warlockery:seedsmandrake", 5, "warlockery:seedsbelladonna", 4,
            "warlockery:seedsartichoke", 3, "warlockery:seedssnowbell", 2, "warlockery:seedswolfsbane", 1,
            "warlockery:garlic", 1, "minecraft:empty", 10), weights);
    }

    @Test
    void newRecipesAreDiscoverableBeforeCrafting() throws IOException {
        checkUnlock("wolftrap_with_wolfsbane");
        for (String id : List.of("snowstairs", "snowpressureplate", "snowslab", "stockade",
                "spruce_stockade", "birch_stockade", "jungle_stockade", "acacia_stockade", "dark_oak_stockade")) {
            checkUnlock(id);
        }
        for (String wood : List.of("rowan", "alder", "hawthorn")) {
            checkUnlock("stairswood" + wood);
            checkUnlock(wood + "_slab");
            checkUnlock(wood + "_stockade");
        }
        for (String color : List.of("white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
                "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black")) {
            checkUnlock(color + "_shaded_glass");
            checkUnlock("brewbag_dyed_" + color);
        }
        for (String plant : List.of("poppy", "dandelion", "dead_bush")) {
            for (String payload : List.of("webs", "ink", "thorns", "sprouting")) {
                checkUnlock("plant_mine_" + plant + "_" + payload);
            }
        }
        for (String piece : List.of("hat", "coat", "leggings", "boots")) {
            for (String finish : List.of("", "_silvered", "_dawn")) {
                checkUnlock("werewolf_hunter_" + piece + finish + "_dyed");
            }
        }
    }

    private static void checkUnlock(final String id) throws IOException {
        final var recipe = resource("recipe/" + id);
        final var book = resource("advancement/recipes/misc/" + id);
        final var recipes = book.getAsJsonObject("rewards").getAsJsonArray("recipes");
        assertEquals(1, recipes.size(), id);
        assertEquals("warlockery:" + id, recipes.get(0).getAsString(), id);
        final var criteria = book.getAsJsonObject("criteria");
        final var requirements = book.getAsJsonArray("requirements");
        assertEquals(1, requirements.size(), id);
        final var alternatives = requirements.get(0).getAsJsonArray();
        assertTrue(alternatives.asList().stream().map(key -> criteria.getAsJsonObject(key.getAsString()))
            .anyMatch(condition -> {
                if (!condition.get("trigger").getAsString().equals("minecraft:inventory_changed")) return false;
                final var ingredient = condition.getAsJsonObject("conditions").getAsJsonArray("items")
                    .get(0).getAsJsonObject().get("items");
                if (recipe.has("key")) {
                    return recipe.getAsJsonObject("key").entrySet().stream()
                        .anyMatch(entry -> entry.getValue().equals(ingredient));
                }
                return recipe.get(recipe.has("target") ? "target" : "input").equals(ingredient);
            }), "No ingredient unlock for " + id);
    }
}
