package com.kadamitas.warlockery.entity.plant;

import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.behavior.Ticks;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.ArrayList;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;

public final class DreamrootRuntime {
    private static final int THRESHOLD_CADENCE_TICKS = 20;
    private static final double OUTER_RADIUS = 6.0D;
    private static final double INNER_RADIUS = 3.0D;
    private static final int SIGHT_CAP = 2;
    private static final int ONSET_TICKS = 30;
    static final int DREAM_COOLDOWN_TICKS = 400;
    private static final int SUBSIDE_TICKS = 40;
    static final int SUSTAIN_CADENCE_TICKS = 40;
    private static final int COMBAT_WINDOW_TICKS = 100;

    private DreamrootRuntime() {}

    private enum Phase { ROOTED, STIR, THRESHOLD, DREAM, SUBSIDE, ESCAPE }

    public static final class TransientState {
        Phase phase = Phase.ROOTED;
        int phaseTicks, ownerStrike, combatTicks, meleeDelay, unseenTicks, routeDelay, routeFailures, routeBackoff,
            attackerTick;
        UUID subject, attacker;
        ResourceKey<Level> subjectDimension, attackerDimension, lastDimension;
        BlockPos anchor, escapeDestination;
        boolean escapeAbandon, escapeRouteActive;
        Vec3 lastPosition;
        boolean rooted() {
            return phase == Phase.ROOTED || phase == Phase.SUBSIDE;
        }
        public void resetForLoad() {
            phase = Phase.ROOTED;
            phaseTicks = ownerStrike = combatTicks = meleeDelay = unseenTicks = routeDelay = routeFailures =
                routeBackoff = attackerTick = 0;
            subject = attacker = null;
            subjectDimension = attackerDimension = lastDimension = null;
            anchor = escapeDestination = null;
            escapeAbandon = escapeRouteActive = false;
            lastPosition = null;
        }
    }

