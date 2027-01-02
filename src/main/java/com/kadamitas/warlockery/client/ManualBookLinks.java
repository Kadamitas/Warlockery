package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.item.manual.ManualProfile;
import com.kadamitas.warlockery.item.manual.ManualView;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

final class ManualBookLinks {
    private ManualBookLinks() {}

    static List<Reference> references(final ManualProfile profile, final String section) {
        final var guide = ManualProfile.itemGuide(section);
        if (profile.id().equals("ingredient_book_satchel") && guide.isPresent()) {
            final var source = guide.orElseThrow();
            final var links = new java.util.ArrayList<Reference>();
            ManualIngredientGuide.source("warlockery:" + section).ifPresent(links::add);
            if (section.startsWith("ingredient_contract")) links.add(new Reference(source, section));
            else links.addAll(references(source, section));
            return List.copyOf(links);
        }
        if (section.startsWith("werewolf_hunter_")) return List.of(reference("infusions", "hunters"));
        if (section.equals("rite_infuse_seer_stone")) return List.of(reference("infusions", "oil"),
            reference("circle_magic", "ritual_ui"), reference("circle_magic", "power"));
        if (section.equals("rite_blood_audience")) return List.of(reference("circle_magic", "rite_necrostone"),
            reference("brews", "machine_recipe_cauldron_drop_of_luck"), reference("circle_magic", "ritual_ui"),
            reference("circle_magic", "power"));
        if (section.equals("rite_summon_cat_familiar")) return List.of(reference("distilling", "machine_recipe_distill_magic"),
            reference("distilling", "machine_recipe_distill_infernal_blood_from_netherrack"),
            reference("circle_magic", "ritual_ui"), reference("circle_magic", "power"));
        if (section.equals("rite_bind_warlock_ladder")) return List.of(reference("circle_magic", "crafting_hex_ladder"),
            reference("circle_magic", "ritual_ui"), reference("circle_magic", "power"));
        if (section.equals("rite_cure_vampire") || section.equals("rite_cure_wolf"))
            return List.of(reference("circle_magic", "helpers"), reference("circle_magic", "ritual_ui"), reference("circle_magic", "power"));
        if (section.equals("rite_bind_statue_player")) return List.of(reference("villages", "binding"),
            reference("villages", "quarry"), reference("villages", "tree_farm"),
            reference("circle_magic", "ritual_ui"), reference("circle_magic", "power"));
        if (section.startsWith("rite_")) return List.of(reference("circle_magic", "ritual_ui"), reference("circle_magic", "power"));
        if (section.equals("brew_entry_summon_abyssal_regent")) return List.of(reference("worlds", "abyss_exit"),
            reference("creatures", "mob_abyssal_regent"), reference("brews", "machines"));
        if (section.equals("brew_entry_sleeping")) return List.of(reference("worlds", "dream_wake"),
            reference("herbology", "plant_snowbell"), reference("brews", "machines"));
        if (section.startsWith("brew_entry_")) return List.of(reference("brews", "machines"));
        if (section.startsWith("machine_recipe_brazier_")) return List.of(reference("burning", "brazier"));
        if (section.equals("machine_recipe_cauldron_drop_of_luck")) return List.of(
            reference("distilling", "machine_recipe_distill_refined_evil"), reference("brews", "machines"));
        if (section.equals("machine_recipe_distill_refined_evil")) return List.of(
            reference("distilling", "machine_recipe_distill_diamond_vapour"), reference("distilling", "inputs"));
        if (section.startsWith("machine_recipe_distill_")) return List.of(reference("distilling", "inputs"));
        if (section.startsWith("machine_recipe_oven_")) return List.of(reference("oven", "oven"));
        if (section.startsWith("machine_recipe_spin_")) return List.of(reference("distilling", "spinningwheel"));
        if (section.startsWith("machine_recipe_silver_")) return List.of(reference("distilling", "silvervat"));
        if (section.startsWith("machine_recipe_kettle_") || section.startsWith("machine_recipe_cauldron_"))
            return List.of(reference("brews", "machines"));

        return switch (section) {
            case "preamble" -> routes(profile);
            case "onboarding_library" -> ManualProfile.profiles().stream()
                .filter(book -> book.sections().contains("preamble"))
                .map(book -> new Reference(book, "preamble")).toList();
            case "ingredient_subdued_spirit", "ingredient_attuned_stone" ->
                List.of(reference("circle_magic", "spirit_locator"));
            case "ingredient_waystone_creature_bound" -> List.of(reference("circle_magic", "veil_waystones"));
            case "arcane_focus", "arcane_focus_targets" -> List.of(reference("infusions", "imp_attunement"));
            case "mob_imp" -> List.of(reference("circle_magic", "rite_summon_imp"),
                reference("burning", "ingredient_contract"), reference("infusions", "imp_attunement"));
            case "imp_attunement" -> List.of(reference("burning", "ingredient_contract"),
                reference("infusions", "arcane_focus"));
            case "ingredient_contract_fiery_touch", "ingredient_contract_evaporate",
                "ingredient_contract_resist_fire", "ingredient_contract_smelting", "ingredient_contract_blaze" ->
                List.of(reference("burning", "ingredient_contract"));
            case "field_index" -> indexLinks(profile);
            case "kettle" -> local(profile, "crafting_kettle", "machine_recipe_kettle_redstone_soup",
                "machine_recipe_kettle_infusion_base", "brew_entry_fire_resistance", "machines");
            case "first_project" -> openingLinks(profile);
            case "mirrorblock" -> List.of(reference("worlds", "mirror_exit"), reference("worlds", "mirror_duel"),
                reference("wands", "mirrorwall"), reference("wands", "mirrorblock2"));
            case "mirrorblock2" -> List.of(reference("worlds", "mirror_passages"), reference("worlds", "mirror_exit"));
            case "mirrorwall" -> List.of(reference("wands", "crafting_mirror_surface"), reference("wands", "mirror"));
            case "mirror_entry" -> List.of(reference("worlds", "mirror_gifts"), reference("worlds", "mirror_exit"),
                reference("worlds", "mirror_duel"), reference("worlds", "mirror_passages"), reference("wands", "mirror"));
            case "mirror_duel" -> local(profile, "mirror_exit", "mirror_gifts", "mirror_passages");
            case "mirror_passages" -> List.of(reference("worlds", "mirror_exit"), reference("wands", "mirrorblock2"));
            case "mirror_gifts" -> List.of(reference("burning", "sympathetic_vials"), reference("burning", "replication_charge"));
            case "dream_entry" -> List.of(reference("worlds", "dream_wake"), reference("herbology", "plant_snowbell"),
                reference("brews", "brew_entry_sleeping"), reference("burning", "spirit_world_laws"));
            case "dream_wake" -> List.of(reference("worlds", "dream_entry"), reference("circle_magic", "rite_manifestation"));
            case "dream_loot" -> List.of(reference("burning", "spirit_world_harvest"), reference("brews", "brew_entry_flowing_spirit"));
            case "abyss_entry", "sign_abyssal_banishment", "ingredient_contract_torment", "ingredient_soul_of_torment" ->
                List.of(reference("worlds", "abyss_exit"), reference("brews", "brew_entry_summon_abyssal_regent"));
            case "shops" -> List.of(reference("getting_started", "wool"), reference("getting_started", "trust"),
                reference("herbology", "onboarding_warlock"), reference("circle_magic", "spirit_locator"));
            case "wool" -> local(profile, "shops");
            case "trust" -> local(profile, "guard", "defense");
            case "guard", "defense" -> List.of(reference("getting_started", "trust"), reference("creatures", "mob_village_guard"));
            case "goblin_huts" -> local(profile, "hobgoblins", "trade");
            case "hobgoblins" -> local(profile, "caravans", "trade", "miners");
            case "caravans" -> local(profile, "trade", "miners", "tree_farm");
            case "trade" -> List.of(reference("villages", "miners"), reference("villages", "trouble"),
                reference("villages", "tree_farm"), reference("getting_started", "metals"));
            case "miners" -> local(profile, "binding", "quarry", "smelter", "tree_farm");
            case "binding" -> List.of(reference("circle_magic", "rite_bind_statue_player"),
                reference("villages", "fetish_statue_worship"), reference("villages", "quarry"),
                reference("villages", "tree_farm"));
            case "fetish_statue_worship" -> List.of(reference("villages", "binding"),
                reference("villages", "patron_challenge"), reference("villages", "quarry"),
                reference("villages", "tree_farm"));
            case "patron_challenge" -> List.of(reference("villages", "fetish_statue_worship"),
                reference("creatures", "mob_stonebroker"), reference("creatures", "mob_forgewarden"));
            case "quarry" -> local(profile, "crafting_servitude_collar", "assign_workers", "stalled");
            case "assign_workers" -> local(profile, "hauling", "smelter", "release");
            case "hauling" -> local(profile, "smelter", "stalled");
            case "smelter" -> local(profile, "sorting_ore", "stalled");
            case "sorting_ore" -> local(profile, "pit_corners", "stalled");
            case "pit_corners" -> local(profile, "rings");
            case "rings" -> local(profile, "pit_corners", "stalled");
            case "tree_farm" -> local(profile, "binding", "replanting", "trade", "stalled");
            case "replanting" -> local(profile, "tree_farm", "trade", "stalled");
            case "stalled" -> local(profile, "quarry", "assign_workers", "smelter", "tree_farm", "release");
            case "release" -> local(profile, "miners", "fetish_statue_worship");
            case "landmarks" -> List.of(reference("creatures", "mob_circle_mage"), reference("creatures", "mob_goblin"));
            case "bonds", "mob_familiar_cat", "mob_toad" -> List.of(reference("circle_magic", "rite_bind_familiar"),
                reference("circle_magic", "rite_call_familiar"), reference("burning", "summoning"));
            case "couriers", "mob_storm_simian", "mob_owl" -> List.of(reference("circle_magic", "rite_summon_storm_simian"),
                reference("circle_magic", "rite_bind_waystone"), reference("creatures", "bonds"));
            case "mob_bramble_colossus" -> List.of(reference("creatures", "crafting_ingredient_bramble_colossus_seed"),
                reference("herbology", "boline"), reference("burning", "sympathetic_vials"));
            case "mob_village_guard" -> List.of(reference("getting_started", "guard"));
            case "mob_goblin" -> List.of(reference("villages", "first_project"), reference("villages", "trade"),
                reference("villages", "miners"));
            case "mob_hobgoblin" -> List.of(reference("villages", "hobgoblins"), reference("villages", "caravans"),
                reference("villages", "trade"), reference("villages", "tree_farm"));
            case "mob_glass_doppelganger" -> List.of(reference("worlds", "mirror_exit"), reference("worlds", "mirror_duel"));
            case "mob_spirit", "mob_spectral_familiar" -> List.of(reference("burning", "spectralstone"),
                reference("burning", "fetish_scarecrow"));
            case "bosses" -> local(profile, "mob_abyssal_regent", "mob_stonebroker", "mob_forgewarden", "mob_emberhorn_archfiend");
            case "mob_abyssal_regent" -> List.of(reference("worlds", "abyss_exit"), reference("brews", "brew_entry_summon_abyssal_regent"));
            case "mob_stonebroker", "mob_forgewarden" -> List.of(
                reference("circle_magic", "rite_summon_" + section.substring(4)), reference("villages", "patron_challenge"));
            case "mob_circle_mage", "mob_demon", "mob_spectre",
                "mob_poltergeist", "mob_lost_soul", "mob_banshee", "mob_parasytic_louse", "mob_thorned_pursuer" ->
                List.of(reference("circle_magic", "rite_summon_" + section.substring(4)));
            case "helpers" -> local(profile, "rite_summon_circle_mage", "rite_infuse_seer_stone", "rite_bind_familiar",
                "rite_cure_vampire", "rite_cure_wolf");
            case "hunters" -> List.of(reference("brews", "crafting_ingredient_nullcatalyst"),
                reference("infusions", "crafting_ingredient_nullifiedleather"), reference("infusions", "crafting_werewolf_hunter_boots"));
            case "brooms" -> local(profile, "crafting_ingredient_broom", "rite_infuse_broom", "rite_infuse_brew_soaring");
            case "dream_charm" -> List.of(reference("distilling", "machine_recipe_spin_fanciful_thread"),
                reference("burning", "crafting_ingredient_charm_disrupted_dreams"));
            case "beast_speech" -> local(profile, "crafting_beast_speech_charm", "crafting_silver_tongue_charm");
            case "werewolf_level_1" -> List.of(reference("burning", "crafting_beartrap"), reference("distilling", "silvervat"),
                reference("circle_magic", "crafting_wolftrap"));
            case "saplings" -> List.of(reference("distilling", "machine_recipe_distill_magic"),
                reference("distilling", "machine_recipe_spin_fanciful_thread"), reference("distilling", "machine_recipe_spin_tormented_twine"));
            case "silvervat" -> List.of(reference("distilling", "crafting_silver_ingot_from_smelting"),
                reference("distilling", "machine_recipe_silver_vat_silver_dust"), reference("circle_magic", "crafting_wolftrap"));
            case "trouble" -> switch (profile.titleKey()) {
                case "villages" -> local(profile, "trade", "miners", "stalled");
                case "satchel" -> List.of();
                case "circles" -> local(profile, "power", "ritual_ui", "golden_chalk");
                case "symbology" -> List.of(reference("distilling", "machine_recipe_distill_magic"),
                    reference("wands", "divinerwater"), reference("wands", "focus"));
                case "infusions" -> local(profile, "oil", "rite_infuse_seer_stone", "paths");
                case "start" -> local(profile, "basics", "shelf", "onboarding_first_steps");
                default -> local(profile, "first_project");
            };
            case "shelf" -> List.of(reference("getting_started", "basics"),
                reference("getting_started", "crafting_ingredient_book_herbology"), reference("herbology", "preamble"),
                reference("getting_started", "crafting_ingredient_book_oven"), reference("getting_started", "smoke"));
            case "smoke" -> List.of(reference("oven", "first_project"), reference("oven", "onboarding_oven"),
                reference("getting_started", "light"));
            case "light" -> List.of(reference("distilling", "first_project"), reference("distilling", "onboarding_distillery"),
                reference("circle_magic", "onboarding_cast"), reference("wands", "divinerwater"));
            case "basics" -> local(profile, "shelf", "crafting_ingredient_book_getting_started");
            case "trees" -> List.of(reference("oven", "oven"), reference("wands", "splinter"),
                reference("villages", "trade"), reference("villages", "replanting"));
            case "metals" -> List.of(reference("villages", "trade"), reference("villages", "binding"),
                reference("villages", "miners"));
            case "oil" -> List.of(reference("distilling", "machine_recipe_distill_vitriol"),
                reference("distilling", "machine_recipe_distill_diamond_vapour"),
                reference("distilling", "machine_recipe_distill_refined_evil"),
                reference("brews", "machine_recipe_cauldron_drop_of_luck"),
                reference("infusions", "crafting_ingredient_happenstance_oil"), reference("infusions", "rite_infuse_seer_stone"));
            case "splinter" -> List.of(reference("wands", "crafting_ingredient_book_wands"),
                reference("infusions", "rite_infuse_mystic_branch"));
            case "doll" -> local(profile, "crafting_doll", "crafting_earth_guard_doll", "earth_guard_doll", "water_guard_doll");
            case "paths" -> List.of(reference("burning", "death_guard_doll"), reference("infusions", "rite_infusion_light"),
                reference("infusions", "imp_attunement"));
            case "minedrake_mutation" -> List.of(reference("brews", "brew_entry_flowing_spirit"),
                reference("distilling", "machine_recipe_distill_condensed_fear"));
            case "plant_wormwood", "plant_wolfsbane" -> local(profile, "onboarding_warlock");
            case "plant_blood_rose" -> List.of(new Reference(profile, "ingredient_verdant_catalyst", true));
            case "plant_spanish_moss", "plant_glint_weed", "plant_leaping_lily" ->
                local(profile, "ingredient_verdant_catalyst");
            case "onboarding_first_steps" -> List.of(reference("getting_started", "preamble"),
                reference("herbology", "onboarding_seeds"),
                reference("oven", "onboarding_oven"), reference("distilling", "onboarding_distillery"),
                reference("circle_magic", "onboarding_cast"));
            case "onboarding_skills" -> List.of(reference("brews", "machines"), reference("burning", "doll"),
                reference("infusions", "preamble"), reference("wands", "preamble"), reference("satchel", "preamble"));
            case "onboarding_adventures" -> List.of(reference("biomes", "overview"),
                reference("bookbiomes2", "shifting_rite"), reference("circle_magic", "werewolf_level_1"),
                reference("vampirebook", "preamble"), reference("worlds", "mirror_exit"),
                reference("villages", "preamble"), reference("creatures", "preamble"));
            case "onboarding_escape" -> List.of(reference("worlds", "mirror_exit"), reference("worlds", "dream_wake"),
                reference("worlds", "abyss_exit"));
            case "crafting_ingredient_annointing_paste" -> List.of(reference("herbology", "onboarding_seeds"));
            case "onboarding_seeds" -> List.of(reference("herbology", "crops"), reference("herbology", "plant_belladonna"),
                reference("oven", "onboarding_oven"), reference("herbology", "onboarding_warlock"));
            case "plant_belladonna", "plant_mandrake" -> List.of(reference("herbology", "onboarding_seeds"));
            case "mutations" -> List.of(reference("distilling", "ingredient_attuned_stone"),
                reference("brews", "machine_recipe_cauldron_verdant_catalyst_prime"));
            case "onboarding_oven" -> List.of(reference("oven", "crafting_alchemical_oven"),
                reference("oven", "jars"), reference("distilling", "power"));
            case "oven" -> List.of(reference("distilling", "onboarding_distillery"));
            case "onboarding_distillery" -> List.of(reference("distilling", "power"),
                reference("distilling", "machine_recipe_distill_magic"), reference("circle_magic", "golden_chalk"));
            case "inputs" -> List.of(reference("oven", "onboarding_oven"), reference("circle_magic", "golden_chalk"));
            case "power" -> List.of(new Reference(profile, "crafting_altar"),
                profile.id().equals("ingredient_book_circle_magic")
                    ? new Reference(profile, "machine_recipe_oven_fume_breath_of_the_goddess")
                    : reference("oven", "onboarding_oven"), reference("distilling", "onboarding_altar"));
            case "chalk" -> List.of(reference("circle_magic", "onboarding_cast"), reference("circle_magic", "golden_chalk"),
                reference("circle_magic", "power"));
            case "onboarding_cast" -> local(profile, "rite_cook_food", "golden_chalk", "power", "ritual_ui", "trouble");
            case "golden_chalk" -> local(profile, "machine_recipe_distill_vitriol", "power",
                "crafting_alchemical_oven", "crafting_distilleryidle");
            case "overview", "shifting_rite", "biome_notes" -> List.of(reference("circle_magic", "rite_climate_change"));
            case "crafting_arcane_focus" -> List.of(reference("herbology", "plant_belladonna"), reference("herbology", "plant_mandrake"));
            case "focus" -> List.of(reference("circle_magic", "crafting_arcane_focus"), reference("infusions", "paths"));
            case "ingredient_contract" -> List.of(reference("burning", "sympathetic_vials"),
                reference("circle_magic", "rite_summon_imp"));
            case "mysticbranch_signs" -> List.of(reference("villages", "fetish_statue_worship"),
                reference("burning", "ingredient_contract"));
            case "mysticbranch" -> List.of(reference("wands", "sign_warlocklight"), reference("wands", "mysticbranch_signs"),
                reference("infusions", "rite_infuse_mystic_branch"));
            case "custom_brews" -> List.of(reference("herbology", "plant_mandrake"), reference("brews", "capacity"), reference("brews", "power_duration"),
                reference("brews", "delivery"));
            case "brew_casts" -> List.of(reference("brews", "brew_distance"), reference("brews", "brew_grades"),
                reference("brews", "circle_brewing"));
            case "machines" -> List.of(reference("brews", "first_project"), reference("brews", "kettle"),
                reference("brews", "machine_recipe_kettle_redstone_soup"), reference("brews", "machine_recipe_kettle_infusion_base"));
            case "summoning" -> List.of(reference("circle_magic", "rite_bind_familiar"), reference("circle_magic", "ritual_ui"));
            case "fetish_scarecrow" -> List.of(reference("burning", "crafting_scarecrow"),
                reference("circle_magic", "rite_bind_fetish"));
            case "spirit_world_nightmares" -> local(profile, "crafting_ingredient_sleeping_apple", "dream_charm");
            case "crafting_ingredient_sleeping_apple" -> List.of(reference("worlds", "dream_wake"),
                reference("burning", "spirit_world_nightmares"));
            case "spirit_world_harvest" -> List.of(reference("brews", "brew_entry_flowing_spirit"));
            case "spectralstone" -> List.of(reference("circle_magic", "rite_spectral_stone"));
            case "spirit_world_entry" -> List.of(reference("worlds", "dream_wake"),
                reference("herbology", "plant_snowbell"), reference("brews", "brew_entry_sleeping"));
            case "nami" -> List.of(reference("vampirebook", "blood_audience"),
                reference("circle_magic", "rite_marriage"), reference("circle_magic", "rite_divorce"));
            case "blood_audience" -> List.of(reference("vampirebook", "vampire_level_1"),
                reference("circle_magic", "rite_blood_audience"));
            case "vampire_level_1" -> List.of(reference("burning", "coffinblock"));
            case "vampire_level_10" -> List.of(reference("burning", "glassgoblet"), reference("burning", "bloodcrucible"));
            default -> List.of();
        };
    }

