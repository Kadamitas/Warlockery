package com.kadamitas.warlockery.entity.undead;

import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.behavior.HazardEscapeRuntime;
import com.kadamitas.warlockery.entity.boss.BossAction;
import com.kadamitas.warlockery.entity.boss.BossMove;
import com.kadamitas.warlockery.entity.boss.BossTell;
import com.kadamitas.warlockery.entity.undead.DeathRules.Candidate;
import com.kadamitas.warlockery.entity.undead.DeathRules.CandidateObservation;
import com.kadamitas.warlockery.entity.undead.DeathRules.Phase;
import com.kadamitas.warlockery.entity.undead.DeathRules.ReleaseReason;
import com.kadamitas.warlockery.entity.undead.DeathRules.SubjectObservation;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.pathfinder.Path;

/**
 * The only server-side Death behavior controller. It owns MOVE completely; the entity's look
 * goals own LOOK only. Every scan, line-of-sight ray, and path request is counted against the
 * declared per-Death and per-level budgets. Nothing here enumerates a dimension, forces a chunk,
 * edits a block or inventory, listens to a global death event, records victim history, or writes
 * another entity's persistent state. Each appointment gets one damage attempt through vanilla
 * combat hooks, including armor, invulnerability, cancellation and death protection.
 */
public final class DeathRuntime {
    private static final Map<ServerLevel, LevelBudget> LEVEL_BUDGETS = new WeakHashMap<>();

    private DeathRuntime() {
    }

    /**
     * Execution scratch rebuilt after every load. Nothing here is meaning: losing it can delay
     * work by one cadence but can never replay a reaping call, a sound, or a path.
     */
    public static final class TransientState {
        boolean reconciled;
        boolean disguisedNearby;
        int pathCooldownTicks;
        int discoveryCooldownTicks;
        int healCooldownTicks;

        public void resetForLoad() {
            reconciled = false;
            disguisedNearby = false;
            pathCooldownTicks = 0;
            discoveryCooldownTicks = 0;
            healCooldownTicks = 0;
        }
    }

    /** Per-level per-tick work quota shared by every loaded Death in that level. */
    private static final class LevelBudget {
        long gameTime = Long.MIN_VALUE;
        int pathRequests;
        int discoveryScans;

        void rollOver(final long now) {
            if (gameTime != now) {
                gameTime = now;
                pathRequests = 0;
                discoveryScans = 0;
            }
        }

        boolean claimPathRequest() {
            if (!DeathRules.budgetAllows(pathRequests, DeathRules.MAX_LEVEL_PATH_REQUESTS_PER_TICK)) {
                return false;
            }
            pathRequests++;
            return true;
        }

        boolean claimDiscoveryScan() {
            if (!DeathRules.budgetAllows(discoveryScans, DeathRules.MAX_LEVEL_DISCOVERY_SCANS_PER_TICK)) {
                return false;
            }
            discoveryScans++;
            return true;
        }
    }

    public static void tick(final DeathEntity death, final ServerLevel level) {
        reconcileOnLoad(death, level);
        advanceLoadedTimers(death);
        death.bossAction().tick();
        tickVigilHealing(death);
        if (HazardEscapeRuntime.tick(death, level, CreatureKind.DEATH)) {
            death.bossAction().cancel();
            if (death.deathState().phase() == Phase.TELEGRAPH) {
                death.setDeathState(death.deathState().releaseAppointment());
            }
            death.syncPresentation(death.deathState().phase());
            return;
        }
        switch (death.deathState().phase()) {
            case QUIESCENT -> tickQuiescent(death, level);
            case APPOINTED, APPROACH -> tickApproach(death, level);
            case TELEGRAPH -> tickTelegraph(death, level);
            case REAP -> releaseAppointment(death);
            case RECOVER -> tickRecover(death, level);
            case RELEASE -> settleRelease(death);
        }
        death.syncPresentation(death.deathState().phase());
    }

    // ---------------------------------------------------------------- lifecycle

    private static void reconcileOnLoad(final DeathEntity death, final ServerLevel level) {
        final TransientState scratch = death.deathTransient();
        if (scratch.reconciled) {
            return;
        }
        scratch.reconciled = true;
        scratch.discoveryCooldownTicks =
            DeathRules.stableOffset(death.getUUID(), DeathRules.DISCOVERY_INTERVAL_TICKS);
        scratch.healCooldownTicks =
            DeathRules.stableOffset(death.getUUID(), DeathRules.VIGIL_HEAL_INTERVAL_TICKS);
        final DeathState state = death.deathState();
        final boolean subjectElsewhere = state.appointment().present()
            && state.appointment().dimension()
                .map(stored -> !stored.equals(dimensionOf(level)))
                .orElse(true);
        if (subjectElsewhere) {
            releaseAppointment(death);
        }
    }

