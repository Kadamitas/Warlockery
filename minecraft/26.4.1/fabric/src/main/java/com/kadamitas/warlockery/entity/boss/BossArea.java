package com.kadamitas.warlockery.entity.boss;

import net.minecraft.world.phys.Vec3;

/** Planar footprints relative to the telegraphed origin. The encounter checks height and sight. */
final class BossArea {
    private BossArea() {}

    static boolean ring(final Vec3 offset, final double inner, final double outer) {
        final double d2 = offset.horizontalDistanceSqr();
        return d2 >= inner * inner && d2 <= outer * outer;
    }

    static boolean lane(final Vec3 offset, final Vec3 direction, final double length, final double halfWidth) {
        final double along = direction.dot(offset);
        final double across = offset.x * direction.z - offset.z * direction.x;
        return along >= 0 && along <= length && Math.abs(across) <= halfWidth;
    }

    static boolean arc(final Vec3 offset, final Vec3 direction, final double radius, final double halfAngleDegrees) {
        final double d2 = offset.horizontalDistanceSqr();
        return d2 <= radius * radius
            && direction.dot(offset) + 1.0E-7D >= Math.sqrt(d2) * Math.cos(Math.toRadians(halfAngleDegrees));
    }
}
