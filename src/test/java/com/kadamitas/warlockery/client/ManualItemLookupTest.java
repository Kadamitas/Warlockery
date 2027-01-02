package com.kadamitas.warlockery.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kadamitas.warlockery.brew.BrewFactory;
import com.kadamitas.warlockery.client.ManualBookLinks.Reference;
import com.kadamitas.warlockery.item.manual.ManualProfile;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class ManualItemLookupTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void everyManualOpensAtItsBeginningAndAllSatchelItemsOpenToTheirOwnLesson() {
        for (final ManualProfile book : ManualProfile.profiles()) {
            assertEquals(new Reference(book, book.sections().getFirst()), lookup(book.id()));
        }
        final ManualProfile satchel = ManualProfile.find("ingredient_book_satchel").orElseThrow();
        for (final String section : satchel.sections()) {
            if (ManualProfile.itemGuide(section).isPresent()) assertEquals(new Reference(satchel, section), lookup(section));
        }
        expect("ruby_slippers", "satchel", "ruby_slippers");
        expect("iceslippers", "satchel", "iceslippers");
        expect("emberstep_slippers", "satchel", "emberstep_slippers");
        expect("seepingshoes", "satchel", "seepingshoes");
    }

    @Test
    void prefersPracticalLessonsAndKeepsSpecificVariants() {
        expect("statueofworship", "villages", "binding");
        expect("delvealloyaxe", "villages", "trade");
        expect("ingredient_delvealloydust", "getting_started", "metals");
        expect("servitude_collar", "villages", "assign_workers");
        expect("alchemical_oven", "oven", "oven");
        expect("distilleryidle", "distilling", "inputs");
        expect("altar", "distilling", "power");
        expect("spinningwheel", "distilling", "spinningwheel");
        expect("kettle", "brews", "kettle");
        expect("cauldron", "brews", "machines");
        expect("chalkheart", "circle_magic", "golden_chalk");
        expect("ritual_knife", "circle_magic", "arthana");
        expect("ingredient_broom_enchanted", "infusions", "brooms");
        expect("crystalball", "wands", "device_crystal_ball");
        expect("seedsbelladonna", "herbology", "plant_belladonna");
        expect("dream_weaver_fasting", "burning", "fetish_dream_weaver_fasting");
        expect("hobgoblin_spawn_egg", "creatures", "mob_hobgoblin");
        expect("red_shaded_glass", "satchel", "shadedglass");
        expect("plant_mine_poppy_ink", "herbology", "device_plant_mine");
        expect("ingredient_brew_soul_fear", "wands", "sign_dread_sigil");
    }

    @Test
    void brewAndSourceFallbacksOpenNormalLessons() {
        for (final String brew : BrewFactory.ids()) {
            expect(brew, "brews", "brew_entry_" + brew.substring("brew_".length()));
        }
        expect("ingredient_brew_sleep", "brews", "brew_entry_sleeping");
        expect("ingredient_brew_ice", "brews", "brew_entry_frost");
        expect("raw_delvealloy", "getting_started", "metals");
        expect("ingredient_gypsum", "distilling", "machine_recipe_distill_vitriol");
        expect("delvealloypickaxe", "distilling", "crafting_delvealloypickaxe");
    }

    @Test
    void customBrewUsesItsFormulaWithoutClaimingOrdinaryPotions() {
        final Identifier potion = Identifier.parse("minecraft:potion");
        final Identifier bottling = Identifier.parse("warlockery:brew_bottling");
        final CompoundTag formula = new CompoundTag();
        formula.putString("delivery", "drinkable");
        final CompoundTag tag = new CompoundTag();
        tag.put("WarlockeryCustomBrew", formula);
        final CustomData data = CustomData.of(tag);
        final Reference custom = ManualBookLinks.reference("brews", "custom_brews");
        assertEquals(custom, ManualItemLookup.find(potion, data).orElseThrow());
        assertEquals(custom, ManualItemLookup.find(bottling, data).orElseThrow());
        assertTrue(ManualItemLookup.find(potion, CustomData.EMPTY).isEmpty());
        expect("brew_bottling", "brews", "brew_entry_bottling");
    }

    @Test
    void noHintForEmptySlotsOtherNamespacesDisguisesOrUnknownItems() {
        assertTrue(ManualItemLookup.find(ItemStack.EMPTY).isEmpty());
        assertTrue(ManualItemLookup.find(Identifier.parse("minecraft:gold_nugget"), CustomData.EMPTY).isEmpty());
        assertTrue(ManualItemLookup.find(Identifier.parse("other:ruby_slippers"), CustomData.EMPTY).isEmpty());
        assertTrue(ManualItemLookup.find(Identifier.parse("warlockery:ingredient_sleeping_apple"), CustomData.EMPTY).isEmpty());
        assertTrue(ManualItemLookup.find(Identifier.parse("warlockery:unknown"), CustomData.EMPTY).isEmpty());
    }

    private static Reference lookup(final String item) {
        return ManualItemLookup.find(Identifier.fromNamespaceAndPath("warlockery", item), CustomData.EMPTY)
            .orElseThrow(() -> new AssertionError("No lesson for " + item));
    }

    private static void expect(final String item, final String book, final String section) {
        assertEquals(ManualBookLinks.reference(book, section), lookup(item), item);
    }
}
