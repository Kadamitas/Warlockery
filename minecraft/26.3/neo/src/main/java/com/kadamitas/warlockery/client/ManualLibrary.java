package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.item.manual.ManualProfile;
import com.kadamitas.warlockery.item.manual.ManualProgress;
import com.kadamitas.warlockery.item.manual.ManualView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Only text is cached between visits. The list of visible lessons belongs to the current reader. */
final class ManualLibrary {
    private static Language language;
    private static final Map<String, Map<String, Page>> INDEX = new HashMap<>();
    private final List<Page> pages = new ArrayList<>();
    private int pending;

    static ManualView readable(ManualProfile book, Player player) {
        if (!ManualProgress.isObservations(book)) return new ManualView(book, book.sections());
        ItemStack best = ItemStack.EMPTY;
        int count = 0;
        if (player != null) {
            var inventory = player.getInventory();
            var id = Identifier.fromNamespaceAndPath("warlockery", book.id());
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                ItemStack stack = inventory.getItem(i);
                if (stack.isEmpty() || !BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(id)) continue;
                // Reading old progress can migrate its tag. Never do so on a live inventory stack here.
                ItemStack copy = stack.copy();
                int unlocked = ManualProgress.unlockedSectionCount(book, copy);
                if (unlocked > count) {
                    best = copy;
                    count = unlocked;
                }
            }
        }
        return ManualView.from(book, best);
    }

    ManualLibrary(Player player) {
        if (language != Language.getInstance()) {
            INDEX.clear();
            language = Language.getInstance();
        }
        for (var book : ManualProfile.profiles()) {
            var volume = INDEX.computeIfAbsent(book.id(), ignored -> new HashMap<>());
            var name = Component.translatable(book.translatedTitleKey()).getString();
            for (var section : readable(book, player).sections()) {
                if ("onboarding_library".equals(section)) continue;
                pages.add(volume.computeIfAbsent(section, key -> new Page(book, key, name,
                    book.sectionTitle(key).getString(), Component.translatable(book.chapterFor(key).titleKey()).getString())));
            }
        }
    }

    // Articles use live client translations and registries. Load them on the render thread in short
    // batches, so the title index is usable immediately even on a cold start in a large modpack.
    boolean advance() {
        long deadline = System.nanoTime() + 4_000_000L;
        boolean changed = false;
        while (pending < pages.size()) {
            var page = pages.get(pending++);
            if (page.body != null) continue;
            page.text();
            changed = true;
            if (System.nanoTime() >= deadline) break;
        }
        return changed;
    }

    boolean loading() {
        return pending < pages.size();
    }

    List<Page> search(String query) {
        return search(pages, query);
    }

    static List<Page> search(List<Page> pages, String query) {
        String needle = ManualNavigation.normalize(query);
        if (needle.isEmpty()) return pages.stream().filter(p -> p.section.equals("preamble")).toList();
        record Hit(Page page, int score) {}
        return pages.stream().map(page -> new Hit(page, page.rank(needle)))
            .filter(hit -> hit.score >= 0)
            .sorted(Comparator.comparingInt(Hit::score))
            .map(Hit::page).toList();
    }

    static final class Page {
        final ManualProfile book;
        final String section;
        final String volume;
        final String title;
        final String chapter;
        private final String volumeKey;
        private ManualNavigation.Entry entry;
        private String body;

        Page(ManualProfile book, String section, String volume, String title, String chapter) {
            this.book = book;
            this.section = section;
            this.volume = volume;
            this.title = title;
            this.chapter = chapter;
            volumeKey = ManualNavigation.normalize(volume);
            entry = new ManualNavigation.Entry(section, title, chapter, "");
        }

        String text() {
            if (body == null) {
                body = ManualArticleCatalog.article(book, section).body().getString();
                entry = new ManualNavigation.Entry(section, title, chapter,
                    ManualCraftGuide.searchText(book, section, body));
            }
            return body;
        }

        int rank(String needle) {
            if (section.equals("preamble") && volumeKey.contains(needle)) return volumeKey.equals(needle) ? 0 : 2;
            int rank = entry.rank(needle);
            if (rank < 0) return -1;
            // A direct use lesson comes before references to that item in other recipes.
            return rank * 3 + (book.id().equals("ingredient_book_satchel") ? 0
                : section.startsWith("crafting_") || section.startsWith("machine_recipe_") ? 2 : 1);
        }
    }
}