    private static List<Reference> local(final ManualProfile book, final String... sections) {
        return java.util.Arrays.stream(sections).map(section -> new Reference(book, section)).toList();
    }

    // A shortcut never changes the linear reading order or grants access to a locked page.
    private static List<Reference> routes(final ManualProfile book) {
        return switch (book.titleKey()) {
            case "start" -> local(book, "first_project", "shelf", "smoke", "light", "shops");
            case "villages" -> local(book, "first_project", "hobgoblins", "trade", "binding", "miners");
            case "worlds" -> local(book, "first_project", "mirror_exit", "dream_entry", "dream_wake", "abyss_exit");
            case "creatures" -> local(book, "first_project", "field_index", "couriers", "bosses");
            case "codex" -> local(book, "first_project", "kettle", "field_index", "machines");
            case "infusions" -> List.of(new Reference(book, "first_project"), new Reference(book, "paths"),
                new Reference(book, "oil"), reference("brews", "field_index"));
            case "conjuration" -> local(book, "first_project", "brazier", "fetish_scarecrow", "ingredient_contract");
            case "circles" -> local(book, "first_project", "chalk", "power", "ritual_ui", "field_index");
            case "distilling" -> local(book, "first_project", "field_index", "inputs", "power");
            case "herbology" -> local(book, "first_project", "field_index", "crops", "mutations");
            case "fumes" -> local(book, "first_project", "saplings", "jars", "trouble");
            case "symbology" -> local(book, "first_project", "mysticbranch", "field_index", "gestures", "device_crystal_ball");
            case "satchel" -> local(book, "first_project", "field_index");
            case "biomes" -> local(book, "first_project", "field_index", "biomenote", "crafting_bookbiomes2");
            case "biomes_extended" -> local(book, "first_project", "field_index", "biome_notes", "shifting_rite");
            case "immortal" -> local(book, "nami", "blood_audience");
            default -> List.of();
        };
    }

