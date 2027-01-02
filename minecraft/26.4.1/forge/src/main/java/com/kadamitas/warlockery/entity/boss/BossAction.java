package com.kadamitas.warlockery.entity.boss;

import java.util.UUID;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Per-mob, transient commitment. Only animation timing crosses the network. */
public final class BossAction {
    private final Mob actor;
    private final EntityDataAccessor<Long> presentation;
    private BossMove move = BossMove.NONE;
    private Vec3 origin = Vec3.ZERO;
    private Vec3 aim = Vec3.ZERO;
    private Vec3 direction = Vec3.ZERO;
    private @Nullable UUID targetId;
    private int age;
    private long lastTick;
    private final BossPose.Playback playback = new BossPose.Playback();

    public BossAction(final Mob actor, final EntityDataAccessor<Long> presentation) {
        this.actor = actor;
        this.presentation = presentation;
    }

    public boolean start(final BossMove next, final LivingEntity target) {
        if (active() || next == BossMove.NONE || actor.level().isClientSide() || !actor.isAlive()
            || !target.isAlive() || actor.level() != target.level() || actor == target) return false;
        move = next;
        targetId = target.getUUID();
        origin = actor.position();
        aim = target.position();
        final Vec3 delta = aim.subtract(origin).multiply(1, 0, 1);
        direction = delta.lengthSqr() < 1.0E-6D ? Vec3.directionFromRotation(0, actor.getYRot()) : delta.normalize();
        age = 0;
        lastTick = actor.level().getGameTime();
        actor.getEntityData().set(presentation, next.stamp(lastTick));
        return true;
    }

    public void tick() {
        if (!active()) return;
        final long now = actor.level().getGameTime();
        if (lastTick == now) return;
        if (++age >= move.total() || !actor.isAlive()) {
            cancel();
            return;
        }
        // A suspended AI must never skip its release or apply it on the wrong animation frame.
        if (now != lastTick + 1) actor.getEntityData().set(presentation, move.stamp(now - age));
        lastTick = now;
    }

    public void cancel() {
        if (!active()) return;
        targetId = null;
        age = 0;
        move = BossMove.NONE;
        actor.getEntityData().set(presentation, 0L);
    }

    public boolean active() { return move != BossMove.NONE; }
    public BossMove move() { return move; }
    public int age() { return age; }
    public boolean released() { return active() && age == move.windup(); }
    public boolean recovering() { return active() && age >= move.windup() + move.strike(); }
    public Vec3 origin() { return origin; }
    public Vec3 aim() { return aim; }
    public Vec3 direction() { return direction; }
    public @Nullable UUID targetId() { return targetId; }

    public BossPose pose(final float partialTicks) {
        final long stamp = actor.getEntityData().get(presentation);
        final long now = actor.level().getGameTime();
        return BossPose.sample(stamp, actor.level().isClientSide()
            ? playback.time(stamp, now, actor.tickCount) : now, partialTicks);
    }

    public void faceTarget() {
        final float yaw = (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
        actor.setYRot(yaw);
        actor.setYBodyRot(yaw);
        actor.setYHeadRot(yaw);
        // Vanilla runs the controls after the AI step. Replace pending path steering and
        // ambient look requests so neither can turn the weapon away from its marked lane.
        if (actor.getNavigation().isDone() && actor.getMoveControl().hasWanted()) {
            actor.getMoveControl().setWantedPosition(actor.getX(), actor.getY(), actor.getZ(), 0);
        }
        actor.getLookControl().setLookAt(actor.getX() + direction.x, actor.getEyeY(),
            actor.getZ() + direction.z, 0, 0);
    }

    public boolean inRing(final Vec3 point, final double inner, final double outer) {
        return BossArea.ring(point.subtract(origin), inner, outer);
    }

    public boolean inLane(final Vec3 point, final double length, final double halfWidth) {
        return BossArea.lane(point.subtract(origin), direction, length, halfWidth);
    }

    public boolean inArc(final Vec3 point, final double radius, final double halfAngleDegrees) {
        return BossArea.arc(point.subtract(origin), direction, radius, halfAngleDegrees);
    }
}
