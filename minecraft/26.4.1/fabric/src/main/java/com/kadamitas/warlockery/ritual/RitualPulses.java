package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.Warlockery;
import java.util.ArrayDeque;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ServerLevel;

/** Short-lived stages belong to one level. An effect returns false to end its sequence. */
final class RitualPulses {
    private final ArrayDeque<Pulse> pending = new ArrayDeque<>();

    static void schedule(final ServerLevel level, final int interval, final BooleanSupplier effect) {
        if (interval < 1) throw new IllegalArgumentException("Ritual interval must be positive");
        RitualSessionData.get(level).pulses.pending.addLast(new Pulse(interval, effect));
    }

    void tick() {
        // Only visit work present at the start. A pulse may itself enqueue another effect.
        for (int left = pending.size(); left > 0; left--) {
            final Pulse pulse = pending.removeFirst();
            if (--pulse.delay == 0) {
                try {
                    if (!pulse.effect.getAsBoolean()) continue;
                } catch (RuntimeException error) {
                    Warlockery.LOGGER.error("Stopping a ritual after a failed stage", error);
                    continue;
                }
                pulse.delay = pulse.interval;
            }
            pending.addLast(pulse);
        }
    }

    private static final class Pulse {
        private final int interval;
        private final BooleanSupplier effect;
        private int delay;

        private Pulse(final int interval, final BooleanSupplier effect) {
            this.interval = interval;
            this.effect = effect;
            delay = interval;
        }
    }
}
