package com.kadamitas.warlockery.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kadamitas.warlockery.item.manual.ManualProfile;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class ManualLibraryTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void titlesOutrankMentionsAndUseLessonsOutrankRecipes() {
        var satchel = ManualProfile.find("ingredient_book_satchel").orElseThrow();
        var other = ManualProfile.find("ingredient_book_circle_magic").orElseThrow();
        var use = new ManualLibrary.Page(satchel, "ruby_slippers", "Satchel", "Ruby Slippers", "Footwear");
        var craft = new ManualLibrary.Page(other, "crafting_ruby_slippers", "Other", "Ruby Slippers", "Gear");
        var chapter = new ManualLibrary.Page(other, "travel", "Other", "Travel", "Ruby Slippers");
        var partial = new ManualLibrary.Page(other, "waystone", "Other", "Binding Ruby Slippers", "Travel");
        var pages = List.of(chapter, partial, craft, use);
        assertEquals(List.of(use, craft, partial, chapter), ManualLibrary.search(pages, "  rUBY slippers "));
        assertTrue(ManualLibrary.search(pages, "absent").isEmpty());
    }

    @Test
    void directoryAndVolumeMatchesKeepTheBookIdentityEvenForIdenticalSectionIds() {
        var pages = new ManualLibrary(null).search("");
        assertEquals(16, pages.size());
        assertTrue(pages.stream().allMatch(page -> page.section.equals("preamble")));
        assertEquals(16, pages.stream().map(page -> page.book.id()).distinct().count());
        var first = pages.getFirst();
        assertEquals(first, ManualLibrary.search(pages, first.volume).getFirst());
    }

    @Test
    void aReaderWithoutTornPagesGetsOnlyTheStartingObservations() {
        var book = ManualProfile.find("vampirebook").orElseThrow();
        var view = ManualLibrary.readable(book, null);
        assertEquals(book.sections().subList(0, 4), view.sections());
        assertFalse(view.sections().contains(book.sections().get(4)));
    }
}
