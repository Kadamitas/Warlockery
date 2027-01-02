package com.kadamitas.warlockery.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

final class ClassicMagicItemTest {
    @Test
    void brewBagUsesEightGesturesWithoutMovingExistingSavedBrews() {
        final float[][] gestures = {
            {0, -7}, {0, 7}, {7, 0}, {-7, 0}, {3.5F, -3.5F}, {-3.5F, 3.5F}, {-3.5F, -3.5F}, {3.5F, 3.5F}
        };
        final int[] saved = {1, 7, 5, 3, 2, 6, 0, 8};
        for (int i = 0; i < gestures.length; i++) {
            assertEquals(saved[i], BrewSatchelItem.pocketAt(i));
            assertEquals(saved[i], BrewSatchelItem.direction(gestures[i][0], gestures[i][1]));
        }
        assertEquals(-1, BrewSatchelItem.direction(6.99F, 3.49F));
        assertEquals(4, BrewSatchelItem.pocketAt(8));
    }

    @Test
    void dustGrowthClampsAtFifty() {
        assertEquals(42.0, GraveyardDustItem.boostedHealth(40.0));
        assertEquals(50.0, GraveyardDustItem.boostedHealth(49.0));
        assertEquals(50.0, GraveyardDustItem.boostedHealth(50.0));
    }

    @Test
    void infernalAnimusIsATwoDoseBatchWithEitherPotionContainer() throws IOException {
        for (final String suffix : List.of("", "_splash")) {
            final JsonObject brew = resource("warlockery_machine/kettle_infernal_animus" + suffix);
            assertEquals(4000, brew.get("altar_power").getAsInt());
            assertEquals(6, brew.getAsJsonArray("inputs").size());
            assertEquals(suffix.isEmpty() ? "minecraft:potion" : "minecraft:splash_potion",
                brew.getAsJsonArray("inputs").get(1).getAsJsonObject().get("ingredient").getAsString());
            final var result = brew.getAsJsonArray("outputs").get(0).getAsJsonObject();
            assertEquals("warlockery:ingredient_infernal_animus", result.get("item").getAsString());
            assertEquals(2, result.get("count").getAsInt());
        }
    }

    @Test
    void standingMirrorComesFromRiteAndHasAHandheldRoute() throws IOException {
        final var rite = resource("ritual/infuse_mirror");
        assertEquals(2000, rite.get("power").getAsInt());
        assertEquals("warlockery:mirrorblock", rite.get("target").getAsString());
        final var hand = resource("recipe/handheld_mirror");
        assertEquals(rite.get("target"), hand.getAsJsonArray("ingredients").get(0));
        assertEquals("warlockery:mirror", hand.getAsJsonObject("result").get("id").getAsString());
    }

    @Test
    void alternativeRecipesUnlockAndPreserveTheResult() throws IOException {
        for (final String id : List.of("brewbag", "chalice", "candelabra", "ingredient_pentacle",
                "glass_goblet", "alluringskull")) {
            final String classic = id + "_classic";
            final var recipe = resource("recipe/" + classic);
            assertEquals(resource("recipe/" + id).get("result"), recipe.get("result"));
            assertTrue(recipe.getAsJsonArray("pattern").size() == 3);
            assertEquals("warlockery:" + classic, resource("advancement/recipes/misc/" + classic)
                .getAsJsonObject("rewards").getAsJsonArray("recipes").get(0).getAsString());
        }
        assertEquals("minecraft:diamond", resource("recipe/ingredient_pentacle_classic")
            .getAsJsonObject("key").get("D").getAsString());
        for (final String id : List.of("chalice", "candelabra")) {
            assertEquals("warlockery:ingredient_attuned_stone",
                resource("recipe/" + id + "_classic").getAsJsonObject("key").get("A").getAsString());
        }
    }

    private static JsonObject resource(final String name) throws IOException {
        final Path path = Path.of("src/main/resources/data/warlockery", name + ".json");
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }
}