    // The index follows the registered chapters so that new recipes and entries appear automatically.
    private static List<Reference> indexLinks(final ManualProfile book) {
        final String prefix = switch (book.titleKey()) {
            case "herbology" -> "plant_";
            case "distilling" -> "machine_recipe_distill_";
            case "symbology" -> "sign_";
            case "codex" -> "brew_entry_";
            case "circles" -> "rite_";
            case "creatures" -> "mob_";
            case "biomes", "biomes_extended" -> "biome_entry_";
            case "satchel" -> "";
            default -> throw new IllegalArgumentException("No index for " + book.id());
        };
        if (book.indexesIndividualEntries()) {
            return book.sections().stream().filter(section -> section.startsWith(prefix))
                .map(section -> new Reference(book, section)).toList();
        }
        return book.chapters().stream().filter(chapter -> prefix.isEmpty()
                ? ManualProfile.itemGuide(chapter.sections().getFirst()).isPresent()
                : chapter.sections().stream().anyMatch(section -> section.startsWith(prefix)))
            .map(chapter -> new Reference(book, chapter.sections().getFirst())).toList();
    }

    static Optional<String> routeKey(final ManualProfile book, final String section) {
        final boolean custom = switch (book.titleKey()) {
            case "villages" -> !section.equals("hobgoblins");
            case "conjuration" -> true;
            case "codex" -> section.equals("first_project") || section.equals("kettle");
            case "infusions" -> section.equals("field_index");
            case "symbology" -> section.equals("mysticbranch");
            case "circles" -> section.equals("first_project") || section.equals("chalk");
            default -> false;
        };
        return custom ? Optional.of("manual.warlockery.route." + book.titleKey() + "." + section) : Optional.empty();
    }