    private static void advanceLoadedTimers(final DeathEntity death) {
        final TransientState scratch = death.deathTransient();
        scratch.pathCooldownTicks = Math.max(0, scratch.pathCooldownTicks - 1);
        scratch.discoveryCooldownTicks = Math.max(0, scratch.discoveryCooldownTicks - 1);
        scratch.healCooldownTicks = Math.max(0, scratch.healCooldownTicks - 1);

        DeathState state = death.deathState();
        final DeathState.Cadence cadence = state.cadence();
        state = state.withCadence(new DeathState.Cadence(
            DeathRules.decrementLoaded(cadence.reappointCooldownTicks()),
            cadence.routeFailures(),
            DeathRules.decrementLoaded(cadence.routeRetryTicks())
        ));
        final DeathState.Appointment appointment = state.appointment();
        state = switch (state.phase()) {
            case APPOINTED, APPROACH -> state.withAppointment(new DeathState.Appointment(
                appointment.subject(), appointment.dimension(), appointment.lastSeen(),
                DeathRules.decrementLoaded(appointment.approachRemainingTicks()),
                appointment.telegraphRemainingTicks(), appointment.recoverRemainingTicks(),
                appointment.reaped()
            ));
            // The approach deadline deliberately stops running once the telegraph begins, so a
            // telegraph entered on the last approach tick still gets its whole finite hold
            // instead of aborting through the timeout release.
            case TELEGRAPH -> state.withAppointment(new DeathState.Appointment(
                appointment.subject(), appointment.dimension(), appointment.lastSeen(),
                appointment.approachRemainingTicks(),
                DeathRules.decrementLoaded(appointment.telegraphRemainingTicks()),
                appointment.recoverRemainingTicks(), appointment.reaped()
            ));
            case RECOVER -> state.withAppointment(new DeathState.Appointment(
                appointment.subject(), appointment.dimension(), appointment.lastSeen(),
                appointment.approachRemainingTicks(), appointment.telegraphRemainingTicks(),
                DeathRules.decrementLoaded(appointment.recoverRemainingTicks()),
                appointment.reaped()
            ));
            case REAP, RELEASE, QUIESCENT -> state;
        };
        death.setDeathState(state);
    }

    /** The preserved one health per twenty loaded ticks. Loaded time only, never world time. */
    private static void tickVigilHealing(final DeathEntity death) {
        final TransientState scratch = death.deathTransient();
        if (scratch.healCooldownTicks > 0) {
            return;
        }
        scratch.healCooldownTicks = DeathRules.VIGIL_HEAL_INTERVAL_TICKS;
        if (death.getHealth() < death.getMaxHealth()) {
            death.heal(DeathRules.VIGIL_HEAL_AMOUNT);
        }
    }

    // ---------------------------------------------------------------- acquisition

    private static void tickQuiescent(final DeathEntity death, final ServerLevel level) {
        final TransientState scratch = death.deathTransient();
        final DeathState state = death.deathState();
        if (scratch.discoveryCooldownTicks > 0) {
            return;
        }
        scratch.discoveryCooldownTicks = DeathRules.DISCOVERY_INTERVAL_TICKS;
        // The hazard overlay already returned before this phase could run, so the hazard fact is
        // decided here; the disguise fact is what the previous bounded scan actually observed and
        // it suppresses exactly one acquisition cadence before being re-observed.
        final boolean allowed = DeathRules.discoveryAllowed(
            true,
            false,
            recentlyHurt(death),
            peaceful(level),
            scratch.disguisedNearby,
            state.cadence().reappointCooldownTicks()
        );
        scratch.disguisedNearby = false;
        if (!allowed) {
            return;
        }
        if (!budget(level).claimDiscoveryScan()) {
            return;
        }
        discoverSubject(death, level);
    }

