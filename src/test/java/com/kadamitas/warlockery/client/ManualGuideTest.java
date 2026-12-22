package com.kadamitas.warlockery.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.kadamitas.warlockery.item.manual.ManualProfile;
import com.kadamitas.warlockery.item.manual.ManualProgress;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class ManualGuideTest {
    private static final Path RESOURCES = Path.of("src/main/resources");

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void bookGuideReachesEveryVolumeAndItsCraftingPreview() {
        final Set<String> volumes = ManualProfile.profiles().stream()
            .filter(book -> book.sections().contains("preamble"))
            .map(ManualProfile::id).collect(Collectors.toSet());
        assertEquals(15, volumes.size());
        for (final ManualProfile book : ManualProfile.profiles()) {
            if (!volumes.contains(book.id()) || ManualProgress.isObservations(book)) continue;
            final Set<String> linked = new HashSet<>();
            for (final String section : book.sectionsInChapter("book_guide", book.sections())) {
                for (final var link : ManualBookLinks.references(book, section)) {
                    final String id = link.profile().id();
                    assertEquals(link, ManualBookLinks.decode(link.id()).orElseThrow());
                    assertEquals("crafting_" + id, link.recipeView().sections().getFirst());
                    assertTrue(Files.isRegularFile(RESOURCES.resolve("data/warlockery/recipe/" + id + ".json")), id);
                    linked.add(id);
                }
            }
            assertEquals(volumes, linked, book.id());
        }
    }

    @Test
    void everyBookOpensWithAnIllustratedProjectAndHelp() throws IOException {
        final var languages = RESOURCES.resolve("assets/warlockery/lang");
        final Set<String> required = new HashSet<>();
        for (final var book : ManualProfile.profiles()) {
            if (book.id().equals("ingredient_vbook_page")) continue;
            assertEquals("preamble", book.sections().getFirst(), book.id());
            required.add(book.translatedTitleKey());
            required.add(book.translatedSectionKey("preamble"));
            required.add(book.translatedSectionKey("trouble"));
            if (ManualProgress.isObservations(book)) {
                assertEquals("vampire_level_1", book.sections().get(3));
                assertTrue(ManualArticleCatalog.article(book, "preamble").body().getString().contains(
                    net.minecraft.network.chat.Component.translatable("manual.warlockery.trouble.title").getString()));
            } else {
                assertTrue(book.chapters().getFirst().sections().contains("trouble"), book.id());
            }
            assertTrue(ManualArticleCatalog.article(book, "preamble").hasPictograms(), book.id());
        }
        try (var files = Files.list(languages)) {
            for (var file : files.filter(path -> path.toString().endsWith(".json")).toList()) {
                var text = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                for (String key : required) {
                    assertTrue(text.has(key) && !text.get(key).getAsString().isBlank(), file + " " + key);
                }
            }
        }
    }

    @Test
    void everyCreatureHasAnIllustratedEntryAndEveryOrdinaryRecipeHasAPage() throws IOException {
        final var creatures = ManualProfile.find("ingredient_book_creatures").orElseThrow();
        final Set<String> entries = creatures.sections().stream().filter(s -> s.startsWith("mob_")).collect(Collectors.toSet());
        final Set<String> eggs;
        try (var files = Files.list(RESOURCES.resolve("assets/warlockery/items"))) {
            eggs = files.map(path -> path.getFileName().toString()).filter(name -> name.endsWith("_spawn_egg.json"))
                .map(name -> "mob_" + name.substring(0, name.length() - "_spawn_egg.json".length())).collect(Collectors.toSet());
        }
        assertTrue(eggs.contains("mob_village_guard"));
        assertEquals(eggs, entries);
        for (final var section : entries) {
            assertTrue(ManualArticleCatalog.article(creatures, section).hasPictograms(), section);
        }
        final var recipes = ManualProfile.profiles().stream().flatMap(book -> book.sections().stream())
            .filter(section -> section.startsWith("crafting_"))
            .map(section -> section.substring("crafting_".length())).collect(Collectors.toSet());
        try (var files = Files.list(RESOURCES.resolve("data/warlockery/recipe"))) {
            for (var path : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                final String name = path.getFileName().toString().replace(".json", "");
                // These recipes preserve stack data. Their inputs are explained in Conjuration.
                final var lesson = switch (name) {
                    case "archfiends_urn_upgrade" -> "archfiends_urn";
                    case "sign_contract" -> "ingredient_contract";
                    default -> null;
                };
                if (lesson == null) {
                    assertTrue(recipes.contains(name), name);
                } else {
                    final var conjuration = ManualProfile.find("ingredient_book_burning").orElseThrow();
                    assertTrue(conjuration.sections().contains(lesson), name);
                }
            }
        }
    }

    @Test
    void recipeUnlocksMatchTheInstalledMinecraftVersion() throws IOException {
        final var folder = RESOURCES.resolve("data/warlockery/advancement/recipes/misc");
        final var example = JsonParser.parseString(Files.readString(folder.resolve("ingredient_book_getting_started.json")));
        final var field = example.getAsJsonObject().getAsJsonObject("criteria").getAsJsonObject("has_the_recipe")
            .getAsJsonObject("conditions").has("recipes") ? "recipes" : "recipe";
        for (var book : ManualProfile.profiles()) {
            for (var section : book.sections()) {
                if (!section.startsWith("crafting_")) continue;
                final var id = section.substring("crafting_".length()).replace("ingredient_soft_clay_jar", "ingredient_clay_jar_soft");
                final var unlock = JsonParser.parseString(Files.readString(folder.resolve(id + ".json"))).getAsJsonObject();
                final var conditions = unlock.getAsJsonObject("criteria").getAsJsonObject("has_the_recipe").getAsJsonObject("conditions");
                assertTrue(conditions.has(field), id);
                assertEquals("warlockery:" + id, conditions.get(field).getAsString(), id);
                assertEquals("warlockery:" + id, unlock.getAsJsonObject("rewards").getAsJsonArray("recipes").get(0).getAsString(), id);
            }
        }
    }

    @Test
    void everyLanguageHasTheFieldGuidesAndLiteralEscapePhrases() throws IOException {
        try (var files = Files.list(RESOURCES.resolve("assets/warlockery/lang"))) {
            for (var path : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                final var text = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                for (var id : Set.of("creatures", "villages", "worlds")) {
                    final var book = ManualProfile.find("ingredient_book_" + id).orElseThrow();
                    for (var chapter : book.chapters()) assertTrue(text.has(chapter.titleKey()), chapter.titleKey());
                    for (var section : book.sections()) {
                        for (String key : java.util.List.of(book.translatedSectionKey(section), book.translatedSectionTitleKey(section))) {
                            assertTrue(text.has(key) && !text.get(key).getAsString().isBlank(), path + " " + key);
                        }
                    }
                }
                for (var key : Set.of("worlds.mirror_exit", "onboarding.escape", "symbology.mirrorblock")) {
                    final var page = text.get("manual.warlockery." + key).getAsString().lines().toList();
                    assertTrue(page.contains("Mirror, mirror, send me home"), path + " " + key);
                    assertTrue(page.contains("Mirror, mirror, I give up"), path + " " + key);
                }
                assertTrue(!text.get("item.warlockery.mirror").equals(text.get("item.warlockery.mirrorblock")), path.toString());
            }
        }
    }

    @Test
    void lessonsUseTheNamesPrintedOnBottlesAndSpellsInEveryLanguage() throws IOException {
        try (var files = Files.list(RESOURCES.resolve("assets/warlockery/lang"))) {
            for (var path : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                final var text = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                final var lessons = java.util.Map.of(
                    "item.warlockery.brew_sleeping", Set.of("worlds.dream_entry", "brew.guide.sleeping", "conjuration.spirit_world_entry"),
                    "item.warlockery.ingredient_brew_sleep", Set.of("conjuration.spirit_world_entry"),
                    "message.warlockery.symbol.spell.witchlight", Set.of("symbology.mysticbranch", "symbology.sign_witchlight", "rite.infuse_mystic_branch"));
                lessons.forEach((key, sections) -> {
                    final var label = text.get(key).getAsString();
                    assertTrue(!label.isBlank(), path + " " + key);
                    for (var section : sections) {
                        final var page = text.get("manual.warlockery." + section).getAsString();
                        assertTrue(page.contains(label), path + " " + section + " needs " + label);
                    }
                });
                final var ladder = text.get("item.warlockery.hex_ladder").getAsString();
                assertTrue(text.get("ritual.warlockery.bind_witch_ladder.title").getAsString().contains(ladder), path + " " + ladder);
            }
        }
    }

    @Test
    void firstProjectsLinkToTheActualSourceOfEachMaterial() {
        final var paths = java.util.Map.ofEntries(
            java.util.Map.entry("seedsbelladonna", "onboarding_seeds"),
            java.util.Map.entry("ingredient_clay_jar", "crafting_ingredient_clay_jar_from_smelting"),
            java.util.Map.entry("ingredient_ash_wood", "crafting_ingredient_ash_wood_from_smelting"),
            java.util.Map.entry("ingredient_gypsum", "machine_recipe_distill_vitriol"),
            java.util.Map.entry("ingredient_tear_of_the_goddess", "machine_recipe_distill_magic"),
            java.util.Map.entry("ingredient_drop_of_luck", "machine_recipe_cauldron_drop_of_luck"),
            java.util.Map.entry("ingredient_happenstance_oil", "oil"),
            java.util.Map.entry("ingredient_heartwood_splinter", "splinter"),
            java.util.Map.entry("ingredient_necro_stone", "rite_necrostone"),
            java.util.Map.entry("raw_silver", "metals"),
            java.util.Map.entry("ingredient_delvealloynugget", "metals"),
            java.util.Map.entry("bloodrose", "plant_blood_rose"),
            java.util.Map.entry("bloodedwool", "crafting_bloodedwool"),
            java.util.Map.entry("earth_guard_doll", "crafting_earth_guard_doll"));
        paths.forEach((item, section) -> {
            final var source = ManualIngredientGuide.source("warlockery:" + item).orElseThrow();
            assertEquals(section, source.section(), item);
            assertTrue(source.ingredient());
            assertEquals(source, ManualBookLinks.decode(source.id()).orElseThrow());
        });
    }

    @Test
    void ingredientHelpCannotOpenLockedPages() {
        final var book = ManualProfile.find("vampirebook").orElseThrow();
        final var locked = new ManualBookLinks.Reference(book, "vampire_level_10", true);
        assertTrue(ManualBookLinks.decode(locked.id()).isEmpty());
    }

    @Test
    void starterRecipesFitTheInventoryAndKeepTheFlowerBannerRecipeDistinct() throws IOException {
        final Path recipes = RESOURCES.resolve("data/warlockery/recipe");
        final var guide = JsonParser.parseString(Files.readString(
            recipes.resolve("ingredient_book_getting_started.json"))).getAsJsonObject();
        assertEquals("minecraft:crafting_shapeless", guide.get("type").getAsString());
        assertEquals(java.util.List.of("#minecraft:small_flowers", "#minecraft:small_flowers", "minecraft:paper"),
            guide.getAsJsonArray("ingredients").asList().stream().map(value -> value.getAsString()).sorted().toList());
        final var wool = JsonParser.parseString(Files.readString(recipes.resolve("bloodedwool.json"))).getAsJsonObject();
        assertEquals("warlockery:bloodedwool", wool.getAsJsonObject("result").get("id").getAsString());
        assertEquals(java.util.List.of("#minecraft:wool", "warlockery:ingredient_warm_blood"),
            wool.getAsJsonArray("ingredients").asList().stream().map(value -> value.getAsString()).sorted().toList());
    }

    @Test
    void starterLessonsAndRecipePagesHaveTitlesAndSources() throws IOException {
        final var english = JsonParser.parseString(Files.readString(
            RESOURCES.resolve("assets/warlockery/lang/en_us.json"))).getAsJsonObject();
        final Path data = RESOURCES.resolve("data/warlockery");
        for (final ManualProfile book : ManualProfile.profiles()) {
            for (final String section : book.sections()) {
                final String page = book.id() + "/" + section;
                for (final var link : ManualBookLinks.references(book, section)) {
                    assertTrue(link.profile().sections().contains(link.section()), page);
                }
                if (section.startsWith("crafting_")) {
                    final String recipe = section.equals("crafting_ingredient_soft_clay_jar")
                        ? "ingredient_clay_jar_soft" : section.substring("crafting_".length());
                    assertTrue(Files.isRegularFile(data.resolve("recipe/" + recipe + ".json")), page);
                } else if (section.startsWith("machine_recipe_")) {
                    final String recipe = section.substring("machine_recipe_".length());
                    assertTrue(Files.isRegularFile(data.resolve("warlockery_machine/" + recipe + ".json")), page);
                } else if (section.startsWith("onboarding_") || section.equals("preamble")
                    || section.equals("trouble") || book.titleKey().equals("start")
                    || section.equals("oil") || section.equals("splinter")) {
                    assertTrue(english.has(book.translatedSectionKey(section)), page);
                } else {
                    continue;
                }
                assertTrue(english.has(book.translatedSectionTitleKey(section)), page);
            }
        }
    }
}
