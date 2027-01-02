package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.brew.BrewFactory;
import com.kadamitas.warlockery.client.ManualBookLinks.Reference;
import com.kadamitas.warlockery.item.manual.ManualProfile;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

/** A material link opens just the source lesson. It never grants a book or the ability to cast. */
final class ManualIngredientGuide {
    private static final Map<String, Reference> SOURCES = sources();
    private static final Set<Reference> LESSONS = Set.copyOf(SOURCES.values());
    private static Language language;
    private static Map<String, Reference> names;
    private static Pattern pattern;

    private ManualIngredientGuide() {}

    private static Map<String, Reference> sources() {
        final Map<String, Reference> result = new LinkedHashMap<>();
        for (final ManualProfile book : ManualProfile.profiles()) {
            for (final String section : book.sections()) {
                final Reference target = new Reference(book, section, true);
                if (section.startsWith("crafting_")) {
                    final String recipe = section.substring("crafting_".length());
                    final var output = ManualArticleCatalog.craftingData(recipe).getAsJsonObject("result");
                    result.putIfAbsent(output.get("id").getAsString(), target);
                } else if (section.startsWith("machine_recipe_")) {
                    final String recipe = section.substring("machine_recipe_".length());
                    final var outputs = ManualArticleCatalog.machineData(recipe).getAsJsonArray("outputs");
                    if (outputs != null) outputs.forEach(entry -> result.putIfAbsent(
                        entry.getAsJsonObject().get("item").getAsString(), target));
                } else if (section.startsWith("brew_entry_")) {
                    final String brew = section.substring("brew_entry_".length());
                    result.put("warlockery:brew_" + brew, target);
                    BrewFactory.kettleIngredient(brew).ifPresent(item -> result.put("warlockery:" + item, target));
                }
            }
        }
        // Prefer the first practical method when the same ingredient has several sources.
        add(result, "getting_started", "metals", "raw_silver", "raw_delvealloy", "ingredient_delvealloyingot", "ingredient_delvealloynugget");
        add(result, "getting_started", "trees", "alder_log", "alder_sapling", "hawthorn_log", "hawthorn_sapling", "rowan_log", "rowan_sapling");
        add(result, "herbology", "onboarding_seeds", "seedsartichoke", "seedsbelladonna", "seedsmandrake", "seedssnowbell", "garlic");
        add(result, "herbology", "plant_belladonna", "belladonna", "ingredient_belladonna");
        add(result, "herbology", "plant_mandrake", "mandrake", "ingredient_mandrake_root");
        add(result, "herbology", "plant_snowbell", "ingredient_icy_needle");
        add(result, "herbology", "plant_artichoke", "ingredient_artichoke");
        add(result, "herbology", "onboarding_warlock", "ingredient_wolfsbane", "ingredient_wormwood", "seedswolfsbane", "seedswormwood");
        add(result, "herbology", "plant_blood_rose", "bloodrose");
        add(result, "herbology", "ingredient_verdant_catalyst", "spanishmoss", "glintweed", "hex_sapling");
        add(result, "herbology", "sprig_bramble", "wild_bramble");
        add(result, "brews", "brew_entry_infection", "ingredient_brew_infection");
        add(result, "brews", "brew_entry_wasting", "ingredient_brew_wasting");
        add(result, "brews", "brew_entry_erosion", "ingredient_brew_erosion");
        add(result, "oven", "machine_recipe_oven_logs", "ingredient_foul_fume");
        add(result, "oven", "crafting_ingredient_ash_wood_from_smelting", "ingredient_ash_wood");
        add(result, "distilling", "machine_recipe_distill_magic", "ingredient_whiff_of_magic", "ingredient_tear_of_the_goddess");
        add(result, "distilling", "machine_recipe_distill_vitriol", "ingredient_gypsum", "ingredient_oil_of_vitriol");
        add(result, "circle_magic", "arthana", "ingredient_bat_wool", "ingredient_toe_of_frog", "ingredient_dog_tongue",
            "ingredient_spectral_dust", "ingredient_owlets_wing", "ingredient_creeper_heart");
        add(result, "circle_magic", "rite_charge_attuned_stone", "ingredient_attuned_stone_charged");
        add(result, "circle_magic", "rite_necrostone", "ingredient_necro_stone");
        add(result, "circle_magic", "rite_bind_waystone", "ingredient_waystone_bound");
        add(result, "circle_magic", "ingredient_waystone_creature_bound", "ingredient_waystone_creature_bound");
        add(result, "circle_magic", "rite_spectral_stone", "spectralstone");
        add(result, "burning", "device_demon_heart", "demonheart");
        add(result, "burning", "ingredient_subdued_spirit", "ingredient_subdued_spirit");
        add(result, "burning", "ingredient_soul_of_torment", "ingredient_soul_of_torment");
        add(result, "burning", "spirit_world_harvest", "somniancotton", "ingredient_disturbed_cotton", "ingredient_mellifluous_hunger");
        add(result, "infusions", "oil", "ingredient_happenstance_oil");
        add(result, "infusions", "rite_infuse_mystic_branch", "mysticbranch");
        add(result, "infusions", "rite_infuse_seer_stone", "ingredient_seer_stone");
        add(result, "wands", "splinter", "ingredient_heartwood_splinter");
        add(result, "brews", "machines", "cauldron");
        return java.util.Collections.unmodifiableMap(result);
    }