    private static void discoverSubject(final DeathEntity death, final ServerLevel level) {
        final List<Candidate> inspected = new ArrayList<>();
        int visited = 0;
        int sightChecks = 0;
        boolean disguisedNear = false;
        for (final ServerPlayer player : level.players()) {
            if (visited >= DeathRules.MAX_CANDIDATES_VISITED) {
                break;
            }
            final double distanceSquared = death.distanceToSqr(player);
            // A player out of appointment range can never be appointed, so it is not a candidate
            // and must not be charged a visit. Charging it would let players who are merely
            // earlier in the level's player list exhaust the budget before the ones in reach are
            // ever examined, which makes the whole sweep depend on join order rather than range.
            if (distanceSquared > DeathRules.APPOINT_RANGE_SQUARED) {
                continue;
            }
            visited++;
            final boolean disguised = isComplete(player);
            if (disguised && distanceSquared <= DeathRules.APPOINT_RANGE_SQUARED) {
                disguisedNear = true;
                break;
            }
            if (!DeathRules.appointable(new CandidateObservation(
                player.isAlive(),
                !player.isCreative() && !player.isSpectator(),
                player.isInvulnerable(),
                disguised,
                player.level() == level,
                level.hasChunkAt(player.blockPosition()),
                distanceSquared
            ))) {
                continue;
            }
            if (inspected.size() >= DeathRules.MAX_RETAINED_CANDIDATES
                || sightChecks >= DeathRules.MAX_LINE_OF_SIGHT_CHECKS) {
                break;
            }
            sightChecks++;
            inspected.add(new Candidate(
                player.getUUID(), distanceSquared, death.getSensing().hasLineOfSight(player)
            ));
        }
        death.deathTransient().disguisedNearby = disguisedNear;
        if (disguisedNear) {
            return;
        }
        DeathRules.select(inspected).ifPresent(selected -> {
            if (!DeathRules.leaseAvailable(selected.id(), heldSubjectsNearby(death, level))) {
                return;
            }
            death.setDeathState(death.deathState()
                .withAppointment(DeathState.Appointment.appointed(selected.id(), dimensionOf(level)))
                .withPhase(Phase.APPOINTED)
                .withCadence(new DeathState.Cadence(
                    death.deathState().cadence().reappointCooldownTicks(),
                    0,
                    death.deathState().cadence().routeRetryTicks()
                )));
        });
    }

    /**
     * The bounded level-local lease read. At most {@link DeathRules#MAX_LEASE_NEIGHBOURS} other
     * loaded Deaths inside one fixed radius are inspected; this is a local claim, never a global
     * uniqueness promise and never a level-wide entity enumeration.
     */
    private static List<UUID> heldSubjectsNearby(final DeathEntity death, final ServerLevel level) {
        final List<UUID> held = new ArrayList<>();
        for (final DeathEntity other : level.getEntitiesOfClass(
            DeathEntity.class,
            death.getBoundingBox().inflate(DeathRules.LEASE_RADIUS),
            candidate -> candidate != death && candidate.isAlive()
        )) {
            if (held.size() >= DeathRules.MAX_LEASE_NEIGHBOURS) {
                break;
            }
            other.deathState().appointment().subject().ifPresent(held::add);
        }
        return held;
    }

    // ---------------------------------------------------------------- episode

    private static final double KNELL_RADIUS = 8.0D;
    private static final double HALF_SWEEP = 70.0D;
    private static final double MAX_HEIGHT = 2.0D;

    private static void tickApproach(final DeathEntity death, final ServerLevel level) {
        final Optional<ServerPlayer> resolved = observeSubject(death, level);
        if (resolved.isEmpty()) {
            return;
        }
        final ServerPlayer subject = resolved.orElseThrow();
        final BossAction attack = death.bossAction();
        death.getLookControl().setLookAt(subject, 30.0F, 30.0F);
        final double distance = death.position().subtract(subject.position()).horizontalDistanceSqr();
        if (distance > KNELL_RADIUS * KNELL_RADIUS || Math.abs(death.getY() - subject.getY()) > MAX_HEIGHT
            || !death.getSensing().hasLineOfSight(subject)) {
            requestRoute(death, level, subject);
            return;
        }
        final BossMove move = DeathRules.withinReach(distance) ? BossMove.DEATH_REAP : BossMove.DEATH_KNELL;
        if (death.deathState().appointment().reaped() || !attack.start(move, subject)) {
            releaseAppointment(death);
            return;
        }
        death.getNavigation().stop();
        attack.faceTarget();
        final DeathState state = death.deathState();
        death.setDeathState(state.withAppointment(withTelegraph(state.appointment(), move.windup()))
            .withPhase(Phase.TELEGRAPH));
        BossTell.sound(level, death, move == BossMove.DEATH_REAP
            ? SoundEvents.SOUL_ESCAPE.value() : SoundEvents.BELL_RESONATE, 0.63F);
        trace(level, attack);
    }

