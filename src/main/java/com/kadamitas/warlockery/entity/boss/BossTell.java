package com.kadamitas.warlockery.entity.boss;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Sparse outlines. The caller chooses the material and pulse cadence for each attack. */
public final class BossTell {
    private BossTell() {}

    public static void sound(final ServerLevel level, final Mob source, final SoundEvent sound, final float pitch) {
        if (!source.isSilent()) level.playSound(null, source.getX(), source.getY(), source.getZ(), sound,
            source.getSoundSource(), 1.1F, pitch);
    }

    public static void burst(final ServerLevel level, final ParticleOptions type, final Vec3 point) {
        level.sendParticles(type, point.x, point.y + 0.24D, point.z, 14, 0.56D, 0.24D, 0.56D, 0.08D);
    }

    private static void mark(final ServerLevel level, final ParticleOptions type, final Vec3 point) {
        level.sendParticles(type, point.x, point.y + 0.12D, point.z, 1, 0, 0, 0, 0);
    }

    public static void line(final ServerLevel level, final ParticleOptions type, final Vec3 start, final Vec3 end) {
        final int n = Math.clamp((int) Math.ceil(start.distanceTo(end) * 1.65D), 1, 16);
        for (int i = 0; i <= n; i++) mark(level, type, start.lerp(end, (double) i / n));
    }

    public static void lane(final ServerLevel level, final ParticleOptions type, final Vec3 origin,
                            final Vec3 direction, final double length, final double halfWidth) {
        final Vec3 across = new Vec3(direction.z * halfWidth, 0, -direction.x * halfWidth);
        final Vec3 end = origin.add(direction.scale(length));
        line(level, type, origin.subtract(across), end.subtract(across));
        line(level, type, origin.add(across), end.add(across));
        mark(level, type, end);
    }

    public static void ring(final ServerLevel level, final ParticleOptions type, final Vec3 center, final double radius) {
        final int count = Math.clamp((int) Math.ceil(radius * 8), 12, 32);
        for (int i = 0; i < count; i++) {
            final double angle = Math.PI * 2 * i / count;
            mark(level, type, center.add(Math.sin(angle) * radius, 0, Math.cos(angle) * radius));
        }
    }

    public static void arc(final ServerLevel level, final ParticleOptions type, final Vec3 origin,
                           final Vec3 direction, final double radius, final double halfAngleDegrees) {
        final double center = Math.atan2(direction.x, direction.z);
        final double half = Math.toRadians(halfAngleDegrees);
        final int n = Math.clamp((int) Math.ceil(half * radius * 3.2D), 8, 24);
        for (int i = 0; i <= n; i++) {
            final double angle = center + half * (2D * i / n - 1D);
            final Vec3 delta = new Vec3(Math.sin(angle) * radius, 0, Math.cos(angle) * radius);
            mark(level, type, origin.add(delta));
            if (i == 0 || i == n) mark(level, type, origin.add(delta.scale(0.5D)));
        }
    }
}