    private static List<Reference> openingLinks(final ManualProfile book) {
        return switch (book.id()) {
            case "ingredient_book_satchel" -> local(book, "iceslippers", "ruby_slippers", "seepingshoes",
                "emberstep_slippers", "trouble");
            case "ingredient_book_worlds" -> local(book, "mirror_gifts", "mirror_entry", "mirror_exit");
            case "ingredient_book_villages" -> local(book, "goblin_huts", "hobgoblins");
            case "ingredient_book_creatures" -> local(book, "bonds", "mob_familiar_cat", "trouble");
            case "ingredient_book_getting_started" -> local(book, "shelf", "basics", "trouble");
            case "ingredient_book_herbology" -> local(book, "onboarding_seeds", "crops", "plant_belladonna", "trouble");
            case "ingredient_book_oven" -> local(book, "crafting_alchemical_oven", "jars", "onboarding_oven", "trouble");
            case "ingredient_book_distilling" -> local(book, "power", "crafting_distilleryidle", "onboarding_distillery", "trouble");
            case "ingredient_book_circle_magic" -> local(book, "onboarding_cast", "chalk", "golden_chalk", "power", "trouble");
            case "cauldronbook" -> List.of(new Reference(book, "crafting_ingredient_annointing_paste"),
                reference("herbology", "onboarding_seeds"), reference("herbology", "plant_mandrake"),
                new Reference(book, "custom_brews"), new Reference(book, "machines"), new Reference(book, "trouble"));
            case "ingredient_book_wands" -> local(book, "divinerwater", "trouble");
            case "ingredient_book_infusions" -> List.of(new Reference(book, "rite_infuse_seer_stone"),
                new Reference(book, "oil"), new Reference(book, "trouble"), new Reference(book, "paths"),
                reference("burning", "death_guard_doll"));
            case "ingredient_book_burning" -> local(book, "doll", "earth_guard_doll", "trouble", "summoning", "spirit_world_entry");
            case "ingredient_book_biomes", "bookbiomes2" -> local(book, "crafting_biomenote", "biome_notes", "trouble", "overview");
            default -> List.of();
        };
    }

