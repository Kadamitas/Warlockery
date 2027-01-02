package com.kadamitas.warlockery.entity.infernal;

import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.entity.boss.BossAction;
import com.kadamitas.warlockery.entity.boss.BossMove;
import com.kadamitas.warlockery.entity.boss.BossTell;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyRules.Intent;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyRules.PhaseState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Intent selection stays on the court's cadence. A committed attack needs a frame every tick. */
final class TideCourtCombat {
    private static final double CRASH_LENGTH = InfernalHierarchyRules.EMBER_FRONT_RANGE;
    private static final double CRASH_HALF_WIDTH = 1.25D;
    private static final double RUSH_LENGTH = 5.25D;
    private static final double RUSH_HALF_WIDTH = 1.1D;
    private static final double EYE = 2.5D;
    private static final double REPULSE = 3.75D;
    private static final double OUTER = 7.0D;

    private TideCourtCombat() {}

    static boolean inTormentPhase(final InfernalHierarchyState state) {
        return state.phaseState() == PhaseState.TELEGRAPH || state.phaseState() == PhaseState.COMMIT
            || state.phaseState() == PhaseState.RECOVERY;
    }

    static void tick(final InfernalHierarchyEntity mob, final ServerLevel level) {
        final BossAction action = mob.bossAction();
        if (!action.active()) {
            tryStart(mob, level);
            return;
        }
        action.tick();
        if (!action.active()) return;
        final InfernalHierarchyState state = mob.hierarchyState();
        final LivingEntity target = mob.getTarget();
        final boolean attacking = action.age() <= action.move().windup()
            || (action.move() == BossMove.REEF_RUSH && !action.recovering() && !mob.hierarchyTransient().rushConnected);
        if (inTormentPhase(state) || InfernalHierarchyRules.cancelsExecution(state.intent())
            || state.intent() == Intent.PACT_FOLLOW
            || (attacking && (target == null || !target.getUUID().equals(action.targetId()) || !eligible(mob, target)))) {
            action.cancel();
            return;
        }
        mob.getNavigation().stop();
        action.faceTarget();
        if (action.recovering()) return;
        if (action.age() < action.move().windup()) {
            if (action.age() % 5 == 0) trace(action, level);
            return;
        }
        if (action.move() == BossMove.REEF_RUSH) {
            rush(mob, level, target);
        } else if (action.released()) {
            if (action.move() == BossMove.TIDEFIEND_CRASH) crash(mob, level);
            else vortex(mob, level);
        }
    }

    static boolean tryStart(final InfernalHierarchyEntity mob, final ServerLevel level) {
        final InfernalHierarchyState state = mob.hierarchyState();
        final long now = level.getGameTime();
        if (mob.bossAction().active() || now < mob.hierarchyTransient().nextSpecialAt
            || !InfernalHierarchyRules.engagesTarget(state.intent()) || inTormentPhase(state)) return false;
        final LivingEntity target = mob.getTarget();
        if (target == null || Math.abs(target.getY() - mob.getY()) > 2.0D) return false;
        final double distance = target.position().subtract(mob.position()).horizontalDistance();
        final BossMove move = switch (mob.hierarchyRank()) {
            case DEMON -> distance >= 2.0D && distance <= RUSH_LENGTH ? BossMove.REEF_RUSH : BossMove.NONE;
            case EMBERHORN_ARCHFIEND -> state.intent() == Intent.EMBER_FRONT
                && InfernalHierarchyRules.due(state.actionBackoffUntil(), now)
                && state.challengerExpiresAt() > now && state.challengerId().filter(target.getUUID()::equals).isPresent()
                && distance <= CRASH_LENGTH ? BossMove.TIDEFIEND_CRASH : BossMove.NONE;
            case ABYSSAL_REGENT -> distance <= EYE ? BossMove.REGENT_UNDERTOW
                : distance <= OUTER ? BossMove.REGENT_MAELSTROM : BossMove.NONE;
        };
        if (move == BossMove.NONE || !eligible(mob, target) || !mob.getSensing().hasLineOfSight(target)
            || !mob.bossAction().start(move, target)) return false;

        final int cooldown;
        if (move == BossMove.TIDEFIEND_CRASH) {
            // The next decision falls back to FOCUS. The locked lane still resolves on frame 20.
            cooldown = move.windup() + InfernalHierarchyRules.EMBER_FRONT_SPACING_TICKS;
            mob.setHierarchyState(state.withRouteFailures(state.routeFailures(),
                InfernalHierarchyRules.saturatingAdd(now, cooldown)));
            BossTell.sound(level, mob, SoundEvents.BLAZE_SHOOT.value(), 0.65F);
        } else if (move == BossMove.REEF_RUSH) {
            cooldown = 86;
            mob.hierarchyTransient().rushConnected = false;
            BossTell.sound(level, mob, SoundEvents.DOLPHIN_SPLASH, 0.65F);
        } else {
            cooldown = state.phaseState() == PhaseState.DONE ? 96 : 124;
            BossTell.sound(level, mob, SoundEvents.CONDUIT_ACTIVATE, move == BossMove.REGENT_UNDERTOW ? 1.3F : 0.75F);
        }
        mob.hierarchyTransient().nextSpecialAt = now + cooldown;
        mob.getNavigation().stop();
        mob.bossAction().faceTarget();
        trace(mob.bossAction(), level);
        return true;
    }

    private static boolean eligible(final InfernalHierarchyEntity mob, final LivingEntity target) {
        return target != mob && target.isAlive() && target.level() == mob.level()
            && !(target instanceof Player player && (player.isCreative() || player.isSpectator()))
            && !mob.isAlliedTo(target) && mob.hierarchyState().authorityId().filter(target.getUUID()::equals).isEmpty()
            && mob.canAttack(target);
    }

