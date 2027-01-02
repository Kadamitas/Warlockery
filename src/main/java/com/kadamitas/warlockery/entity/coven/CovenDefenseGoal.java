package com.kadamitas.warlockery.entity.coven;

import java.util.EnumSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.component.SwingAnimation;

/** Mages and crones only strike a visible target already brought into reach by their own AI. */
final class CovenDefenseGoal extends Goal {
    private final Monster mob;
    private int cooldown;

    CovenDefenseGoal(final Monster mob) {
        this.mob = mob;
        setFlags(EnumSet.noneOf(Flag.class));
    }

    @Override
    public boolean canUse() {
        final LivingEntity target = mob.getTarget();
        return target != null && target.isAlive() && mob.isWithinMeleeAttackRange(target)
            && mob.getSensing().hasLineOfSight(target);
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        cooldown = 0;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        cooldown = Math.max(0, cooldown - 1);
        final LivingEntity target = mob.getTarget();
        if (cooldown > 0 || target == null || !(mob.level() instanceof ServerLevel level)) return;
        cooldown = 20;
        mob.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
        mob.doHurtTarget(level, target);
    }
}
