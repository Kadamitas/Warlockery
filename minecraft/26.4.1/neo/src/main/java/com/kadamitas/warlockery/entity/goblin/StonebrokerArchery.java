package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.entity.boss.BossAction;
import com.kadamitas.warlockery.entity.boss.BossMove;
import com.kadamitas.warlockery.entity.boss.BossTell;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Ordinary volleys re-aim between arrows. Special shots always use the original sight line. */
final class StonebrokerArchery {
    private static final float FAN_ANGLE = (float) Math.toRadians(21);
    private static final double FAN_TRACE = 9;
    private static final double SINGLE_TRACE = 16;

    private StonebrokerArchery() {}

    static void shoot(final ServerLevel level, final GoblinPatronEntity shooter, final LivingEntity victim) {
        final Vec3 distance = victim.position().subtract(shooter.position()).multiply(1, 0, 1);
        final Vec3 heading = distance.lengthSqr() < 1.0E-6D
            ? Vec3.directionFromRotation(0, shooter.getYRot()) : distance.normalize();
        launch(level, shooter, heading, distance.length(), victim.getY(0.52D), 1.85F, 3.4D);
        loose(level, shooter, 1.12F);
    }

    static void mark(final ServerLevel level, final BossAction action) {
        final boolean fan = action.move() == BossMove.BROKER_FAN;
        final int spread = fan ? 1 : 0;
        for (int index = -spread; index <= spread; index++) {
            final Vec3 heading = action.direction().yRot(index * FAN_ANGLE);
            final Vec3 end = action.origin().add(heading.scale(fan ? FAN_TRACE : SINGLE_TRACE));
            BossTell.line(level, fan ? ParticleTypes.WAX_ON : ParticleTypes.ELECTRIC_SPARK, action.origin(), end);
        }
    }

    static void release(final ServerLevel level, final GoblinPatronEntity shooter, final BossAction action,
                        final LivingEntity victim) {
        final boolean fan = action.move() == BossMove.BROKER_FAN;
        final double range = action.aim().subtract(action.origin()).horizontalDistance();
        final int spread = fan ? 1 : 0;
        for (int index = -spread; index <= spread; index++) {
            launch(level, shooter, action.direction().yRot(index * FAN_ANGLE), range,
                action.aim().y + victim.getBbHeight() * 0.52D, fan ? 1.75F : 2.45F, fan ? 3.8D : 4.5D);
        }
        loose(level, shooter, fan ? 1.28F : 0.73F);
    }

    private static void loose(final ServerLevel level, final GoblinPatronEntity shooter, final float pitch) {
        shooter.recordArrowShot();
        BossTell.sound(level, shooter, SoundEvents.ARROW_SHOOT, pitch);
    }

    private static void launch(final ServerLevel level, final GoblinPatronEntity shooter, final Vec3 direction,
                               final double distance, final double targetY, final float speed, final double damage) {
        final var ammo = new ItemStack(Items.ARROW);
        final var arrow = new Arrow(level, shooter, ammo, null);
        // Start inside the owner's footprint so contact-range targets and walls cannot be skipped.
        final double y = shooter.getY(0.64D);
        arrow.setPos(shooter.getX(), y, shooter.getZ());
        arrow.setBaseDamage(damage);
        final double range = Math.max(0.45D, distance);
        final double flight = range / speed;
        final double lift = 0.025D * flight * Math.max(0, flight - 1);
        Projectile.spawnProjectileUsingShoot(arrow, level, ammo, direction.x * range, targetY - y + lift,
            direction.z * range, speed, 0);
    }
}
