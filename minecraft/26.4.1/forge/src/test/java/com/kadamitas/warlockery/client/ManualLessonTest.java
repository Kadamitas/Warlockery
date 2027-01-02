package com.kadamitas.warlockery.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kadamitas.warlockery.item.manual.ManualProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class ManualLessonTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void highlightOnlyNumberedInstructionsWithoutRewritingTheText() {
        final var lore = Component.literal("1.25\n1. Just one entry\n/warlockery example");
        assertSame(lore, ManualLesson.prose(lore));
        final String text = "Use 2.5 buckets.\n\n1. 準備\n2. /warlockery example\n\nCheck the output.";
        final var formatted = ManualLesson.prose(Component.literal(text));
        assertEquals(text, formatted.getString());
        final List<String> highlighted = new ArrayList<>();
        formatted.visitWithoutResult((style, part) -> {
            if (style.getColor() != null) highlighted.add(part);
            return Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        assertEquals(List.of("1.", "2."), highlighted);
    }

    @Test
    void walkThroughTheActualMachineBeforeListingItsOutput() {
        final String oven = page("machine_recipe_oven_fume_breath_of_the_goddess");
        ordered(oven, "entry.ingredients", "lesson.alchemical_oven", "lesson.catch_fumes",
            "machine_recipe.requires_fuel", "entry.workings", "machine_recipe.oven_fumes");
        assertFalse(page("machine_recipe_oven_acacia_sapling").contains(label("lesson.catch_fumes")));
        final String vat = page("machine_recipe_silver_vat_silver_dust");
        ordered(vat, "entry.ingredients", "lesson.silvervat", "entry.workings");
        assertFalse(vat.contains(label("machine_recipe.heat")));
        ordered(page("machine_recipe_brazier_summon_spectre"), "lesson.brazier", "machine_recipe.ignite", "entry.workings");
    }

    @Test
    void existingCirclesDoNotNeedASecondDrawing() {
        ordered(page("rite_cook_food"), "ritual.offerings", "lesson.cast", "lesson.draw");
        assertFalse(page("rite_bind_circle").contains(label("lesson.draw")));
        assertFalse(page("rite_glyph_to_ritual").contains(label("lesson.draw")));
    }

    private static String page(final String section) {
        return ManualArticleCatalog.article(ManualProfile.find("ingredient_book_circle_magic").orElseThrow(), section)
            .body().getString();
    }

    private static String label(final String key) {
        return Component.translatable("manual.warlockery." + key).getString();
    }

    private static void ordered(final String body, final String... labels) {
        int previous = -1;
        for (String key : labels) {
            final int index = body.indexOf(label(key), previous + 1);
            assertTrue(index > previous, () -> key + " missing or out of order in " + body);
            previous = index;
        }
    }
}
