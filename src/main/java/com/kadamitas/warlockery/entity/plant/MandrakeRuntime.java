package com.kadamitas.warlockery.entity.plant;

import com.kadamitas.warlockery.entity.behavior.Ticks;
import com.kadamitas.warlockery.registry.ModSounds;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;

public final class MandrakeRuntime {
    private static final double WAIL_RADIUS = 8.0D;
    private static final int WAIL_SIGHT_CAP = 4;
    private static final int WAIL_DURATION_TICKS = 120;
    private static final int WAIL_AMPLIFIER = 0;
    static final int WAIL_COOLDOWN_TICKS = 600;
    static final int EPISODE_TICKS = 200;
    static final int TELEGRAPH_TICKS = 20;
    private static final int FLAIL_TICKS = 100;

    private MandrakeRuntime() {}

    private enum Phase { SEEDED, DISTURBED, WAIL, FLAIL, RESETTLE, ESCAPE }

    public static final class TransientState {
        Phase phase = Phase.SEEDED;
        int phaseTicks, meleeDelay, unseenTicks, routeDelay, routeFailures, routeBackoff;
        UUID subject;
        ResourceKey<Level> subjectDimension, lastDimension;
        BlockPos anchor, escapeDestination;
        boolean subjectVisible, subjectRequired, escapeAbandon, escapeRouteActive, resettleRouteActive;
        Vec3 lastPosition;
        boolean rooted() {
            return phase == Phase.SEEDED || phase == Phase.RESETTLE;
        }
        public void resetForLoad() {
            phase = Phase.SEEDED;
            phaseTicks = meleeDelay = unseenTicks = routeDelay = routeFailures = routeBackoff = 0;
            subject = null;
            subjectDimension = lastDimension = null;
            anchor = escapeDestination = null;
            lastPosition = null;
            subjectVisible = subjectRequired = escapeAbandon = escapeRouteActive = resettleRouteActive = false;
        }
    }

    public static void tick(MandrakeEntity mob, ServerLevel level) {
        TransientState s = mob.mandrakeTransient();
        if (s.lastDimension != null && s.lastDimension != level.dimension()) {
            cancelEpisode(mob);
            s.anchor = mob.blockPosition();
        } else if (s.lastPosition != null && (!s.rooted() || s.subject != null)
            && s.lastPosition.distanceToSqr(mob.position()) > 64.0D) {
            cancelEpisode(mob);
            s.anchor = mob.blockPosition();
        }
        s.lastDimension = level.dimension();
        s.lastPosition = mob.position();
        if (s.anchor == null)
            s.anchor = mob.blockPosition();
        final LivingEntity boundActor = LivingRootsRules.subject(level, s.subject, s.subjectDimension);
        if (LivingRootsRules.shouldCancel(boundActor)) {
            cancelEpisode(mob);
            s.phase = Phase.SEEDED;
            s.anchor = mob.blockPosition();
        }
        mob.wailCooldown = Ticks.decrementLoaded(mob.wailCooldown);
        mob.episodeCooldown = Ticks.decrementLoaded(mob.episodeCooldown);
        if (s.routeDelay > 0)
            s.routeDelay--;
        if (s.routeBackoff > 0)
            s.routeBackoff--;
        final boolean hazard = LivingRootsRules.hazardActive(mob, level);
        if (hazard && s.phase != Phase.ESCAPE) {
            cancelEpisode(mob);
            s.phase = Phase.ESCAPE;
        }
        if (s.phase == Phase.ESCAPE) {
            escape(mob, level, hazard);
            return;
        }
        if (mob.consumeExtractionBorn() && s.phase == Phase.SEEDED) {
            // Extraction wakes the root without restarting its saved damage cooldown.
            int remaining = mob.episodeCooldown;
            disturb(mob, null);
            mob.episodeCooldown = remaining;
        }
        s.phaseTicks++;
        // Only warn if the cooldown will have expired when this disturbance reaches its wail.
        if (s.phase == Phase.DISTURBED && s.phaseTicks == 1 && mob.wailCooldown < TELEGRAPH_TICKS) {
            mob.setWindingUp(true);
        }
        if (s.phase == Phase.DISTURBED && s.phaseTicks >= TELEGRAPH_TICKS) {
            mob.setWindingUp(false);
            if (mob.wailCooldown == 0) {
                s.phase = Phase.WAIL;
                boolean emitted = emitWail(mob, level);
                s.phase = emitted ? Phase.FLAIL : Phase.WAIL;
                if (emitted)
                    mob.wailCooldown = WAIL_COOLDOWN_TICKS;
            } else {
                s.phase = Phase.FLAIL;
            }
            if (s.phase == Phase.FLAIL)
                s.phaseTicks = 0;
        } else if (s.phase == Phase.WAIL) {
            boolean emitted = emitWail(mob, level);
            s.phase = emitted ? Phase.FLAIL : Phase.WAIL;
            if (emitted) {
                mob.wailCooldown = WAIL_COOLDOWN_TICKS;
                s.phaseTicks = 0;
            }
        } else if (s.phase == Phase.FLAIL) {
            flail(mob, level);
            if (s.phaseTicks >= FLAIL_TICKS || (s.subjectRequired && s.subject == null)) {
                s.phase = Phase.RESETTLE;
                s.phaseTicks = 0;
                s.resettleRouteActive = false;
                LivingRootsRules.stop(mob);
            }
        } else if (s.phase == Phase.RESETTLE)
            resettle(mob, level);
        else if (s.phase == Phase.SEEDED) {
            LivingRootsRules.stop(mob);
        }
    }

