package com.kadamitas.warlockery.client;

import static com.kadamitas.warlockery.client.ManualLesson.heading;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kadamitas.warlockery.brew.BrewFactory;
import com.kadamitas.warlockery.brew.BrewKind;
import com.kadamitas.warlockery.magic.BranchGestures;
import com.kadamitas.warlockery.magic.SymbolSpell;
import com.kadamitas.warlockery.item.manual.ManualProfile;
import com.kadamitas.warlockery.ritual.ChalkCircleLayout;
import com.kadamitas.warlockery.ritual.RitualDefinition;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

final class ManualArticleCatalog {
    // The small blue ring also appears in the first cooking lesson.
    static final Map<String, Integer> CHALK_EXAMPLE = Map.of(
        "circleglyphinfernal", 16, "circleglyph_veil", 28, "circleglyphritual", 40);
    private static final String RITUAL_PREFIX = "rite_";
    private static final String BREW_PREFIX = "brew_entry_";
    private static final String BIOME_PREFIX = "biome_entry_";
    private static final String MACHINE_RECIPE_PREFIX = "machine_recipe_";
    private static final Map<String, String> DEVICE_ITEM_SECTIONS = Map.ofEntries(
        Map.entry("device_alluring_skull", "warlockery:alluringskull"),
        Map.entry("device_bear_trap", "warlockery:beartrap"),
        Map.entry("device_plant_mine", "warlockery:plantmine"),
        Map.entry("device_wicker_bundle", "warlockery:wickerbundle"),
        Map.entry("device_demon_heart", "warlockery:demonheart"),
        Map.entry("device_crystal_ball", "warlockery:crystalball"),
        Map.entry("device_sun_collector", "warlockery:daylightcollector"),
        Map.entry("device_void_bramble", "warlockery:voidbramble"),
        Map.entry("device_dream_weaver", "warlockery:dreamcatcher")
    );

    private ManualArticleCatalog() {
    }

    static Article article(final ManualProfile manual, final String section) {
        if (section.equals("saplings") && manual.titleKey().equals("fumes")) {
            return ManualFumeGuide.article(manual);
        }
        if (section.startsWith("sign_")) {
            return branchSign(manual, section);
        }
        if (section.startsWith("crafting_")) {
            return crafting(section.substring("crafting_".length()));
        }
        if (section.startsWith(RITUAL_PREFIX)) {
            final Article rite = ritual(section.substring(RITUAL_PREFIX.length()));
            if (!section.equals("rite_bind_statue_player")) return rite;
            return new Article(ManualBookLinks.append(rite.body(), manual, section), rite.glyphs(), rite.pictograms());
        }
        if (section.startsWith(BREW_PREFIX)) {
            return brew(section.substring(BREW_PREFIX.length()));
        }
        if (section.startsWith(BIOME_PREFIX)) {
            return biome(section.substring(BIOME_PREFIX.length()));
        }
        if (section.startsWith(MACHINE_RECIPE_PREFIX)) {
            final Article article = machineRecipe(section.substring(MACHINE_RECIPE_PREFIX.length()));
            return new Article(ManualBookLinks.append(article.body(), manual, section), article.glyphs(), article.pictograms());
        }
        final MutableComponent text = ManualLesson.prose(Component.translatable(manual.translatedSectionKey(section)));
        if ("nami".equals(section) && "vampirebook".equals(manual.id())) {
            // Keep help on the first lesson without shifting any Torn Page unlocks.
            text.append("\n\n").append(heading("manual.warlockery.trouble.title"))
                .append("\n").append(Component.translatable(manual.translatedSectionKey("trouble")));
        }
        return new Article(
            ManualBookLinks.append(text, manual, section),
            "ingredient_book_circle_magic".equals(manual.id()) && "chalk".equals(section)
                ? CHALK_EXAMPLE : Map.of(),
            manualPictograms(manual, section)
        );
    }

    static JsonObject craftingData(final String id) {
        final String recipeId = id.equals("ingredient_soft_clay_jar") ? "ingredient_clay_jar_soft" : id;
        return resource("/data/warlockery/recipe/" + recipeId + ".json");
    }

    private static Article crafting(final String id) {
        final JsonObject recipe = craftingData(id);
        final MutableComponent directions = Component.empty();
        final String type = recipe.get("type").getAsString();
        final Map<String, Integer> amounts = new LinkedHashMap<>();
        if ("minecraft:crafting_shaped".equals(type) || "warlockery:hunter_upgrade".equals(type)
            || "warlockery:potion_shaped".equals(type)) {
            final JsonObject key = recipe.getAsJsonObject("key");
            final JsonArray pattern = recipe.getAsJsonArray("pattern");
            directions.append(Component.translatable("manual.warlockery.crafting.shaped"));
            for (int row = 0; row < pattern.size(); row++) {
                final String cells = pattern.get(row).getAsString();
                final MutableComponent contents = Component.empty();
                for (int column = 0; column < cells.length(); column++) {
                    if (column > 0) contents.append(" | ");
                    final String symbol = cells.substring(column, column + 1);
                    if (" ".equals(symbol)) {
                        contents.append(Component.translatable("manual.warlockery.crafting.empty"));
                    } else {
                        final String ingredient = key.get(symbol).getAsString();
                        contents.append(craftingIngredientName(recipe, ingredient));
                        amounts.merge(ingredient, 1, Integer::sum);
                    }
                }
                directions.append("\n").append(Component.translatable("manual.warlockery.crafting.row",
                    ManualLesson.accent(Integer.toString(row + 1)), contents));
            }
        } else if ("minecraft:crafting_shapeless".equals(type) || "warlockery:mirror_conversion".equals(type)
            || "warlockery:potion_shapeless".equals(type)) {
            directions.append(Component.translatable("manual.warlockery.crafting.shapeless"));
            recipe.getAsJsonArray("ingredients").forEach(value -> amounts.merge(value.getAsString(), 1, Integer::sum));
        } else if ("minecraft:smelting".equals(type) || "minecraft:blasting".equals(type)) {
            directions.append(Component.translatable("manual.warlockery.crafting." + type.substring("minecraft:".length())));
            amounts.put(recipe.get("ingredient").getAsString(), 1);
        } else {
            throw new IllegalArgumentException("Unsupported manual crafting type: " + type);
        }
        final JsonObject result = recipe.getAsJsonObject("result");
        final String output = result.get("id").getAsString();
        final int count = result.has("count") ? result.get("count").getAsInt() : 1;
        final MutableComponent body = Component.empty()
            .append(Component.translatable("manual.warlockery.use." + Identifier.parse(output).getPath())).append("\n");
        append(body, "manual.warlockery.entry.ingredients", amounts.entrySet().stream()
            .map(entry -> Component.translatable("manual.warlockery.entry.amount", entry.getValue(), craftingIngredientName(recipe, entry.getKey())))
            .toList());
        if ("ingredient_sleeping_apple".equals(id)) {
            body.append("\n\n").append(Component.translatable("manual.warlockery.crafting.nightmare_warning"));
        }
        if (id.startsWith("werewolf_hunter_") && (id.endsWith("_silvered") || id.endsWith("_dawn"))) {
            body.append("\n\n").append(Component.translatable("manual.warlockery.infusions.upgrade"));
        }
        if (id.equals("divinerwater")) {
            body.append("\n\n").append(Component.translatable("manual.warlockery.start.water"));
        }
        body.append("\n\n").append(heading("manual.warlockery.crafting.intro"))
            .append("\n").append(directions)
            .append("\n\n").append(Component.translatable("manual.warlockery.machine_recipe.produces",
                count, ingredientName(output)));
        final java.util.ArrayList<Pictogram> pictures = new java.util.ArrayList<>();
        pictures.add(picture(output, count));
        amounts.forEach((ingredient, amount) -> pictures.add(new Pictogram(representativeItem(ingredient), amount,
            bottle(recipe, ingredient))));
        return new Article(body, Map.of(), List.copyOf(pictures));
    }

