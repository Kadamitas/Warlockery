package com.kadamitas.warlockery.entity.guard;

import java.util.EnumSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;

final class DefendVillageGoal extends TargetGoal {
    private static final TargetingConditions DEFENSE = TargetingConditions.forCombat().ignoreLineOfSight();
    private final VillageGuardEntity guard;

    DefendVillageGoal(VillageGuardEntity guard) {
        super(guard, false, true);
        this.guard = guard;
        setFlags(EnumSet.of(Flag.TARGET));
    }

    @Override
    public boolean canUse() {
        if (!guard.hasHome() || !(guard.level() instanceof ServerLevel level)) return false;
        VillageReputation village = VillageReputation.get(level);
        targetMob = village.nearestAggressor(level, guard);
        if (targetMob != null && canAttack(targetMob, DEFENSE)) return true;
        if (guard.getRandom().nextInt(20) != 0) return false;
        targetMob = village.nearestOutlaw(level, guard);
        return targetMob != null && canAttack(targetMob, DEFENSE);
    }

    @Override
    public void start() {
        mob.setTarget(targetMob);
        super.start();
    }
}