    public static void tick(DreamrootEntity mob, ServerLevel level) {
        TransientState s = mob.dreamrootTransient();
        if (s.lastDimension != null && s.lastDimension != level.dimension()) {
            cancelEpisode(mob);
            s.anchor = mob.blockPosition();
        } else if (s.lastPosition != null
            && (!s.rooted() || s.subject != null || s.attacker != null)
            && s.lastPosition.distanceToSqr(mob.position()) > 64.0D) {
            cancelEpisode(mob);
            s.anchor = mob.blockPosition();
        }
        s.lastDimension = level.dimension();
        s.lastPosition = mob.position();
        if (s.anchor == null)
            s.anchor = mob.blockPosition();
        mob.dreamCooldown = Ticks.decrementLoaded(mob.dreamCooldown);
        mob.sustainRemainder = (mob.sustainRemainder + 1) % SUSTAIN_CADENCE_TICKS;
        mob.episodeCooldown = Ticks.decrementLoaded(mob.episodeCooldown);
        if (s.routeDelay > 0)
            s.routeDelay--;
        if (s.routeBackoff > 0)
            s.routeBackoff--;
        final boolean actorCancellation =
            LivingRootsRules.shouldCancel(LivingRootsRules.subject(level, s.subject, s.subjectDimension))
            || LivingRootsRules.shouldCancel(LivingRootsRules.subject(level, s.attacker, s.attackerDimension));
        if (actorCancellation) {
            cancelEpisode(mob);
            s.phase = Phase.ROOTED;
            s.anchor = mob.blockPosition();
        }
        final boolean hazard = LivingRootsRules.hazardActive(mob, level);
        if (hazard && s.phase != Phase.ESCAPE) {
            cancelEpisode(mob);
            s.phase = Phase.ESCAPE;
        }
        if (s.phase == Phase.ESCAPE) {
            escape(mob, level, hazard);
            return;
        }
        if (actorCancellation) {
            return;
        }
        if (mob.getOwnerReference() != null) assistOwner(mob, s);
        tickCombat(mob, level);
        if (mob.sustainRemainder == 0) {
            if (livingGround(mob)) {
                mob.heal(sustainAmount(CreatureBehaviorState.empowerment(mob)));
            }
        }
        s.phaseTicks++;
        if (s.phase == Phase.ROOTED) {
            LivingRootsRules.stop(mob);
            if (mob.getOwnerReference() == null && mob.dreamCooldown == 0
                && LivingRootsRules.staggeredDue(
                    mob.tickCount, mob.getId(), THRESHOLD_CADENCE_TICKS))
                observe(mob, level);
        } else if (s.phase == Phase.STIR) {
            LivingEntity target = LivingRootsRules.subject(level, s.subject, s.subjectDimension);
            if (target == null || !eligible(mob, target)
                || mob.distanceToSqr(target) > OUTER_RADIUS * OUTER_RADIUS) {
                s.phase = Phase.ROOTED;
                s.subject = null;
                s.subjectDimension = null;
            } else if ((mob.tickCount % 10) == 0) {
                var q = LivingRootsRules.quota(level);
                if (q.sight()) {
                    if (mob.hasLineOfSight(target))
                        s.unseenTicks = 0;
                    else
                        s.unseenTicks += 10;
                }
                if (s.unseenTicks >= 20) {
                    s.phase = Phase.ROOTED;
                    s.subject = null;
                    s.subjectDimension = null;
                }
            }
            if (s.phase == Phase.STIR && s.phaseTicks >= ONSET_TICKS
                && mob.distanceToSqr(target) <= INNER_RADIUS * INNER_RADIUS) {
                var q = LivingRootsRules.quota(level);
                if (q.sight()) {
                    if (mob.hasLineOfSight(target))
                        s.phase = Phase.THRESHOLD;
                }
            }
        }
        if (s.phase == Phase.THRESHOLD) {
            LivingEntity target = LivingRootsRules.subject(level, s.subject, s.subjectDimension);
            if (target == null) {
                s.phase = Phase.ROOTED;
                s.subjectDimension = null;
            } else if (!livingGround(mob)) {
                s.phase = Phase.SUBSIDE;
                s.phaseTicks = 0;
                mob.dreamCooldown = DREAM_COOLDOWN_TICKS;
            } else {
                boolean granted = LivingRootsRules.quota(level).dream();
                s.phase = granted ? Phase.DREAM : Phase.THRESHOLD;
                if (granted) {
                    target.addEffect(new MobEffectInstance(MobEffects.DARKNESS,
                        dreamDuration(CreatureBehaviorState.empowerment(mob)), 0));
                    feedback(mob, level);
                    s.subject = null;
                    s.subjectDimension = null;
                    s.phase = Phase.SUBSIDE;
                    s.phaseTicks = 0;
                    mob.dreamCooldown = DREAM_COOLDOWN_TICKS;
                }
            }
        } else if (s.phase == Phase.SUBSIDE && s.phaseTicks >= SUBSIDE_TICKS) {
            s.phase = Phase.ROOTED;
            s.phaseTicks = 0;
            s.subject = null;
            s.subjectDimension = null;
        }
    }

    private static void assistOwner(final DreamrootEntity mob, final TransientState state) {
        if (!(mob.getOwner() instanceof Player owner) || owner.isSpectator()) return;
        final int strike = owner.getLastHurtMobTimestamp();
        if (strike == state.ownerStrike || !LivingRootsRules.fresh((long) owner.tickCount - strike)) return;
        state.ownerStrike = strike;
        final LivingEntity target = owner.getLastHurtMob();
        if (target == null || !eligible(mob, target) || mob.distanceToSqr(target) > OUTER_RADIUS * OUTER_RADIUS) return;
        acceptedDamage(mob, target);
    }

    private static int dreamDuration(int empowerment) {
        return Math.clamp(100 + 20 * empowerment, 100, 200);
    }

    private static float sustainAmount(int empowerment) {
        return 1.0F + Math.clamp(empowerment, 0, 5) * 0.5F;
    }