    static String bottle(final JsonObject recipe, final String ingredient) {
        if ("#warlockery:utility_reagents/water_bottles".equals(ingredient)) return "minecraft:water";
        return recipe.has("potion") && "minecraft:potion".equals(ingredient) ? recipe.get("potion").getAsString() : "";
    }

    private static Component potionName(final String id) {
        return BuiltInRegistries.POTION.get(Identifier.parse(id))
            .<Component>map(potion -> Component.translatable("item.minecraft.potion.effect." + potion.value().name()))
            .orElseGet(() -> ingredientName("minecraft:potion"));
    }

    static Component craftingIngredientName(final JsonObject recipe, final String ingredient) {
        if (recipe.has("potion") && "minecraft:potion".equals(ingredient)) return potionName(recipe.get("potion").getAsString());
        final String family = switch (ingredient) {
            case "#minecraft:small_flowers" -> "flower";
            case "#warlockery:stew_meats" -> "stew_meats";
            case "#warlockery:stew_proteins" -> "stew_proteins";
            case "#c:stones" -> "stone";
            case "#minecraft:coals" -> "coal";
            case "#warlockery:utility_reagents/water_bottles" -> "water";
            case "#minecraft:saplings" -> "sapling";
            case "#minecraft:wool" -> "wool";
            default -> null;
        };
        if (family != null) return Component.translatable("manual.warlockery.ingredient." + family);
        final String example = representativeItem(ingredient);
        return ingredientName(ingredient.startsWith("#") && !"minecraft:paper".equals(example)
            ? example : ingredient);
    }

    private static Article biome(final String id) {
        return new Article(Component.translatable(
            ManualProfile.translatedBiomeEntryKey(id),
            biomeName(id)
        ), Map.of(), List.of());
    }

    static JsonObject machineData(final String id) {
        return resource("/data/warlockery/warlockery_machine/" + id + ".json");
    }

    private static Article machineRecipe(final String id) {
        final Article steps = machineRecipe(id, "manual.warlockery.entry.ingredients");
        final String purpose = com.kadamitas.warlockery.crafting.BrazierEffectRuntime.Effect
            .fromRecipe(Identifier.fromNamespaceAndPath("warlockery", id))
            .map(effect -> "jei.warlockery.effect." + effect.recipePath())
            .orElse("manual.warlockery.process." + id);
        return new Article(Component.translatable(purpose).append("\n\n").append(steps.body()),
            steps.glyphs(), steps.pictograms());
    }

    private static Article machineRecipe(final String id, final String inputHeading) {
        final JsonObject recipe = machineData(id);
        final MutableComponent body = Component.empty();
        final JsonArray inputs = recipe.getAsJsonArray("inputs");
        final String machine = recipe.get("machine").getAsString();
        appendIngredients(body, inputs, "", inputHeading);
        if (recipe.has("fluid")) {
            final JsonObject fluid = recipe.getAsJsonObject("fluid");
            append(body, "manual.warlockery.machine_recipe.fluid", java.util.List.of(
                Component.translatable(
                    "manual.warlockery.entry.fluid_amount",
                    fluid.get("amount").getAsString(),
                    ingredientName(fluid.get("ingredient").getAsString())
                )
            ));
        }
        if (recipe.has("altar_power") && recipe.get("altar_power").getAsInt() > 0) {
            append(body, "manual.warlockery.entry.altar_power", List.of(Component.literal(recipe.get("altar_power").getAsString())));
            if (recipe.has("power_mode") && "continuous".equals(recipe.get("power_mode").getAsString())) {
                body.append("\n").append(Component.translatable("manual.warlockery.machine_recipe.continuous_power"));
            }
        }
        final String setup = switch (id) {
            case "cauldron_flowing_spirit" -> "spirit_world";
            case "kettle_brew_bodega", "kettle_ingredient_brew_hitchcock" -> "bodega";
            case "kettle_brew_cursed_leaping", "kettle_ingredient_brew_hexed_leaping" -> "cursed_leaping";
            case "kettle_brew_frogs_tongue" -> "frogs_tongue";
            case "brazier_drain_growth" -> "drain_growth";
            default -> "";
        };
        if (!setup.isEmpty()) body.append("\n\n").append(Component.translatable("manual.warlockery.machine_setup." + setup));
        final JsonArray outputs = recipe.getAsJsonArray("outputs");
        final boolean catchesFumes = machine.equals("alchemical_oven") && outputs != null && outputs.size() > 1;
        final List<Component> actions = new ArrayList<>();
        actions.add(Component.translatable("manual.warlockery.lesson." + machine));
        if (catchesFumes) actions.add(Component.translatable("manual.warlockery.lesson.catch_fumes"));
        if (machine.equals("brazier")) actions.add(Component.translatable("manual.warlockery.machine_recipe.ignite"));
        if (recipe.has("requires_fuel") && recipe.get("requires_fuel").getAsBoolean()) {
            actions.add(Component.translatable("manual.warlockery.machine_recipe.requires_fuel"));
        }
        if (recipe.has("processing_time")) {
            actions.add(Component.translatable("manual.warlockery.machine_recipe.processing_time",
                decimal(recipe.get("processing_time").getAsInt() / 20.0F)));
        }
        ManualLesson.steps(body, heading(machineName(machine)), actions);
        if (outputs != null && !outputs.isEmpty()) {
            final List<Component> products = new ArrayList<>();
            for (final var element : outputs) {
                final JsonObject output = element.getAsJsonObject();
                final Component name = ingredientName(output.get("item").getAsString());
                if (catchesFumes && !products.isEmpty()) {
                    products.add(Component.translatable("manual.warlockery.machine_recipe.oven_fumes").append(" ").append(name));
                } else {
                    final int count = output.has("count") ? output.get("count").getAsInt() : 1;
                    products.add(Component.translatable("manual.warlockery.entry.amount", count, name));
                }
            }
            body.append("\n");
            append(body, "manual.warlockery.entry.workings", products);
        }
        if (recipe.has("item_ritual")) {
            final JsonObject ritual = recipe.getAsJsonObject("item_ritual");
            final int triggerIndex = ritual.get("trigger_index").getAsInt();
            final Component trigger = ingredientName(inputs.get(triggerIndex).getAsJsonObject().get("ingredient").getAsString());
            body.append("\n\n").append(Component.translatable(inputs.size() == 1
                ? "manual.warlockery.machine_recipe.single_offering"
                : "manual.warlockery.machine_recipe.item_ritual", trigger));
            final int power = (recipe.has("altar_power") ? recipe.get("altar_power").getAsInt() : 0)
                + (ritual.has("extra_power") ? ritual.get("extra_power").getAsInt() : 0);
            if (power > 0) {
                final double rate = com.kadamitas.warlockery.brew.CauldronChalkCircles.State.EMPTY.ritualPowerMultiplier();
                body.append(" ").append(Component.translatable("manual.warlockery.machine_recipe.bare_power",
                    (int) Math.ceil(power * rate)));
            }
        }
        if (setup.equals("spirit_world") || id.equals("kettle_brew_flowing_spirit")) {
            appendBookReference(body, "ingredient_book_burning", "spirit_world_entry");
            appendBookReference(body, "ingredient_book_burning", "spirit_world_laws");
        } else if (setup.equals("bodega") || setup.equals("cursed_leaping") || setup.equals("frogs_tongue")) {
            appendBookReference(body, "ingredient_book_circle_magic", "rite_bind_familiar");
        }
        return new Article(body, Map.of(), pictograms(inputs));
    }

