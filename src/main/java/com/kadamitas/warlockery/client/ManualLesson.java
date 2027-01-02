package com.kadamitas.warlockery.client;

import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Shared typography for written instructions and steps composed from recipe data. */
final class ManualLesson {
    private static final Pattern STEP = Pattern.compile("(?m)^([1-9][0-9]?)\\.(?=\\h)");
    private static final int ACCENT = 0x7C2E23;

    private ManualLesson() {}

    static MutableComponent accent(final String text) {
        return Component.literal(text).withColor(ACCENT);
    }

    static MutableComponent heading(final String key) {
        return heading(Component.translatable(key));
    }

    static MutableComponent heading(final Component label) {
        return label.copy().withStyle(style -> style.withColor(ACCENT).withUnderlined(true));
    }

    // Only plain, authored paragraphs come through here, before any item or chapter links are added.
    static MutableComponent prose(final MutableComponent paragraph) {
        final String text = paragraph.getString();
        final var marker = STEP.matcher(text);
        if (!marker.find() || !marker.group(1).equals("1") || !marker.find() || !marker.group(1).equals("2")) {
            return paragraph;
        }
        final var result = Component.empty();
        int start = 0;
        marker.reset();
        while (marker.find()) {
            result.append(text.substring(start, marker.start())).append(accent(marker.group()));
            start = marker.end();
        }
        return result.append(text.substring(start));
    }

    static void steps(final MutableComponent body, final Component heading, final List<Component> actions) {
        body.append("\n\n").append(heading);
        for (int index = 0; index < actions.size(); index++) {
            body.append("\n").append(accent((index + 1) + ". ")).append(actions.get(index));
        }
    }
}
