package com.kadamitas.warlockery.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kadamitas.warlockery.item.manual.ManualProfile;
import com.kadamitas.warlockery.magic.SymbolSpell;
import com.kadamitas.warlockery.ritual.ChalkCircleLayout;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class ManualCastingMotionTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void eachPrintedBranchSpellHasAnAnimatedDrawingAndRelease() {
        var book = ManualProfile.find("ingredient_book_wands").orElseThrow();
        for (var spell : SymbolSpell.VALUES) {
            String section = "sign_" + spell.id();
            assertTrue(book.sections().contains(section));
            var motion = ManualCastingMotion.find(book, section);
            assertNotNull(motion, section);
            assertEquals(List.of(caption("hold"), caption("draw"),
                caption(spell == SymbolSpell.WARLOCKLIGHT ? "light" : "release")), motion.captions());
        }
    }

    @Test
    void ringLessonsUseADeclaredLayoutAndCheckRequirementsBeforeResults() {
        for (var book : ManualProfile.profiles()) {
            for (var section : book.sections()) {
                if (!section.startsWith("rite_")) continue;
                var data = ManualArticleCatalog.resource("/data/warlockery/ritual/" + section.substring(5) + ".json");
                var motion = ManualCastingMotion.find(book, section);
                if (!data.has("glyphs") || data.getAsJsonObject("glyphs").size() == 0) {
                    assertNull(motion, section);
                    continue;
                }
                assertNotNull(motion, section);
                var steps = motion.captions();
                var glyphs = new LinkedHashMap<String, Integer>();
                data.getAsJsonObject("glyphs").entrySet().forEach(e -> glyphs.put(e.getKey(), e.getValue().getAsInt()));
                var expected = ChalkCircleLayout.rings(glyphs).stream()
                    .map(ring -> caption(ring.glyph().equals("circleglyphgolden") ? "gold" : "ring")).toList();
                int heart = steps.indexOf(caption("heart"));
                assertTrue(heart >= 0, section);
                assertEquals(expected, steps.subList(heart + 1, heart + 1 + expected.size()), section);
                assertEquals(expected.size(), steps.stream()
                    .filter(step -> step.equals(caption("gold")) || step.equals(caption("ring"))).count(), section);
                assertTrue(heart + expected.size() < steps.indexOf(caption("book")), section);
                assertTrue(steps.indexOf(caption("book")) < steps.indexOf(caption("check")));
                if (data.get("action").getAsString().equals("infuse_path")) {
                    assertEquals(caption("guard"), steps.getFirst());
                }
            }
        }
    }

    @Test
    void chalkLessonShowsAllThreeChalkTypesAndTracesEveryMark() {
        var rings = ChalkCircleLayout.rings(ManualArticleCatalog.CHALK_EXAMPLE).stream()
            .map(ManualChalkRing::from).toList();
        assertEquals(List.of("chalkinfernal", "chalk_veil", "chalkritual"),
            rings.stream().map(ManualChalkRing::chalk).toList());
        for (var ring : rings) {
            int shown = 0;
            for (int tick = 0; tick < 78; tick++) {
                int next = ring.drawn(Math.min(1F, tick * 1.3F / 78));
                assertTrue(next == shown || next == shown + 1);
                shown = next;
            }
            assertEquals(ring.marks().size(), shown);
        }
        var book = ManualProfile.find("ingredient_book_circle_magic").orElseThrow();
        assertEquals(List.of(caption("heart"), caption("ring"), caption("ring"), caption("ring")),
            ManualCastingMotion.find(book, "chalk").captions());
    }

    @Test
    void introductionsLeadToTheRightDemonstration() {
        var circle = ManualProfile.find("ingredient_book_circle_magic").orElseThrow();
        var infusion = ManualProfile.find("ingredient_book_infusions").orElseThrow();
        var conjuration = ManualProfile.find("ingredient_book_burning").orElseThrow();
        assertEquals(caption("steak"), ManualCastingMotion.find(circle, "first_project").captions().getLast());
        assertEquals(caption("seer"), ManualCastingMotion.find(infusion, "first_project").captions().getLast());
        assertEquals(List.of(caption("stone"), caption("bind"), caption("keep")),
            ManualMotion.find(conjuration, "first_project").captions());
        var familiar = ManualCastingMotion.find(conjuration, "summoning").captions();
        assertFalse(familiar.isEmpty());
        assertEquals(caption("bond"), familiar.getLast());
    }

    private static Component caption(String key) {
        return Component.translatable("manual.warlockery.motion.cast." + key);
    }
}