    private static void appendBookReference(final MutableComponent body, final String book, final String section) {
        final var reference = new ManualBookLinks.Reference(ManualProfile.find(book).orElseThrow(), section);
        body.append("\n\n").append(reference.label().copy().withStyle(style -> style.withColor(ManualBinding.LINK).withUnderlined(true)
            .withClickEvent(new net.minecraft.network.chat.ClickEvent.Custom(reference.id(), java.util.Optional.empty()))));
    }

    private static Article ritual(final String id) {
        final JsonObject ritual = resource("/data/warlockery/ritual/" + id + ".json");
        final String passage = "manual.warlockery.rite." + id;
        final boolean hasPassage = net.minecraft.locale.Language.getInstance().has(passage);
        final MutableComponent body = Component.empty();
        final Map<String, Integer> glyphs = ChalkCircleLayout.canonicalGlyphs(integers(ritual.getAsJsonObject("glyphs")));
        final JsonObject requirements = ritual.has("requirements")
            ? ritual.getAsJsonObject("requirements")
            : new JsonObject();
        final JsonArray ingredients = requirements.getAsJsonArray("ingredients");
        final JsonArray entities = requirements.getAsJsonArray("entities");
        final String action = ritual.get("action").getAsString();
        body.append(Component.translatable(ritual.get("description").getAsString())).append("\n");
        // Several rite descriptions refer to the offerings below. Read the site and safety notes first.
        final boolean walkthrough = hasPassage && id.equals("infuse_seer_stone");
        if (hasPassage && !walkthrough) {
            body.append("\n").append(ManualLesson.prose(Component.translatable(passage))).append("\n");
        }
        appendIngredients(body, ingredients, action, "manual.warlockery.ritual.offerings");
        appendEntities(body, entities);
        if (ritual.has("power")) {
            append(body, "manual.warlockery.entry.altar_power", java.util.List.of(
                Component.literal(ritual.get("power").getAsString())
            ));
        }
        appendConditions(body, ritual, requirements);
        if (ritual.has("relocatable") && ritual.get("relocatable").getAsBoolean()) {
            body.append("\n\n").append(Component.translatable("manual.warlockery.ritual.projection"));
        }
        if (!hasPassage) appendRitualNotes(body, id, ritual, action);
        if (walkthrough) {
            // This lesson already walks through drawing, casting, timing and checking the finished tool.
            body.append("\n\n").append(ManualLesson.prose(Component.translatable(passage)));
        } else if ("cook_food".equals(id)) {
            // Teach the casting controls once. Each rite links back to the illustrated guide.
            final List<Component> actions = new ArrayList<>();
            if (!glyphs.isEmpty()) actions.add(Component.translatable("manual.warlockery.lesson.draw"));
            // The fallback site notes above already cover dropping the offerings.
            if (hasPassage && ingredients != null && !ingredients.isEmpty()) {
                actions.add(Component.translatable("manual.warlockery.lesson.drop"));
            }
            actions.add(Component.translatable("manual.warlockery.lesson.begin",
                Component.translatable("manual.warlockery.circles.title"),
                Component.translatable(ritual.get("title").getAsString()),
                Component.translatable("screen.warlockery.manual.perform_ritual"),
                Component.translatable("screen.warlockery.ritual.begin")));
            actions.add(Component.translatable("manual.warlockery.ritual.cast_time",
                decimal((ritual.has("casting_time") ? ritual.get("casting_time").getAsInt() : 80) / 20.0F)));
            ManualLesson.steps(body, heading("manual.warlockery.lesson.cast"), actions);
        } else {
            body.append("\n\n").append(Component.translatable("manual.warlockery.ritual.cast_time",
                decimal((ritual.has("casting_time") ? ritual.get("casting_time").getAsInt() : 80) / 20.0F)));
        }
        if ("remove_vampirism".equals(action) || "remove_werewolf".equals(action)
            || "transform_werewolf".equals(action)) {
            appendBookReference(body, "ingredient_book_burning", "sympathetic_vials");
        }
        return new Article(body, glyphs, ritualPictograms(ritual, requirements, ingredients, entities));
    }

    private static void appendRitualNotes(
        final MutableComponent body, final String id, final JsonObject ritual, final String action
    ) {
        final String target = ritual.has("target") ? ritual.get("target").getAsString() : "";
        final boolean guarding = RitualDefinition.summonsGuard(action, target);
        if ("summon_item".equals(action)) body.append("\n\n").append(Component.translatable(
            "manual.warlockery.ritual.item_result", ritual.has("count") ? ritual.get("count").getAsInt() : 1,
            ingredientName(target)));
        if (!guarding && ("summon_entity".equals(action) || "summon_huntsman".equals(action))) {
            body.append("\n\n").append(Component.translatable(
                "manual.warlockery.ritual.entity_result", ritual.has("count") ? ritual.get("count").getAsInt() : 1,
                entityName(target)));
        }
        if ("bind_fetish".equals(action)) body.append("\n\n").append(Component.translatable("manual.warlockery.ritual.fetish_setup"));
        if ("summon_huntsman".equals(action)) body.append("\n\n").append(Component.translatable("manual.warlockery.ritual.huntsman_setup"));
        if ("cook".equals(action)) body.append("\n\n").append(Component.translatable("manual.warlockery.ritual.cook_setup"));
        if ("climate_change".equals(id)) {
            append(body, "manual.warlockery.entry.climate_reach", List.of(
                Component.translatable("manual.warlockery.ritual.climate_change.guide")
            ));
        }
        if ("glyph_transform".equals(ritual.get("action").getAsString())) {
            body.append("\n").append(Component.translatable("manual.warlockery.glyph_transform.sizes"));
        }
        body.append(ManualRitualInstructions.additional(id, ritual));
        if (guarding) {
            appendBookReference(body, "ingredient_book_distilling", "machine_recipe_distill_condensed_fear");
        }
    }

    private static Article branchSign(final ManualProfile manual, final String section) {
        final SymbolSpell spell = SymbolSpell.find(section.substring("sign_".length())).orElseThrow();
        final MutableComponent body = Component.translatable(manual.translatedSectionKey(section));
        // The book and the wand must agree about every variant, its rank and its reserve cost.
        final Map<BranchGestures.Sign, List<String>> forms = new LinkedHashMap<>();
        BranchGestures.patterns().forEach((pattern, sign) -> {
            if (sign.spell() == spell) forms.computeIfAbsent(sign, ignored -> new java.util.ArrayList<>()).add(pattern);
        });
        forms.forEach((sign, patterns) -> {
            final MutableComponent cost = spell.urnSlot() >= 0
                ? Component.translatable("manual.warlockery.symbology.urn_cost")
                : Component.translatable("manual.warlockery.symbology.rank", sign.rank(), sign.cost());
            body.append("\n\n").append(cost.withStyle(style -> style.withColor(0x7C2E23)));
            patterns.forEach(word -> body.append("\n").append(String.join(" ", word.split(""))));
        });
        if (spell.infernal()) body.append("\n\n").append(Component.translatable("manual.warlockery.symbology.infernal"));
        spell.soulIngredient().ifPresent(id -> body.append("\n\n").append(
            Component.translatable("manual.warlockery.symbology.soul", ingredientName("warlockery:" + id))));
        appendBookReference(body, "ingredient_book_wands", "mysticbranch");
        return new Article(ManualBookLinks.append(body, manual, section), Map.of(),
            List.of(picture("warlockery:mysticbranch", 1)));
    }

