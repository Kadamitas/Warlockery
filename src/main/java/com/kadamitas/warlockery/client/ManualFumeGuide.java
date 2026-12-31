package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.client.ManualArticleCatalog.Article;
import com.kadamitas.warlockery.client.ManualArticleCatalog.Pictogram;
import com.kadamitas.warlockery.client.ManualBookLinks.Reference;
import com.kadamitas.warlockery.item.manual.ManualProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** The oven book uses the same bundled recipes for its lookup and each detailed page. */
final class ManualFumeGuide {
    private static final List<Row> ROWS = List.of(
        "oven_saplings", "oven_fume_breath_of_the_goddess", "oven_fume_hint_of_rebirth",
        "oven_rowan_sapling", "oven_hawthorn_sapling", "oven_alder_sapling",
        "oven_acacia_sapling", "oven_dark_oak_sapling", "oven_other_saplings"
    ).stream().map(ManualFumeGuide::row).toList();

    private ManualFumeGuide() {}

    static List<Reference> references(final ManualProfile profile) {
        return ROWS.stream().map(row -> row.target(profile)).toList();
    }

    static Article article(final ManualProfile profile) {
        final String key = profile.translatedSectionKey("saplings");
        final var body = Component.translatable(key, name("ingredient_clay_jar"), name("ingredient_ash_wood"));
        body.append("\n");
        for (final Row row : ROWS) {
            final Reference target = row.target(profile);
            body.append("\n");
            for (int i = 0; i < row.plants().size(); i++) {
                if (i != 0) body.append(", ");
                body.append(link(target, row.plants().get(i)));
            }
            body.append(" → ").append(link(target, row.result()));
        }
        body.append("\n\n").append(Component.translatable(key + ".uses",
            name("ingredient_breath_of_the_goddess"), name("ingredient_whiff_of_magic"),
            name("ingredient_tear_of_the_goddess"), name("brew_sleeping"),
            name("ingredient_odour_of_purity"), name("ingredient_fanciful_thread"),
            name("ingredient_reek_of_misfortune"), name("ingredient_tormented_twine")));
        return new Article(ManualBookLinks.append(body, profile, "saplings"), Map.of(), List.of(
            new Pictogram("warlockery:alchemical_oven", 1),
            new Pictogram("warlockery:ingredient_clay_jar", 1),
            new Pictogram("warlockery:ingredient_ash_wood", 1)));
    }

    private static Component name(final String path) {
        return ManualArticleCatalog.ingredientName("warlockery:" + path);
    }

    private static Component link(final Reference target, final String item) {
        // Whiff of Magic and Foul Fume have other sources. Pin both names to this sapling recipe.
        return ManualBookLinks.link(ManualArticleCatalog.ingredientName(item), target);
    }

    private static Row row(final String recipe) {
        final var data = ManualArticleCatalog.machineData(recipe);
        final String input = data.getAsJsonArray("inputs").get(0).getAsJsonObject().get("ingredient").getAsString();
        final var outputs = data.getAsJsonArray("outputs");
        // Output zero is the ash. When present, output one is the chance to collect a fume.
        final String result = outputs.get(outputs.size() > 1 ? 1 : 0).getAsJsonObject().get("item").getAsString();
        return new Row("machine_recipe_" + recipe, plants(input), result);
    }

    private static List<String> plants(final String input) {
        if (!input.startsWith("#")) return List.of(input);
        final Identifier tag = Identifier.parse(input.substring(1));
        final var data = ManualArticleCatalog.resource("/data/" + tag.getNamespace() + "/tags/item/" + tag.getPath() + ".json");
        final var plants = new ArrayList<String>();
        data.getAsJsonArray("values").forEach(value -> plants.add(value.getAsString()));
        return List.copyOf(plants);
    }

    private record Row(String section, List<String> plants, String result) {
        Reference target(final ManualProfile profile) {
            return new Reference(profile, section);
        }
    }
}