    static Reference reference(final String book, final String section) {
        final String id = switch (book) {
            case "brews" -> "cauldronbook";
            case "vampirebook", "bookbiomes2" -> book;
            default -> "ingredient_book_" + book;
        };
        return new Reference(ManualProfile.find(id).orElseThrow(), section);
    }

    static Optional<Reference> decode(final Identifier id) {
        if (!id.getNamespace().equals("warlockery")) return Optional.empty();
        final String[] parts = id.getPath().split("/", -1);
        if (parts.length != 3 || !(parts[0].equals("manual") || parts[0].equals("material"))) return Optional.empty();
        return ManualProfile.find(parts[1]).filter(profile -> profile.sections().contains(parts[2]))
            .map(profile -> new Reference(profile, parts[2], parts[0].equals("material")))
            .filter(ref -> !ref.ingredient() || ManualIngredientGuide.isSource(ref));
    }

    static Component append(final Component body, final ManualProfile profile, final String section) {
        final var targets = references(profile, section);
        // Put the links on the shoe names themselves. The icons above them open recipes.
        if (profile.id().equals("ingredient_book_satchel") && section.equals("first_project")) {
            return Component.translatable(profile.translatedSectionKey(section),
                targets.stream().map(target -> link(profile, target)).toArray());
        }
        if (section.equals("onboarding_library")) {
            final var shelf = Component.empty();
            for (final Reference target : targets) {
                if (!shelf.getSiblings().isEmpty()) shelf.append("\n");
                shelf.append(link(Component.translatable(target.profile().translatedTitleKey()), target));
            }
            return shelf;
        }
        final boolean index = section.equals("field_index");
        final boolean introduction = section.equals("preamble");
        final var result = body.copy();
        // The chapter list already offers every route. Lead directly into the first lesson.
        final int count = introduction ? Math.min(1, targets.size()) : targets.size();
        for (int i = 0; i < count; i++) {
            final Reference target = targets.get(i);
            if (i > 0) result.append(index && profile.indexesIndividualEntries()
                && !profile.titleKey().equals("distilling") ? "  ·  " : "\n");
            else result.append("\n\n");
            if (introduction) {
                final Component label = routeKey(profile, target.section()).<Component>map(Component::translatable)
                    .orElseGet(() -> target.profile().sectionTitle(target.section()));
                result.append("› ").append(link(label, target));
            } else if (index && !profile.indexesIndividualEntries()) {
                final var group = profile.chapterFor(target.section());
                result.append(link(Component.translatable(group.titleKey()), target))
                    .append(" (" + group.sections().size() + ")");
            } else {
                result.append(link(profile, target));
            }
        }
        return result;
    }