    private static Article brew(final String id) {
        final Article preparation = machineRecipe("kettle_brew_" + id, "manual.warlockery.brew.kettle_recipe");
        final MutableComponent body = Component.translatable("manual.warlockery.brew.guide." + id)
            .append("\n\n").append(preparation.body());
        if (BrewKind.require(id).fuelBurnTime() == 0) {
            final JsonObject effect = resource("/data/warlockery/custom_brew_component/effect/" + id + ".json");
            body.append("\n\n").append(heading("manual.warlockery.brew.as_ingredient")).append("\n")
                .append(ingredientName(effect.get("ingredient").getAsString())).append("\n")
                .append(Component.translatable("manual.warlockery.brew.measures", effect.get("capacity_cost").getAsInt(),
                    effect.has("altar_power") ? effect.get("altar_power").getAsInt() : 0));
            if (effect.has("inverse_brew")) {
                final String inverse = effect.get("inverse_brew").getAsString();
                body.append("\n").append(Component.translatable("manual.warlockery.brew.reversal",
                    ingredientName("warlockery:brew_" + inverse)));
            }
        } else {
            appendBookReference(body, "cauldronbook", "brew_grades");
        }
        BrewFactory.kettleIngredient(id).ifPresent(ingredient -> {
            final String step = id.equals("bodega") ? "owl_ingredient" : "first_batch";
            body.append("\n\n").append(Component.translatable("manual.warlockery.brew." + step));
            body.append("\n\n").append(machineRecipe("kettle_" + ingredient, "manual.warlockery.entry.ingredients").body());
        });
        return new Article(body, Map.of(), preparation.pictograms());
    }

    private static List<Pictogram> ritualPictograms(
        final JsonObject ritual,
        final JsonObject requirements,
        final JsonArray ingredients,
        final JsonArray entities
    ) {
        final List<Pictogram> climateFocus = "climate_shift".equals(ritual.get("action").getAsString())
            ? List.of(
                picture("warlockery:ingredient_book_biomes", 1),
                picture("warlockery:ingredient_seer_stone", 1),
                picture("minecraft:player_head", 5),
                picture("minecraft:nether_star", 3)
            )
            : List.of();
        return java.util.stream.Stream.of(
            java.util.stream.Stream.of(picture("warlockery:ingredient_book_circle_magic", 1)),
            climateFocus.stream(),
            conditionPictograms(ritual, requirements).stream(),
            pictograms(ingredients).stream(),
            entityPictograms(entities).stream()
        ).flatMap(java.util.function.Function.identity()).toList();
    }

    private static List<Pictogram> conditionPictograms(
        final JsonObject ritual,
        final JsonObject requirements
    ) {
        final java.util.ArrayList<Pictogram> pictures = new java.util.ArrayList<>();
        if ((ritual.has("night_only") && ritual.get("night_only").getAsBoolean())
            || (requirements.has("full_moon") && requirements.get("full_moon").getAsBoolean())) {
            pictures.add(picture("minecraft:clock", 1));
        }
        if (requirements.has("day_only") && requirements.get("day_only").getAsBoolean()) {
            pictures.add(picture("minecraft:sunflower", 1));
        }
        if (requirements.has("raining") && requirements.get("raining").getAsBoolean()) {
            pictures.add(picture("minecraft:water_bucket", 1));
        }
        if (requirements.has("thundering") && requirements.get("thundering").getAsBoolean()) {
            pictures.add(picture("minecraft:lightning_rod", 1));
        }
        return List.copyOf(pictures);
    }

    static List<Pictogram> statueOfferings() {
        return pictograms(resource("/data/warlockery/ritual/bind_statue_player.json")
            .getAsJsonObject("requirements").getAsJsonArray("ingredients"));
    }

    static List<Pictogram> pictograms(final JsonArray ingredients) {
        if (ingredients == null || ingredients.isEmpty()) {
            return List.of();
        }
        return java.util.stream.StreamSupport.stream(ingredients.spliterator(), false)
            .map(element -> {
                final JsonObject ingredient = element.getAsJsonObject();
                final String raw = ingredient.get("ingredient").getAsString();
                final int count = ingredient.has("count") ? ingredient.get("count").getAsInt() : 1;
                return new Pictogram(representativeItem(raw), count, bottle(ingredient, raw));
            })
            .toList();
    }

    private static List<Pictogram> entityPictograms(final JsonArray entities) {
        if (entities == null || entities.isEmpty()) {
            return List.of();
        }
        return java.util.stream.StreamSupport.stream(entities.spliterator(), false)
            .map(element -> {
                final JsonObject entity = element.getAsJsonObject();
                final String raw = entity.get("entity").getAsString();
                final int count = entity.has("count") ? entity.get("count").getAsInt() : 1;
                return picture(representativeEntity(raw), count);
            })
            .toList();
    }

    private static String representativeEntity(final String raw) {
        if (raw.startsWith("#warlockery:death_binding/")) {
            final String family = raw.substring(raw.lastIndexOf('/') + 1);
            final String singular = family.endsWith("s") ? family.substring(0, family.length() - 1) : family;
            return "warlockery:" + singular + "_spawn_egg";
        }
        final Identifier id = Identifier.tryParse(raw);
        return id == null
            ? "minecraft:egg"
            : id.getNamespace() + ":" + id.getPath() + "_spawn_egg";
    }

