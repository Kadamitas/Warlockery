package com.kadamitas.warlockery.entity.behavior;

/** Loaded ticks since an action, capped at the interval for the next action. */
public record Cadence(int period, int sinceLast) {

    public Cadence {
        if (period < 1) {
            throw new IllegalArgumentException("a cadence period must be at least one: " + period);
        }
        if (sinceLast < 0) {
            throw new IllegalArgumentException("elapsed ticks must not be negative: " + sinceLast);
        }
        sinceLast = Math.min(sinceLast, period);
    }

    /** A cadence that is due at once, for work that should run on the first tick it is offered. */
    public static Cadence every(final int period) {
        return new Cadence(period, period);
    }

    public boolean due() {
        return sinceLast >= period;
    }

    /** Advances one tick. Saturates at the period, so a long idle cadence cannot overflow. */
    public Cadence step() {
        return due() ? this : new Cadence(period, sinceLast + 1);
    }

    /** Records that the work ran, whatever it found. */
    public Cadence arm() {
        return sinceLast == 0 ? this : new Cadence(period, 0);
    }

    /** Makes the work due on the next offer, for an event that should pre-empt the period. */
    public Cadence trigger() {
        return due() ? this : every(period);
    }
}
