package com.kadamitas.warlockery.client;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A render snapshot, independent of the server's movement and passenger position. */
public record BroomRenderPose(
    float yawDegrees,
    float pitchDegrees,
    float rollDegrees,
    float bob,
    float wake,
    float phase
) {
    // The saddle is just over one model pixel above the shaft. Its top meets the rider at y = 0.28.
    static final float SCALE = 1.14F;
    static final float HEIGHT = 0.214F;

    /** Low-pass the turn rate, pitch and speed in ticks so frame rate does not affect the lean. */
    static final class Motion {
        private double previousTime = Double.NaN;
        private Vec3 previousPosition = Vec3.ZERO;
        private float previousYaw;
        private float bank;
        private float pitch;
        private float speed;
        private float phase;

        BroomRenderPose sample(
            final double age, final Vec3 position, final float yaw, final float lookPitch, final boolean gliding
        ) {
            final double dt = age - previousTime;
            // A local -Z handle pitches down with a negative rotation around X.
            final float targetPitch = Math.clamp(-lookPitch * (gliding ? 0.62F : 0.78F), -41, 41);
            final double distance = position.distanceTo(previousPosition);
            if (!Double.isFinite(dt) || dt < 0 || dt > 8 || distance > 12) {
                bank = 0;
                pitch = targetPitch;
                speed = 0;
            } else if (dt > 0) {
                final double response = 2.6;
                final float follow = (float) -Math.expm1(-dt / response);
                final float turn = Mth.wrapDegrees(yaw - previousYaw) / (float) dt;
                final float targetBank = Math.clamp(-turn * (gliding ? 1.1F : 1.8F), -23, 23);
                bank = Mth.lerp(follow, bank, targetBank);
                pitch = Mth.lerp(follow, pitch, targetPitch);
                final float targetSpeed = (float) Math.min(1.0, distance / dt);
                final float change = (targetSpeed - speed) * follow;
                speed += change;
                // Integrate the acceleration curve, keeping the sparkle spacing independent of FPS.
                final double travel = targetSpeed * dt - response * change;
                phase = (float) ((phase + 0.032 * dt + 0.17 * travel) % 1.0);
            }
            previousTime = age;
            previousPosition = position;
            previousYaw = yaw;

            final float tick = (float) age;
            final float lift = Mth.sin(tick * 0.145F) * 0.009F + Mth.sin(tick * 0.37F) * speed * 0.006F;
            final float sway = Mth.sin(tick * 0.112F) * 0.85F;
            final float wake = Math.clamp((speed - 0.03F) * 2.6F, 0, 1);
            return new BroomRenderPose(180 - yaw, pitch + sway, bank, lift, wake, phase);
        }
    }
}