    private static List<Pictogram> manualPictograms(final ManualProfile manual, final String section) {
        if (section.startsWith("mob_")) return List.of(picture("warlockery:" + section.substring(4) + "_spawn_egg", 1));
        if ("wool".equals(section)) return List.of(picture("warlockery:distilleryidle", 1),
            picture("warlockery:ingredient_bat_wool", 1));
        if ("hobgoblins".equals(section)) return List.of(picture("warlockery:hobgoblin_spawn_egg", 1),
            picture("warlockery:forgewarden_spawn_egg", 1));
        if ("miners".equals(section)) return List.of(picture("minecraft:iron_pickaxe", 1),
            picture("minecraft:iron_axe", 1), picture("minecraft:oak_sapling", 1), picture("minecraft:chest", 1));
        if ("binding".equals(section)) return statueOfferings();
        if ("tree_farm".equals(section)) return List.of(picture("warlockery:statueofworship", 1),
            picture("warlockery:servitude_collar", 2), picture("minecraft:iron_axe", 1),
            picture("minecraft:chest", 1), picture("minecraft:oak_sapling", 1));
        if ("replanting".equals(section)) return List.of(picture("minecraft:oak_sapling", 1),
            picture("minecraft:chest", 1), picture("minecraft:bone_meal", 1));
        if ("quarry".equals(section)) return List.of(picture("warlockery:statueofworship", 1),
            picture("minecraft:chest", 1), picture("warlockery:servitude_collar", 2));
        if ("assign_workers".equals(section)) return List.of(picture("warlockery:servitude_collar", 2),
            picture("minecraft:iron_pickaxe", 1), picture("minecraft:cobblestone", 64));
        if ("smelter".equals(section)) return List.of(picture("minecraft:chest", 1),
            picture("minecraft:furnace", 1), picture("minecraft:barrel", 1));
        if ("release".equals(section)) return List.of(picture("minecraft:shears", 1), picture("minecraft:stick", 1));
        if ("guard".equals(section)) return List.of(picture("minecraft:leather_chestplate", 1));
        // Trading starts with an empty hand. A lead would start a different interaction.
        if ("trade".equals(section)) return List.of();
        if ("kettle".equals(section)) return List.of(picture("warlockery:kettle", 1),
            picture("minecraft:water_bucket", 1), picture("minecraft:glass_bottle", 1));
        if ("bonds".equals(section)) return List.of(picture("minecraft:cod", 1), picture("minecraft:salmon", 1));
        if ("couriers".equals(section)) return List.of(picture("warlockery:ingredient_waystone_bound", 1));
        if ("dream_entry".equals(section)) return List.of(picture("warlockery:ingredient_icy_needle", 2));
        if ("dream_wake".equals(section)) return List.of(picture("warlockery:ingredient_icy_needle", 1));
        if ("mirror_gifts".equals(section)) return List.of(picture("warlockery:ingredient_quartz_sphere", 1));
        if ("mirror_passages".equals(section)) return List.of(picture("warlockery:mirrorblock", 2));
        if ("hunters".equals(section)) return List.of(picture("warlockery:ingredient_nullcatalyst", 2),
            picture("minecraft:leather", 16), picture("warlockery:silver_ingot", 1));
        if ("brooms".equals(section)) return List.of(picture("warlockery:ingredient_broom", 1));
        if ("onboarding_oven".equals(section)) {
            return List.of(picture("minecraft:birch_sapling", 1), picture("warlockery:ingredient_clay_jar", 1),
                picture("minecraft:coal", 1));
        }
        if ("onboarding_distillery".equals(section)) {
            return List.of(picture("warlockery:ingredient_breath_of_the_goddess", 1),
                picture("minecraft:lapis_lazuli", 1), picture("warlockery:ingredient_clay_jar", 3));
        }
        if ("onboarding_seeds".equals(section)) {
            return List.of(picture("minecraft:short_grass", 1), picture("minecraft:tall_grass", 1),
                picture("warlockery:seedsbelladonna", 1));
        }
        if ("power".equals(section)) return List.of(picture("warlockery:altar", 6));
        final String illustration = illustratedItem(section);
        if (illustration != null) return List.of(picture(illustration, 1));
        if (ManualProfile.itemGuide(section).isPresent()) {
            return List.of(picture("warlockery:" + section, 1));
        }
        if ("first_project".equals(section)) return firstProject(manual.id());
        if ("onboarding_cast".equals(section)) return List.of(picture("minecraft:blaze_rod", 2),
            picture("warlockery:ingredient_ash_wood", 2), picture("minecraft:coal", 1), picture("minecraft:beef", 1));
        if ("shelf".equals(section)) return List.of(picture("minecraft:book", 1), picture("minecraft:black_dye", 1),
            picture("minecraft:feather", 1), picture("minecraft:poppy", 2));
        if ("smoke".equals(section)) return List.of(picture("minecraft:birch_sapling", 4),
            picture("warlockery:ingredient_clay_jar", 8), picture("warlockery:ingredient_breath_of_the_goddess", 4));
        if ("light".equals(section)) return List.of(picture("warlockery:altar", 6), picture("warlockery:distilleryidle", 1),
            picture("warlockery:ingredient_whiff_of_magic", 1));
        if ("basics".equals(section)) return List.of(picture("minecraft:sugar_cane", 3), picture("minecraft:paper", 3),
            picture("minecraft:leather", 1), picture("minecraft:book", 1));
        if ("metals".equals(section)) return List.of(picture("warlockery:raw_silver", 1),
            picture("warlockery:silver_ingot", 1), picture("warlockery:raw_delvealloy", 1),
            picture("warlockery:ingredient_delvealloyingot", 1), picture("warlockery:ingredient_delvealloynugget", 1));
        if ("trees".equals(section)) return List.of(picture("warlockery:alder_sapling", 1),
            picture("warlockery:hawthorn_sapling", 1), picture("warlockery:rowan_sapling", 1));
        if ("oil".equals(section)) return List.of(picture("minecraft:diamond", 1), picture("minecraft:ghast_tear", 1),
            picture("minecraft:rabbit_foot", 1), picture("warlockery:ingredient_drop_of_luck", 1));
        if ("splinter".equals(section)) return List.of(picture("warlockery:rowan_log", 1),
            picture("minecraft:iron_axe", 1), picture("warlockery:ingredient_heartwood_splinter", 1));
        if ("vampirebook".equals(manual.id())) {
            return immortalPictograms(section);
        }
        if ("beast_speech".equals(section)) {
            return List.of(
                picture("minecraft:player_head", 1),
                picture("warlockery:beast_speech_charm", 1),
                picture("minecraft:sheep_spawn_egg", 1)
            );
        }
        return List.of();
    }

    static String illustratedItem(final String section) {
        if (section.startsWith("fetish_")) return fetishItem(section);
        if (section.startsWith("plant_")) return plantItem(section.substring("plant_".length()));
        return DEVICE_ITEM_SECTIONS.get(section);
    }

    private static List<Pictogram> firstProject(final String id) {
        return switch (id) {
            case "ingredient_book_satchel" -> List.of(picture("warlockery:iceslippers", 1),
                picture("warlockery:ruby_slippers", 1), picture("warlockery:seepingshoes", 1),
                picture("warlockery:emberstep_slippers", 1));
            case "ingredient_book_worlds" -> List.of(picture("warlockery:mirrorblock", 1),
                picture("warlockery:ingredient_quartz_sphere", 1), picture("warlockery:sympathetic_vial", 1));
            case "ingredient_book_villages" -> List.of(picture("warlockery:goblin_spawn_egg", 1),
                picture("warlockery:stonebroker_spawn_egg", 1));
            case "ingredient_book_creatures" -> List.of(picture("minecraft:cod", 1), picture("minecraft:salmon", 1),
                picture("warlockery:familiar_cat_spawn_egg", 1));
            case "ingredient_book_getting_started", "ingredient_book_herbology" -> List.of(
                picture("minecraft:short_grass", 1), picture("warlockery:seedsbelladonna", 1),
                picture("minecraft:wooden_hoe", 1), picture("warlockery:ingredient_belladonna", 1));
            case "ingredient_book_oven" -> List.of(picture("warlockery:alchemical_oven", 1),
                picture("minecraft:birch_sapling", 1), picture("warlockery:ingredient_clay_jar", 1), picture("minecraft:coal", 1));
            case "ingredient_book_distilling" -> List.of(picture("warlockery:altar", 6));
            case "ingredient_book_circle_magic" -> List.of(picture("warlockery:chalkheart", 1),
                picture("warlockery:chalkinfernal", 1), picture("minecraft:beef", 1), picture("minecraft:cooked_beef", 1));
            case "cauldronbook" -> List.of(picture("warlockery:ingredient_annointing_paste", 1),
                picture("warlockery:ingredient_mandrake_root", 1), picture("minecraft:charcoal", 1), picture("minecraft:water_bucket", 3));
            case "ingredient_book_infusions" -> List.of(picture("warlockery:ingredient_quartz_sphere", 1),
                picture("minecraft:obsidian", 1), picture("warlockery:ingredient_happenstance_oil", 1),
                picture("warlockery:ingredient_seer_stone", 1));
            case "ingredient_book_wands" -> List.of(picture("warlockery:divinerwater", 1));
            case "ingredient_book_burning" -> List.of(picture("warlockery:earth_guard_doll", 1));
            case "ingredient_book_biomes" -> List.of(picture("minecraft:grass_block", 1), picture("warlockery:" + id, 1));
            case "bookbiomes2" -> List.of(picture("warlockery:biomenote", 1), picture("warlockery:bookbiomes2", 1));
            default -> List.of();
        };
    }