    private static void trace(final ServerLevel level, final BossAction attack) {
        if (attack.move() == BossMove.DEATH_REAP) {
            BossTell.arc(level, ParticleTypes.SOUL_FIRE_FLAME, attack.origin(), attack.direction(),
                DeathRules.REACH, HALF_SWEEP);
        } else {
            // The outer circle stays fixed. The loose souls fall inwards to show which side is unsafe.
            BossTell.ring(level, ParticleTypes.SOUL_FIRE_FLAME, attack.origin(), DeathRules.REACH);
            if (attack.age() % 16 == 0) {
                BossTell.ring(level, ParticleTypes.SOUL_FIRE_FLAME, attack.origin(), KNELL_RADIUS);
            }
            final double progress = (double) attack.age() / attack.move().windup();
            BossTell.ring(level, ParticleTypes.SOUL, attack.origin(),
                KNELL_RADIUS - progress * (KNELL_RADIUS - DeathRules.REACH));
        }
    }

    private static void tickTelegraph(final DeathEntity death, final ServerLevel level) {
        final Optional<ServerPlayer> resolved = observeSubject(death, level);
        if (resolved.isEmpty()) {
            return;
        }
        final ServerPlayer subject = resolved.orElseThrow();
        final BossAction attack = death.bossAction();
        if (!subject.getUUID().equals(attack.targetId())) {
            releaseAppointment(death);
            return;
        }
        death.getNavigation().stop();
        attack.faceTarget();
        if (attack.released()) {
            death.setDeathState(death.deathState().withPhase(Phase.REAP));
            finishStrike(death, level, subject);
        } else if (attack.age() % 8 == 0) {
            trace(level, attack);
        }
    }

    /** Commit the appointment before invoking combat hooks. A dodge also spends the recovery. */
    private static void finishStrike(final DeathEntity death, final ServerLevel level, final ServerPlayer subject) {
        final BossAction attack = death.bossAction();
        final boolean reap = attack.move() == BossMove.DEATH_REAP;
        final var appointment = death.deathState().appointment();
        final boolean contact = reap
            ? attack.inArc(subject.position(), DeathRules.REACH, HALF_SWEEP)
            : attack.inRing(subject.position(), DeathRules.REACH, KNELL_RADIUS);
        final boolean hits = DeathRules.reapAllowed(
            death.canAttack(subject) && death.getSensing().hasLineOfSight(subject),
            contact && Math.abs(subject.getY() - attack.origin().y) <= MAX_HEIGHT
                && death.position().distanceToSqr(attack.origin()) <= 2.25D,
            appointment.telegraphRemainingTicks(), appointment.reaped()
        );
        death.setDeathState(death.deathState()
            .withAppointment(new DeathState.Appointment(
                appointment.subject(), appointment.dimension(), Optional.of(subject.blockPosition()),
                appointment.approachRemainingTicks(), 0, attack.move().strike() + attack.move().recovery(), true
            )));
        if (reap) {
            BossTell.sound(level, death, SoundEvents.PLAYER_ATTACK_SWEEP, 0.57F);
            BossTell.arc(level, ParticleTypes.SOUL, attack.origin().add(0, 0.94D, 0), attack.direction(),
                DeathRules.REACH, HALF_SWEEP);
            death.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
            if (hits) death.doHurtTarget(level, subject);
        } else {
            BossTell.sound(level, death, SoundEvents.BELL_BLOCK, 0.52F);
            BossTell.ring(level, ParticleTypes.SOUL, attack.origin(), DeathRules.REACH);
            BossTell.ring(level, ParticleTypes.SOUL, attack.origin(), KNELL_RADIUS);
            if (hits) {
                BossTell.burst(level, ParticleTypes.SOUL, subject.position());
                subject.hurtServer(level, death.damageSources().mobAttack(death), 7.0F);
            }
        }
        death.setDeathState(death.deathState().withPhase(Phase.RECOVER));
    }