    private static void observe(DreamrootEntity mob, ServerLevel level) {
        var q = LivingRootsRules.quota(level);
        if (!q.expensive()) {
            return;
        }
        var list = new ArrayList<LivingEntity>();
        level.getEntities(EntityTypeTest.forClass(LivingEntity.class),
            mob.getBoundingBox().inflate(OUTER_RADIUS),
            e -> true, list, LivingRootsRules.RAW_CANDIDATE_CAP);
        if (!q.entities(list.size())) {
            return;
        }
        list.stream()
            .filter(e -> eligible(mob, e))
            .sorted(java.util.Comparator.comparingDouble((LivingEntity e) -> mob.distanceToSqr(e))
                .thenComparing(LivingEntity::getUUID))
            .limit(SIGHT_CAP)
            .filter(e -> {
                if (!q.sight())
                    return false;
                return mob.hasLineOfSight(e);
            })
            .findFirst()
            .ifPresent(e -> {
                TransientState s = mob.dreamrootTransient();
                s.subject = e.getUUID();
                s.subjectDimension = e.level().dimension();
                s.phase = Phase.STIR;
                s.phaseTicks = s.unseenTicks = 0;
            });
    }

    private static boolean eligible(DreamrootEntity mob, LivingEntity e) {
        return e != mob && e.isAlive() && !e.isRemoved() && e.level() == mob.level()
            && !(e instanceof MandrakeEntity) && !(e instanceof DreamrootEntity)
            && !e.hasEffect(MobEffects.DARKNESS) && !mob.isAlliedTo(e) && mob.canAttack(e)
            && (!(e instanceof Player p) || !p.isCreative() && !p.isSpectator() && !p.isSleeping())
            && (!(e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager villager)
                || villager.getTradingPlayer() == null)
            && !(e instanceof net.minecraft.world.entity.npc.villager.Villager villager
                && (villager.getBrain().hasMemoryValue(
                        net.minecraft.world.entity.ai.memory.MemoryModuleType.BREED_TARGET)
                    || villager.getBrain().hasMemoryValue(
                        net.minecraft.world.entity.ai.memory.MemoryModuleType.IS_PANICKING)
                    || villager.getBrain().isActive(net.minecraft.world.entity.schedule.Activity.PANIC)))
            && !(e instanceof net.minecraft.world.entity.raid.Raider raider && raider.getCurrentRaid() != null);
    }

    public static void acceptedDamage(DreamrootEntity mob, LivingEntity attacker) {
        acceptedDamageAt(mob, attacker, attacker.tickCount);
    }

    static void acceptedDamageAt(DreamrootEntity mob, LivingEntity attacker, int attackerTick) {
        long age = (long) attacker.tickCount - attackerTick;
        if (!LivingRootsRules.fresh(age)) {
            return;
        }
        TransientState s = mob.dreamrootTransient();
        s.attacker = attacker.getUUID();
        s.attackerDimension = attacker.level().dimension();
        s.attackerTick = attackerTick;
        s.combatTicks = COMBAT_WINDOW_TICKS;
        s.meleeDelay = 0;
    }

    private static void tickCombat(DreamrootEntity mob, ServerLevel level) {
        TransientState s = mob.dreamrootTransient();
        if (s.combatTicks <= 0 || s.attacker == null)
            return;
        s.combatTicks--;
        LivingEntity target = LivingRootsRules.subject(level, s.attacker, s.attackerDimension);
        if (target == null || !eligible(mob, target)) {
            s.attacker = null;
            s.attackerDimension = null;
            s.combatTicks = 0;
            return;
        }
        if (!LivingRootsRules.fresh((long) target.tickCount - s.attackerTick)) {
            s.attacker = null;
            s.attackerDimension = null;
            s.combatTicks = 0;
            return;
        }
        if (s.meleeDelay > 0)
            s.meleeDelay--;
        if (mob.distanceToSqr(target) <= 4 && s.meleeDelay == 0) {
            var q = LivingRootsRules.quota(level);
            if (q.sight()) {
                if (mob.hasLineOfSight(target) && q.melee()) {
                    mob.doHurtTarget(level, target);
                    s.meleeDelay = LivingRootsRules.MELEE_CADENCE_TICKS;
                }
            }
        }
    }