    public static void disturb(MandrakeEntity mob, LivingEntity attacker) {
        acceptedDamageAt(mob, attacker, attacker == null ? 0 : attacker.tickCount);
    }

    public static void acceptedDamage(MandrakeEntity mob, LivingEntity attacker) {
        acceptedDamageAt(mob, attacker, attacker.tickCount);
    }

    static void acceptedDamageAt(MandrakeEntity mob, LivingEntity attacker, int attackerTick) {
        if (attacker != null && !LivingRootsRules.fresh((long) attacker.tickCount - attackerTick)) {
            return;
        }
        if (attacker != null && !eligible(mob, attacker)) {
            return;
        }
        TransientState s = mob.mandrakeTransient();
        Phase prior = s.phase;
        if (!s.rooted() && prior != Phase.DISTURBED && prior != Phase.FLAIL) {
            return;
        }
        if (s.rooted()) {
            if (prior == Phase.RESETTLE) {
                s.resettleRouteActive = false;
                s.routeDelay = s.routeFailures = s.routeBackoff = 0;
                LivingRootsRules.stop(mob);
            }
            s.phase = Phase.DISTURBED;
            s.phaseTicks = 0;
            mob.episodeCooldown = EPISODE_TICKS;
        }
        s.subject = attacker == null ? null : attacker.getUUID();
        s.subjectDimension = attacker == null ? null : attacker.level().dimension();
        s.subjectRequired = attacker != null;
        s.subjectVisible = false;
    }

    private static boolean emitWail(MandrakeEntity mob, ServerLevel level) {
        var quota = LivingRootsRules.quota(level);
        if (!quota.wail()) {
            return false;
        }
        var list = new ArrayList<LivingEntity>();
        level.getEntities(EntityTypeTest.forClass(LivingEntity.class),
            mob.getBoundingBox().inflate(WAIL_RADIUS),
            candidate -> true, list, LivingRootsRules.RAW_CANDIDATE_CAP);
        if (!quota.entities(list.size())) {
            return false;
        }
        for (LivingEntity candidate : list.stream()
                 .filter(e -> eligible(mob, e))
                 .sorted(Comparator.<LivingEntity>comparingDouble(mob::distanceToSqr)
                         .thenComparing(LivingEntity::getUUID))
                 .limit(WAIL_SIGHT_CAP)
                 .toList()) {
            if (!quota.sight())
                break;
            if (!candidate.getItemBySlot(EquipmentSlot.HEAD).is(WarlockeryTags.Items.SOUND_DAMPENING_ARMOR)
                    && mob.hasLineOfSight(candidate)) {
                candidate.addEffect(new MobEffectInstance(
                    MobEffects.NAUSEA, WAIL_DURATION_TICKS, WAIL_AMPLIFIER));
            }
        }
        feedback(mob, level);
        return true;
    }

