package com.kadamitas.warlockery.entity.behavior;

import java.util.Optional;

/** A phase stays named at zero until its owner handles the transition. An idle timer has no phase. */
public record PhaseTimer<P>(Optional<P> activePhase, int remaining) {
    public PhaseTimer {
        if (remaining < 0 || activePhase.isEmpty() && remaining != 0) {
            throw new IllegalArgumentException("Invalid phase duration");
        }
    }

    public static <P> PhaseTimer<P> none() {
        return new PhaseTimer<>(Optional.empty(), 0);
    }

    public static <P> PhaseTimer<P> start(final P phase, final int ticks) {
        return new PhaseTimer<>(Optional.of(phase), Math.max(0, ticks));
    }

    public PhaseTimer<P> step() {
        return remaining == 0 ? this : new PhaseTimer<>(activePhase, remaining - 1);
    }

    public boolean expired() {
        return remaining == 0 && activePhase.isPresent();
    }

    public Optional<P> expiredPhase() {
        return remaining == 0 ? activePhase : Optional.empty();
    }

    public PhaseTimer<P> endExpired() {
        if (!expired()) throw new IllegalStateException("Phase has not expired");
        return none();
    }
}