    private static void trace(final BossAction action, final ServerLevel level) {
        final Vec3 origin = action.origin();
        switch (action.move()) {
            case TIDEFIEND_CRASH -> BossTell.lane(level, ParticleTypes.SOUL_FIRE_FLAME,
                origin, action.direction(), CRASH_LENGTH, CRASH_HALF_WIDTH);
            case REEF_RUSH -> BossTell.lane(level, ParticleTypes.ELECTRIC_SPARK,
                origin, action.direction(), RUSH_LENGTH, RUSH_HALF_WIDTH);
            case REGENT_MAELSTROM -> {
                BossTell.ring(level, ParticleTypes.END_ROD, origin, EYE);
                BossTell.ring(level, ParticleTypes.SOUL, origin, OUTER);
            }
            case REGENT_UNDERTOW -> {
                BossTell.ring(level, ParticleTypes.ELECTRIC_SPARK, origin, REPULSE);
                BossTell.ring(level, ParticleTypes.ELECTRIC_SPARK, origin, REPULSE * action.age() / action.move().windup());
            }
            default -> {}
        }
    }

    // Physical contact, not a teleport or a hit on the entire lane. Walls stop the lunge.
    private static void rush(final InfernalHierarchyEntity mob, final ServerLevel level, final LivingEntity target) {
        final BossAction action = mob.bossAction();
        if (action.released()) BossTell.sound(level, mob, SoundEvents.DOLPHIN_SPLASH, 1.4F);
        if (mob.hierarchyTransient().rushConnected) return;
        if (action.inLane(target.position(), RUSH_LENGTH, RUSH_HALF_WIDTH) && mob.distanceToSqr(target) <= 2.0D * 2.0D
            && mob.getSensing().hasLineOfSight(target)) {
            mob.hierarchyTransient().rushConnected = true;
            mob.setDeltaMovement(mob.getDeltaMovement().multiply(0.2D, 1.0D, 0.2D));
            BossTell.burst(level, ParticleTypes.SPLASH, target.position());
            if (target.hurtServer(level, level.damageSources().mobAttack(mob), 7.0F)) {
                InfernalHierarchyRuntime.recordSuccessfulMelee(mob, level);
            }
        } else if (action.age() + 1 < action.move().windup() + action.move().strike()) {
            mob.setDeltaMovement(action.direction().scale(0.95D).add(0, mob.getDeltaMovement().y, 0));
            level.sendParticles(ParticleTypes.SPLASH, mob.getX(), mob.getY() + 0.4D, mob.getZ(), 7, 0.4D, 0.2D, 0.4D, 0.02D);
        } else {
            mob.setDeltaMovement(mob.getDeltaMovement().multiply(0.2D, 1.0D, 0.2D));
        }
    }

    private static void crash(final InfernalHierarchyEntity mob, final ServerLevel level) {
        final BossAction action = mob.bossAction();
        final Vec3 end = action.origin().add(action.direction().scale(CRASH_LENGTH));
        BossTell.sound(level, mob, SoundEvents.GUARDIAN_ATTACK, 0.65F);
        BossTell.line(level, ParticleTypes.FLAME, action.origin(), end);
        BossTell.burst(level, ParticleTypes.SPLASH, end);
        final AABB bounds = new AABB(action.origin(), end).inflate(CRASH_HALF_WIDTH, 2.0D, CRASH_HALF_WIDTH);
        for (final LivingEntity victim : BoundedEntityQuery.collect(level, LivingEntity.class, bounds,
            e -> action.inLane(e.position(), CRASH_LENGTH, CRASH_HALF_WIDTH)
                && Math.abs(e.getY() - action.origin().y) <= 2.0D && eligible(mob, e),
            InfernalHierarchyRules.EMBER_FRONT_TARGET_CAP)) {
            if (mob.getSensing().hasLineOfSight(victim) && victim.hurtServer(level,
                level.damageSources().indirectMagic(mob, mob), InfernalHierarchyRules.EMBER_FRONT_DAMAGE)) {
                victim.igniteForSeconds(InfernalHierarchyRules.EMBER_FRONT_FIRE_SECONDS);
            }
        }
    }

    private static void vortex(final InfernalHierarchyEntity mob, final ServerLevel level) {
        final BossAction action = mob.bossAction();
        final Vec3 origin = action.origin();
        BossTell.sound(level, mob, SoundEvents.CONDUIT_ATTACK_TARGET, 0.65F);
        final boolean repulse = action.move() == BossMove.REGENT_UNDERTOW;
        final double inner = repulse ? 0.0D : EYE;
        final double outer = repulse ? REPULSE : OUTER;
        final float damage = repulse ? 6.0F : 9.0F;
        BossTell.ring(level, ParticleTypes.SPLASH, origin, (inner + outer) / 2.0D);
        final AABB bounds = new AABB(origin, origin).inflate(outer, 2.0D, outer);
        final var source = level.damageSources().indirectMagic(mob, mob);
        for (final LivingEntity victim : BoundedEntityQuery.collect(level, LivingEntity.class, bounds,
            e -> (e instanceof Player || e.getUUID().equals(action.targetId()))
                && action.inRing(e.position(), inner, outer) && Math.abs(e.getY() - origin.y) <= 2.0D && eligible(mob, e),
            InfernalHierarchyRules.PHASE_PLAYER_CAP)) {
            if (mob.getSensing().hasLineOfSight(victim) && victim.hurtServer(level, source, damage)) {
                final Vec3 delta = repulse ? origin.subtract(victim.position()) : victim.position().subtract(origin);
                victim.knockback(repulse ? 1.25D : 0.8D, delta.x, delta.z, source, damage);
            }
        }
    }
}
