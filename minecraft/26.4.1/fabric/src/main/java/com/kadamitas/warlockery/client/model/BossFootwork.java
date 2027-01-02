package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.boss.BossPose;

/** Timing for one footprint. The foot only changes position while it is off the ground. */
final class BossFootwork {
    static final Step REST = new Step(0, 0);
    private static final Step PLANTED = new Step(1, 0);

    private BossFootwork() {}

    /** All four times are ticks relative to release, which is zero. */
    static Step step(final BossPose pose, final float start, final float land, final float leave, final float end) {
        return pose.active() ? step(pose.ticksFromRelease(), start, land, leave, end) : REST;
    }

    static Step step(final float time, final float start, final float land, final float leave, final float end) {
        if (time <= start || time >= end) return REST;
        if (time >= land && time <= leave) return PLANTED;
        final float t = time < land ? (time - start) / (land - start) : (end - time) / (end - leave);
        final float plant = t * t * (3 - 2 * t);
        return new Step(plant, 4 * plant * (1 - plant));
    }

    /** Both channels are normalized. Plant holds the new footprint and lift describes the step arc. */
    record Step(float plant, float lift) {}
}
