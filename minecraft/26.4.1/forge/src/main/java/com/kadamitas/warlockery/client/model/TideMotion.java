package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.boss.BossPose;

/** Finish the swing on the server's release tick, then let the joints settle on the strike and recovery. */
final class TideMotion {
    private TideMotion() {}

    static float gather(final BossPose pose) {
        return smooth(pose.windup() / 0.64F) * (1.0F - smooth((pose.windup() - 0.8F) * 5.0F));
    }

    static float impact(final BossPose pose) {
        return smooth((pose.windup() - 0.8F) * 5.0F) * (1.0F - pose.strike());
    }

    static float settle(final BossPose pose) {
        return pose.strike() * (1.0F - pose.recovery());
    }

    private static float smooth(final float t) {
        final float x = Math.clamp(t, 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }
}
