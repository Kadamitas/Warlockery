package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.brew.BrewFactory;
import com.kadamitas.warlockery.client.ManualBookLinks.Reference;
import com.kadamitas.warlockery.item.manual.ManualProfile;
import com.kadamitas.warlockery.magic.SymbolSpell;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Explain This resolves the item under the cursor, independent of its display name and the current language. */
public final class ManualItemLookup {
    // CustomBrewRuntime writes formulas onto ordinary potion or bottling stacks.
    // Match only the compound marker to avoid decoding a recipe every frame.
    private static final Identifier POTION = Identifier.parse("minecraft:potion");
    private static final Identifier BOTTLING = Identifier.parse("warlockery:brew_bottling");
    private static final CompoundTag CUSTOM_BREW = new CompoundTag();
    static {
        CUSTOM_BREW.put("WarlockeryCustomBrew", new CompoundTag());
    }

    private ManualItemLookup() {}

    public static Optional<Reference> find(final ItemStack stack) {
        if (stack.isEmpty()) return Optional.empty();
        return find(BuiltInRegistries.ITEM.getKey(stack.getItem()),
            stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY));
    }

    static Optional<Reference> find(final Identifier id, final CustomData data) {
        if ((id.equals(POTION) || id.equals(BOTTLING)) && data.matchedBy(CUSTOM_BREW)) {
            return Optional.of(Index.CUSTOM_BREWS);
        }
        // An apparent vanilla apple must not give away its disguise with a Warlockery tooltip.
        if (!id.getNamespace().equals("warlockery") || id.getPath().equals("ingredient_sleeping_apple")) {
            return Optional.empty();
        }
        return Optional.ofNullable(Index.LESSONS.computeIfAbsent(id.getPath(), ManualItemLookup::sourceLesson));
    }

    private static Reference sourceLesson(final String item) {
        // A source link in the text is a single-page preview. Explain This opens a regular reading page.
        final String path = BrewFactory.legacyKind(item).map(BrewFactory::itemId).orElse(item);
        return ManualIngredientGuide.source("warlockery:" + path)
            .map(source -> new Reference(source.profile(), source.section())).orElse(null);
    }

    // Delay the index until the first mod item. Never build articles or search translated text on hover.
    private static final class Index {
        private static final Reference CUSTOM_BREWS = ManualBookLinks.reference("brews", "custom_brews");
        private static final Map<String, Reference> LESSONS = lessons();
    }

    private static Map<String, Reference> lessons() {
        final Map<String, Reference> result = new ConcurrentHashMap<>();
        for (final ManualProfile book : ManualProfile.profiles()) {
            result.put(book.id(), new Reference(book, book.sections().getFirst()));
            for (final String section : book.sections()) {
                if (book.id().equals("ingredient_book_satchel") && ManualProfile.itemGuide(section).isPresent()) {
                    result.put(section, new Reference(book, section));
                } else if (section.startsWith("mob_")) {
                    result.put(section.substring(4) + "_spawn_egg", new Reference(book, section));
                } else if (section.startsWith("sign_")) {
                    SymbolSpell.find(section.substring(5)).flatMap(SymbolSpell::soulIngredient)
                        .ifPresent(item -> result.put(item, new Reference(book, section)));
                } else if (section.startsWith("crafting_plant_mine_")) {
                    result.put(section.substring("crafting_".length()), ManualBookLinks.reference("herbology", "device_plant_mine"));
                } else if (section.startsWith("crafting_") && section.endsWith("_shaded_glass")) {
                    result.put(section.substring("crafting_".length()), ManualBookLinks.reference("satchel", "shadedglass"));
                } else {
                    final String illustrated = ManualArticleCatalog.illustratedItem(section);
                    if (illustrated != null) result.put(Identifier.parse(illustrated).getPath(), new Reference(book, section));
                }
            }
        }

        // Prefer a lesson on using the item over the first recipe that happens to make it.
        add(result, "villages", "binding", "statueofworship");
        add(result, "villages", "assign_workers", "servitude_collar");
        add(result, "villages", "trade", "delvealloyaxe");
        add(result, "getting_started", "metals", "ingredient_delvealloydust");
        add(result, "getting_started", "metals", "silver_ore", "deepslate_silver_ore", "silver_ingot",
            "delvealloy_ore", "deepslate_delvealloy_ore");
        add(result, "getting_started", "trees", "alder_leaves", "hawthorn_leaves", "rowan_leaves");
        add(result, "herbology", "hex_sapling", "hex_sapling", "hex_leaves", "hex_log", "hexwood");
        add(result, "herbology", "plant_garlic", "garlicgarland", "garlicplant");
        add(result, "herbology", "plant_wormwood", "wormwood", "ingredient_wormwood");
        add(result, "herbology", "plant_snowbell", "snowbell");
        add(result, "herbology", "vine", "vine");
        add(result, "oven", "oven", "alchemical_oven", "alchemical_oven_lit");
        add(result, "oven", "jars", "ingredient_clay_jar_soft", "ingredient_clay_jar");
        add(result, "oven", "funnels", "fumefunnel", "filteredfumefunnel", "ingredient_fume_filter");
        add(result, "distilling", "power", "altar");
        add(result, "distilling", "onboarding_altar", "candelabra", "chalice", "pentacle",
            "ingredient_candelabra", "ingredient_chalice", "ingredient_chalice_full", "ingredient_pentacle");
        add(result, "distilling", "inputs", "distilleryidle", "distilleryburning");
        add(result, "distilling", "spinningwheel", "spinningwheel");
        add(result, "distilling", "silvervat", "silvervat");
        add(result, "brews", "kettle", "kettle");
        add(result, "brews", "machines", "cauldron", "ingredient_annointing_paste");
        add(result, "burning", "brazier", "brazier");
        add(result, "burning", "sympathetic_vials", "sympathetic_vial");
        add(result, "burning", "beast_speech", "beast_speech_charm", "silver_tongue_charm");
        add(result, "burning", "dream_charm", "ingredient_charm_disrupted_dreams");
        add(result, "circle_magic", "golden_chalk", "chalkheart");
        add(result, "circle_magic", "chalk", "chalkritual", "chalkinfernal", "chalk_veil");
        add(result, "circle_magic", "arthana", "ritual_knife");
        add(result, "circle_magic", "werewolf_level_1", "wolfaltar", "wolftrap", "wolfhead", "hellhound_head");
        add(result, "infusions", "brooms", "ingredient_broom", "ingredient_broom_enchanted");
        add(result, "infusions", "rite_infuse_brew_soaring", "ingredient_brew_soaring");
        add(result, "satchel", "coffinblock", "coffin");
        add(result, "satchel", "canesword", "canesword_drawn");
        add(result, "satchel", "rowanwooddoor", "ingredient_door_rowan");
        add(result, "creatures", "mob_bramble_colossus", "ingredient_bramble_colossus_seed");
        add(result, "creatures", "mob_thorned_pursuer", "thorn_spear");
        add(result, "worlds", "abyss_entry", "abyssal_portal");
        add(result, "vampirebook", "vampire_level_1", "ingredient_matriarchs_blood");
        return result;
    }

    private static void add(final Map<String, Reference> result, final String book, final String section,
                            final String... items) {
        final Reference lesson = ManualBookLinks.reference(book, section);
        for (final String item : items) result.put(item, lesson);
    }
}