    private static List<Pictogram> immortalPictograms(final String section) {
        return switch (section) {
            case "preamble" -> List.of(picture("warlockery:ingredient_vbook_page", 1));
            case "nami" -> List.of(
                picture("minecraft:lead", 1), picture("warlockery:ingredient_book_circle_magic", 1),
                picture("warlockery:nami_spawn_egg", 1),
                picture("warlockery:wedding_ring", 1)
            );
            case "blood_audience" -> ritual("blood_audience").pictograms();
            case "vampire_level_1" -> List.of(
                picture("warlockery:ingredient_matriarchs_blood", 1),
                picture("warlockery:naamah_spawn_egg", 1)
            );
            case "vampire_level_2" -> List.of(
                picture("warlockery:ingredient_vbook_page", 1),
                picture("warlockery:glassgoblet", 1)
            );
            case "vampire_level_3" -> List.of(
                picture("warlockery:ingredient_vbook_page", 2),
                picture("minecraft:villager_spawn_egg", 5)
            );
            case "vampire_level_4" -> List.of(
                picture("warlockery:ingredient_vbook_page", 3),
                picture("minecraft:clock", 4)
            );
            case "vampire_level_5" -> List.of(
                picture("warlockery:ingredient_vbook_page", 4),
                picture("warlockery:sungrenade", 10)
            );
            case "vampire_level_6" -> List.of(
                picture("warlockery:ingredient_vbook_page", 5),
                picture("minecraft:blaze_spawn_egg", 20)
            );
            case "vampire_level_7" -> List.of(
                picture("warlockery:ingredient_vbook_page", 6),
                picture("warlockery:nami_spawn_egg", 1),
                picture("minecraft:poppy", 1)
            );
            case "vampire_level_8" -> List.of(
                picture("warlockery:ingredient_vbook_page", 7),
                picture("minecraft:bell", 4)
            );
            case "vampire_level_9" -> List.of(
                picture("warlockery:ingredient_vbook_page", 8),
                picture("minecraft:minecart", 5)
            );
            case "vampire_level_10" -> List.of(
                picture("warlockery:ingredient_vbook_page", 9),
                picture("warlockery:glassgoblet", 1),
                picture("warlockery:coffin", 1)
            );
            default -> List.of();
        };
    }

    private static String plantItem(final String id) {
        return switch (id) {
            case "artichoke" -> "warlockery:seedsartichoke";
            case "belladonna" -> "warlockery:seedsbelladonna";
            case "garlic" -> "warlockery:garlic";
            case "mandrake" -> "warlockery:seedsmandrake";
            case "dreamroot" -> "warlockery:seedsdreamroot";
            case "snowbell" -> "warlockery:seedssnowbell";
            case "wolfsbane" -> "warlockery:seedswolfsbane";
            case "wormwood" -> "warlockery:seedswormwood";
            case "somnian_cotton" -> "warlockery:somniancotton";
            case "leaping_lily" -> "warlockery:leapinglily";
            case "blood_rose" -> "warlockery:bloodrose";
            case "void_bramble" -> "warlockery:voidbramble";
            case "critter_snare" -> "warlockery:crittersnare";
            default -> "warlockery:" + id.replace("_", "");
        };
    }

    private static String fetishItem(final String section) {
        return switch (section) {
            case "fetish_scarecrow" -> "warlockery:scarecrow";
            case "fetish_trent_effigy" -> "warlockery:trent";
            case "fetish_alluring_skull" -> "warlockery:alluringskull";
            case "fetish_statue_goddess" -> "warlockery:statuegoddess";
            case "fetish_statue_worship" -> "warlockery:statueofworship";
            case "fetish_statue_broken_hexes" -> "warlockery:broken_hexes_statue";
            case "fetish_statue_occluded_summons" -> "warlockery:occluded_summons_statue";
            case "fetish_doll_shelf" -> "warlockery:doll_shelf";
            default -> "warlockery:" + section.substring("fetish_".length());
        };
    }

