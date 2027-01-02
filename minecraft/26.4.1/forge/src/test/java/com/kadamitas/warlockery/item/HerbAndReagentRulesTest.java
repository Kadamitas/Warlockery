package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.crafting.SilverVatFurnaceObserver;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class HerbAndReagentRulesTest {
    private static JsonObject data(String path) throws IOException {
        return JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/warlockery", path + ".json"))).getAsJsonObject();
    }

    @Test
    void silverChecksOnlyAnIncreaseInKnownOutput() {
        assertFalse(SilverVatFurnaceObserver.outputIncreased(-1, 7));
        assertFalse(SilverVatFurnaceObserver.outputIncreased(7, 7));
        assertFalse(SilverVatFurnaceObserver.outputIncreased(7, 2));
        assertTrue(SilverVatFurnaceObserver.outputIncreased(0, 1));
        assertTrue(SilverVatFurnaceObserver.outputIncreased(2, 9));
    }

    @Test
    void ashAndCatalystYieldsAndPasteFormats() throws IOException {
        for (int pairs = 1; pairs <= 4; pairs++) {
            var ash = data("recipe/bone_meal_with_" + 2 * pairs + "_wood_ash");
            assertEquals(1 + 2 * pairs, ash.getAsJsonArray("ingredients").size());
            assertEquals(3 + pairs, ash.getAsJsonObject("result").get("count").getAsInt());
        }
        for (String suffix : new String[]{"", "_duplicate"}) {
            assertEquals(2, data("recipe/ingredient_nullcatalyst" + suffix).getAsJsonObject("result").get("count").getAsInt());
        }
        var paste = data("recipe/ingredient_annointing_paste");
        assertEquals("minecraft:crafting_shapeless", paste.get("type").getAsString());
        assertEquals(4, paste.getAsJsonArray("ingredients").size());
        var batch = data("recipe/ingredient_annointing_paste_batch");
        assertEquals("minecraft:water_bucket", batch.getAsJsonObject("key").get("W").getAsString());
        assertEquals(4, batch.getAsJsonObject("result").get("count").getAsInt());
    }

    @Test
    void bottledSpiritAndBucketRemainSeparate() throws IOException {
        var spirit = data("warlockery_machine/distill_condensed_fear");
        assertEquals("warlockery:brew_flowing_spirit", spirit.getAsJsonArray("inputs").get(0).getAsJsonObject().get("ingredient").getAsString());
        for (int slot = 2; slot <= 3; slot++) {
            var output = spirit.getAsJsonArray("outputs").get(slot).getAsJsonObject();
            assertEquals("warlockery:brew_hollow_tears", output.get("item").getAsString());
            assertEquals(4, output.get("count").getAsInt());
        }
        assertEquals("warlockery:bucketspirit", data("warlockery_machine/distill_condensed_fear_from_bucket")
            .getAsJsonArray("inputs").get(0).getAsJsonObject().get("ingredient").getAsString());
        assertEquals(1800, data("warlockery_machine/cauldron_drop_of_luck").get("altar_power").getAsInt());
        assertEquals(3000, data("warlockery_machine/cauldron_drop_of_luck_with_rabbit_foot").get("altar_power").getAsInt());
    }
}
