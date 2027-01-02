package com.kadamitas.warlockery.client;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

final class ManualNavigation {
    static final int GAP = 2;

    private ManualNavigation() {
    }

    record Entry(String section, String title, String chapter, String body) {
        Entry {
            title = normalize(title);
            chapter = normalize(chapter);
            body = normalize(body);
        }

        int rank(final String query) {
            if (title.equals(query)) return 0;
            if (title.startsWith(query)) return 1;
            if (title.contains(query)) return 2;
            if (chapter.contains(query)) return 3;
            return body.contains(query) ? 4 : -1;
        }
    }

    static String normalize(final String text) {
        return text.strip().toLowerCase(Locale.ROOT);
    }

    /** Exact names come first. Prefer a lesson to a recipe for equally close matches. */
    static List<String> search(final List<Entry> entries, final String query) {
        record Match(String section, int rank) {}
        final String needle = normalize(query);
        return entries.stream().map(entry -> new Match(entry.section(), entry.rank(needle)))
            .filter(match -> match.rank() >= 0)
            .sorted(Comparator.comparingInt(Match::rank).thenComparing(match -> match.section().startsWith("crafting_")))
            .map(Match::section).toList();
    }

    static int end(final List<Integer> heights, final int offset, final int space) {
        int end = offset;
        int used = 0;
        while (end < heights.size()) {
            final int next = used + (end > offset ? GAP : 0) + heights.get(end);
            if (next > space) {
                break;
            }
            used = next;
            end++;
        }
        return end;
    }

    static int reveal(final List<Integer> heights, final int offset, final int selected, final int space) {
        int start = Math.clamp(offset, 0, Math.max(0, heights.size() - 1));
        if (selected < 0 || selected >= heights.size()) {
            return start;
        }
        start = Math.min(start, selected);
        while (start < selected && end(heights, start, space) <= selected) {
            start++;
        }
        return start;
    }
}
