package com.kadamitas.warlockery.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kadamitas.warlockery.item.DollKind;
import com.kadamitas.warlockery.item.SpecialCraftDisplays;
import com.kadamitas.warlockery.item.manual.ManualProfile;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class ManualCraftGuideTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void explainThisFindsEverySpecialCraftWithoutARecipeViewer() {
        Set<String> recipes = new HashSet<>();
        for (String item : List.of("ingredient_bat_ball", "playercompass", "blood_link_doll", "ingredient_door_keyring",
            "archfiends_urn", "biomenote", "dream_weaver_intensity", "bitingbelt", "louse", "ingredient_contract", "vampirebook")) {
            recipes.add(guide(item).recipeId());
        }
        assertEquals(Set.copyOf(SpecialCraftDisplays.IDS), recipes);
        assertEquals("bat_ball_from_snares", guide("crittersnare").recipeId());
        assertEquals("dream_weaver", guide("dreamcatcher").recipeId());
        assertEquals("combine_rowan_keys", guide("ingredient_door_key").recipeId());
        assertEquals("vampire_book_upgrade", guide("ingredient_vbook_page").recipeId());
        assertEquals("copy_biome_note", guide("ingredient_book_biomes").recipeId());
        assertEquals("bookbiomes2", guide("bookbiomes2").focus());
    }

    @Test
    void eachOutputSelectsItsOwnVariantAndExistingGuidesKeepTheirControls() {
        for (var kind : DollKind.values()) {
            if (kind != DollKind.DEATH_GUARD) assertEquals(kind.id(), guide(kind.id()).focus());
        }
        for (var item : List.of("dream_weaver_fasting", "dream_weaver_fleet_foot", "dream_weaver_iron_arm",
            "dream_weaver_intensity", "dream_weaver_nightmares", "ingredient_contract_fiery_touch",
            "ingredient_contract_evaporate", "ingredient_contract_resist_fire", "ingredient_contract_smelting",
            "ingredient_contract_blaze")) {
            assertEquals(item, guide(item).focus());
        }
        for (var book : ManualProfile.profiles()) {
            for (var section : book.sections()) {
                if (ManualCraftGuide.forPage(book, section) == null) continue;
                assertNull(ManualStructure.forPage(book, section), section);
                assertTrue(!section.startsWith("rite_"), section);
            }
        }
    }

    @Test
    void availabilityRespectsTheExistingJournalAndBindingLimits() {
        var book = ManualProfile.find("vampirebook").orElseThrow();
        assertEquals(List.of("preamble"), book.sections().stream()
            .filter(section -> ManualCraftGuide.forPage(book, section) != null).toList());
        var satchel = ManualProfile.find("ingredient_book_satchel").orElseThrow();
        assertNull(ManualCraftGuide.forPage(satchel, "ingredient_contract_torment"));
        assertNull(ManualCraftGuide.forPage(satchel, "death_guard_doll"));
        assertEquals("original", ManualCraftGuide.searchText(satchel, "coffinblock", "original"));
    }

    private static ManualCraftGuide guide(String item) {
        var ref = ManualItemLookup.find(Identifier.fromNamespaceAndPath("warlockery", item), CustomData.EMPTY)
            .orElseThrow(() -> new AssertionError("Missing lesson for " + item));
        var guide = ManualCraftGuide.forPage(ref.profile(), ref.section());
        assertNotNull(guide, item);
        return guide;
    }
}