    private static void add(final Map<String, Reference> map, final String book, final String section, final String... items) {
        final var ref = ManualBookLinks.reference(book, section);
        final var source = new Reference(ref.profile(), ref.section(), true);
        for (String item : items) map.put("warlockery:" + item, source);
    }

    static Optional<Reference> source(final String id) {
        return Optional.ofNullable(SOURCES.get(id));
    }

    static boolean isSource(final Reference reference) {
        return LESSONS.contains(reference);
    }

    private static void loadNames() {
        final Language current = Language.getInstance();
        if (language == current) return;
        final Map<String, Reference> translated = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        SOURCES.forEach((id, target) -> {
            if (!id.startsWith("warlockery:") || ManualProfile.find(id.substring(11)).isPresent()) return;
            // The nightmare fruit is disguised as an ordinary Apple. Match it only by item ID.
            if (id.equals("warlockery:ingredient_sleeping_apple")) return;
            BuiltInRegistries.ITEM.get(Identifier.parse(id)).ifPresent(holder -> {
                final String name = Component.translatable(holder.value().getDescriptionId()).getString();
                if (name.isBlank()) return;
                translated.putIfAbsent(name, target);
                // The item name is singular, while the first few projects ask for several jars.
                if (name.endsWith(" Jar") || name.endsWith(" Sapling")) translated.putIfAbsent(name + "s", target);
            });
        });
        // Match full names before shorter ones such as Doll. CJK names need no spaces.
        final String alternatives = translated.keySet().stream()
            .sorted(Comparator.comparingInt(String::length).reversed()).map(Pattern::quote).collect(Collectors.joining("|"));
        pattern = Pattern.compile("(?<![\\p{IsLatin}\\p{IsCyrillic}])(?:" + alternatives + ")(?![\\p{IsLatin}\\p{IsCyrillic}])",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        names = translated;
        language = current;
    }

    static Component link(final Component body, final ManualProfile book, final String section) {
        loadNames();
        final var output = Component.empty();
        final var linked = new HashSet<String>();
        // A similar stone is a building block. The throwable item called Rock cannot substitute for it.
        final String stones = Component.translatable("manual.warlockery.ingredient.stone").getString();
        body.visitWithoutResult((style, text) -> {
            if (style.getClickEvent() != null || text.isBlank() || text.equals(stones)) {
                output.append(Component.literal(text).setStyle(style));
                return Optional.empty();
            }
            final var matcher = pattern.matcher(text);
            int start = 0;
            while (matcher.find()) {
                final Reference target = names.get(matcher.group());
                if (target == null || (target.profile() == book && target.section().equals(section))
                    || !linked.add(matcher.group())) continue;
                if (start < matcher.start()) output.append(Component.literal(text.substring(start, matcher.start())).setStyle(style));
                output.append(Component.literal(matcher.group()).setStyle(style.withColor(ManualBinding.LINK).withUnderlined(true)
                    .withClickEvent(new ClickEvent.Custom(target.id(), Optional.empty()))));
                start = matcher.end();
            }
            if (start < text.length()) output.append(Component.literal(text.substring(start)).setStyle(style));
            return Optional.empty();
        }, Style.EMPTY);
        return output;
    }
}