    private static Component link(final ManualProfile profile, final Reference target) {
        final Component label = target.profile().id().equals(profile.id())
            ? profile.sectionTitle(target.section()) : target.label();
        return link(label, target);
    }

    static Component link(final Component label, final Reference target) {
        return label.copy().withStyle(style -> style.withColor(ManualBinding.LINK).withUnderlined(true)
            .withClickEvent(new ClickEvent.Custom(target.id(), Optional.empty())));
    }

    record Reference(ManualProfile profile, String section, boolean ingredient) {
        Reference(final ManualProfile profile, final String section) {
            this(profile, section, false);
        }

        Reference {
            if (!profile.sections().contains(section)) throw new IllegalArgumentException("Unknown book section: " + section);
        }

        Identifier id() { return Identifier.fromNamespaceAndPath("warlockery", (ingredient ? "material/" : "manual/") + profile.id() + "/" + section); }

        Component label() {
            if (ingredient) return Component.translatable(section.startsWith("crafting_")
                ? "manual.warlockery.crafting.intro" : "manual.warlockery.ingredient.title")
                .append(" / ").append(Component.translatable(profile.translatedSectionTitleKey(section)));
            return Component.translatable("screen.warlockery.manual.book_link",
                Component.translatable(profile.translatedTitleKey()), profile.sectionTitle(section));
        }

        Optional<ManualView> ownedView(final List<ManualView> inventory) {
            return inventory.stream().filter(view -> view.profile().id().equals(profile.id()) && view.sections().contains(section)).findFirst();
        }

        ManualView recipeView() {
            final String recipe = "crafting_" + profile.id();
            final var preview = new ManualProfile("recipe_" + profile.id(), profile.titleKey(), List.of(recipe),
                List.of(new ManualProfile.Chapter("crafting", "manual.warlockery.crafting.title", List.of(recipe))));
            return new ManualView(preview, preview.sections());
        }
    }
}
