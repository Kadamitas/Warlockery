package com.kadamitas.warlockery.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class GarbAssetsTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/warlockery");

    private static JsonObject read(final String path) throws IOException {
        return JsonParser.parseString(Files.readString(ASSETS.resolve(path + ".json"))).getAsJsonObject();
    }

    @Test
    void clothingIconsTintTheirExistingLayerAndStayUnchangedUntilDyed() throws IOException {
        for (final String id : List.of("warlockhat", "warlockrobe", "necromancerrobe", "barkbelt", "bitingbelt",
                "iceslippers", "seepingshoes", "vampirehat", "vampirecoat", "vampirelegs", "vampireboots",
                "vampirecoat_female", "vampirelegs_kilt", "vampirehelmet", "vampirechaincoat", "vampirechaincoat_female")) {
            final var model = read("items/" + id).getAsJsonObject("model");
            final var tint = model.getAsJsonArray("tints").get(0).getAsJsonObject();
            assertEquals("minecraft:dye", tint.get("type").getAsString(), id);
            assertEquals(0xFFFFFFFF, tint.get("default").getAsInt(), id);
            final var mesh = read("models/" + model.get("model").getAsString().replace("warlockery:", ""));
            final var texture = mesh.getAsJsonObject("textures").get("layer0").getAsString().replace("warlockery:", "");
            assertTrue(Files.isRegularFile(ASSETS.resolve("textures/" + texture + ".png")), id);
        }
    }

    @Test
    void leatherGarmentsRestoreTheirIndividualColorAfterWashing() throws IOException {
        final var colors = Map.of("iceslippers", 0x77A9FF, "seepingshoes", 0x226633,
            "ruby_slippers", 0xDD0000, "bitingbelt", 0x281A13, "barkbelt", 0x6A5534);
        for (final var entry : colors.entrySet()) {
            final String id = entry.getKey();
            final var layers = read("equipment/" + id).getAsJsonObject("layers");
            final var slots = List.of(id.endsWith("belt") ? "humanoid_leggings" : "humanoid", "humanoid_baby");
            for (final var slot : slots) {
                final var parts = layers.getAsJsonArray(slot);
                final var base = parts.get(0).getAsJsonObject();
                assertEquals("minecraft:leather", base.get("texture").getAsString(), id);
                assertEquals(entry.getValue().intValue(), base.getAsJsonObject("dyeable").get("color_when_undyed").getAsInt(), id);
                assertEquals("minecraft:leather_overlay", parts.get(1).getAsJsonObject().get("texture").getAsString(), id);
            }
        }
        assertFalse(read("items/ruby_slippers").getAsJsonObject("model").has("tints"));
    }

    @Test
    void adultBabyAndLeggingOutfitLayersHaveAnOpaqueWhiteFallback() throws IOException {
        for (final String outfit : List.of("circle_mage", "necromancer_robes", "vampire_court",
                "vampire_court_feminine", "vampire_chain", "vampire_chain_feminine")) {
            final var layers = read("equipment/" + outfit).getAsJsonObject("layers");
            assertTrue(layers.has("humanoid") && layers.has("humanoid_baby"), outfit);
            if (outfit.startsWith("vampire_court")) assertTrue(layers.has("humanoid_leggings"), outfit);
            for (final String name : layers.keySet()) {
                final var layer = layers.getAsJsonArray(name).get(0).getAsJsonObject();
                assertEquals(0xFFFFFF, layer.getAsJsonObject("dyeable").get("color_when_undyed").getAsInt(), outfit);
                final String texture = layer.get("texture").getAsString().replace("warlockery:", "");
                assertTrue(Files.isRegularFile(ASSETS.resolve("textures/entity/equipment/" + name + "/" + texture + ".png")),
                    outfit + " " + name);
            }
        }
    }
}
