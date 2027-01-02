package com.kadamitas.warlockery.entity.boss;

/** In ticks. Release happens once, at the boundary between anticipation and follow-through. */
public enum BossMove {
    NONE(0, 0, 0),
    HUNT_CLEAVE(20, 6, 22),
    HUNT_THROW(24, 6, 27),
    HUNT_SNARE(24, 6, 20),
    FORGE_SLAM(24, 6, 24),
    FORGE_SWEEP(16, 7, 20),
    BROKER_DEADEYE(22, 5, 20),
    BROKER_FAN(24, 5, 18),
    NAAMAH_TIDE(20, 6, 24),
    NAAMAH_BIND(20, 5, 25),
    NAAMAH_SURGE(28, 6, 24),
    TIDEFIEND_CRASH(20, 8, 32),
    REEF_RUSH(16, 5, 17),
    REGENT_MAELSTROM(28, 10, 24),
    REGENT_UNDERTOW(20, 8, 24),
    DEATH_REAP(40, 6, 25),
    DEATH_KNELL(32, 7, 25),
    KOSHAY_SIGIL(24, 5, 17),
    KOSHAY_LANCE(17, 5, 16),
    SENTINEL_SLAM(22, 5, 22),
    SENTINEL_CHIME(28, 6, 18),
    BRAMBLE_ROOTS(28, 7, 21),
    BRAMBLE_SWEEP(17, 6, 19);

    private static final BossMove[] MOVES = values();
    private final int windup;
    private final int strike;
    private final int recovery;

    BossMove(final int windup, final int strike, final int recovery) {
        this.windup = windup;
        this.strike = strike;
        this.recovery = recovery;
    }

    public int windup() { return windup; }
    public int strike() { return strike; }
    public int recovery() { return recovery; }
    public int total() { return windup + strike + recovery; }

    // One start event is enough for a client joining the fight partway through a move.
    long stamp(final long gameTime) {
        return this == NONE ? 0L : (gameTime << 8) | ordinal();
    }

    static BossMove decode(final long stamp) {
        final int index = (int) (stamp & 255L);
        return index < MOVES.length ? MOVES[index] : NONE;
    }
}
