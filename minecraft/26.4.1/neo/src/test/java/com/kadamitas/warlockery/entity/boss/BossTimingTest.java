package com.kadamitas.warlockery.entity.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

final class BossTimingTest {
    @Test
    void spectatorsJoiningAtImpactSeeTheSameReleaseAndRecovery() {
        final long start = (1L << 35) + 11;
        for (BossMove move : BossMove.values()) {
            if (move == BossMove.NONE) continue;
            final long stamp = move.stamp(start);
            assertEquals(move, BossMove.decode(stamp));
            assertEquals(0, BossPose.sample(stamp, start - 2, 0.7F).weight());
            assertEquals(0.5F, BossPose.sample(stamp, start + move.windup() / 2, move.windup() % 2 * 0.5F).windup(), 1E-5F);
            final long hit = start + move.windup();
            assertEquals(new BossPose(move, 1, 0, 0), BossPose.sample(stamp, hit, 0));
            assertEquals(new BossPose(move, 1, 1, 0), BossPose.sample(stamp, hit + move.strike(), 0));
            assertEquals(BossPose.IDLE, BossPose.sample(stamp, start + move.total(), 0));
            assertEquals(BossPose.IDLE, BossPose.sample(stamp, start + move.total() - 1, 1));
        }
        assertEquals(BossPose.IDLE, BossPose.sample(0, start, 0));
        assertEquals(BossPose.IDLE, BossPose.sample((start << 8) | 255, start, 0));
    }

    @Test
    void clientPlaybackStaysOnTempoAcrossClockCorrectionsAndReanchorsOnNewAttacks() {
        final var playback = new BossPose.Playback();
        final long start = (1L << 35) + 200;
        final BossMove move = BossMove.HUNT_THROW;
        final long stamp = move.stamp(start);
        for (int tick = 9; tick < move.total(); tick++) {
            final long adjusted = start + tick + (tick == 9 ? 0 : tick % 2 == 0 ? -2 : 2);
            final long time = playback.time(stamp, adjusted, 912 + tick);
            assertEquals(start + tick, time);
            for (int part = 0; part < 4; part++) {
                final float partial = part * 0.25F;
                assertEquals(tick + partial - move.windup(), BossPose.sample(stamp, time, partial).ticksFromRelease(), 0.002F);
            }
        }
        final long next = move.stamp(start + 200);
        assertEquals(start + 210, playback.time(next, start + 210, 1200));
        assertEquals(start + 211, playback.time(next, start + 213, 1201));
    }

    @Test
    void sweepingAndLinearFootprintsLeaveDifferentDodgeRoutes() {
        final Vec3 north = new Vec3(0, 0, -1);
        final Vec3 side = new Vec3(2, 0, -1);
        assertTrue(BossArea.arc(side, north, 4.5, 78));
        assertFalse(BossArea.lane(side, north, 10, 1.1));
        assertFalse(BossArea.arc(new Vec3(0, 0, 1), north, 4.5, 78));
        assertTrue(BossArea.lane(new Vec3(1.1, 0, -10), north, 10, 1.1));
        assertFalse(BossArea.lane(new Vec3(1.11, 0, -10), north, 10, 1.1));
        assertFalse(BossArea.lane(new Vec3(0, 0, 1), north, 10, 1.1));
        final Vec3 diagonal = new Vec3(1, 0, 1).normalize();
        assertTrue(BossArea.lane(new Vec3(4, 0, 4), diagonal, 10, 1.1));
        assertFalse(BossArea.lane(new Vec3(4, 0, 2), diagonal, 10, 1.1));
    }

    @Test
    void ringLeavesInsideAndOutsideSafe() {
        assertFalse(BossArea.ring(Vec3.ZERO, 2, 5));
        assertTrue(BossArea.ring(new Vec3(0, 1, 2), 2, 5));
        assertTrue(BossArea.ring(new Vec3(3, 0, 4), 2, 5));
        assertFalse(BossArea.ring(new Vec3(5.1, 0, 0), 2, 5));
    }
}