    static String representativeItem(final String raw) {
        if (!raw.startsWith("#")) {
            return raw;
        }
        final String tag = raw.substring(1);
        final var members = loadedTagItems(tag);
        final String familiar = switch (tag) {
            case "minecraft:small_flowers" -> "minecraft:poppy";
            case "c:stones" -> "minecraft:stone";
            case "minecraft:coals" -> "minecraft:coal";
            case "minecraft:saplings" -> "minecraft:oak_sapling";
            case "minecraft:wool" -> "minecraft:white_wool";
            default -> "";
        };
        if (!members.isEmpty()) return members.contains(familiar) ? familiar : members.getFirst();
        final String basic = switch (tag) {
            case "c:crops/wheat" -> "minecraft:wheat";
            case "c:dusts/silver" -> "warlockery:ingredient_silverdust";
            case "c:foods/raw_meat", "warlockery:stew_meats" -> "minecraft:beef";
            case "warlockery:stew_proteins" -> "minecraft:beef";
            case "c:gems/emerald" -> "minecraft:emerald";
            case "c:glass_panes/colorless" -> "minecraft:glass_pane";
            case "c:ingots/goblinite" -> "warlockery:ingredient_delvealloyingot";
            case "c:nether_stars" -> "minecraft:nether_star";
            case "c:nuggets/goblinite" -> "warlockery:ingredient_delvealloynugget";
            case "c:nuggets/gold" -> "minecraft:gold_nugget";
            case "c:nuggets/iron" -> "minecraft:iron_nugget";
            case "c:nuggets/silver" -> "warlockery:silver_nugget";
            case "c:obsidians" -> "minecraft:obsidian";
            case "c:raw_materials/goblinite" -> "warlockery:raw_delvealloy";
            case "c:raw_materials/silver" -> "warlockery:raw_silver";
            case "minecraft:arrows" -> "minecraft:arrow";
            case "minecraft:bookshelf_books" -> "minecraft:book";
            case "minecraft:candles" -> "minecraft:candle";
            case "warlockery:alder_logs" -> "warlockery:alder_log";
            case "warlockery:alder_saplings" -> "warlockery:alder_sapling";
            case "warlockery:brew_reagents/apples" -> "minecraft:apple";
            case "warlockery:brew_reagents/infection_brews" -> "warlockery:brew_infection";
            case "warlockery:brew_reagents/magma_creams" -> "minecraft:magma_cream";
            case "warlockery:brew_reagents/wasting_brews" -> "warlockery:brew_wasting";
            case "warlockery:chalice_fillers" -> "warlockery:ingredient_redstone_soup";
            case "warlockery:custom_brew/lingering/two" -> "warlockery:ingredient_belladonna";
            case "warlockery:death_weapons" -> "warlockery:deathshand";
            case "warlockery:distillery/spirit_fluid_containers" -> "warlockery:bucketspirit";
            case "warlockery:hawthorn_logs" -> "warlockery:hawthorn_log";
            case "warlockery:hawthorn_saplings" -> "warlockery:hawthorn_sapling";
            case "warlockery:foul_fume_saplings" -> "minecraft:jungle_sapling";
            case "warlockery:mystic_unguents" -> "warlockery:ingredient_mysticunguent";
            case "warlockery:necromantic_foci" -> "warlockery:ingredient_necro_stone";
            case "warlockery:projectile_reagents/holy_arrows" -> "minecraft:spectral_arrow";
            case "warlockery:projectile_reagents/standard_arrows" -> "minecraft:arrow";
            case "warlockery:rowan_logs" -> "warlockery:rowan_log";
            case "warlockery:rowan_saplings" -> "warlockery:rowan_sapling";
            case "warlockery:utility_reagents/biting_belts" -> "warlockery:bitingbelt";
            case "warlockery:utility_reagents/creeper_hearts" -> "warlockery:ingredient_creeper_heart";
            case "warlockery:utility_reagents/dark_cloths" -> "warlockery:ingredient_woven_cruor";
            case "warlockery:utility_reagents/diamond_swords" -> "minecraft:diamond_sword";
            case "warlockery:utility_reagents/golden_threads" -> "warlockery:ingredient_golden_thread";
            case "warlockery:utility_reagents/impregnated_leathers" -> "warlockery:ingredient_impregnated_leather";
            case "warlockery:utility_reagents/redstone_soups" -> "warlockery:ingredient_redstone_soup";
            case "warlockery:utility_reagents/sunflowers" -> "minecraft:sunflower";
            case "warlockery:wolf_altar_heads" -> "warlockery:wolfhead";
            case "warlockery:wolf_token_attunements" -> "warlockery:ingredient_attuned_stone_charged";
            case "warlockery:wolfsbane_reagents" -> "warlockery:ingredient_wolfsbane";
            case "c:eggs" -> "minecraft:egg";
            case "c:dyes/red" -> "minecraft:red_dye";
            case "c:dyes/yellow" -> "minecraft:yellow_dye";
            case "c:dyes/black" -> "minecraft:black_dye";
            case "c:dusts/redstone" -> "minecraft:redstone";
            case "c:dusts/glowstone" -> "minecraft:glowstone_dust";
            case "c:fertilizers" -> "minecraft:bone_meal";
            case "c:ender_pearls" -> "minecraft:ender_pearl";
            case "c:stones" -> "minecraft:stone";
            case "c:cobblestones" -> "minecraft:cobblestone";
            case "c:bones" -> "minecraft:bone";
            case "c:strings" -> "minecraft:string";
            case "c:ingots/copper" -> "minecraft:copper_ingot";
            case "c:rods/blaze" -> "minecraft:blaze_rod";
            case "c:tools/shield" -> "minecraft:shield";
            case "c:gems/amethyst" -> "minecraft:amethyst_shard";
            case "c:gems/diamond" -> "minecraft:diamond";
            case "c:gems/quartz" -> "minecraft:quartz";
            case "c:gems/lapis" -> "minecraft:lapis_lazuli";
            case "c:buckets/milk" -> "minecraft:milk_bucket";
            case "c:buckets/lava" -> "minecraft:lava_bucket";
            case "c:slime_balls" -> "minecraft:slime_ball";
            case "c:feathers" -> "minecraft:feather";
            case "c:gunpowders" -> "minecraft:gunpowder";
            case "c:player_workstations/furnaces" -> "minecraft:furnace";
            case "c:bars/iron" -> "minecraft:iron_bars";
            case "c:glass_blocks/colorless" -> "minecraft:glass";
            case "minecraft:planks" -> "minecraft:oak_planks";
            case "minecraft:coals" -> "minecraft:coal";
            case "minecraft:wool" -> "minecraft:white_wool";
            case "minecraft:foot_armor" -> "minecraft:leather_boots";
            case "warlockery:crafting/flints" -> "minecraft:flint";
            case "warlockery:crafting/bone_needles" -> "warlockery:ingredient_bone_needle";
            case "warlockery:luck_essences" -> "warlockery:ingredient_drop_of_luck";
            case "warlockery:manual_reagents/biome_manuals" -> "warlockery:ingredient_book_biomes";
            case "warlockery:manual_reagents/books" -> "minecraft:book";
            case "warlockery:manual_reagents/breaths_of_the_goddess" -> "warlockery:ingredient_breath_of_the_goddess";
            case "warlockery:manual_reagents/garlic" -> "warlockery:garlic";
            case "warlockery:brew_reagents/ent_twigs" -> "warlockery:ingredient_heartwood_splinter";
            case "warlockery:brew_reagents/wood_ashes" -> "warlockery:ingredient_ash_wood";
            case "warlockery:brew_reagents/whiffs_of_magic" -> "warlockery:ingredient_whiff_of_magic";
            case "warlockery:brew_reagents/odours_of_purity" -> "warlockery:ingredient_odour_of_purity";
            case "c:crops/nether_wart" -> "minecraft:nether_wart";
            case "warlockery:utility_reagents/water_diviners" -> "warlockery:divinerwater";
            case "warlockery:utility_reagents/water_bottles" -> "minecraft:potion";
            case "warlockery:utility_reagents/clocks" -> "minecraft:clock";
            case "warlockery:utility_reagents/null_catalysts" -> "warlockery:ingredient_nullcatalyst";
            case "warlockery:brazier/tears" -> "warlockery:ingredient_tear_of_the_goddess";
            case "warlockery:bat_binding_fibers" -> "warlockery:ingredient_bat_wool";
            case "warlockery:torment_souls" -> "warlockery:ingredient_soul_of_torment";
            case "warlockery:woven_cruor" -> "warlockery:ingredient_woven_cruor";
            case "warlockery:mutation/mutandis_extremis" -> "warlockery:ingredient_verdant_catalyst_prime";
            case "warlockery:solar_chargeables" -> "warlockery:ingredient_quartz_sphere";
            default -> null;
        };
        if (basic != null) {
            return basic;
        }
        if (tag.contains("ingots/gold")) {
            return "minecraft:gold_ingot";
        }
        if (tag.contains("ingots/iron")) {
            return "minecraft:iron_ingot";
        }
        if (tag.contains("ingots/silver")) {
            return "warlockery:silver_ingot";
        }
        if (tag.contains("rods/wooden")) {
            return "minecraft:stick";
        }
        if (tag.contains("logs")) {
            return "minecraft:oak_log";
        }
        if (tag.contains("sapling")) {
            return "minecraft:oak_sapling";
        }
        if (tag.contains("flower")) {
            return "minecraft:poppy";
        }
        if (tag.contains("leather")) {
            return "minecraft:leather";
        }
        return "minecraft:paper";
    }

    private static Pictogram picture(final String itemId, final int count) {
        return new Pictogram(itemId, count);
    }

    private static void appendIngredients(
        final MutableComponent body, final JsonArray ingredients, final String action, final String heading
    ) {
        if (ingredients == null || ingredients.isEmpty()) {
            return;
        }
        append(body, heading, java.util.stream.StreamSupport.stream(
            ingredients.spliterator(), false
        ).map(element -> {
            final JsonObject ingredient = element.getAsJsonObject();
            final int count = ingredient.has("count") ? ingredient.get("count").getAsInt() : 1;
            final boolean consumed = !ingredient.has("consume") || ingredient.get("consume").getAsBoolean();
            final Component amount = Component.translatable(
                "manual.warlockery.entry.amount",
                count,
                ingredient.has("potion") ? potionName(ingredient.get("potion").getAsString())
                    : action.equals("recharge_path") && "minecraft:potion".equals(ingredient.get("ingredient").getAsString())
                    ? Component.translatable("item.minecraft.potion.effect.regeneration")
                    : ingredientName(ingredient.get("ingredient").getAsString())
            );
            if (RitualDefinition.spentOnTravel(action, ingredient.get("ingredient").getAsString())) {
                return Component.translatable("manual.warlockery.entry.used_on_travel", amount);
            }
            if (RitualDefinition.spentOnSuccess(action, ingredient.get("ingredient").getAsString())) {
                return Component.translatable("manual.warlockery.entry.consumed_on_success", amount);
            }
            return consumed
                ? amount
                : Component.translatable("manual.warlockery.entry.kept", amount);
        }).toList());
    }

