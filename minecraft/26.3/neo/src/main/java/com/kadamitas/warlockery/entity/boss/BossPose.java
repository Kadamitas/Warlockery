package com.kadamitas.warlockery.entity.boss;

/** Each channel eases from zero to one in its own phase and holds until the action ends. */
public record BossPose(BossMove move, float windup, float strike, float recovery) {
    public static final BossPose IDLE = new BossPose(BossMove.NONE, 0, 0, 0);

    public boolean active() { return move != BossMove.NONE; }
    public float weight() { return windup * (1 - recovery); }

    static BossPose sample(final long stamp, final long gameTime, final float partialTick) {
        final BossMove move = BossMove.decode(stamp);
        if (move == BossMove.NONE) return IDLE;
        final float age = (gameTime - (stamp >> 8)) + Math.clamp(partialTick, 0F, 1F);
        if (age >= move.total()) return IDLE;
        return new BossPose(move, ease(age / move.windup()),
            ease((age - move.windup()) / move.strike()),
            ease((age - move.windup() - move.strike()) / move.recovery()));
    }

    /** Recover a continuous timeline across the release frame for uninterrupted weapon arcs. */
    public float ticksFromRelease() {
        if (windup < 1) return (linear(windup) - 1) * move.windup();
        if (strike < 1) return linear(strike) * move.strike();
        return move.strike() + linear(recovery) * move.recovery();
    }

    // Inverse of smoothstep. Keep the eased channels for poses that hold at impact.
    private static float linear(final float value) {
        return (float) (0.5 + Math.sin(Math.asin(2.0 * value - 1.0) / 3.0));
    }

    /** Synchronize on receipt, including for late observers. A periodic level clock
     * correction must not replay or skip part of a swing already in progress. */
    static final class Playback {
        private long stamp;
        private long offset;

        long time(final long next, final long levelTime, final int tick) {
            if (stamp != next) {
                stamp = next;
                offset = levelTime - tick;
            }
            return offset + tick;
        }
    }

    private static float ease(final float t) {
        final float x = Math.clamp(t, 0F, 1F);
        return x * x * (3 - 2 * x);
    }
}