    private static void escape(DreamrootEntity mob, ServerLevel level, boolean hazard) {
        TransientState s = mob.dreamrootTransient();
        if (s.escapeDestination != null) {
            if (mob.distanceToSqr(
                    s.escapeDestination.getX() + .5, s.escapeDestination.getY(), s.escapeDestination.getZ() + .5)
                <= LivingRootsRules.ARRIVAL_DISTANCE_SQUARED) {
                if (new LivingRootsRules.EscapeSearch().safe(mob, level, s.escapeDestination)) {
                    s.escapeDestination = null;
                    s.escapeRouteActive = false;
                    s.routeFailures = s.routeBackoff = 0;
                    s.escapeAbandon = false;
                    s.phase = Phase.ROOTED;
                    s.anchor = mob.blockPosition();
                    LivingRootsRules.stop(mob);
                }
                return;
            }
            if (s.escapeRouteActive) {
                if (!mob.getNavigation().isDone())
                    return;
                routeFailed(mob);
            }
            if (s.escapeDestination != null) {
                if (s.routeDelay > 0)
                    return;
                if (requestPath(mob, level, s.escapeDestination)) {
                    s.escapeRouteActive = true;
                    return;
                }
                return;
            }
        }
        if (s.routeBackoff > 0)
            return;
        if (s.escapeAbandon) {
            s.escapeAbandon = false;
            s.phase = Phase.ROOTED;
            s.anchor = mob.blockPosition();
            LivingRootsRules.stop(mob);
            return;
        }
        if (s.routeDelay > 0)
            return;
        final var search = new LivingRootsRules.EscapeSearch();
        for (BlockPos offset : LivingRootsRules.SAFE_OFFSETS) {
            BlockPos candidate = mob.blockPosition().offset(offset);
            if (search.safe(mob, level, candidate)) {
                s.escapeDestination = candidate;
                if (requestPath(mob, level, candidate)) {
                    s.escapeRouteActive = true;
                    return;
                }
                return;
            }
        }
        if (s.routeFailures == 0) {
            s.escapeAbandon = true;
            s.routeBackoff = LivingRootsRules.ROUTE_BACKOFF_TICKS;
        }
    }

    private static boolean requestPath(DreamrootEntity mob, ServerLevel level, BlockPos destination) {
        TransientState s = mob.dreamrootTransient();
        if (s.routeDelay > 0 || s.routeBackoff > 0)
            return false;
        var quota = LivingRootsRules.quota(level);
        if (!quota.path()) {
            return false;
        }
        s.routeDelay = LivingRootsRules.ROUTE_CADENCE_TICKS;
        var path = mob.getNavigation().createPath(destination, 0);
        boolean accepted = path != null && path.canReach() && mob.getNavigation().moveTo(path, 1.35);
        if (accepted) {
            return true;
        }
        routeFailed(mob);
        return false;
    }

    private static void routeFailed(DreamrootEntity mob) {
        TransientState s = mob.dreamrootTransient();
        s.escapeRouteActive = false;
        s.routeFailures++;
        if (s.routeFailures >= LivingRootsRules.MAX_ROUTE_FAILURES) {
            s.escapeDestination = null;
            s.escapeAbandon = true;
            s.routeBackoff = LivingRootsRules.ROUTE_BACKOFF_TICKS;
        }
    }

    private static boolean livingGround(DreamrootEntity mob) {
        return mob.level().getBlockState(mob.blockPosition().below()).is(WarlockeryTags.Blocks.CREATURE_LIVING_GROUND);
    }

    private static void feedback(DreamrootEntity mob, ServerLevel level) {
        if (!LivingRootsRules.quota(level).feedback()) {
            return;
        }
        level.playSound(null, mob.blockPosition(), SoundEvents.GRASS.stepSound().orElseThrow().value(), SoundSource.HOSTILE, .8F, 1.2F);
        level.sendParticles(ParticleTypes.PORTAL, mob.getX(), mob.getEyeY(), mob.getZ(), 8, .4, .4, .4, 0);
    }

    private static void cancelEpisode(DreamrootEntity mob) {
        TransientState s = mob.dreamrootTransient();
        s.subject = s.attacker = null;
        s.subjectDimension = s.attackerDimension = null;
        s.escapeDestination = null;
        s.escapeAbandon = s.escapeRouteActive = false;
        s.phaseTicks = s.combatTicks = s.meleeDelay = s.unseenTicks = s.routeDelay = s.routeFailures =
            s.routeBackoff = 0;
        s.anchor = null;
        LivingRootsRules.stop(mob);
    }

    public static void cancel(DreamrootEntity mob) {
        cancelEpisode(mob);
        mob.dreamrootTransient().resetForLoad();
    }

}
