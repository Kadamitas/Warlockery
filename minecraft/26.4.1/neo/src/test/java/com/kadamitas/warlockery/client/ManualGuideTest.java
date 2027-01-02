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
import net.minecraft.network.chat.Component;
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
        assertEquals(16, volumes.size());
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
    void everyBookLeadsFromItsIntroductionToAnIllustratedFirstLessonAndHelp() throws IOException {
        final var languages = RESOURCES.resolve("assets/warlockery/lang");
        final Set<String> required = new HashSet<>();
        for (final var book : ManualProfile.profiles()) {
            if (book.id().equals("ingredient_vbook_page")) continue;
            final var introduction = book.chapters().getFirst();
            assertEquals("introduction", introduction.id(), book.id());
            assertEquals("preamble", introduction.sections().getFirst(), book.id());
            assertEquals(book.translatedSectionTitleKey("preamble"), introduction.titleKey(), book.id());
            final String lesson = book.sections().get(1);
            final var routes = ManualBookLinks.references(book, "preamble");
            assertTrue(routes.size() >= 2 && routes.size() <= 5, book.id());
            assertEquals(routes.size(), Set.copyOf(routes).size(), book.id());
            assertTrue(routes.contains(new ManualBookLinks.Reference(book, lesson)), book.id());
            assertEquals(lesson, routes.getFirst().section());
            for (final var link : routes) {
                assertEquals(link, ManualBookLinks.decode(link.id()).orElseThrow(), book.id());
                ManualBookLinks.routeKey(book, link.section()).ifPresent(required::add);
                if (ManualProgress.isObservations(book)) {
                    assertTrue(book.sections().subList(0, 4).contains(link.section()));
                }
            }
            if (book.sections().contains("field_index")) {
                required.add(book.translatedSectionKey("field_index"));
                required.add(book.translatedSectionTitleKey("field_index"));
            }
            required.add(book.translatedTitleKey());
            required.add(introduction.titleKey());
            required.add(book.translatedSectionKey("preamble"));
            required.add(book.translatedSectionKey(lesson));
            required.add(book.translatedSectionTitleKey(lesson));
            required.add(book.translatedSectionKey("trouble"));
            assertTrue(ManualArticleCatalog.article(book, lesson).hasPictograms(), book.id());
            if (ManualProgress.isObservations(book)) {
                assertEquals("nami", lesson);
                assertEquals("vampire_level_1", book.sections().get(3));
                assertTrue(ManualArticleCatalog.article(book, lesson).body().getString().contains(
                    net.minecraft.network.chat.Component.translatable("manual.warlockery.trouble.title").getString()));
            } else {
                assertEquals("first_project", lesson, book.id());
                if (book.id().equals("ingredient_book_villages")) {
                    assertEquals("trade", book.chapterFor("trouble").id());
                } else {
                    assertTrue(book.chapterFor(lesson).sections().contains("trouble"), book.id());
                }
            }
        }
        try (var files = Files.list(languages)) {
            for (var file : files.filter(path -> path.toString().endsWith(".json")).toList()) {
                var text = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                if (file.getFileName().toString().equals("en_us.json")) {
                    assertEquals("Introduction", text.get("manual.warlockery.preamble.title").getAsString());
                }
                for (var book : ManualProfile.profiles()) {
                    if (book.id().equals("ingredient_vbook_page")) continue;
                    String name = text.get(book.translatedTitleKey()).getAsString();
                    assertEquals(name, text.get("item.warlockery." + book.id()).getAsString(), file + " " + book.id());
                    assertTrue(name.replace('\u00a0', ' ').matches("Warlockery *[:：] *\\S.*"), file + " " + name);
                }
                for (String key : required) {
                    assertTrue(text.has(key) && !text.get(key).getAsString().isBlank(), file + " " + key);
                }
            }
        }
    }

    @Test
    void lookupPagesUseRealChaptersAndUnambiguousRecipes() {
        final var sizes = java.util.Map.of("herbology", 19, "distilling", 10, "symbology", 31,
            "codex", 10, "circles", 8, "biomes", 7, "biomes_extended", 7, "creatures", 6, "satchel", 16);
        for (final var book : ManualProfile.profiles()) {
            assertEquals(sizes.containsKey(book.titleKey()), book.sections().contains("field_index"), book.id());
            if (!sizes.containsKey(book.titleKey())) continue;
            final var links = ManualBookLinks.references(book, "field_index");
            assertEquals(sizes.get(book.titleKey()).intValue(), Set.copyOf(links).size(), book.id());
            assertEquals(links.size(), Set.copyOf(links).size());
            for (final var link : links) {
                assertEquals(book, link.profile());
                assertEquals(link, ManualBookLinks.decode(link.id()).orElseThrow());
                if (!book.indexesIndividualEntries()) {
                    assertEquals(book.chapterFor(link.section()).sections().getFirst(), link.section());
                }
            }
        }
        final var fumes = ManualProfile.find("ingredient_book_oven").orElseThrow();
        final var ovens = ManualFumeGuide.references(fumes);
        assertEquals(9, Set.copyOf(ovens).size());
        assertTrue(ManualArticleCatalog.article(fumes, "saplings").hasPictograms());
        for (var oven : ovens) {
            assertEquals(oven, ManualBookLinks.decode(oven.id()).orElseThrow());
            assertTrue(oven.section().startsWith("machine_recipe_oven_"));
        }
        final var codex = ManualProfile.find("cauldronbook").orElseThrow();
        assertTrue(ManualBookLinks.references(codex, "kettle").stream()
            .anyMatch(link -> link.section().equals("brew_entry_fire_resistance")));
        final var infusions = ManualProfile.find("ingredient_book_infusions").orElseThrow();
        assertTrue(ManualBookLinks.references(infusions, "preamble")
            .contains(new ManualBookLinks.Reference(codex, "field_index")));
    }

    @Test
    void bothTribesComeBeforeTradeAndServitude() throws IOException {
        final var book = ManualProfile.find("ingredient_book_villages").orElseThrow();
        final var starter = ManualProfile.find("ingredient_book_getting_started").orElseThrow();
        final var text = JsonParser.parseString(Files.readString(RESOURCES.resolve("assets/warlockery/lang/en_us.json"))).getAsJsonObject();
        assertEquals("Warlockery: Hobs and Goblins", text.get(book.translatedTitleKey()).getAsString());
        assertEquals(java.util.List.of("first_project", "hobgoblins", "trade", "binding", "miners"),
            ManualBookLinks.references(book, "preamble").stream().map(ManualBookLinks.Reference::section).toList());
        assertTrue(!ManualArticleCatalog.article(book, "trade").hasPictograms());
        assertEquals(java.util.List.of("tree_farm", "replanting"), book.chapterFor("tree_farm").sections());
        assertTrue(ManualBookLinks.references(book, "miners").stream().anyMatch(link -> link.section().equals("tree_farm")));
        assertTrue(ManualArticleCatalog.article(book, "tree_farm").hasPictograms());
        final var circles = ManualProfile.find("ingredient_book_circle_magic").orElseThrow();
        final var plot = new ManualBookLinks.Reference(book, "tree_farm");
        assertTrue(ManualArticleCatalog.article(circles, "rite_bind_statue_player").body().getSiblings().stream()
            .anyMatch(part -> part.getStyle().getClickEvent() instanceof net.minecraft.network.chat.ClickEvent.Custom click
                && ManualBookLinks.decode(click.id()).filter(plot::equals).isPresent()));
        assertTrue(ManualQuarryDiagram.height(ManualLayout.calculate(640, 400)) > 0);
        assertEquals(0, ManualQuarryDiagram.height(ManualLayout.calculate(300, 180)));
        assertEquals("Warlockery: Hobs and Goblins", text.get("item.warlockery." + book.id()).getAsString());
        assertEquals(java.util.List.of("introduction", "trade", "patron", "quarry", "smelting"),
            book.chapters().stream().limit(5).map(ManualProfile.Chapter::id).toList());
        assertEquals(java.util.List.of("preamble", "first_project", "goblin_huts", "hobgoblins", "caravans"),
            book.chapters().getFirst().sections());
        assertTrue(text.get(book.translatedSectionKey("preamble")).getAsString().contains("Quillshot"));
        assertTrue(text.get(book.translatedSectionKey("hobgoblins")).getAsString().contains("Anvilbeak"));
        assertTrue(book.sections().containsAll(Set.of("miners", "crafting_servitude_collar", "assign_workers",
            "smelter", "pit_corners", "release")));
        for (String section : Set.of("shops", "wool", "guard", "trust", "defense")) {
            assertTrue(!book.sections().contains(section));
            assertEquals("town", starter.chapterFor(section).id());
        }
    }

    @Test
    void satchelOpensOnFootwearAndReusesTheIllustratedItemLessons() {
        final var satchel = ManualProfile.find("ingredient_book_satchel").orElseThrow();
        final var footwear = java.util.List.of("iceslippers", "ruby_slippers", "seepingshoes", "emberstep_slippers");
        assertEquals(footwear, satchel.sectionsInChapter("footwear", satchel.sections()));
        assertEquals(java.util.List.of("iceslippers", "ruby_slippers", "seepingshoes", "emberstep_slippers", "trouble"),
            ManualBookLinks.references(satchel, "first_project").stream().map(ManualBookLinks.Reference::section).toList());
        for (final var item : footwear) {
            assertTrue(ManualBookLinks.references(satchel, "first_project").stream()
                .anyMatch(link -> link.profile() == satchel && link.section().equals(item)), item);
            assertTrue(ManualBookLinks.references(satchel, item).stream().anyMatch(link ->
                link.ingredient() && link.section().equals("crafting_" + item)
                    && ManualBookLinks.decode(link.id()).isPresent()), item);
        }
        assertEquals("crafting_handheld_mirror", ManualIngredientGuide.source("warlockery:mirror").orElseThrow().section());
        assertEquals("crafting_mirror_block", ManualIngredientGuide.source("warlockery:mirrorblock").orElseThrow().section());
        assertEquals("manual.warlockery.symbology.mirrorwall.title", satchel.translatedSectionTitleKey("mirrorwall"));
        for (final String section : satchel.sections()) {
            ManualProfile.itemGuide(section).ifPresent(source -> {
                assertTrue(source != satchel, section);
                if (section.startsWith("ingredient_contract")) {
                    assertEquals("manual.warlockery.use." + section, satchel.translatedSectionKey(section), section);
                    assertTrue(ManualBookLinks.references(satchel, section).stream().anyMatch(link ->
                        link.profile() == source && link.section().equals(section)
                            && ManualBookLinks.decode(link.id()).isPresent()), section);
                } else {
                    assertEquals(source.translatedSectionKey(section), satchel.translatedSectionKey(section), section);
                }
                assertTrue(ManualArticleCatalog.article(satchel, section).hasPictograms(), section);
            });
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
                if (name.startsWith("brewbag_dyed_")) {
                    final var recipe = ManualArticleCatalog.craftingData(name);
                    assertEquals("minecraft:crafting_transmute", recipe.get("type").getAsString(), name);
                    assertEquals("warlockery:brewbag", recipe.get("input").getAsString(), name);
                    final var result = recipe.getAsJsonObject("result");
                    assertEquals("warlockery:brewbag", result.get("id").getAsString(), name);
                    assertTrue(result.getAsJsonObject("components").has("minecraft:dyed_color"), name);
                    final var book = ManualProfile.find("cauldronbook").orElseThrow();
                    assertTrue(book.sections().contains("brewbag"), name);
                    final var english = JsonParser.parseString(Files.readString(
                        RESOURCES.resolve("assets/warlockery/lang/en_us.json"))).getAsJsonObject();
                    final String page = english.get(book.translatedSectionKey("brewbag")).getAsString();
                    assertTrue(page.contains("one dye") && page.contains("water cauldron"), name);
                    continue;
                }
                if (name.startsWith("werewolf_hunter_") && name.endsWith("_dyed")) {
                    final var recipe = ManualArticleCatalog.craftingData(name);
                    final String armor = name.substring(0, name.length() - "_dyed".length());
                    assertEquals("minecraft:crafting_dye", recipe.get("type").getAsString(), name);
                    assertEquals("warlockery:" + armor, recipe.get("target").getAsString(), name);
                    final var book = ManualProfile.find("ingredient_book_infusions").orElseThrow();
                    assertTrue(book.sections().contains(armor), name);
                    final var english = JsonParser.parseString(Files.readString(
                        RESOURCES.resolve("assets/warlockery/lang/en_us.json"))).getAsJsonObject();
                    // Each piece links to the shared care instructions so the same text appears only once.
                    assertTrue(ManualBookLinks.references(book, armor).stream().anyMatch(link ->
                        link.profile() == book && link.section().equals("hunters")
                            && ManualBookLinks.decode(link.id()).isPresent()), name);
                    assertTrue(english.get(book.translatedSectionKey("hunters")).getAsString().contains("with dye"), name);
                    continue;
                }
                if (name.endsWith("_repair") || name.endsWith("_dyed")) {
                    final boolean coffin = name.equals("coffin_dyed") || name.equals("coffinblock_dyed");
                    final var book = ManualProfile.find(coffin ? "ingredient_book_burning" : "ingredient_book_infusions")
                        .orElseThrow();
                    final String section = coffin ? "coffinblock" : "garb_care";
                    assertTrue(book.sections().contains(section), name);
                    final var english = JsonParser.parseString(Files.readString(
                        RESOURCES.resolve("assets/warlockery/lang/en_us.json"))).getAsJsonObject();
                    final String page = english.get(book.translatedSectionKey(section)).getAsString();
                    final var recipe = ManualArticleCatalog.craftingData(name);
                    final String id = "warlockery:" + name.substring(0, name.lastIndexOf('_'));
                    if (name.endsWith("_repair")) {
                        assertEquals("warlockery:clothing_repair", recipe.get("type").getAsString(), name);
                        assertEquals(id, recipe.get("input").getAsString(), name);
                        assertEquals(id, recipe.getAsJsonObject("result").get("id").getAsString(), name);
                        assertTrue(page.contains("Impregnated Leather") && page.contains(recipe.get("material_count").getAsString()), name);
                    } else {
                        assertEquals("minecraft:crafting_dye", recipe.get("type").getAsString(), name);
                        assertEquals(id, recipe.get("target").getAsString(), name);
                        assertTrue(page.contains("with dye") && page.contains("water cauldron"), name);
                    }
                    continue;
                }
                if (name.startsWith("verdant_from_") || name.startsWith("prime_verdant_from_")) {
                    final var book = ManualProfile.find("ingredient_book_herbology").orElseThrow();
                    assertTrue(book.sections().contains("verdant_food"), name);
                    final var english = JsonParser.parseString(Files.readString(
                        RESOURCES.resolve("assets/warlockery/lang/en_us.json"))).getAsJsonObject();
                    final var page = english.get(book.translatedSectionKey("verdant_food")).getAsString();
                    final var ingredients = ManualArticleCatalog.craftingData(name).getAsJsonArray("ingredients");
                    assertEquals(2, ingredients.size(), name);
                    final String catalyst = "ingredient_verdant_catalyst" + (name.startsWith("prime_") ? "_prime" : "");
                    assertEquals("warlockery:" + catalyst, ingredients.get(0).getAsString(), name);
                    assertTrue(page.contains(english.get("item.warlockery." + catalyst).getAsString()), name);
                    continue;
                }
                if (name.equals("bind_compass")) {
                    final var symbology = ManualProfile.find("ingredient_book_wands").orElseThrow();
                    assertTrue(symbology.sections().contains("playercompass"), name);
                    final var english = JsonParser.parseString(Files.readString(
                        RESOURCES.resolve("assets/warlockery/lang/en_us.json"))).getAsJsonObject();
                    final var page = english.get(symbology.translatedSectionKey("playercompass")).getAsString();
                    assertTrue(page.contains(english.get("item.warlockery.sympathetic_vial").getAsString()), name);
                    continue;
                }
                final var lesson = switch (name) {
                    case "combine_rowan_keys" -> "ingredient_door_keyring";
                    case "copy_biome_note" -> "biomenote";
                    case "dream_weaver" -> "device_dream_weaver";
                    case "vampire_book_upgrade" -> "immortal_fragment";
                    case "parasytic_louse_load" -> "louse";
                    case "load_biting_belt" -> "bitingbelt";
                    case "hexing_doll_from_mandrake" -> "hexing_doll";
                    case "blood_link_doll_from_bat_wool" -> "blood_link_doll";
                    case "doll_shelf_from_attuned_stones" -> "fetish_doll_shelf";
                    case "sympathetic_vial_from_bone" -> "sympathetic_vials";
                    case "archfiends_urn_upgrade" -> "archfiends_urn";
                    case "bat_ball_from_snares" -> "ingredient_bat_ball";
                    case "bind_doll", "doll_from_spanish_moss" -> "doll";
                    case "earth_guard_doll_from_feathers" -> "earth_guard_doll";
                    case "water_guard_doll_from_artichokes" -> "water_guard_doll";
                    case "fire_guard_doll_from_ember_moss" -> "fire_guard_doll";
                    case "hunger_guard_doll_from_melons" -> "hunger_guard_doll";
                    case "death_guard_doll_from_diamond_vapour" -> "death_guard_doll";
                    case "tool_mending_doll_from_luck" -> "tool_mending_doll";
                    case "armor_mending_doll_from_luck" -> "armor_mending_doll";
                    case "hex_guard_doll_from_flowers" -> "hex_guard_doll";
                    case "doll_guard_from_hex_guard" -> "doll_guard";
                    case "sign_contract" -> "ingredient_contract";
                    default -> null;
                };
                if (lesson == null) {
                    assertTrue(recipes.contains(name), name);
                } else {
                    final String book = switch (name) {
                        case "copy_biome_note" -> "bookbiomes2";
                        case "vampire_book_upgrade" -> "ingredient_vbook_page";
                        case "load_biting_belt" -> "ingredient_book_infusions";
                        default -> "ingredient_book_burning";
                    };
                    assertTrue(ManualProfile.find(book).orElseThrow().sections().contains(lesson), name);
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
                for (var id : Set.of("creatures", "villages", "worlds", "satchel")) {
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
                    "message.warlockery.symbol.spell.warlocklight", Set.of("symbology.mysticbranch", "symbology.sign_warlocklight", "rite.infuse_mystic_branch"));
                lessons.forEach((key, sections) -> {
                    final var label = text.get(key).getAsString();
                    assertTrue(!label.isBlank(), path + " " + key);
                    for (var section : sections) {
                        final var page = text.get("manual.warlockery." + section).getAsString();
                        assertTrue(page.contains(label), path + " " + section + " needs " + label);
                    }
                });
                final var ladder = text.get("item.warlockery.hex_ladder").getAsString();
                assertTrue(text.get("ritual.warlockery.bind_warlock_ladder.title").getAsString().contains(ladder), path + " " + ladder);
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
    void recipeLinksOpenWithTheUseOrEffectBeforeTheInstructions() throws IOException {
        final var english = JsonParser.parseString(Files.readString(
            RESOURCES.resolve("assets/warlockery/lang/en_us.json"))).getAsJsonObject();
        for (final ManualProfile book : ManualProfile.profiles()) {
            for (final String section : book.sections()) {
                final String key;
                if (section.startsWith("crafting_")) {
                    final var recipe = ManualArticleCatalog.craftingData(section.substring("crafting_".length()));
                    final String output = recipe.getAsJsonObject("result").get("id").getAsString();
                    key = "manual.warlockery.use." + output.substring(output.indexOf(':') + 1);
                } else if (section.startsWith("machine_recipe_")) {
                    final String id = section.substring("machine_recipe_".length());
                    key = (id.startsWith("brazier_") ? "jei.warlockery.effect." : "manual.warlockery.process.") + id;
                } else if (section.startsWith("brew_entry_")) {
                    key = "manual.warlockery.brew.guide." + section.substring("brew_entry_".length());
                } else if (section.startsWith("rite_")) {
                    key = "ritual.warlockery." + section.substring("rite_".length()) + ".description";
                } else {
                    continue;
                }
                final String page = book.id() + "/" + section + " needs " + key;
                assertTrue(english.has(key) && !english.get(key).getAsString().isBlank(), page);
                final String text = ManualArticleCatalog.article(book, section).body().getString();
                assertTrue(text.startsWith(Component.translatable(key).getString() + "\n\n"), page);
            }
        }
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

    @Test
    void combinedGoblinBookTeachesForestryAndReplanting() {
        final var book = ManualProfile.find("ingredient_book_villages").orElseThrow();
        assertEquals(java.util.List.of("tree_farm", "replanting"), book.chapterFor("tree_farm").sections());
        assertTrue(ManualBookLinks.references(book, "miners").stream().anyMatch(link -> link.section().equals("tree_farm")));
        assertTrue(ManualBookLinks.references(book, "tree_farm").stream().anyMatch(link -> link.section().equals("replanting")));
        assertTrue(ManualBookLinks.references(book, "replanting").stream().anyMatch(link -> link.section().equals("tree_farm")));
        assertTrue(ManualArticleCatalog.article(book, "tree_farm").hasPictograms());
        assertTrue(ManualArticleCatalog.article(book, "replanting").hasPictograms());
        assertEquals(4, ManualMotion.find(book, "tree_farm").captions().size());
        assertEquals(ManualMotion.text("gear_sapling"), ManualMotion.find(book, "replanting").captions().getFirst());
    }
}