    private static void tickRecover(final DeathEntity death, final ServerLevel level) {
        death.getNavigation().stop();
        if (death.bossAction().active()) death.bossAction().faceTarget();
        final DeathState state = death.deathState();
        if (!DeathRules.recoveryComplete(state.appointment().recoverRemainingTicks())) {
            return;
        }
        if (state.appointment().present()) {
            // Keep the duel moving while the same undisguised subject stays in the arena.
            // Leaving the ring during recovery restores the long quiet interval.
            final Optional<ServerPlayer> next = observeSubject(death, level);
            if (next.isEmpty()) {
                return;
            }
            final ServerPlayer subject = next.orElseThrow();
            if (death.distanceToSqr(subject) <= KNELL_RADIUS * KNELL_RADIUS
                && death.getSensing().hasLineOfSight(subject)) {
                death.setDeathState(death.deathState()
                    .withAppointment(DeathState.Appointment.retaliation(subject.getUUID(), dimensionOf(level)))
                    .withPhase(Phase.APPROACH));
                return;
            }
            releaseAppointment(death);
            return;
        }
        death.setDeathState(state.withPhase(Phase.RELEASE));
    }

    private static void settleRelease(final DeathEntity death) {
        death.getNavigation().stop();
        death.setDeathState(death.deathState()
            .withAppointment(DeathState.Appointment.none())
            .withPhase(Phase.QUIESCENT));
    }

    /**
     * One shared observation and retention decision for every appointment phase. Returns the
     * resolved subject only when the episode may continue; any release stops navigation, clears
     * the appointment, and starts the reappointment backoff before returning empty.
     */
    private static Optional<ServerPlayer> observeSubject(final DeathEntity death, final ServerLevel level) {
        final DeathState state = death.deathState();
        final DeathState.Appointment appointment = state.appointment();
        if (!appointment.present()) {
            releaseAppointment(death);
            return Optional.empty();
        }
        final boolean sameDimension = appointment.dimension()
            .map(dimensionOf(level)::equals)
            .orElse(false);
        final Optional<ServerPlayer> resolved = sameDimension
            ? resolvePlayer(level, appointment.subject().orElseThrow())
            : Optional.empty();
        final SubjectObservation observation = resolved
            .map(player -> new SubjectObservation(
                true,
                true,
                player.isAlive(),
                !player.isCreative() && !player.isSpectator(),
                player.isInvulnerable(),
                isComplete(player),
                peaceful(level),
                death.distanceToSqr(player),
                appointment.approachRemainingTicks(),
                state.cadence().routeFailures()
            ))
            .orElseGet(() -> new SubjectObservation(
                false, sameDimension, false, false, false, false, peaceful(level),
                Double.MAX_VALUE, appointment.approachRemainingTicks(), state.cadence().routeFailures()
            ));
        if (DeathRules.releaseReason(observation) != ReleaseReason.NONE) {
            releaseAppointment(death);
            return Optional.empty();
        }
        final ServerPlayer subject = resolved.orElseThrow();
        death.setDeathState(state.withAppointment(new DeathState.Appointment(
            appointment.subject(), appointment.dimension(), Optional.of(subject.blockPosition()),
            appointment.approachRemainingTicks(), appointment.telegraphRemainingTicks(),
            appointment.recoverRemainingTicks(), appointment.reaped()
        )));
        return Optional.of(subject);
    }

    private static DeathState.Appointment withTelegraph(
        final DeathState.Appointment appointment,
        final int telegraphTicks
    ) {
        return new DeathState.Appointment(
            appointment.subject(), appointment.dimension(), appointment.lastSeen(),
            appointment.approachRemainingTicks(), telegraphTicks,
            appointment.recoverRemainingTicks(), appointment.reaped()
        );
    }

    private static void releaseAppointment(final DeathEntity death) {
        death.bossAction().cancel();
        death.getNavigation().stop();
        death.setDeathState(death.deathState().releaseAppointment());
    }

    // ---------------------------------------------------------------- movement

    /**
     * Strict route request against both the per-Death cadence and the per-level quota. The third
     * consecutive failure stops navigation and starts the backoff while the failure counter stays
     * at its observable maximum, so the next decision's retention check releases on it.
     */
    private static void requestRoute(
        final DeathEntity death,
        final ServerLevel level,
        final ServerPlayer subject
    ) {
        final TransientState scratch = death.deathTransient();
        DeathState state = death.deathState();
        if (!DeathRules.pathRequestAllowed(scratch.pathCooldownTicks, state.cadence().routeRetryTicks())) {
            return;
        }
        if (!budget(level).claimPathRequest()) {
            return;
        }
        scratch.pathCooldownTicks = DeathRules.PATH_INTERVAL_TICKS;
        final Path path = death.getNavigation().createPath(subject, 0);
        final boolean reachable = path != null && path.canReach();
        final boolean accepted = reachable
            && death.getNavigation().moveTo(path, DeathRules.APPROACH_SPEED);
        final int failures = DeathRules.routeFailuresAfter(
            state.cadence().routeFailures(),
            new DeathRules.RouteResult(path != null, reachable, accepted)
        );
        int retry = state.cadence().routeRetryTicks();
        if (DeathRules.routeExhausted(failures)) {
            retry = DeathRules.routeBackoffAfter(failures);
            death.getNavigation().stop();
        }
        state = state.withPhase(Phase.APPROACH).withCadence(
            new DeathState.Cadence(state.cadence().reappointCooldownTicks(), failures, retry)
        );
        death.setDeathState(state);
    }

