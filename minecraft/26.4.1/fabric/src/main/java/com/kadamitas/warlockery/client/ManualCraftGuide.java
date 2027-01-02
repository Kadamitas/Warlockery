package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.item.DollKind;
import com.kadamitas.warlockery.item.manual.ManualProfile;
import net.minecraft.network.chat.Component;

/** Route existing lessons to their alternate crafts without adding chapters or unlocking book entries. */
record ManualCraftGuide(String recipeId, String focus) {
    private static final String KEY = "screen.warlockery.manual.special.";

    static ManualCraftGuide forPage(ManualProfile book, String section) {
        // The two editions record different source books. Open the one the reader has in front of them.
        if (section.equals("preamble")) {
            return switch (book.id()) {
                case "vampirebook" -> new ManualCraftGuide("vampire_book_upgrade", book.id());
                case "ingredient_book_biomes", "bookbiomes2" -> new ManualCraftGuide("copy_biome_note", book.id());
                default -> null;
            };
        }
        String item = section.startsWith("crafting_") ? section.substring("crafting_".length())
            : section.startsWith("fetish_") ? section.substring("fetish_".length()) : section;
        String recipe = switch (item) {
            case "archfiends_urn" -> "archfiends_urn_upgrade";
            case "ingredient_bat_ball", "plant_critter_snare", "critter_snare" -> "bat_ball_from_snares";
            case "playercompass", "machine_recipe_cauldron_playercompass" -> "bind_compass";
            case "ingredient_door_key", "ingredient_door_keyring", "rowan_door_key", "rowan_keyring" -> "combine_rowan_keys";
            case "biomenote", "biome_notes", "ingredient_book_biomes", "bookbiomes2" -> "copy_biome_note";
            case "dreamcatcher", "device_dream_weaver", "dream_weaver_fasting", "dream_weaver_fleet_foot",
                 "dream_weaver_iron_arm", "dream_weaver_intensity", "dream_weaver_nightmares" -> "dream_weaver";
            case "bitingbelt" -> "load_biting_belt";
            case "louse" -> "parasytic_louse_load";
            case "ingredient_contract", "ingredient_contract_fiery_touch", "ingredient_contract_evaporate",
                 "ingredient_contract_resist_fire", "ingredient_contract_smelting", "ingredient_contract_blaze" -> "sign_contract";
            case "vampirebook", "immortal_fragment" -> "vampire_book_upgrade";
            case "sympathetic_vials" -> "bind_doll";
            default -> DollKind.find(item).filter(kind -> kind != DollKind.DEATH_GUARD).isPresent() ? "bind_doll" : null;
        };
        if (recipe == null) return null;
        if (recipe.equals("copy_biome_note") && book.id().equals("bookbiomes2")) item = book.id();
        return new ManualCraftGuide(recipe, item);
    }

    static Component button() {
        return Component.translatable(KEY + "open");
    }

    Component tip(String output) {
        return Component.translatable(KEY + (output.equals("blood_link_doll") ? "blood_link" : recipeId));
    }

    /** Index only the explanation attached to this lesson. Constructing example stacks is deferred until the click. */
    static String searchText(ManualProfile book, String section, String text) {
        var guide = forPage(book, section);
        return guide == null ? text : text + "\n" + button().getString() + "\n" + guide.tip(guide.focus).getString();
    }
}
