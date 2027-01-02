package com.kadamitas.warlockery.entity.guard;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Keep the village watch's original sight, pursuit and firing timers in game ticks. */
final class GuardBowGoal extends Goal {
    static final float RANGE = 15.0F;
    private final VillageGuardEntity guard;
    private @Nullable LivingEntity target;
    private int visibleTicks;
    private int cooldown = -1;
    private boolean clockwise;

    GuardBowGoal(VillageGuardEntity guard) {
        this.guard = guard;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity current = guard.getTarget();
        if (!guard.getMainHandItem().is(Items.BOW) || current == null || !current.isAlive()) return false;
        target = current;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse() || guard.getMainHandItem().is(Items.BOW) && !guard.getNavigation().isDone();
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }
    @Override public void start() { guard.setAggressive(true); }

    @Override
    public void stop() {
        target = null;
        visibleTicks = 0;
        cooldown = -1;
        if (guard.getUseItem().is(Items.BOW)) guard.stopUsingItem();
        guard.setXxa(0.0F);
        guard.setAggressive(false);
    }

    @Override
    public void tick() {
        if (target == null) return;
        double distance = guard.distanceToSqr(target.getX(), target.getBoundingBox().minY, target.getZ());
        boolean visible = guard.getSensing().hasLineOfSight(target);
        visibleTicks = visible ? visibleTicks + 1 : 0;
        boolean inRange = distance <= RANGE * RANGE;
        guard.getLookControl().setLookAt(target, 30.0F, 30.0F);
        // On a parapet the normal twenty-tick approach can carry an archer over the edge.
        boolean aboveTarget = guard.getY() - target.getY() > guard.getMaxFallDistance();
        guard.setXxa(0.0F);
        if (inRange && visible && (aboveTarget || visibleTicks >= 20)) {
            guard.getNavigation().stop();
            if (visibleTicks >= 20 && (target.isHolding(Items.BOW) || target.isHolding(Items.CROSSBOW))) strafe(target);
        } else {
            guard.getNavigation().moveTo(target, 1.0);
        }

        // Let the client show the last second of the draw. Releasing through BowItem
        // would fire a second projectile and consume ammunition.
        if (visible && inRange && cooldown > 0 && cooldown <= 20) {
            if (!guard.isUsingItem()) guard.startUsingItem(InteractionHand.MAIN_HAND);
        } else if (guard.getUseItem().is(Items.BOW)) {
            guard.stopUsingItem();
        }
        if (--cooldown > 0) return;
        float fraction = (float) Math.sqrt(distance) / RANGE;
        if (cooldown == 0) {
            if (guard.getUseItem().is(Items.BOW)) guard.stopUsingItem();
            if (!visible || !inRange) return;
            guard.performRangedAttack(target, Math.clamp(fraction, 0.1F, 1.0F));
        }
        cooldown = (int) (fraction * 40.0F + 20.0F);
    }

    private void strafe(LivingEntity enemy) {
        if (!guard.onGround()) return;
        guard.lookAt(enemy, 30.0F, 30.0F);
        if (visibleTicks % 20 == 0 && guard.getRandom().nextFloat() < 0.3F) clockwise = !clockwise;
        // MoveControl's positive sideways input is to the left of the mob's yaw.
        Vec3 forward = guard.getForward();
        Vec3 left = new Vec3(forward.z, 0.0, -forward.x).normalize();
        if (!clearStep(clockwise ? left.reverse() : left)) {
            clockwise = !clockwise;
            if (!clearStep(clockwise ? left.reverse() : left)) return;
        }
        guard.getMoveControl().strafe(0.0F, clockwise ? -0.5F : 0.5F);
    }

    private boolean clearStep(Vec3 offset) {
        BlockPos below = BlockPos.containing(guard.position().add(offset)).below();
        var level = guard.level();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)
            && level.getFluidState(below.above()).isEmpty()
            && level.noCollision(guard, guard.getBoundingBox().move(offset));
    }
}
