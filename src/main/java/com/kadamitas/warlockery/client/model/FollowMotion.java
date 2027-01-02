package com.kadamitas.warlockery.client.model;

import com.google.common.collect.MapMaker;
import java.util.Map;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** Client-only follow motion sampled after vanilla extracts interpolated position and body yaw. */
public final class FollowMotion {
    // Weak keys use identity, so a new entity with a recycled network ID starts at rest.
    private final Map<Entity, Track> tracks = new MapMaker().weakKeys().makeMap();
    private final double rate;

    public FollowMotion(final float delayTicks) {
        if (!(delayTicks > 0) || !Float.isFinite(delayTicks)) {
            throw new IllegalArgumentException("Expected finite positive delay");
        }
        rate = 2.0 / delayTicks;
    }

    /** Delayed pose minus the current pose, in local model pixels and radians. */
    public record Offset(float x, float y, float z, float yaw) {
        public static final Offset ZERO = new Offset(0, 0, 0, 0);
    }

    public Offset sample(final Entity entity, final LivingEntityRenderState state, final float partialTicks) {
        return tracks.computeIfAbsent(entity, ignored -> new Track())
            .sample(state, (double) entity.tickCount + partialTicks, rate);
    }

    private static final class Track {
        private final Axis x = new Axis();
        private final Axis y = new Axis();
        private final Axis z = new Axis();
        private final Axis yaw = new Axis();
        private Offset current = Offset.ZERO;
        private double lastTime = Double.NEGATIVE_INFINITY;

        private Offset sample(final LivingEntityRenderState state, final double time, final double rate) {
            final double dt = time - lastTime;
            final double dx = state.x - x.target;
            final double dy = state.y - y.target;
            final double dz = state.z - z.target;
            if (dt < 0 || dt > 8 || dx * dx + dy * dy + dz * dz > 4) {
                // First render, replay, prolonged culling or teleport.
                lastTime = time;
                x.reset(state.x);
                y.reset(state.y);
                z.reset(state.z);
                yaw.reset(state.bodyRot);
                current = Offset.ZERO;
                return current;
            }
            if (dt == 0) return current;
            lastTime = time;
            // Exact critically damped response to the line between render samples.
            // The two cascaded filters share coefficients for all four channels.
            final double t = dt * rate;
            final double decay = Math.exp(-t);
            final double first = -Math.expm1(-t) / t;
            final double second = 2 * first - decay;
            x.step(state.x, dx, t, decay, first, second);
            y.step(state.y, dy, t, decay, first, second);
            z.step(state.z, dz, t, decay, first, second);
            yaw.step(state.bodyRot, Mth.wrapDegrees(state.bodyRot - yaw.target), t, decay, first, second);

            final float angle = state.bodyRot * Mth.DEG_TO_RAD;
            final float sin = Mth.sin(angle);
            final float cos = Mth.cos(angle);
            final float pixels = state.scale > 0 ? 16.0F / state.scale : 16.0F;
            current = new Offset(
                (float) ((x.lag * cos + z.lag * sin) * pixels),
                (float) (-y.lag * pixels),
                (float) ((x.lag * sin - z.lag * cos) * pixels),
                (float) yaw.lag * Mth.DEG_TO_RAD
            );
            return current;
        }
    }

    private static final class Axis {
        private double target;
        private double lead;
        private double lag;

        private void reset(final double value) {
            target = value;
            lead = lag = 0;
        }

        private void step(final double value, final double delta, final double t,
                          final double decay, final double first, final double second) {
            lag = decay * (lag + t * lead) - delta * second;
            lead = decay * lead - delta * first;
            target = value;
        }
    }
}