    // ---------------------------------------------------------------- entity hooks

    /**
     * Complete-disguise pacification, preserved exactly, plus the recovery bar. Death never
     * attacks a completely disguised player and never attacks at all while recovering.
     */
    public static boolean legalTarget(final DeathEntity death, final LivingEntity target) {
        if (target instanceof Player player && isComplete(player)) {
            return false;
        }
        return DeathRules.mayAttack(
            death.deathState().phase(),
            death.deathState().appointment().recoverRemainingTicks()
        );
    }

    /**
     * Direct-attacker defense. A legal attacker becomes the one bounded episode subject without
     * taking an acquisition lease, which is why it is deliberately allowed to replace an existing
     * appointment but never to interrupt a recovery or to run in Peaceful.
     */
    public static void onAcceptedDamage(
        final DeathEntity death,
        final ServerLevel level,
        final DamageSource source
    ) {
        if (peaceful(level) || death.deathState().phase() == Phase.RECOVER
            || death.deathState().phase() == Phase.REAP) {
            return;
        }
        if (!(source.getEntity() instanceof Player attacker)
            || !(attacker instanceof ServerPlayer)
            || attacker.level() != level) {
            return;
        }
        if (!attacker.isAlive() || attacker.isCreative() || attacker.isSpectator()
            || attacker.isInvulnerable() || isComplete(attacker)) {
            return;
        }
        if (death.deathState().appointment().subject()
            .map(attacker.getUUID()::equals).orElse(false)) {
            return;
        }
        death.bossAction().cancel();
        death.deathTransient().pathCooldownTicks = 0;
        death.setDeathState(death.deathState()
            .withAppointment(DeathState.Appointment.retaliation(attacker.getUUID(), dimensionOf(level)))
            .withPhase(Phase.APPROACH)
            .withCadence(new DeathState.Cadence(
                death.deathState().cadence().reappointCooldownTicks(), 0, 0
            )));
    }

    /** Explicit cleanup on death, discard, and every other removal route. */
    public static void onRemoved(final DeathEntity death) {
        death.getNavigation().stop();
        death.deathTransient().resetForLoad();
        death.setDeathState(death.deathState()
            .withAppointment(DeathState.Appointment.none())
            .withPhase(Phase.QUIESCENT));
    }

    // ---------------------------------------------------------------- helpers

    private static LevelBudget budget(final ServerLevel level) {
        final LevelBudget budget = LEVEL_BUDGETS.computeIfAbsent(level, _ -> new LevelBudget());
        budget.rollOver(level.getGameTime());
        return budget;
    }

    private static boolean peaceful(final ServerLevel level) {
        return level.getDifficulty() == Difficulty.PEACEFUL;
    }

    private static boolean recentlyHurt(final DeathEntity death) {
        return death.getLastHurtByMob() != null
            && DeathRules.attackerFresh(death.tickCount - death.getLastHurtByMobTimestamp());
    }

    private static Optional<ServerPlayer> resolvePlayer(final ServerLevel level, final UUID id) {
        final Player resolved = level.getPlayerByUUID(id);
        return resolved instanceof ServerPlayer player && player.level() == level
            ? Optional.of(player)
            : Optional.empty();
    }

    static String dimensionOf(final ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    public static boolean isComplete(final LivingEntity entity) {
        return entity.getItemBySlot(EquipmentSlot.HEAD).is(WarlockeryTags.Items.DEATH_DISGUISE_ARMOR)
            && entity.getItemBySlot(EquipmentSlot.CHEST).is(WarlockeryTags.Items.DEATH_DISGUISE_ARMOR)
            && entity.getItemBySlot(EquipmentSlot.FEET).is(WarlockeryTags.Items.DEATH_DISGUISE_ARMOR)
            && (entity.getMainHandItem().is(WarlockeryTags.Items.DEATH_WEAPONS)
                || entity.getOffhandItem().is(WarlockeryTags.Items.DEATH_WEAPONS));
    }
}
