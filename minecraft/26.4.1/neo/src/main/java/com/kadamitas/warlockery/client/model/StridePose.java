package com.kadamitas.warlockery.client.model;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** Two-link stride in the sagittal plane. Authored joints lie on local +Y, with the sole at model Y=24. */
final class StridePose {
    private StridePose() {
    }

    static void step(
        final ModelPart upper, final ModelPart lower, final ModelPart foot,
        final float phase, final float amplitude, final float soleHeight, final boolean kneeForward
    ) {
        final float swing = Math.max(0.0F, Mth.sin(phase));
        final float lift = swing * swing * amplitude * 0.55F;
        final float down = 24.0F - soleHeight - upper.y - lift;
        final float back = Mth.cos(phase) * amplitude;
        // Solve to the ankle rather than rotating a straight leg through the floor.
        final float thigh = lower.y;
        final float shin = foot.y;
        final float cosine = (down * down + back * back - thigh * thigh - shin * shin) / (2.0F * thigh * shin);
        final float bend = (float) Math.acos(Math.clamp(cosine, -1.0F, 1.0F)) * (kneeForward ? 1.0F : -1.0F);
        upper.xRot = (float) (Math.atan2(back, down) - Math.atan2(shin * Mth.sin(bend), thigh + shin * Mth.cos(bend)));
        lower.xRot = bend;
        foot.xRot = -upper.xRot - bend + lift * Mth.cos(phase) * 0.14F;
    }
}