    private static boolean eligible(MandrakeEntity mob, LivingEntity e) {
        return e != mob && e.isAlive() && !e.isRemoved() && e.level() == mob.level()
            && !(e instanceof MandrakeEntity) && !(e instanceof DreamrootEntity) && mob.canAttack(e)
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

    private static void flail(MandrakeEntity mob, ServerLevel level) {
        TransientState s = mob.mandrakeTransient();
        LivingEntity target = LivingRootsRules.subject(level, s.subject, s.subjectDimension);
        if (target == null) {
            if (s.subjectRequired)
                s.subject = null;
            return;
        }
        if (!eligible(mob, target) || mob.distanceToSqr(target) > 256) {
            s.subject = null;
            return;
        }
        if (s.meleeDelay > 0)
            s.meleeDelay--;
        if ((mob.tickCount % 10) == 0) {
            var q = LivingRootsRules.quota(level);
            if (q.sight()) {
                s.subjectVisible = mob.hasLineOfSight(target);
                if (s.subjectVisible)
                    s.unseenTicks = 0;
                else
                    s.unseenTicks += 10;
            }
            if (s.unseenTicks >= 40) {
                s.subject = null;
                return;
            }
        }
        if (mob.distanceToSqr(target) <= 4 && s.subjectVisible) {
            if (s.meleeDelay == 0 && LivingRootsRules.quota(level).melee()) {
                mob.doHurtTarget(level, target);
                s.meleeDelay = LivingRootsRules.MELEE_CADENCE_TICKS;
            }
        } else
            requestPath(mob, level, target.blockPosition(), 1.0);
    }

    private static void resettle(MandrakeEntity mob, ServerLevel level) {
        TransientState s = mob.mandrakeTransient();
        if (mob.distanceToSqr(s.anchor.getX() + .5, s.anchor.getY(), s.anchor.getZ() + .5)
            <= LivingRootsRules.ARRIVAL_DISTANCE_SQUARED) {
            rootHere(mob);
            return;
        }
        if (s.phaseTicks >= EPISODE_TICKS) {
            rootHere(mob);
            return;
        }
        if (s.resettleRouteActive) {
            if (!mob.getNavigation().isDone())
                return;
            routeFailed(mob);
            if (s.routeFailures >= LivingRootsRules.MAX_ROUTE_FAILURES) {
                rootHere(mob);
                return;
            }
        }
        if (s.routeDelay > 0 || s.routeBackoff > 0)
            return;
        if (requestPath(mob, level, s.anchor, 1.0)) {
            s.resettleRouteActive = true;
            return;
        }
        if (s.routeFailures >= LivingRootsRules.MAX_ROUTE_FAILURES)
            rootHere(mob);
    }

    private static void rootHere(MandrakeEntity mob) {
        TransientState s = mob.mandrakeTransient();
        s.phase = Phase.SEEDED;
        s.phaseTicks = s.routeFailures = s.routeDelay = 0;
        s.subject = null;
        s.subjectDimension = null;
        s.subjectVisible = s.subjectRequired = s.escapeAbandon = s.escapeRouteActive = s.resettleRouteActive =
            false;
        s.escapeDestination = null;
        s.anchor = mob.blockPosition();
        LivingRootsRules.stop(mob);
    }

    private static boolean requestPath(MandrakeEntity mob, ServerLevel level, BlockPos destination, double speed) {
        TransientState s = mob.mandrakeTransient();
        if (s.routeDelay > 0 || s.routeBackoff > 0)
            return false;
        var quota = LivingRootsRules.quota(level);
        if (!quota.path()) {
            return false;
        }
        s.routeDelay = LivingRootsRules.ROUTE_CADENCE_TICKS;
        var path = mob.getNavigation().createPath(destination, 0);
        boolean accepted = path != null && path.canReach() && mob.getNavigation().moveTo(path, speed);
        if (accepted) {
            return true;
        }
        routeFailed(mob);
        return false;
    }

    private static void escape(MandrakeEntity mob, ServerLevel level, boolean hazard) {
        TransientState s = mob.mandrakeTransient();
        if (s.escapeDestination != null) {
            if (mob.distanceToSqr(
                    s.escapeDestination.getX() + .5, s.escapeDestination.getY(), s.escapeDestination.getZ() + .5)
                <= LivingRootsRules.ARRIVAL_DISTANCE_SQUARED) {
                if (new LivingRootsRules.EscapeSearch().safe(mob, level, s.escapeDestination)) {
                    s.escapeDestination = null;
                    s.escapeRouteActive = false;
                    s.routeFailures = s.routeBackoff = 0;
                    s.escapeAbandon = false;
                    s.phase = Phase.SEEDED;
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
                if (requestPath(mob, level, s.escapeDestination, 1.35)) {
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
            s.phase = Phase.SEEDED;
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
                if (requestPath(mob, level, candidate, 1.35)) {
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

    private static void routeFailed(MandrakeEntity mob) {
        TransientState s = mob.mandrakeTransient();
        s.escapeRouteActive = s.resettleRouteActive = false;
        s.routeFailures++;
        if (s.routeFailures >= LivingRootsRules.MAX_ROUTE_FAILURES) {
            s.escapeDestination = null;
            s.escapeAbandon = true;
            s.routeBackoff = LivingRootsRules.ROUTE_BACKOFF_TICKS;
        }
    }

    private static void feedback(MandrakeEntity mob, ServerLevel level) {
        if (!LivingRootsRules.quota(level).feedback()) {
            return;
        }
        if (!mob.isSilent()) {
            level.playSound(null, mob.getX(), mob.getEyeY(), mob.getZ(),
                ModSounds.MANDRAKE_WAIL.get(), SoundSource.HOSTILE, 1.0F, 1.0F);
        }
        // A quota retry, cancellation or cooldown never sends a release to tracking clients.
        level.broadcastEntityEvent(mob, MandrakeEntity.WAIL_EVENT);
    }

    private static void cancelEpisode(MandrakeEntity mob) {
        if (!mob.level().isClientSide()) mob.setWindingUp(false);
        TransientState s = mob.mandrakeTransient();
        s.subject = null;
        s.subjectDimension = null;
        s.subjectVisible = s.subjectRequired = s.escapeAbandon = s.escapeRouteActive = s.resettleRouteActive =
            false;
        s.escapeDestination = null;
        s.phaseTicks = s.meleeDelay = s.unseenTicks = s.routeDelay = s.routeFailures = s.routeBackoff = 0;
        s.anchor = null;
        LivingRootsRules.stop(mob);
    }

    public static void cancel(MandrakeEntity mob) {
        cancelEpisode(mob);
        mob.mandrakeTransient().resetForLoad();
    }

}
