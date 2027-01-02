package com.kadamitas.warlockery.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kadamitas.warlockery.item.manual.ManualProfile;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class ManualBrewingMotionTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void eachMachineAndBrewPageHasPlayableInstructions() {
        for (var book : ManualProfile.profiles()) {
            for (var section : book.sections()) {
                if (!section.startsWith("machine_recipe_") && !section.startsWith("brew_entry_")) continue;
                var motion = ManualBrewingMotion.find(book, section);
                assertNotNull(motion, section);
                assertTrue(motion.captions().size() >= 3, section);
            }
        }
    }

    @Test
    void optionalJarsAndBrazierAshFollowTheRecipe() {
        var birch = steps("machine_recipe_oven_fume_breath_of_the_goddess");
        assertTrue(birch.contains(Component.translatable("manual.warlockery.motion.brew_jar")));
        assertFalse(steps("machine_recipe_oven_acacia_sapling").contains(
            Component.translatable("manual.warlockery.motion.brew_jar")));
        var brazier = steps("machine_recipe_brazier_summon_spectre");
        assertTrue(brazier.contains(Component.translatable("manual.warlockery.machine_recipe.ignite")));
        assertFalse(brazier.contains(Component.translatable("manual.warlockery.motion.brew_get")));
    }

    private static List<Component> steps(String section) {
        return ManualBrewingMotion.find(ManualProfile.find("ingredient_book_oven").orElseThrow(), section).captions();
    }
}
