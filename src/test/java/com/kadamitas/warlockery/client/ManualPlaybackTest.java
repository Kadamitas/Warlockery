package com.kadamitas.warlockery.client;

import static org.junit.jupiter.api.Assertions.*;

import com.kadamitas.warlockery.item.manual.ManualProfile;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class ManualPlaybackTest {
    @BeforeAll
    static void setup() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void pausedStepsWrapAndReplayStartsAtTheBeginning() {
        var motion = new ManualMotion(List.of(Component.literal("First"), Component.literal("Second")), (c,i,t) -> {});
        var player = new ManualPlayback(motion);
        player.pauseOrPlay();
        for (int i = 0; i < 300; i++) player.tick();
        assertEquals(0, player.step());
        player.move(-1);
        assertEquals("Second", player.caption().getString());
        assertFalse(player.playing());
        player.move(1);
        assertEquals(0, player.step());
        player.restart();
        assertTrue(player.playing());
        for (int i = 0; i < 40; i++) player.tick();
        assertEquals(1, player.step());
        for (int i = 0; i < 40; i++) player.tick();
        assertEquals(0, player.step());
    }

    @Test
    void eachOfferingHasTimeToLeaveTheHandAndReachTheHeart() {
        var circles = ManualProfile.find("ingredient_book_circle_magic").orElseThrow();
        var hobs = ManualProfile.find("ingredient_book_villages").orElseThrow();
        for (String section : List.of("ritual_ui", "first_project", "rite_blindness", "binding")) {
            boolean binding = section.equals("binding");
            var motion = ManualMotion.find(binding ? hobs : circles, section);
            var player = new ManualPlayback(motion);
            var offer = ManualMotion.text(binding ? "gear_offer" : "cast.offer");
            player.move(motion.captions().indexOf(offer));
            assertEquals(offer, player.caption());
            int stacks = section.equals("rite_blindness") ? 8 : 4;
            assertTrue(player.duration() >= stacks * ManualOfferings.TICKS_PER_STACK, section);
            player.move(1);
            assertTrue(player.duration() < stacks * ManualOfferings.TICKS_PER_STACK, section);
        }
        assertEquals(4, ManualMotion.find(hobs, "tree_farm").captions().size());
        assertEquals(ManualMotion.text("gear_sapling"), ManualMotion.find(hobs, "replanting").captions().getFirst());
    }

    @Test
    void goldenChalkShowsTheHeartAndRingInSeparateSteps() {
        var book = ManualProfile.find("ingredient_book_circle_magic").orElseThrow();
        assertEquals(List.of(ManualMotion.text("cast.heart"), ManualMotion.text("cast.gold")),
            ManualMotion.find(book, "golden_chalk").captions());
        assertNull(ManualMotion.find(book, "crafting_chalkheart_from_gypsum"));
        assertNotNull(ManualMotion.find(book, "machine_recipe_distill_vitriol"));
    }

    @Test
    void ordinaryRecipesAreOptionalAndDoNotInterruptTheChalkLesson() {
        var book = ManualProfile.find("ingredient_book_circle_magic").orElseThrow();
        var order = new ManualReadingOrder(book.sections());
        var lessons = order.including("chalk");
        assertEquals("golden_chalk", lessons.get(lessons.indexOf("chalk") + 1));
        assertTrue(lessons.contains("crafting_ingredient_clay_jar_from_smelting"));
        assertTrue(lessons.contains("machine_recipe_distill_vitriol"));
        String recipe = "crafting_chalkheart_from_gypsum";
        var direct = order.including(recipe);
        assertEquals(lessons.size() + 1, direct.size());
        assertEquals("golden_chalk", direct.get(direct.indexOf(recipe) + 1));
        assertFalse(order.including("golden_chalk").contains(recipe));
        assertEquals(List.of(recipe), new ManualReadingOrder(List.of(recipe)).including(recipe));
        assertEquals(List.of("chalk"), new ManualReadingOrder(List.of("chalk")).including(recipe));
    }

    @Test
    void onlyInventoryCraftingIsOmittedFromNormalReading() {
        for (var book : ManualProfile.profiles()) {
            var lessons = new ManualReadingOrder(book.sections()).including(book.sections().getFirst());
            for (String section : book.sections()) {
                if (!section.startsWith("crafting_")) {
                    assertTrue(lessons.contains(section), section);
                    continue;
                }
                var data = ManualArticleCatalog.craftingData(section.substring("crafting_".length()));
                var type = data.get("type").getAsString();
                assertEquals(!type.equals("minecraft:crafting_shaped") && !type.equals("minecraft:crafting_shapeless"),
                    lessons.contains(section), section);
                assertNull(ManualMotion.find(book, section), section);
            }
        }
    }

    @Test
    void illustrationsAreAvailableAcrossVolumesWithoutReplacingIntroductions() {
        for (var book : ManualProfile.profiles()) {
            if (!book.sections().contains("preamble")) continue;
            assertNull(ManualMotion.find(book, "preamble"), book.id());
            assertTrue(book.sections().stream().anyMatch(section -> ManualMotion.find(book, section) != null), book.id());
        }
    }
}