    private static void appendEntities(final MutableComponent body, final JsonArray entities) {
        if (entities == null || entities.isEmpty()) {
            return;
        }
        append(body, "manual.warlockery.entry.offerings", java.util.stream.StreamSupport.stream(
            entities.spliterator(), false
        ).map(element -> {
            final JsonObject entity = element.getAsJsonObject();
            final int count = entity.has("count") ? entity.get("count").getAsInt() : 1;
            return Component.translatable(
                "manual.warlockery.entry.amount",
                count,
                entityName(entity.get("entity").getAsString())
            );
        }).toList());
    }

    private static void appendConditions(
        final MutableComponent body,
        final JsonObject ritual,
        final JsonObject requirements
    ) {
        final java.util.List<Component> conditions = new java.util.ArrayList<>();
        if (ritual.has("night_only") && ritual.get("night_only").getAsBoolean()) {
            conditions.add(Component.translatable("manual.warlockery.condition.night"));
        }
        addCondition(requirements, conditions, "day_only", "manual.warlockery.condition.daylight");
        addCondition(requirements, conditions, "full_moon", "manual.warlockery.condition.full_moon");
        addCondition(requirements, conditions, "raining", "manual.warlockery.condition.rain");
        addCondition(requirements, conditions, "thundering", "manual.warlockery.condition.thunderstorm");
        if (requirements.has("dimension") && !requirements.get("dimension").getAsString().isBlank()) {
            conditions.add(Component.translatable(
                "manual.warlockery.condition.dimension",
                dimensionName(requirements.get("dimension").getAsString())
            ));
        }
        if (requirements.has("minimum_players") && requirements.get("minimum_players").getAsInt() > 1) {
            conditions.add(Component.translatable(
                "manual.warlockery.condition.participants",
                requirements.get("minimum_players").getAsInt()
            ));
        }
        append(body, "manual.warlockery.entry.conditions", conditions);
    }

    private static void addCondition(
        final JsonObject requirements,
        final java.util.List<Component> conditions,
        final String key,
        final String translationKey
    ) {
        if (requirements.has(key) && requirements.get(key).getAsBoolean()) {
            conditions.add(Component.translatable(translationKey));
        }
    }

    private static void append(
        final MutableComponent body,
        final String heading,
        final List<? extends Component> values
    ) {
        append(body, heading, values, "\n");
    }

    private static void append(
        final MutableComponent body,
        final String heading,
        final List<? extends Component> values,
        final String separator
    ) {
        if (values.isEmpty()) {
            return;
        }
        if (!body.getSiblings().isEmpty()) body.append("\n");
        body.append(heading(heading));
        final boolean scalar = heading.equals("manual.warlockery.entry.altar_power")
            || heading.equals("manual.warlockery.machine_recipe.fluid");
        body.append(scalar ? "  " : "\n");
        for (int index = 0; index < values.size(); index++) {
            if (index > 0) {
                body.append(separator);
            }
            body.append(values.get(index));
        }
    }

    static Component ingredientName(final String raw) {
        if (raw.startsWith("#")) {
            final String tag = raw.substring(1);
            final var examples = loadedTagItems(tag).stream().map(id -> ingredientName(id).getString()).limit(4).toList();
            final Component label = translatedFallback("tag.item." + tag.replace(':', '.').replace('/', '.'), humanizeTag(tag));
            if (examples.size() == 1) return Component.literal(examples.getFirst());
            if (tag.startsWith("warlockery:custom_brew/effect/") && !examples.isEmpty()) {
                return Component.literal(String.join(" / ", examples));
            }
            return examples.isEmpty() ? label : Component.translatable("manual.warlockery.entry.ingredient_examples",
                label, String.join(", ", examples));
        }
        final Identifier id = Identifier.tryParse(raw);
        if (id == null) {
            return Component.literal(humanize(raw));
        }
        return BuiltInRegistries.ITEM.get(id)
            .map(holder -> holder.value().getDescriptionId())
            .<Component>map(Component::translatable)
            .orElseGet(() -> translatedFallback(id.toLanguageKey("item"), humanize(raw)));
    }

    private static Component entityName(final String raw) {
        final Identifier id = Identifier.tryParse(raw.startsWith("#") ? raw.substring(1) : raw);
        return id == null
            ? Component.literal(humanize(raw))
            : translatedFallback(id.toLanguageKey("entity"), humanize(raw));
    }

    private static List<String> loadedTagItems(final String tag) {
        try {
            return java.util.stream.StreamSupport.stream(BuiltInRegistries.ITEM.getTagOrEmpty(
                net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, Identifier.parse(tag)))
                .spliterator(), false).map(holder -> BuiltInRegistries.ITEM.getKey(holder.value()).toString()).sorted().toList();
        } catch (final IllegalStateException unboundTags) {
            if (unboundTags.getMessage() != null && unboundTags.getMessage().startsWith("Tags not bound")) return List.of();
            throw unboundTags;
        }
    }

    private static Component machineName(final String raw) {
        final Identifier id = Identifier.fromNamespaceAndPath("warlockery",
            com.kadamitas.warlockery.crafting.MachineProfiles.forRecipeType(raw).map(profile -> profile.displayBlock()).orElse(raw));
        return translatedFallback(id.toLanguageKey("block"), humanize(raw));
    }

    private static Component biomeName(final String raw) {
        final Identifier id = Identifier.fromNamespaceAndPath("minecraft", raw);
        return translatedFallback(id.toLanguageKey("biome"), humanize(raw));
    }

    private static Component dimensionName(final String raw) {
        final Identifier id = Identifier.tryParse(raw);
        return id == null
            ? Component.literal(humanize(raw))
            : translatedFallback(id.toLanguageKey("dimension"), humanize(raw));
    }

    private static Component translatedFallback(final String key, final String fallback) {
        return Component.translatableWithFallback(key, fallback);
    }

    private static String humanize(final String raw) {
        final String path = raw.substring(Math.max(raw.lastIndexOf(':'), raw.lastIndexOf('/')) + 1);
        final String words = path.replace('_', ' ').replace('-', ' ').strip();
        if (words.isEmpty()) {
            return raw;
        }
        return words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
    }

    private static String humanizeTag(final String raw) {
        final String path = raw.substring(raw.indexOf(':') + 1);
        final String[] parts = path.split("/");
        if (parts.length < 2) {
            return humanize(path);
        }
        final String category = parts[parts.length - 2];
        final String material = humanize(parts[parts.length - 1]);
        final String singular = category.endsWith("s") ? category.substring(0, category.length() - 1) : category;
        return material + " " + humanize(singular).toLowerCase(Locale.ROOT);
    }

    static String decimal(final float value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static Map<String, Integer> integers(final JsonObject object) {
        if (object == null) {
            return Map.of();
        }
        final Map<String, Integer> values = new LinkedHashMap<>();
        object.entrySet().forEach(entry -> values.put(entry.getKey(), entry.getValue().getAsInt()));
        return Map.copyOf(values);
    }

    static JsonObject resource(final String path) {
        try (var stream = ManualArticleCatalog.class.getResourceAsStream(path)) {
            if (stream == null) {
                throw new IllegalStateException("Missing manual source " + path);
            }
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    record Article(Component body, Map<String, Integer> glyphs, List<Pictogram> pictograms) {
        Article {
            glyphs = Map.copyOf(glyphs);
            pictograms = List.copyOf(pictograms);
        }

        boolean hasDiagram() {
            return !glyphs.isEmpty();
        }

        boolean hasPictograms() {
            return !pictograms.isEmpty();
        }
    }

    record Pictogram(String itemId, int count, String potion) {
        Pictogram(final String itemId, final int count) {
            this(itemId, count, "");
        }

        Pictogram {
            if (Identifier.tryParse(itemId) == null || count < 1) {
                throw new IllegalArgumentException("Manual pictograms require an item and count");
            }
        }
    }
}
