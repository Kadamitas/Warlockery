package com.kadamitas.warlockery.item.manual;

import com.kadamitas.warlockery.brew.BrewKind;
import com.kadamitas.warlockery.item.UtilityDecision;
import com.kadamitas.warlockery.magic.BranchGestures;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;

public record ManualProfile(
    String id,
    String titleKey,
    List<String> sections,
    List<Chapter> chapters
) {
    private static final String RITUAL_PREFIX = "rite_";
    private static final String BREW_PREFIX = "brew_entry_";
    private static final String BIOME_PREFIX = "biome_entry_";
    private static final String MACHINE_RECIPE_PREFIX = "machine_recipe_";
    private static final List<String> RITUAL_SECTIONS = """
        anguish_of_the_dead
        banish_demon
        banish_demon_portable
        barrier
        barrier_large
        barrier_portable
        bind_circle
        bind_circle_portable
        bind_death
        bind_familiar
        bind_fetish
        bind_trent
        bind_spectral
        bind_statue_player
        bind_waystone
        bind_warlock_ladder
        bind_waystone_player
        bind_waystone_player_portable
        bind_waystone_portable
        blight
        blindness
        call_beasts
        call_familiar
        charge_attuned_stone
        climate_change
        cook_food
        cook_food_portable
        copy_waystone
        copy_waystone_portable
        corrupt_doll
        cure_heat_metal
        cure_insanity
        cure_misfortune
        cure_nightmare
        cure_overheating
        cure_sinking
        cure_vampire
        cure_wolf
        deathly_veil
        drain_growth
        eclipse
        eclipse_portable
        fertility
        fertility_portable
        forestation
        forestation_spruce
        forestation_birch
        forestation_jungle
        forestation_rowan
        forestation_alder
        forestation_hawthorn
        fortification_of_the_corpse
        glyph_to_infernal
        glyph_to_ritual
        glyph_to_the_veil
        graveyard_mist
        guarding
        hell_on_earth
        hex_insanity
        hex_misfortune
        hex_nightmare
        hex_overheating
        hex_heat_metal
        hex_sinking
        hex_wolf
        ice_shell
        imprisonment
        infuse_brew_grave
        infuse_brew_soaring
        infuse_broom
        infuse_crystal_ball
        infuse_mirror
        infuse_mystic_branch
        infuse_seer_stone
        infusion_earth
        infusion_ender
        infusion_hell
        infusion_light
        infusion_sky
        manifestation
        marriage
        divorce
        natures_power
        necrostone
        part_earth
        prior_incarnation
        rain_of_toads
        raise_earth
        raise_earth_small
        raise_earth_large
        recharge_infusion
        sanctity
        spectral_stone
        storm
        storm_large
        storm_portable
        summon_banshee
        summon_cat_familiar
        summon_circle_mage
        blood_audience
        summon_demon
        summon_demon_expensive
        summon_familiar
        summon_forgewarden
        summon_imp
        summon_lost_soul
        summon_parasytic_louse
        summon_poltergeist
        summon_reflection
        summon_spectre
        summon_stonebroker
        summon_storm_simian
        summon_thorned_pursuer
        summon_witch
        summon_wither
        summon_wither_expensive
        teleport_entity
        teleport_blooded_waystone
        teleport_waystone
        transpose_ore
        volcano
        volcano_cobblestone
        """.lines()
        .map(String::strip)
        .filter(section -> !section.isEmpty())
        .map(RITUAL_PREFIX::concat)
        .toList();
    private static final List<String> BREW_SECTIONS = BrewKind.builtIns().stream()
        .map(BrewKind::id)
        .map(BREW_PREFIX::concat)
        .toList();
    private static final List<String> BIOME_SECTIONS = entries(BIOME_PREFIX, """
        the_void plains sunflower_plains snowy_plains ice_spikes desert swamp mangrove_swamp forest
        flower_forest birch_forest dark_forest pale_garden old_growth_birch_forest old_growth_pine_taiga
        old_growth_spruce_taiga taiga snowy_taiga savanna savanna_plateau windswept_hills
        windswept_gravelly_hills windswept_forest windswept_savanna jungle sparse_jungle bamboo_jungle
        badlands eroded_badlands wooded_badlands meadow cherry_grove grove snowy_slopes frozen_peaks
        jagged_peaks stony_peaks river frozen_river beach snowy_beach stony_shore warm_ocean
        lukewarm_ocean deep_lukewarm_ocean ocean deep_ocean cold_ocean deep_cold_ocean frozen_ocean
        deep_frozen_ocean mushroom_fields dripstone_caves lush_caves deep_dark sulfur_caves nether_wastes
        warped_forest crimson_forest soul_sand_valley basalt_deltas the_end end_highlands end_midlands
        small_end_islands end_barrens
        """);
    private static final List<String> DISTILLING_RECIPE_SECTIONS = entries(MACHINE_RECIPE_PREFIX, """
        distill_magic distill_vitriol distill_diamond_vapour distill_ender_dew distill_refined_evil
        distill_infernal_blood distill_condensed_fear distill_condensed_fear_from_bucket distill_infernal_blood_from_netherrack
        distill_glowstone
        """);
    private static final List<String> VAMPIRE_PROGRESSION_SECTIONS = entries("vampire_level_", """
        1 2 3 4 5 6 7 8 9 10
        """);
    private static final List<String> WEREWOLF_PROGRESSION_SECTIONS = entries("werewolf_level_", """
        1 2 3 4 5 6 7 8 9 10
        """);
    private static final List<Chapter> SATCHEL_CHAPTERS = List.of(
        chapter("footwear", "manual.warlockery.satchel.chapter.footwear",
            "iceslippers", "ruby_slippers", "seepingshoes",
            "emberstep_slippers"),
        chapter("charms", "manual.warlockery.satchel.chapter.charms",
            "barkbelt", "bitingbelt", "louse",
            "twisting_band", "earmuffs", "forgewardens_girdle",
            "stonebrokers_quiver", "mooncharm"),
        chapter("robes", "manual.warlockery.satchel.chapter.robes",
            "warlockhat", "warlockrobe", "hedge_crones_hat",
            "necromancerrobe", "deathscowl", "deathsrobe",
            "deathsfeet", "deathshand"),
        chapter("travel", "manual.warlockery.satchel.chapter.travel",
            "ingredient_waystone", "ingredient_waystone_bound", "ingredient_waystone_creature_bound",
            "mirror", "mirrorblock", "mirrorblock2",
            "mirrorwall", "biomenote"),
        chapter("scrying", "manual.warlockery.satchel.chapter.scrying",
            "divinerwater", "divinerlava", "playercompass",
            "shelfcompass", "ingredient_seer_stone"),
        chapter("casting", "manual.warlockery.satchel.chapter.casting",
            "arcane_focus", "mysticbranch", "circletalisman",
            "ingredient_attuned_stone", "ingredient_attuned_stone_charged", "ingredient_brew_grave"),
        chapter("escape", "manual.warlockery.satchel.chapter.escape",
            "replication_charge", "replication_staff", "rowanwooddoor",
            "ingredient_door_key", "ingredient_door_keyring", "leechchest",
            "shadedglass", "shadedglass_active"),
        chapter("healing", "manual.warlockery.satchel.chapter.healing",
            "universal_antidote", "ingredient_purified_milk", "ingredient_icy_needle",
            "ingredient_wolfsbane", "boline", "ingredient_artichoke",
            "seedsdreamroot", "mutator", "ingredient_verdant_catalyst",
            "ingredient_verdant_catalyst_prime"),
        chapter("potions", "manual.warlockery.satchel.chapter.potions",
            "brewbag", "ingredient_redstone_soup", "bucketspirit",
            "buckethollowtears", "bucketerosionbrew", "bucketbrew"),
        chapter("dolls", "manual.warlockery.satchel.chapter.dolls",
            "doll", "earth_guard_doll", "water_guard_doll",
            "hunger_guard_doll", "fire_guard_doll", "death_guard_doll",
            "hex_guard_doll", "tool_mending_doll", "armor_mending_doll",
            "doll_guard", "hexing_doll", "blood_link_doll"),
        chapter("spirits", "manual.warlockery.satchel.chapter.spirits",
            "ingredient_bat_ball", "spectralstone", "ingredient_subdued_spirit",
            "ingredient_subdued_spirit_village", "hornofthehunt", "ingredient_fool_skull",
            "ingredient_necro_stone", "ingredient_infernal_animus", "ingredient_soul_of_torment",
            "archfiends_urn"),
        chapter("contracts", "manual.warlockery.satchel.chapter.contracts",
            "ingredient_contract", "ingredient_contract_fiery_touch", "ingredient_contract_evaporate",
            "ingredient_contract_resist_fire", "ingredient_contract_smelting", "ingredient_contract_blaze",
            "ingredient_contract_torment"),
        chapter("vampire", "manual.warlockery.satchel.chapter.vampire",
            "bloodcrucible", "coffinblock", "glassgoblet",
            "ingredient_warm_blood", "sungrenade", "canesword"),
        chapter("hunting", "manual.warlockery.satchel.chapter.hunting",
            "ingredient_bolt_stake", "ingredient_bolt_holy", "ingredient_bolt_splitting",
            "ingredient_bolt_silver", "ingredient_bolt_anti_magic", "silverhelm",
            "silverchestplate", "silverleggings", "silverboots"),
        chapter("gear", "manual.warlockery.satchel.chapter.gear",
            "werewolf_hunter_hat", "werewolf_hunter_coat", "werewolf_hunter_leggings",
            "werewolf_hunter_boots", "werewolf_hunter_hat_silvered", "werewolf_hunter_coat_silvered",
            "werewolf_hunter_leggings_silvered", "werewolf_hunter_boots_silvered", "werewolf_hunter_hat_dawn",
            "werewolf_hunter_coat_dawn", "werewolf_hunter_leggings_dawn", "werewolf_hunter_boots_dawn"),
        chapter("ingredients", "manual.warlockery.satchel.chapter.ingredients",
            "ingredient_bone_needle", "ingredient_creeper_heart", "ingredient_graveyard_dust",
            "ingredient_rock")
    );
    private static final List<ManualProfile> PROFILES = List.of(
        gettingStartedProfile(),
        worldsProfile(),
        goblinServitudeProfile(),
        creaturesProfile(),
        biomeProfile("bookbiomes2", "biomes_extended", true),
        brewProfile(),
        vampireProfile(),
        biomeProfile("ingredient_book_biomes", "biomes", false),
        conjurationProfile(),
        ritualProfile(),
        distillingProfile(),
        herbologyProfile(),
        infusionProfile(),
        fumesProfile(),
        symbologyProfile(),
        groupedProfile("ingredient_book_satchel", "satchel", SATCHEL_CHAPTERS.toArray(Chapter[]::new)),
        profile("ingredient_vbook_page", "torn_page", "immortal_fragment")
    );
    private static final Map<String, ManualProfile> BY_ID = PROFILES.stream()
        .collect(Collectors.toUnmodifiableMap(ManualProfile::id, Function.identity()));

    // The Satchel collects existing item lessons. Keep one source for their text and illustrations.
    private static final Map<String, ManualProfile> ITEM_GUIDES = SATCHEL_CHAPTERS.stream()
        .flatMap(chapter -> chapter.sections().stream())
        .collect(Collectors.toUnmodifiableMap(Function.identity(), item -> PROFILES.stream()
            .filter(book -> !book.id().equals("ingredient_book_satchel") && book.sections().contains(item))
            .findFirst().orElseThrow(() -> new IllegalArgumentException("Missing item lesson: " + item))));

    public static Optional<ManualProfile> itemGuide(final String item) {
        return Optional.ofNullable(ITEM_GUIDES.get(item));
    }

    public ManualProfile {
        id = normalized(id, "id");
        titleKey = normalized(titleKey, "titleKey");
        sections = List.copyOf(sections);
        chapters = List.copyOf(chapters);
        if (sections.isEmpty() || sections.stream().anyMatch(String::isBlank)
            || Set.copyOf(sections).size() != sections.size()) {
            throw new IllegalArgumentException("A manual requires named sections");
        }
        if (chapters.isEmpty() || !chapters.stream().flatMap(chapter -> chapter.sections().stream()).toList()
            .equals(sections)) {
            throw new IllegalArgumentException("Manual chapters must contain every section in reading order");
        }
    }

    public static List<ManualProfile> profiles() {
        return PROFILES;
    }

    public static Optional<ManualProfile> find(final String id) {
        return Optional.ofNullable(BY_ID.get(id));
    }

    public static Set<String> ids() {
        return BY_ID.keySet();
    }

    public static List<ManualProfile> search(
        final String query,
        final Function<String, String> translationResolver
    ) {
        final String needle = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) {
            return PROFILES;
        }
        return PROFILES.stream()
            .filter(profile -> profile.searchTerms(translationResolver)
                .map(value -> value.toLowerCase(Locale.ROOT))
                .anyMatch(value -> value.contains(needle)))
            .toList();
    }

    public UtilityDecision diagnose() {
        return sections.isEmpty()
            ? UtilityDecision.failure("missing_sections")
            : UtilityDecision.success("ready");
    }

    public String translatedTitleKey() {
        return "manual.warlockery." + titleKey + ".title";
    }

    public String translatedSectionKey(final String section) {
        if ("ingredient_book_satchel".equals(id) && ITEM_GUIDES.containsKey(section)) {
            // The Satchel identifies a contract. Its full lesson lives in Conjuration.
            if (section.startsWith("ingredient_contract")) return "manual.warlockery.use." + section;
            return ITEM_GUIDES.get(section).translatedSectionKey(section);
        }
        if (Set.of("bloodcrucible", "coffinblock", "glassgoblet").contains(section)) {
            return "manual.warlockery.immortal." + section;
        }
        if ("fetish_statue_broken_hexes".equals(section)) {
            return "manual.warlockery.conjuration.broken_hexes_ward";
        }
        if ("ingredient_book_villages".equals(id) && ("fetish_statue_worship".equals(section) || "patron_challenge".equals(section))) {
            return "manual.warlockery.conjuration." + section;
        }
        if ("field_index".equals(section)) {
            return "manual.warlockery.field_index." + (indexesIndividualEntries() ? "entry" : "group");
        }
        if ("onboarding_library".equals(section)) return "manual.warlockery.chapter.book_guide";
        if (section.startsWith("onboarding_")) {
            return "manual.warlockery.onboarding." + section.substring("onboarding_".length());
        }
        if (section.startsWith("crafting_")) {
            return "manual.warlockery.crafting.intro";
        }
        if (isRitualSection(section)) {
            return "ritual.warlockery." + section.substring(RITUAL_PREFIX.length()) + ".description";
        }
        if (isBrewSection(section)) {
            return "item.warlockery." + "brew_" + section.substring(BREW_PREFIX.length());
        }
        if (isBiomeSection(section)) {
            return translatedBiomeEntryKey(section.substring(BIOME_PREFIX.length()));
        }
        if (isMachineRecipeSection(section)) {
            return "manual.warlockery.machine_recipe.entry";
        }
        return "manual.warlockery." + titleKey + "." + section;
    }

    public Component sectionTitle(final String section) {
        final Component title = Component.translatable(translatedSectionTitleKey(section));
        if (section.startsWith("crafting_") && section.endsWith("_classic")) {
            return Component.translatable("manual.warlockery.crafting.traditional", title);
        }
        return section.startsWith("crafting_")
            ? Component.translatable("overlay.warlockery.cauldron.recipe", title)
            : title;
    }

    public boolean indexesIndividualEntries() {
        return switch (titleKey) {
            case "distilling", "herbology", "symbology" -> true;
            default -> false;
        };
    }

    private static String indexTitleKey(final String title) {
        return "manual.warlockery." + ("biomes_extended".equals(title) ? "biomes" : title) + ".field_index.title";
    }

    public String translatedSectionTitleKey(final String section) {
        if ("field_index".equals(section)) return indexTitleKey(titleKey);
        if ("kettle".equals(section) && "codex".equals(titleKey)) return "block.warlockery.kettle";
        if ("ingredient_book_satchel".equals(id) && ITEM_GUIDES.containsKey(section)) {
            return switch (section) {
                case "mirrorblock2", "mirrorwall", "shadedglass_active" -> ITEM_GUIDES.get(section).translatedSectionTitleKey(section);
                default -> "item.warlockery." + section;
            };
        }
        if (section.startsWith("mob_")) return "entity.warlockery." + section.substring(4);
        if ("trouble".equals(section)) return "satchel".equals(titleKey)
            ? "manual.warlockery.satchel.trouble.title" : "manual.warlockery.trouble.title";
        if (section.startsWith("sign_")) {
            return "message.warlockery.symbol.spell." + section.substring("sign_".length());
        }
        if (section.startsWith("crafting_")) {
            final String recipe = section.substring("crafting_".length());
            if (recipe.endsWith("_classic")) {
                return translatedSectionTitleKey(section.substring(0, section.length() - "_classic".length()));
            }
            return switch (recipe) {
                case "twisting_band_inverted" -> "item.warlockery.twisting_band";
                case "twisting_band" -> "manual.warlockery.crafting.twisting_band_book";
                case "wickerbundle_bloodied" -> "manual.warlockery.crafting.bloodied_wicker";
                case "netherrack_from_gravel" -> "manual.warlockery.crafting.netherrack";
                case "poisonous_potatoes" -> "manual.warlockery.crafting.poisonous_potato";
                case "ingredient_purified_milk_from_cake" -> "item.warlockery.ingredient_purified_milk";
                case "chalkheart_from_gypsum" -> "item.warlockery.chalkheart";
                case "ingredient_clay_jar_from_smelting" -> "item.warlockery.ingredient_clay_jar";
                case "ingredient_ash_wood_from_smelting" -> "item.warlockery.ingredient_ash_wood";
                case "ingredient_odd_porkchop_cooked_from_smelting" -> "item.warlockery.ingredient_odd_porkchop_cooked";
                case "stew_from_smelting" -> "item.warlockery.stew";
                case "ingredient_soft_clay_jar" -> "item.warlockery.ingredient_clay_jar_soft";
                case "critter_snare" -> "item.warlockery.crittersnare";
                case "bone_meal_with_2_wood_ash" -> "manual.warlockery.crafting.bone_meal";
                case "bone_meal_with_4_wood_ash" -> "manual.warlockery.crafting.bone_meal";
                case "bone_meal_with_6_wood_ash" -> "manual.warlockery.crafting.bone_meal";
                case "bone_meal_with_8_wood_ash" -> "manual.warlockery.crafting.bone_meal";
                case "coffin_with_bed" -> "item.warlockery.coffin";
                case "gold_nugget_from_golden_thread" -> "manual.warlockery.crafting.gold_nugget";
                case "ingredient_bolt_silver_from_ingot" -> "item.warlockery.ingredient_bolt_silver";
                case "silversword_from_dust" -> "item.warlockery.silversword";
                case "ingredient_annointing_paste_batch" -> "item.warlockery.ingredient_annointing_paste";
                case "ingredient_nullcatalyst_duplicate" -> "item.warlockery.ingredient_nullcatalyst";
                case "handheld_mirror" -> "item.warlockery.mirror";
                case "wolftrap_with_wolfsbane" -> "manual.warlockery.crafting.wolftrap_with_wolfsbane";
                case "silver_bolts" -> "item.warlockery.ingredient_bolt_silver";
                case "voidbramble" -> "manual.warlockery.herbology.void_bramble_recipe.title";
                case "leech_chest" -> "item.warlockery.leechchest";
                case "shaded_glass" -> "item.warlockery.shadedglass";
                case "blood_crucible" -> "item.warlockery.bloodcrucible";
                case "glass_goblet" -> "item.warlockery.glassgoblet";
                case "statue_of_hobgoblin_patron" -> "item.warlockery.statueofworship";
                case "garlic_garland" -> "item.warlockery.garlicgarland";
                case "silver_ingot_from_smelting" -> "item.warlockery.silver_ingot";
                case "wolf_head" -> "item.warlockery.wolfhead";
                case "trent_effigy" -> "item.warlockery.trent";
                case "wolf_altar" -> "item.warlockery.wolfaltar";
                case "ingredient_mystic_unguent" -> "item.warlockery.ingredient_mysticunguent";
                case "fume_funnel" -> "block.warlockery.fumefunnel";
                case "filtered_fume_funnel" -> "block.warlockery.filteredfumefunnel";
                case "blooded_wool_smelting" -> "item.warlockery.ingredient_woven_cruor";
                case "delvealloy_ingot_from_smelting" -> "item.warlockery.ingredient_delvealloyingot";
                case "gunpowder_from_creeper_heart" -> "manual.warlockery.crafting.gunpowder";
                case "ingredient_sleeping_apple" -> "manual.warlockery.crafting.nightmare_apple";
                case "mirror_surface" -> "item.warlockery.mirrorwall";
                case "raw_delvealloy_from_block" -> "item.warlockery.raw_delvealloy";
                case "raw_silver_from_block" -> "item.warlockery.raw_silver";
                case "rowan_door_key" -> "item.warlockery.ingredient_door_key";
                case "rowan_keyring" -> "item.warlockery.ingredient_door_keyring";
                case "silver_ingot_from_blasting", "silver_ingot_from_block", "silver_ingot_from_nuggets",
                    "delvealloy_ingot_from_blasting", "delvealloy_ingot_from_block" -> "manual.warlockery.crafting." + recipe;
                case "spirit_portal" -> "item.warlockery.spiritportal";
                case "mirror_block" -> "item.warlockery.mirrorblock";
                case "warm_blood_from_blood_poppy" -> "item.warlockery.ingredient_warm_blood";
                case "altar", "alchemical_oven", "distilleryidle", "cauldron", "kettle", "silvervat", "brazier", "spinningwheel" -> "block.warlockery." + recipe;
                default -> "item.warlockery." + recipe;
            };
        }
        if ("onboarding_library".equals(section)) return "manual.warlockery.chapter.book_guide";
        if ("preamble".equals(section)) {
            return "manual.warlockery.preamble.title";
        }
        if (isRitualSection(section)) {
            return "ritual.warlockery." + section.substring(RITUAL_PREFIX.length()) + ".title";
        }
        if (isBrewSection(section)) {
            return translatedSectionKey(section);
        }
        if (isBiomeSection(section)) {
            return translatedBiomeTitleKey(section.substring(BIOME_PREFIX.length()));
        }
        if (isMachineRecipeSection(section)) {
            return "manual.warlockery.recipe." + section.substring(MACHINE_RECIPE_PREFIX.length()) + ".title";
        }
        return translatedSectionKey(section) + ".title";
    }

    public static String translatedBiomeEntryKey(final String biomeId) {
        final String section = BIOME_PREFIX + biomeId;
        return BIOME_SECTIONS.contains(section)
            ? "manual.warlockery.biome.entry." + biomeChapter(section)
            : "manual.warlockery.biome.entry";
    }

    public static String translatedBiomeTitleKey(final String biomeId) {
        return "sulfur_caves".equals(biomeId)
            ? "biome.warlockery.sulfur_caves"
            : "biome.minecraft." + biomeId;
    }

    public Chapter chapterFor(final String section) {
        return chapters.stream()
            .filter(chapter -> chapter.sections().contains(section))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Unknown manual section: " + section));
    }

    public List<String> sectionsInChapter(final String chapterId, final List<String> visibleSections) {
        return chapters.stream()
            .filter(chapter -> chapter.id().equals(chapterId))
            .findFirst()
            .map(chapter -> chapter.sections().stream().filter(visibleSections::contains).toList())
            .orElse(List.of());
    }

    public String adjacentSection(final String current, final int offset) {
        final int index = Math.max(0, sections.indexOf(current));
        return sections.get(Math.floorMod(index + offset, sections.size()));
    }

    private Stream<String> searchTerms(final Function<String, String> translationResolver) {
        final Stream<String> raw = Stream.of(
            Stream.of(id, titleKey),
            chapters.stream().map(Chapter::id),
            sections.stream()
        ).flatMap(Function.identity());
        final Stream<String> translated = Stream.concat(
            Stream.of(
                translationResolver.apply(translatedTitleKey())
            ),
            Stream.concat(
                chapters.stream().map(chapter -> translationResolver.apply(chapter.titleKey())),
                sections.stream().flatMap(section -> Stream.of(
                    translationResolver.apply(translatedSectionTitleKey(section)),
                    translationResolver.apply(translatedSectionKey(section))
                ))
            )
        );
        return Stream.concat(raw, translated);
    }

    private static ManualProfile profile(final String id, final String title, final String... sections) {
        final Chapter contents = chapter("contents", "manual.warlockery.chapter.contents", sections);
        return new ManualProfile(id, title, contents.sections(), List.of(contents));
    }

    private static ManualProfile gettingStartedProfile() {
        return groupedProfile(
            "ingredient_book_getting_started", "start",
            chapter("materials", "manual.warlockery.chapter.supplies", "basics", "trees", "metals",
                "crafting_ingredient_book_herbology", "crafting_ingredient_book_oven",
                "crafting_alchemical_oven", "crafting_ingredient_clay_jar_soft", "crafting_ingredient_clay_jar_from_smelting",
                "machine_recipe_oven_fume_breath_of_the_goddess", "crafting_ingredient_book_distilling",
                "crafting_altar", "crafting_distilleryidle", "machine_recipe_distill_magic",
                "crafting_ingredient_book_circle_magic"),
            chapter("town", "manual.warlockery.chapter.town",
                "shops", "wool", "trust", "guard", "defense"),
            chapter("landmarks", "manual.warlockery.start.landmarks.title", "landmarks"),
            chapter("building_materials", "manual.warlockery.chapter.building_materials",
                "crafting_rowan_slab", "crafting_stairswoodrowan", "crafting_alder_slab",
                "crafting_stairswoodalder", "crafting_hawthorn_slab", "crafting_stairswoodhawthorn",
                "crafting_snowslab", "crafting_snowstairs", "crafting_snowpressureplate"),
            chapter("stockades", "manual.warlockery.chapter.stockades",
                "crafting_stockade", "crafting_acacia_stockade", "crafting_alder_stockade",
                "crafting_birch_stockade", "crafting_dark_oak_stockade", "crafting_hawthorn_stockade",
                "crafting_jungle_stockade", "crafting_rowan_stockade", "crafting_spruce_stockade"),
            chapter("new_books", "manual.warlockery.chapter.new_books",
                "crafting_ingredient_book_satchel", "crafting_ingredient_book_worlds",
                "crafting_ingredient_book_villages", "crafting_ingredient_book_creatures",
                "crafting_vampirebook")
        );
    }

    private static ManualProfile worldsProfile() {
        return groupedProfile(
            "ingredient_book_worlds", "worlds",
            chapter("mirrors", "manual.warlockery.chapter.mirrors",
                "mirror_exit", "mirror_entry", "crafting_mirror_block",
                "crafting_handheld_mirror",
                "mirror_gifts", "mirror_duel", "mirror_passages",
                "crafting_mirror_surface"),
            chapter("spirit_world", "manual.warlockery.chapter.spirit_world",
                "dream_wake", "dream_entry", "dream_loot",
                "crafting_spirit_portal"),
            chapter("abyss", "manual.warlockery.chapter.abyss",
                "abyss_exit", "abyss_entry")
        );
    }

    // Keep the existing item ID so copies of the field guide already in the world still work.
    private static ManualProfile goblinServitudeProfile() {
        return groupedProfile(
            "ingredient_book_villages", "villages",
            chapter("trade", "manual.warlockery.villages.chapter.trade",
                "trade", "miners", "trouble"),
            chapter("patron", "manual.warlockery.villages.chapter.patron",
                "binding", "crafting_statue_of_hobgoblin_patron", "fetish_statue_worship", "patron_challenge"),
            chapter("quarry", "manual.warlockery.villages.chapter.quarry",
                "quarry", "crafting_servitude_collar", "assign_workers", "hauling"),
            chapter("smelting", "manual.warlockery.villages.chapter.smelting", "smelter", "sorting_ore"),
            chapter("forestry", "manual.warlockery.villages.chapter.forestry", "tree_farm", "replanting"),
            chapter("crown", "manual.warlockery.villages.chapter.crown", "pit_corners", "rings"),
            chapter("workers", "manual.warlockery.villages.chapter.workers", "stalled", "release")
        );
    }

    private static ManualProfile creaturesProfile() {
        return groupedProfile(
            "ingredient_book_creatures", "creatures",
            chapter("companions", "manual.warlockery.chapter.companions", "bonds", "couriers"),
            chapter("friends", "manual.warlockery.chapter.friends",
                "mob_familiar_cat", "mob_owl", "mob_toad",
                "mob_hellhound", "mob_storm_simian", "mob_spectral_familiar",
                "mob_bramble_colossus", "crafting_ingredient_bramble_colossus_seed", "mob_pale_steed"),
            chapter("town", "manual.warlockery.chapter.town",
                "mob_village_guard", "mob_nami", "mob_lycan_villager", "mob_werewolf_hunter"),
            chapter("wild", "manual.warlockery.chapter.wild",
                "mob_goblin", "mob_hobgoblin", "mob_circle_mage",
                "mob_mandrake", "mob_ent", "mob_dreamroot",
                "mob_parasytic_louse", "mob_thorned_pursuer", "mob_ironbound_sentinel",
                "mob_hex_bat"),
            chapter("night", "manual.warlockery.chapter.night",
                "mob_hedge_crone", "mob_feral_lycan", "mob_werewolf", "mob_vampire",
                "mob_blood_thrall", "mob_corpse", "mob_banshee",
                "mob_death", "mob_eldritch_watcher"),
            chapter("spirits", "manual.warlockery.chapter.spirits",
                "mob_spirit", "mob_lost_soul", "mob_spectre",
                "mob_poltergeist", "mob_nightmare", "mob_glass_doppelganger",
                "mob_echo_shade", "mob_illusion_creeper", "mob_illusion_spider",
                "mob_illusion_zombie", "mob_umbral_sigil"),
            chapter("sea", "manual.warlockery.chapter.sea",
                "bosses", "mob_demon", "mob_imp", "mob_emberhorn_archfiend",
                "mob_forgewarden", "mob_stonebroker", "mob_naamah",
                "mob_abyssal_regent")
        );
    }

    private static ManualProfile ritualProfile() {
        final Map<String, List<String>> grouped = groupSections(RITUAL_SECTIONS, ManualProfile::ritualChapter);
        final List<Chapter> chapters = Stream.of(
            Stream.of(chapter(
                "chalk", "manual.warlockery.chapter.chalk",
                "chalk", "crafting_chalkritual", "crafting_chalkritual_classic", "crafting_chalkinfernal", "crafting_chalk_veil",
                "crafting_chalkheart_from_gypsum", "golden_chalk",
                "crafting_ingredient_clay_jar_soft", "crafting_ingredient_clay_jar_from_smelting",
                "crafting_alchemical_oven", "machine_recipe_oven_saplings", "crafting_ingredient_quicklime",
                "crafting_altar", "machine_recipe_oven_fume_breath_of_the_goddess",
                "crafting_distilleryidle", "machine_recipe_distill_vitriol"
            )),
            Stream.of(chapter(
                "foundations",
                "manual.warlockery.chapter.foundations",
                "arthana",
                "spirit_locator",
                "veil_waystones",
                "crafting_ingredient_waystone",
                "ingredient_waystone",
                "ingredient_waystone_bound",
                "ingredient_waystone_creature_bound",
                "circletalisman",
                "ritual_ui", "helpers",
                "power"
            )),
            Stream.of(chapter(
                "crafting", "manual.warlockery.crafting.title",
                "crafting_ritual_knife", "crafting_arcane_focus",
                "crafting_sympathetic_vial", "crafting_wedding_ring",
                "crafting_scarecrow", "crafting_rowan_planks", "crafting_hex_ladder", "crafting_hex_ladder_classic",
                "crafting_wolf_head", "crafting_wolf_altar", "crafting_wolftrap",
                "crafting_wolftrap_with_wolfsbane", "crafting_wolftoken",
                "crafting_circletalisman", "crafting_trent_effigy", "crafting_trent_effigy_classic", "crafting_silversword",
                "crafting_silversword_from_dust"
            )),
            grouped.entrySet().stream().map(entry -> chapter(
                entry.getKey(),
                "manual.warlockery.chapter." + entry.getKey(),
                entry.getValue().toArray(String[]::new)
            )),
            Stream.of(chapter(
                "lycanthropy_trials",
                "manual.warlockery.chapter.lycanthropy_trials",
                Stream.concat(WEREWOLF_PROGRESSION_SECTIONS.stream(), Stream.of("mooncharm")).toArray(String[]::new)
            ))
        ).flatMap(Function.identity()).toList();
        return groupedProfile("ingredient_book_circle_magic", "circles", chapters.toArray(Chapter[]::new));
    }

    private static ManualProfile brewProfile() {
        final Map<String, List<String>> grouped = groupSections(BREW_SECTIONS, ManualProfile::brewChapter);
        final List<Chapter> chapters = Stream.concat(
            Stream.of(chapter(
                "brewing_primer",
                "manual.warlockery.chapter.brewing_primer",
                "kettle", "crafting_kettle", "crafting_kettle_classic",
                "crafting_ingredient_annointing_paste",
                "crafting_ingredient_annointing_paste_batch",
                "crafting_ingredient_brew_congealed_spirit",
                "machines",
                "machine_recipe_cauldron_colored_brew_water",
                "machine_recipe_cauldron_drop_of_luck", "machine_recipe_cauldron_drop_of_luck_with_rabbit_foot",
                "machine_recipe_kettle_redstone_soup",
                "machine_recipe_kettle_infusion_base", "machine_recipe_kettle_mystic_unguent",
                "machine_recipe_cauldron_flowing_spirit",
                "machine_recipe_cauldron_playercompass",
                "machine_recipe_cauldron_verdant_catalyst_prime",
                "custom_brews", "direct_reagents",
                "capacity",
                "power_duration",
                "brew_modifiers",
                "delivery",
                "bottling",
                "antidotes",
                "circle_brewing",
                "brew_casts",
                "brew_distance",
                "brew_grades",
                "diagnostics"
            ),
            chapter(
                "cauldron_offerings",
                "manual.warlockery.chapter.cauldron_offerings",
                "machine_recipe_cauldron_chalkheart",
                "machine_recipe_cauldron_chalkinfernal",
                "machine_recipe_cauldron_chalk_veil",
                "machine_recipe_cauldron_pitdirt",
                "machine_recipe_cauldron_pitgrass"
            ),
            chapter(
                "cauldron_materials",
                "manual.warlockery.chapter.cauldron_materials",
                "machine_recipe_cauldron_verdant_catalyst",
                "machine_recipe_cauldron_verdant_catalyst_prime_with_nether_wart",
                "machine_recipe_cauldron_nether_wart",
                "machine_recipe_cauldron_end_stone",
                "machine_recipe_cauldron_mutator"
            ),
            chapter(
                "cauldron_cooking",
                "manual.warlockery.chapter.cauldron_cooking",
                "machine_recipe_cauldron_cooked_porkchop",
                "machine_recipe_cauldron_cooked_beef",
                "machine_recipe_cauldron_cooked_chicken",
                "machine_recipe_cauldron_cooked_mutton",
                "machine_recipe_cauldron_cooked_odd_porkchop",
                "machine_recipe_cauldron_rotten_flesh"
            ),
            chapter(
                "fluid_vessels",
                "manual.warlockery.chapter.fluid_vessels",
                "bucketspirit", "buckethollowtears", "bucketerosionbrew", "bucketbrew"
            ),
            chapter("infusion_kettle", "manual.warlockery.chapter.infusion_kettle",
                "machine_recipe_kettle_congealed_spirit", "machine_recipe_kettle_flying_ointment",
                "machine_recipe_kettle_happenstance_oil", "machine_recipe_kettle_infusion_base_from_flowing_spirit",
                "machine_recipe_kettle_double_infusion_base", "machine_recipe_kettle_ghost_of_the_light",
                "machine_recipe_kettle_soul_of_the_world", "machine_recipe_kettle_spirit_of_the_veil"),
            chapter("materials", "manual.warlockery.ingredient.title",
            "crafting_ingredient_apple_wormy", "crafting_ingredient_frozen_heart", "crafting_ingredient_odd_porkchop_raw",
            "crafting_ingredient_ghost_of_the_light", "crafting_ingredient_soul_of_the_world",
            "crafting_ingredient_spirit_of_the_veil", "crafting_ingredient_nullcatalyst",
                "crafting_ingredient_nullcatalyst_duplicate",
            "crafting_ingredient_impregnated_leather", "crafting_ingredient_web", "crafting_bloodedwool",
            "crafting_ingredient_woven_cruor", "crafting_netherrack_from_gravel", "crafting_silver_ingot_from_smelting"),
            chapter("brew_storage", "manual.warlockery.chapter.brew_storage", "crafting_brewbag",
                "crafting_brewbag_classic", "brewbag")),
            grouped.entrySet().stream().map(entry -> chapter(
                entry.getKey(),
                "manual.warlockery.chapter." + entry.getKey(),
                entry.getValue().toArray(String[]::new)
            ))
        ).toList();
        return groupedProfile("cauldronbook", "codex", chapters.toArray(Chapter[]::new));
    }

    private static ManualProfile biomeProfile(final String id, final String title, final boolean extended) {
        final List<Chapter> chapters = new java.util.ArrayList<>();
        chapters.add(chapter(
            "biome_practice",
            "manual.warlockery.chapter.biome_practice",
            extended ? new String[] {"overview", "biome_notes", "crafting_ingredient_book_biomes", "crafting_bookbiomes2", "crafting_biomenote", "biomenote", "shifting_rite"}
                : new String[] {"overview", "biome_notes", "crafting_ingredient_book_biomes", "crafting_bookbiomes2", "crafting_biomenote", "biomenote"}
        ));
        groupSections(BIOME_SECTIONS, ManualProfile::biomeChapter).forEach((chapterId, sections) -> chapters.add(chapter(
            chapterId,
            "manual.warlockery.chapter." + chapterId,
            sections.toArray(String[]::new)
        )));
        return groupedProfile(id, title, chapters.toArray(Chapter[]::new));
    }

    private static ManualProfile vampireProfile() {
        return groupedProfile(
            "vampirebook",
            "immortal",
            chapter(
                "vampire_awakening",
                "manual.warlockery.chapter.vampire_awakening",
                Stream.concat(
                    // Saved torn-page progress indexes this sequence; utility guides live in Conjuration.
                    Stream.of("nami", "blood_audience"),
                    VAMPIRE_PROGRESSION_SECTIONS.subList(0, 2).stream()
                ).toArray(String[]::new)
            ),
            chapter(
                "vampire_trials",
                "manual.warlockery.chapter.vampire_trials",
                VAMPIRE_PROGRESSION_SECTIONS.subList(2, 6).toArray(String[]::new)
            ),
            chapter(
                "vampire_ascendance",
                "manual.warlockery.chapter.vampire_ascendance",
                VAMPIRE_PROGRESSION_SECTIONS.subList(6, 10).toArray(String[]::new)
            )
        );
    }

    private static ManualProfile conjurationProfile() {
        return groupedProfile(
            "ingredient_book_burning",
            "conjuration",
            chapter("brazier_workshop", "manual.warlockery.chapter.brazier_workshop",
                "crafting_brazier", "crafting_brazier_classic", "brazier",
                "machine_recipe_brazier_summon_spectre", "machine_recipe_brazier_summon_banshee",
                "machine_recipe_brazier_summon_poltergeist", "machine_recipe_brazier_deathly_veil",
                "machine_recipe_brazier_graveyard_mist", "machine_recipe_brazier_fortification_of_the_corpse",
                "machine_recipe_brazier_anguish_of_the_dead", "machine_recipe_brazier_drain_growth"),
            chapter(
                "conjuration",
                "manual.warlockery.chapter.conjuration",
                "summoning",
                "rite_call_beasts",
                "rite_call_familiar"
            ),
            chapter(
                "summoned_allies",
                "manual.warlockery.chapter.summoned_allies",
                "rite_summon_cat_familiar",
                "rite_summon_circle_mage",
                "rite_summon_familiar",
                "rite_guarding",
                "rite_summon_imp",
                "rite_summon_storm_simian",
                "rite_summon_witch"
            ),
            chapter(
                "summoned_spirits",
                "manual.warlockery.chapter.summoned_spirits",
                "rite_summon_banshee",
                "rite_summon_lost_soul",
                "rite_summon_parasytic_louse", "louse",
                "rite_summon_poltergeist",
                "rite_summon_spectre"
            ),
            chapter(
                "summoned_powers",
                "manual.warlockery.chapter.summoned_powers",
                "rite_blood_audience",
                "rite_summon_demon",
                "device_demon_heart",
                "rite_hell_on_earth", "archfiends_urn",
                "rite_summon_forgewarden",
                "rite_summon_reflection",
                "rite_summon_stonebroker",
                "rite_summon_thorned_pursuer",
                "rite_summon_wither"
            ),
            chapter(
                "bound_fetishes",
                "manual.warlockery.chapter.bound_fetishes",
                "crafting_scarecrow", "crafting_scarecrow_classic", "fetish_scarecrow",
                "fetish_trent_effigy",
                "crafting_dreamcatcher", "device_dream_weaver",
                "crafting_dream_weaver_fasting", "fetish_dream_weaver_fasting",
                "crafting_dream_weaver_fleet_foot", "fetish_dream_weaver_fleet_foot",
                "crafting_dream_weaver_intensity", "fetish_dream_weaver_intensity",
                "crafting_dream_weaver_iron_arm", "fetish_dream_weaver_iron_arm",
                "crafting_dream_weaver_nightmares", "fetish_dream_weaver_nightmares",
                "crafting_alluringskull",
                "crafting_alluringskull_classic", "device_alluring_skull", "fetish_alluring_skull",
                "crafting_statuegoddess", "crafting_statuegoddess_classic", "fetish_statue_goddess",
                "crafting_broken_hexes_statue", "fetish_statue_broken_hexes",
                "crafting_occluded_summons_statue", "fetish_statue_occluded_summons"
            ),
            chapter("goblin_patrons", "manual.warlockery.chapter.goblin_patrons",
                "crafting_statue_of_hobgoblin_patron", "crafting_statue_of_hobgoblin_patron_classic", "fetish_statue_worship",
                "crafting_servitude_collar", "patron_challenge"),
            chapter(
                "binding_tools",
                "manual.warlockery.chapter.binding_tools",
                "crafting_sympathetic_vial", "sympathetic_vials",
                "crafting_blood_crucible", "crafting_blood_crucible_classic", "bloodcrucible",
                "crafting_coffin",
                "crafting_coffin_with_bed", "coffinblock", "crafting_glass_goblet",
                "crafting_glass_goblet_classic", "glassgoblet",
                "beast_speech", "crafting_beast_speech_charm", "crafting_silver_tongue_charm",
                "crafting_replication_charge", "replication_charge",
                "crafting_ingredient_infernal_animus", "ingredient_infernal_animus",
                "crafting_sungrenade", "sungrenade"
            ),
            chapter(
                "imp_contracts",
                "manual.warlockery.chapter.imp_contracts",
                "ingredient_contract", "crafting_ingredient_contract",
                "crafting_ingredient_contract_fiery_touch", "ingredient_contract_fiery_touch",
                "crafting_ingredient_contract_evaporate", "ingredient_contract_evaporate",
                "crafting_ingredient_contract_resist_fire", "ingredient_contract_resist_fire",
                "crafting_ingredient_contract_smelting", "ingredient_contract_smelting",
                "crafting_ingredient_contract_blaze", "ingredient_contract_blaze",
                "crafting_ingredient_contract_torment", "ingredient_contract_torment"
            ),
            chapter(
                "workshop_devices",
                "manual.warlockery.chapter.workshop_devices",
                "crafting_leech_chest", "leechchest",
                "crafting_shaded_glass", "shadedglass", "shadedglass_active",
                "crafting_beartrap", "crafting_beartrap_classic", "device_bear_trap",
                "crafting_wickerbundle", "crafting_wickerbundle_classic",
                "crafting_wickerbundle_bloodied", "device_wicker_bundle",
                "rowanwooddoor", "ingredient_door_key", "crafting_rowan_door_key",
                "crafting_ingredient_door_alder", "crafting_ingredient_door_rowan",
                "ingredient_door_keyring", "crafting_rowan_keyring"
            ),
            chapter("colored_glass", "manual.warlockery.chapter.colored_glass",
                "crafting_black_shaded_glass", "crafting_blue_shaded_glass", "crafting_brown_shaded_glass",
                "crafting_cyan_shaded_glass", "crafting_gray_shaded_glass", "crafting_green_shaded_glass",
                "crafting_light_blue_shaded_glass", "crafting_light_gray_shaded_glass",
                "crafting_lime_shaded_glass", "crafting_magenta_shaded_glass", "crafting_orange_shaded_glass",
                "crafting_pink_shaded_glass", "crafting_purple_shaded_glass", "crafting_red_shaded_glass",
                "crafting_white_shaded_glass", "crafting_yellow_shaded_glass"),
            chapter(
                "sympathetic_dolls",
                "manual.warlockery.chapter.sympathetic_dolls",
                "crafting_doll", "doll",
                "crafting_doll_shelf", "fetish_doll_shelf",
                "crafting_earth_guard_doll", "earth_guard_doll",
                "crafting_water_guard_doll", "water_guard_doll",
                "crafting_hunger_guard_doll", "hunger_guard_doll",
                "crafting_fire_guard_doll", "fire_guard_doll",
                "crafting_tool_mending_doll", "tool_mending_doll",
                "crafting_death_guard_doll", "death_guard_doll",
                "crafting_hex_guard_doll", "hex_guard_doll",
                "crafting_hexing_doll", "hexing_doll",
                "crafting_blood_link_doll", "blood_link_doll",
                "crafting_doll_guard", "doll_guard",
                "crafting_armor_mending_doll", "armor_mending_doll"
            ),
            chapter("enchanted_reagents", "manual.warlockery.chapter.enchanted_reagents",
                "crafting_ingredient_bone_needle", "ingredient_bone_needle",
                "crafting_ingredient_graveyard_dust", "ingredient_graveyard_dust",
                "ingredient_creeper_heart", "crafting_gunpowder_from_creeper_heart",
                "crafting_blooded_wool_smelting", "crafting_ingredient_rock", "ingredient_rock"),
            chapter(
                "capturing_and_calling",
                "manual.warlockery.chapter.capturing_and_calling",
                "crafting_ingredient_bat_ball",
                "ingredient_bat_ball",
                "spectralstone",
                "ingredient_subdued_spirit",
                "ingredient_subdued_spirit_village",
                "hornofthehunt",
                "ingredient_fool_skull",
                "ingredient_necro_stone",
                "ingredient_soul_of_torment"
            ),
            chapter(
                "spirit_world",
                "manual.warlockery.chapter.spirit_world",
                "spirit_world_entry",
                "spirit_world_laws",
                "spirit_world_harvest",
                "spirit_world_nightmares", "dream_charm", "crafting_ingredient_charm_disrupted_dreams",
                "crafting_ingredient_sleeping_apple"
            )
        );
    }

    private static ManualProfile distillingProfile() {
        return groupedProfile(
            "ingredient_book_distilling",
            "distilling",
            chapter(
                "distilling_practice",
                "manual.warlockery.chapter.distilling_practice",
                "crafting_distilleryidle", "crafting_distilleryidle_classic",
                "crafting_altar", "crafting_altar_classic",
                "power", "onboarding_altar",
                "crafting_ritual_knife", "crafting_candelabra",
                "crafting_candelabra_classic", "crafting_chalice",
                "crafting_chalice_classic",
                "crafting_ingredient_chalice_full", "crafting_ingredient_pentacle",
                "crafting_ingredient_pentacle_classic",
                "inputs",
                "outputs",
                "automation"
            ),
            chapter(
                "distilling_recipes",
                "manual.warlockery.chapter.distilling_recipes",
                DISTILLING_RECIPE_SECTIONS.toArray(String[]::new)
            ),
            chapter("portable_altar_power", "manual.warlockery.chapter.portable_altar_power",
                "crafting_ingredient_attuned_stone", "ingredient_attuned_stone",
                "rite_charge_attuned_stone", "ingredient_attuned_stone_charged"),
            chapter("workshop_tools", "manual.warlockery.chapter.workshop_tools", "crafting_spinningwheel", "crafting_spinningwheel_classic", "spinningwheel",
                "machine_recipe_spin_wool", "machine_recipe_spin_fanciful_thread", "machine_recipe_spin_golden_thread",
                "crafting_gold_nugget_from_golden_thread",
                "machine_recipe_spin_tormented_twine", "crafting_silver_ingot_from_smelting",
                "crafting_silvervat", "crafting_silvervat_classic", "silvervat", "machine_recipe_silver_vat_silver_dust"),
            chapter("smith", "manual.warlockery.chapter.smith",
                "crafting_silver_ingot_from_blasting", "crafting_raw_silver_block", "crafting_raw_silver_from_block",
                "crafting_silver_block", "crafting_silver_ingot_from_block", "crafting_silver_ingot_from_nuggets",
                "crafting_silver_nugget", "crafting_silveraxe", "crafting_silverhoe",
                "crafting_silverpickaxe", "crafting_silvershovel", "crafting_delvealloy_ingot_from_smelting",
                "crafting_delvealloy_ingot_from_blasting", "crafting_delvealloy_block", "crafting_delvealloy_ingot_from_block",
                "crafting_raw_delvealloy_block", "crafting_raw_delvealloy_from_block", "crafting_delvealloyaxe",
                "crafting_delvealloyboots", "crafting_delvealloychestplate", "crafting_delvealloyhelm", "crafting_delvealloyhelm_classic",
                "crafting_delvealloyhoe", "crafting_delvealloyleggings", "crafting_delvealloypickaxe", "crafting_delvealloypickaxe_classic",
                "crafting_delvealloyshovel", "crafting_delvealloysword")
        );
    }

    private static ManualProfile herbologyProfile() {
        return groupedProfile(
            "ingredient_book_herbology",
            "herbology",
            chapter(
                "cultivated_herbs",
                "manual.warlockery.chapter.cultivated_herbs",
                "crops", "onboarding_warlock",
                "plant_artichoke",
                "ingredient_artichoke",
                "plant_belladonna",
                "plant_garlic", "crafting_garlic_garland", "crafting_garlic_garland_classic",
                "plant_mandrake",
                "plant_dreamroot",
                "seedsdreamroot",
                "plant_snowbell",
                "plant_wolfsbane",
                "plant_wormwood"
            ),
            chapter(
                "wild_plants",
                "manual.warlockery.chapter.wild_plants",
                "plant_ember_moss",
                "plant_glint_weed",
                "plant_spanish_moss",
                "hex_sapling",
                "vine",
                "plant_somnian_cotton",
                "plant_leaping_lily", "crafting_leapinglily",
                "plant_blood_rose",
                "plant_bramble",
                "plant_void_bramble", "crafting_voidbramble", "crafting_voidbramble_classic", "device_void_bramble",
                "crafting_plantmine", "device_plant_mine",
                "plant_grassper",
                "plant_pitgrass",
                "crafting_critter_snare",
                "plant_critter_snare"
            ),
            chapter("loaded_mines", "manual.warlockery.chapter.loaded_mines",
                "crafting_plant_mine_dandelion_ink", "crafting_plant_mine_dandelion_sprouting",
                "crafting_plant_mine_dandelion_thorns", "crafting_plant_mine_dandelion_webs",
                "crafting_plant_mine_dead_bush_ink", "crafting_plant_mine_dead_bush_sprouting",
                "crafting_plant_mine_dead_bush_thorns", "crafting_plant_mine_dead_bush_webs",
                "crafting_plant_mine_poppy_ink", "crafting_plant_mine_poppy_sprouting",
                "crafting_plant_mine_poppy_thorns", "crafting_plant_mine_poppy_webs"),
            chapter(
                "mutations",
                "manual.warlockery.chapter.mutations",
                "crafting_mutator",
                "mutator",
                "mutations",
                "sprig_chests", "sprig_bramble", "sprig_creatures",
                "toad_mutation",
                "minedrake_mutation",
                "minedrake_bulbs",
                "safe_harvest"
            ),
            chapter(
                "vampire_gear",
                "manual.warlockery.chapter.vampire_gear",
                "crafting_canesword", "canesword",
                "crafting_vampirehat", "crafting_vampirecoat", "crafting_vampirecoat_female",
                "crafting_vampirelegs", "crafting_vampirelegs_kilt", "crafting_vampireboots",
                "crafting_vampirehelmet", "crafting_vampirechaincoat", "crafting_vampirechaincoat_female"
            ),
            chapter(
                "field_tools",
                "manual.warlockery.chapter.field_tools",
                "crafting_boline",
                "boline",
                "ingredient_icy_needle",
                "ingredient_wolfsbane",
                "crafting_universal_antidote", "crafting_universal_antidote_classic", "universal_antidote",
                "crafting_ingredient_purified_milk", "crafting_ingredient_purified_milk_from_cake", "ingredient_purified_milk",
                "crafting_warm_blood_from_blood_poppy", "ingredient_warm_blood",
                "crafting_ingredient_verdant_catalyst", "ingredient_verdant_catalyst",
                "ingredient_verdant_catalyst_prime", "verdant_food", "crafting_poisonous_potatoes",
                "ingredient_redstone_soup"
            ),
            chapter("planks", "manual.warlockery.chapter.planks",
                "crafting_alder_planks", "crafting_hawthorn_planks")
        );
    }

    private static ManualProfile infusionProfile() {
        return groupedProfile(
            "ingredient_book_infusions",
            "infusions",
            chapter(
                "infusion_practice",
                "manual.warlockery.chapter.infusion_practice",
                "oil",
                "crafting_ingredient_happenstance_oil", "paths",
                "focus", "arcane_focus", "arcane_focus_targets",
                "infusion_passives", "imp_attunement",
                "infernal_sacrifices", "infernal_sacrifices_movement",
                "reserve"
            ),
            chapter(
                "personal_infusions",
                "manual.warlockery.chapter.personal_infusions",
                "rite_infusion_earth",
                "rite_infusion_ender",
                "rite_infusion_hell",
                "rite_infusion_light",
                "rite_infusion_sky",
                "rite_recharge_infusion"
            ),
            chapter(
                "object_infusions",
                "manual.warlockery.chapter.object_infusions",
                "rite_infuse_brew_grave", "ingredient_brew_grave",
                "rite_infuse_brew_soaring",
                "crafting_ingredient_broom",
                "crafting_ingredient_flying_ointment", "rite_infuse_broom", "brooms",
                "rite_infuse_crystal_ball",
                "rite_infuse_mirror",
                "crafting_ingredient_mystic_unguent", "machine_recipe_kettle_mystic_unguent",
                "rite_infuse_mystic_branch",
                "rite_infuse_seer_stone",
                "crafting_replication_staff", "replication_staff"
            ),
            chapter(
                "enchanted_clothing",
                "manual.warlockery.chapter.enchanted_clothing",
                "crafting_earmuffs", "earmuffs",
                "crafting_seepingshoes", "seepingshoes", "crafting_barkbelt", "barkbelt",
                "crafting_twisting_band_inverted", "twisting_band", "crafting_twisting_band", "crafting_iceslippers", "iceslippers",
                "crafting_bitingbelt", "bitingbelt",
                "crafting_emberstep_slippers", "emberstep_slippers"
            ),
            chapter(
                "patron_equipment",
                "manual.warlockery.chapter.patron_equipment",
                "forgewardens_girdle", "stonebrokers_quiver"
            ),
            chapter(
                "death_disguise",
                "manual.warlockery.chapter.death_disguise",
                "crafting_deathscowl", "deathscowl", "deathsrobe", "deathsfeet", "deathshand"
            ),
            chapter(
                "brewing_garb",
                "manual.warlockery.chapter.brewing_garb",
                "crafting_warlockhat", "warlockhat", "garb_care",
                "crafting_warlockrobe", "warlockrobe", "hedge_crones_hat",
                "crafting_necromancerrobe", "necromancerrobe"
            ),
            chapter(
                "silver_armor",
                "manual.warlockery.chapter.silver_armor",
                "crafting_silverhelm", "silverhelm",
                "crafting_silverchestplate", "silverchestplate", "crafting_silverleggings", "silverleggings",
                "crafting_silverboots", "silverboots"
            ),
            chapter(
                "hunter_armor",
                "manual.warlockery.chapter.hunter_armor",
                "hunters", "crafting_ingredient_nullifiedleather",
                "crafting_werewolf_hunter_hat", "werewolf_hunter_hat",
                "crafting_werewolf_hunter_coat", "werewolf_hunter_coat", "crafting_werewolf_hunter_leggings", "werewolf_hunter_leggings",
                "crafting_werewolf_hunter_boots", "werewolf_hunter_boots",
                "crafting_werewolf_hunter_hat_silvered", "werewolf_hunter_hat_silvered",
                "crafting_werewolf_hunter_coat_silvered", "werewolf_hunter_coat_silvered",
                "crafting_werewolf_hunter_leggings_silvered", "werewolf_hunter_leggings_silvered",
                "crafting_werewolf_hunter_boots_silvered", "werewolf_hunter_boots_silvered",
                "crafting_werewolf_hunter_hat_dawn", "werewolf_hunter_hat_dawn",
                "crafting_werewolf_hunter_coat_dawn", "werewolf_hunter_coat_dawn",
                "crafting_werewolf_hunter_leggings_dawn", "werewolf_hunter_leggings_dawn",
                "crafting_werewolf_hunter_boots_dawn", "werewolf_hunter_boots_dawn"
            ),
            chapter(
                "hunter_ammunition",
                "manual.warlockery.chapter.hunter_ammunition",
                "crafting_handbow", "crafting_ingredient_stake",
                "crafting_ingredient_bolt_stake", "ingredient_bolt_stake",
                "crafting_ingredient_bolt_holy", "ingredient_bolt_holy",
                "crafting_ingredient_bolt_splitting", "ingredient_bolt_splitting",
                "crafting_silver_bolts", "crafting_ingredient_bolt_silver_from_ingot", "ingredient_bolt_silver",
                "crafting_ingredient_bolt_anti_magic", "ingredient_bolt_anti_magic"
            )
        );
    }

    private static ManualProfile fumesProfile() {
        return groupedProfile(
            "ingredient_book_oven",
            "fumes",
            chapter(
                "fume_workshop",
                "manual.warlockery.chapter.fume_workshop",
                "crafting_alchemical_oven", "crafting_alchemical_oven_classic",
                "crafting_ingredient_soft_clay_jar",
                "crafting_ingredient_clay_jar_from_smelting",
                "crafting_ingredient_ash_wood_from_smelting",
                "crafting_bone_meal_with_2_wood_ash", "crafting_bone_meal_with_4_wood_ash", "crafting_bone_meal_with_6_wood_ash", "crafting_bone_meal_with_8_wood_ash",
                "crafting_ingredient_odd_porkchop_cooked_from_smelting",
                "crafting_stewraw", "crafting_stew_from_smelting",
                "oven",
                "jars", "saplings",
                "funnels", "crafting_fume_funnel", "crafting_fume_funnel_classic", "crafting_ingredient_fume_filter", "crafting_filtered_fume_funnel"
            ),
            chapter("sun_collector", "item.warlockery.daylightcollector",
                "crafting_daylightcollector", "crafting_daylightcollector_classic", "crafting_ingredient_quartz_sphere", "device_sun_collector"
            ),
            chapter(
                "common_fumes",
                "manual.warlockery.chapter.common_fumes",
                recipeSections("oven_logs", "oven_saplings", "oven_fume_breath_of_the_goddess",
                    "oven_fume_hint_of_rebirth", "oven_other_saplings")
            ),
            chapter(
                "tree_essences",
                "manual.warlockery.chapter.tree_essences",
                recipeSections(
                    "oven_alder_sapling",
                    "oven_essence_alder",
                    "oven_hawthorn_sapling",
                    "oven_essence_hawthorn",
                    "oven_rowan_sapling",
                    "oven_essence_rowan"
                )
            ),
            chapter(
                "oven_transformations",
                "manual.warlockery.chapter.oven_transformations",
                recipeSections("oven_acacia_sapling", "oven_dark_oak_sapling", "oven_stew")
            )
        );
    }

    private static ManualProfile symbologyProfile() {
        return groupedProfile(
            "ingredient_book_wands",
            "symbology",
            chapter(
                "foci_and_staves",
                "manual.warlockery.chapter.foci_and_staves",
                "focus", "mysticbranch", "splinter", "mysticbranch_signs",
                "deflection"
            ),
            chapter("branch_signs", "manual.warlockery.chapter.branch_signs",
                BranchGestures.patterns().values().stream()
                    .map(sign -> "sign_" + sign.spell().id()).distinct().toArray(String[]::new)),
            chapter(
                "gestures_and_marks",
                "manual.warlockery.chapter.gestures_and_marks",
                "gestures", "rite_infuse_crystal_ball", "device_crystal_ball"
            ),
            chapter("divination_tools", "manual.warlockery.chapter.divination_tools",
                "crafting_divinerwater", "divinerwater", "crafting_divinerlava", "divinerlava",
                "machine_recipe_cauldron_playercompass", "playercompass",
                "crafting_shelfcompass", "shelfcompass",
                "rite_infuse_seer_stone", "ingredient_seer_stone"),
            chapter("travel_tools", "manual.warlockery.chapter.travel_tools",
                "crafting_mirror_block",
                "crafting_handheld_mirror", "crafting_mirror_surface", "mirrorblock", "mirrorblock2", "mirrorwall",
                "rite_infuse_mirror", "mirror", "crafting_ruby_slippers", "ruby_slippers")
        );
    }

    private static ManualProfile groupedProfile(
        final String id,
        final String title,
        final Chapter... chapters
    ) {
        final List<Chapter> ordered = new java.util.ArrayList<>();
        final boolean tribes = "ingredient_book_villages".equals(id);
        // Keep the field notes together and preserve the section IDs used by links and bookmarks.
        ordered.add(tribes
            ? chapter("introduction", "manual.warlockery.preamble.title",
                "preamble", "first_project", "goblin_huts", "hobgoblins", "caravans")
            : chapter("introduction", "manual.warlockery.preamble.title", "preamble"));
        // Torn Pages unlock sections by index. Nami remains the first lesson after the introduction.
        if (!"vampirebook".equals(id) && !tribes) {
            final String[] lessons = switch (id) {
                case "ingredient_book_getting_started" -> new String[] {"first_project", "shelf", "smoke", "light", "trouble"};
                case "ingredient_book_herbology" -> new String[] {"first_project", "onboarding_seeds", "trouble"};
                case "ingredient_book_oven" -> new String[] {"first_project", "onboarding_oven", "trouble"};
                case "ingredient_book_distilling" -> new String[] {"first_project", "onboarding_distillery", "trouble"};
                case "ingredient_book_circle_magic" -> new String[] {"first_project", "onboarding_cast", "trouble"};
                default -> new String[] {"first_project", "trouble"};
            };
            final String firstTitle = switch (title) {
                case "start" -> "manual.warlockery.chapter.first_workshop";
                case "satchel" -> "manual.warlockery.satchel.chapter.choosing";
                default -> "manual.warlockery." + title + ".first_project.title";
            };
            ordered.add(chapter("first_project", firstTitle, lessons));
            if (Set.of("herbology", "distilling", "symbology", "codex", "circles",
                "creatures", "biomes", "biomes_extended", "satchel").contains(title)) {
                ordered.add(chapter("field_index", indexTitleKey(title), "field_index"));
            }
        }
        ordered.addAll(List.of(chapters));
        if (!"vampirebook".equals(id)) {
            final List<String> guide = new java.util.ArrayList<>();
            if ("start".equals(title)) {
                guide.addAll(List.of("onboarding_first_steps", "onboarding_skills", "onboarding_adventures"));
            } else {
                guide.add("onboarding_library");
            }
            if ("worlds".equals(title)) guide.add("onboarding_escape");
            final String recipe = "crafting_" + id;
            if (ordered.stream().noneMatch(chapter -> chapter.sections().contains(recipe))) {
                guide.add(recipe);
                if ("cauldronbook".equals(id)) guide.add("crafting_cauldronbook_classic");
            }
            ordered.add(new Chapter("book_guide", "manual.warlockery.chapter.book_guide", guide));
        }
        return new ManualProfile(
            id,
            title,
            ordered.stream().flatMap(chapter -> chapter.sections().stream()).toList(),
            ordered
        );
    }

    private static Chapter chapter(final String id, final String titleKey, final String... sections) {
        return new Chapter(id, titleKey, List.of(sections));
    }

    private static Map<String, List<String>> groupSections(
        final List<String> sections,
        final Function<String, String> classifier
    ) {
        final Map<String, List<String>> groups = new LinkedHashMap<>();
        sections.forEach(section -> groups.computeIfAbsent(classifier.apply(section), _ -> new java.util.ArrayList<>())
            .add(section));
        return groups;
    }

    private static List<String> entries(final String prefix, final String entries) {
        return Stream.of(entries.split("\\s+"))
            .map(String::strip)
            .filter(entry -> !entry.isEmpty())
            .map(prefix::concat)
            .toList();
    }

    private static String[] recipeSections(final String... recipeIds) {
        return Stream.of(recipeIds).map(MACHINE_RECIPE_PREFIX::concat).toArray(String[]::new);
    }

    private static String biomeChapter(final String section) {
        final String id = section.substring(BIOME_PREFIX.length());
        if (startsWithAny(id, "nether_", "warped_forest", "crimson_forest", "soul_sand_valley", "basalt_deltas")) {
            return "nether_biomes";
        }
        if (startsWithAny(id, "the_end", "end_", "small_end_islands")) {
            return "end_biomes";
        }
        if (id.equals("cherry_grove")) {
            return "green_lands";
        }
        if (containsAny(id, "snow", "ice", "frozen", "peak", "slope") || id.equals("grove")) {
            return "cold_lands_and_peaks";
        }
        if (containsAny(id, "ocean", "river", "beach", "shore", "swamp")) {
            return "waters_and_shores";
        }
        if (containsAny(id, "desert", "savanna", "badlands", "windswept")) {
            return "dry_and_windswept_lands";
        }
        if (containsAny(id, "cave", "deep_dark", "mushroom", "the_void")) {
            return "caves_and_strange_places";
        }
        return "green_lands";
    }

    private static String ritualChapter(final String section) {
        final String id = section.substring(RITUAL_PREFIX.length());
        if (startsWithAny(id, "bind_", "copy_waystone", "charge_attuned", "corrupt_doll")) {
            return "binding_rites";
        }
        if (id.equals("guarding") || startsWithAny(id, "summon_", "call_")) {
            return "summoning_rites";
        }
        if (startsWithAny(id, "hex_", "cure_", "blight", "blindness")) {
            return "hexes_and_cures";
        }
        if (startsWithAny(id, "infuse_", "infusion_", "recharge_infusion")) {
            return "infusion_rites";
        }
        if (startsWithAny(id, "fertility", "forestation", "natures_power", "drain_growth", "climate_change",
            "storm", "rain_", "volcano", "cook_food", "ice_shell", "graveyard_mist")) {
            return "land_and_weather";
        }
        if (startsWithAny(id, "teleport_", "transpose_", "part_earth", "raise_earth", "manifestation")) {
            return "passage_rites";
        }
        if (startsWithAny(id, "deathly_", "necro", "spectral_", "anguish_", "prior_incarnation",
            "imprisonment", "fortification_of_the_corpse")) {
            return "death_and_spirits";
        }
        return "greater_rites";
    }

    private static String brewChapter(final String section) {
        final String id = section.substring(BREW_PREFIX.length());
        if (containsAny(id, "heal", "health", "absorption", "regeneration", "fullness", "resistance",
            "remove_debuff", "keep_")) {
            return "restorative_brews";
        }
        if (containsAny(id, "movement", "jump", "float", "fall", "soaring", "air_hike", "swim", "transpose",
            "sinking", "frogs_leg")) {
            return "movement_brews";
        }
        if (containsAny(id, "grow", "fertiliz", "flower", "sapling", "harvest", "plant", "tree", "leaves",
            "land", "vines", "thorns", "web", "blight", "erosion")) {
            return "verdant_brews";
        }
        if (containsAny(id, "fire", "flame", "inferno", "combust", "freeze", "frost", "ice", "snow", "water",
            "lava", "blast", "volatility")) {
            return "elemental_brews";
        }
        if (containsAny(id, "bat", "soul", "spirit", "dead", "undead", "demon", "grave", "raising")) {
            return "spirit_brews";
        }
        if (containsAny(id, "poison", "harm", "wither", "weak", "blind", "paralysis", "infection", "disease",
            "fear", "wasting", "curse", "nightmare", "insanity")) {
            return "baneful_brews";
        }
        if (containsAny(id, "animal_", "werewolf", "vampire", "demonbane", "insect_bane", "toad", "flock",
            "bodega", "abyssal")) {
            return "creature_brews";
        }
        if (containsAny(id, "invisible", "night_vision", "remove_", "stout_belly", "absorb_magic",
            "attract_arrows", "gas_immunity", "ender_inhibition", "reflect_", "repel_attacker", "grotesque")) {
            return "protective_brews";
        }
        if (containsAny(id, "pulverize", "part_", "solidify_", "substitution", "resizing", "shifting_seasons",
            "tint_skin")) {
            return "transmutation_brews";
        }
        return "utility_brews";
    }

    private static boolean startsWithAny(final String value, final String... prefixes) {
        return Stream.of(prefixes).anyMatch(value::startsWith);
    }

    private static boolean containsAny(final String value, final String... fragments) {
        return Stream.of(fragments).anyMatch(value::contains);
    }

    private static boolean isRitualSection(final String section) {
        return section.startsWith(RITUAL_PREFIX);
    }

    private static boolean isBrewSection(final String section) {
        return section.startsWith(BREW_PREFIX);
    }

    private static boolean isBiomeSection(final String section) {
        return section.startsWith(BIOME_PREFIX);
    }

    private static boolean isMachineRecipeSection(final String section) {
        return section.startsWith(MACHINE_RECIPE_PREFIX);
    }

    private static String normalized(final String value, final String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return value.strip();
    }

    public record Chapter(String id, String titleKey, List<String> sections) {
        public Chapter {
            id = normalized(id, "chapter id");
            titleKey = normalized(titleKey, "chapter title key");
            sections = List.copyOf(sections);
            if (sections.isEmpty() || sections.stream().anyMatch(String::isBlank)
                || Set.copyOf(sections).size() != sections.size()) {
                throw new IllegalArgumentException("A chapter requires unique named subchapters");
            }
        }
    }
}
