package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.item.manual.ManualProfile;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.minecraft.network.chat.Component;

/** One illustrated lesson. Constructed only when an unlocked article is actually displayed. */
record ManualMotion(List<Component> captions, Renderer renderer, int extendedStep, int minimumTicks) {
    ManualMotion(List<Component> captions, Renderer renderer) {
        this(captions, renderer, -1, 0);
    }

    ManualMotion withMinimumTicks(int step, int ticks) {
        return new ManualMotion(captions, renderer, step, ticks);
    }

    @FunctionalInterface
    interface Renderer {
        void draw(ManualCanvas canvas, int step, float progress);
    }

    ManualMotion {
        captions = List.copyOf(captions);
        if (captions.isEmpty()) throw new IllegalArgumentException("An illustration needs a caption");
        Objects.requireNonNull(renderer);
    }

    static Component text(String key) {
        return Component.translatable("manual.warlockery.motion." + key);
    }

    static ManualMotion scene(String keys, Renderer renderer) {
        return new ManualMotion(Arrays.stream(keys.split(" ")).map(ManualMotion::text).toList(), renderer);
    }

    static ManualMotion find(ManualProfile book, String section) {
        var motion = ManualGearMotion.find(book, section);
        if (motion == null) motion = ManualFieldMotion.find(book, section);
        if (motion == null) motion = ManualBrewingMotion.find(book, section);
        if (motion == null) motion = ManualCastingMotion.find(book, section);
        return motion;
    }
}
