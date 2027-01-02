package com.kadamitas.warlockery.entity.spirit;

import com.kadamitas.warlockery.registry.ModSounds;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.behavior.MobAnchor;
import com.kadamitas.warlockery.entity.behavior.Ticks;
import com.kadamitas.warlockery.entity.spirit.ApparitionEpisodeRules.BandAction;
import com.kadamitas.warlockery.entity.spirit.ApparitionEpisodeRules.EpisodeCadence;
import com.kadamitas.warlockery.entity.spirit.LostSoulRules.EpisodeEnd;
import com.kadamitas.warlockery.entity.spirit.LostSoulRules.Phase;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * The only server-side Lost Soul behavior controller and the sole ordinary navigation writer for
 * this species. Nothing here enumerates a dimension, forces a chunk, iterates entities globally,
 * edits a block or an inventory, writes another entity's persistent state, sets a combat target,
 * teleports, or completes the shade as a reward.
 *
 * <p>The single approved outward mutation is the preserved Night Vision owner aura.</p>
 */
public final class LostSoulRuntime {
    private LostSoulRuntime() {
    }

    /**
     * Execution scratch rebuilt after every load. Nothing here is meaning: losing it can delay
     * work by one cadence but can never replay a pulse, an aura, a path, or an episode.
     */
    public static final class TransientState {
        boolean reconciled;
        int pathCooldownTicks;
        int hazardCooldownTicks;
        int discoveryCooldownTicks;
        int wanderCooldownTicks;
        boolean hazardActive;

        public void resetForLoad() {
            reconciled = false;
            pathCooldownTicks = 0;
            hazardCooldownTicks = 0;
            discoveryCooldownTicks = 0;
            wanderCooldownTicks = 0;
            hazardActive = false;
        }

        public boolean hazardActive() {
            return hazardActive;
        }
    }

    public static void tick(final LostSoulEntity soul, final ServerLevel level) {
        reconcileOnLoad(soul, level);
        advanceLoadedTimers(soul);
        if (tickHazard(soul, level)) {
            return;
        }
        if (CreatureBehaviorState.owner(soul).isPresent()) {
            tickBoundAttendance(soul, level);
            return;
        }
        if (soul.lostSoulState().phase() == Phase.BOUND) {
            soul.setLostSoulState(soul.lostSoulState().unbind());
            soul.getNavigation().stop();
            return;
        }
        switch (soul.lostSoulState().phase()) {
            case APPROACH -> tickApproach(soul, level);
            case PETITION -> tickPetition(soul, level);
            case SETTLE -> tickSettle(soul, level);
            case COOLDOWN, WANDER -> tickWander(soul, level);
            case BOUND -> {
            }
        }
    }

    // ---------------------------------------------------------------- lifecycle

    private static void reconcileOnLoad(final LostSoulEntity soul, final ServerLevel level) {
        final TransientState scratch = soul.lostSoulTransient();
        if (scratch.reconciled) {
            return;
        }
        scratch.reconciled = true;
        scratch.discoveryCooldownTicks =
            Ticks.stableOffset(soul.getUUID(), LostSoulRules.DISCOVERY_INTERVAL_TICKS);
        scratch.wanderCooldownTicks =
            Ticks.stableOffset(soul.getUUID(), LostSoulRules.WANDER_INTERVAL_TICKS);
        LostSoulState state = soul.lostSoulState();
        if (CreatureBehaviorState.owner(soul).isPresent() && state.phase() != Phase.BOUND) {
            state = state.bind();
        }
        soul.setLostSoulState(state);
    }

    private static void advanceLoadedTimers(final LostSoulEntity soul) {
        final TransientState scratch = soul.lostSoulTransient();
        scratch.pathCooldownTicks = Math.max(0, scratch.pathCooldownTicks - 1);
        scratch.hazardCooldownTicks = Math.max(0, scratch.hazardCooldownTicks - 1);
        scratch.discoveryCooldownTicks = Math.max(0, scratch.discoveryCooldownTicks - 1);
        scratch.wanderCooldownTicks = Math.max(0, scratch.wanderCooldownTicks - 1);

        LostSoulState state = soul.lostSoulState();
        state = state.withCadence(state.cadence().step());
        final Phase phase = state.phase();
        if (phase == Phase.APPROACH || phase == Phase.PETITION || phase == Phase.SETTLE) {
            final LostSoulState.Episode episode = state.episode();
            state = state.withEpisode(new LostSoulState.Episode(
                Ticks.decrementLoaded(episode.remainingTicks()),
                phase == Phase.PETITION
                    ? Ticks.decrementLoaded(episode.petitionRemainingTicks())
                    : episode.petitionRemainingTicks(),
                phase == Phase.SETTLE
                    ? Ticks.decrementLoaded(episode.settleRemainingTicks())
                    : episode.settleRemainingTicks(),
                phase == Phase.PETITION
                    ? Ticks.decrementLoaded(episode.pulseRemainingTicks())
                    : episode.pulseRemainingTicks(),
                episode.pulsesEmitted()
            ));
        }
        soul.setLostSoulState(state);
    }

    // ---------------------------------------------------------------- hazard overlay

    private static boolean tickHazard(final LostSoulEntity soul, final ServerLevel level) {
        final TransientState scratch = soul.lostSoulTransient();
        if (scratch.hazardCooldownTicks > 0) {
            return scratch.hazardActive && !soul.getNavigation().isDone();
        }
        scratch.hazardCooldownTicks = ApparitionEpisodeRules.HAZARD_INTERVAL_TICKS;
        scratch.hazardActive = ApparitionEpisodeRuntime.observeHazard(soul, level);
        if (!LostSoulRules.hazardPreempts(soul.lostSoulState().phase(), scratch.hazardActive)) {
            return false;
        }
        searchAndRoute(soul, level, soul.blockPosition(),
            LostSoulRules.ESCAPE_SEARCH_HORIZONTAL, LostSoulRules.ESCAPE_SEARCH_VERTICAL,
            ApparitionEpisodeRules.MAX_SAFE_CANDIDATES, Optional.empty(), true, SpectralEntity.ESCAPE_SPEED);
        return true;
    }

    // ---------------------------------------------------------------- bound attendance

    /**
     * Quiet bound attendance. The shade follows inside a bounded band and supplies the preserved
     * aura. It never copies an owner target, never attacks on the owner's behalf, never teleports
     * to its owner, never collects souls, never consumes corpses, and never despawns as a reward.
     */
    private static void tickBoundAttendance(final LostSoulEntity soul, final ServerLevel level) {
        LostSoulState state = soul.lostSoulState();
        if (state.episode().active() || state.anchor().present()) {
            // An owner acquired outside the interaction hook still ends the episode through the
            // one shared ender, so EpisodeEnd.BOUND is the single statement of that priority.
            endEpisodeIfRequired(soul, level, state);
            state = soul.lostSoulState();
        }
        if (state.phase() != Phase.BOUND) {
            state = state.bind();
            soul.setLostSoulState(state);
        }
        soul.setTarget(null);
        final Optional<LivingEntity> owner = SpectralEntity.resolveOwner(soul, level);
        if (owner.isEmpty()) {
            soul.getNavigation().stop();
            return;
        }
        final LivingEntity attended = owner.orElseThrow();
        final double distanceSquared = soul.distanceToSqr(attended);
        // The recall is evaluated before the attendance range gate so a shade that drifted past
        // the gate is still recovered instead of being silently abandoned.
        if (LostSoulRules.ownerRecallRequired(distanceSquared)) {
            soul.getNavigation().stop();
            soul.teleportTo(attended.getX() + 1.0D, attended.getY(), attended.getZ() + 1.0D);
            return;
        }
        if (!LostSoulRules.ownerAttendanceAllowed(true, attended.isAlive(),
            attended.level() == level, distanceSquared)) {
            soul.getNavigation().stop();
            return;
        }
        if (LostSoulRules.auraDue(soul.tickCount)) {
            SpectralEntity.applyOwnerAura(attended, LostSoulRules.AURA_NIGHT_VISION_TICKS);
        }
        final BandAction action = LostSoulRules.followBand(distanceSquared);
        if (action == BandAction.HOLD) {
            return;
        }
        if (!soul.getNavigation().isDone()) {
            return;
        }
        final Vec3 toOwner = attended.position().subtract(soul.position());
        final Vec3 direction = toOwner.lengthSqr() < 1.0E-4D
            ? new Vec3(1.0D, 0.0D, 0.0D)
            : toOwner.normalize();
        final double band = (LostSoulRules.FOLLOW_BAND_MIN + LostSoulRules.FOLLOW_BAND_MAX) / 2.0D;
        final Vec3 goal = action == BandAction.APPROACH
            ? attended.position().subtract(direction.scale(band))
            : attended.position().subtract(direction.scale(band + 1.0D));
        searchAndRoute(soul, level, BlockPos.containing(goal.x, goal.y + 1.0D, goal.z),
            2, 2, ApparitionEpisodeRules.MAX_SAFE_CANDIDATES, Optional.empty(), false,
            SpectralEntity.ROUTE_SPEED);
    }

    /**
     * Atomic binding completion, invoked inside the very interaction that wrote the owner UUID.
     * The whole memorial episode, its anchor, its petition feedback and its route accounting are
     * cancelled in one state write, and navigation stops immediately.
     */
    public static void onBindingCommitted(
        final LostSoulEntity soul,
        final ServerLevel level,
        final UUID owner
    ) {
        soul.getNavigation().stop();
        soul.setTarget(null);
        final LostSoulState state = soul.lostSoulState();
        soul.setLostSoulState(state.bind());
        SpectralEntity.resolveOwner(soul, level)
            .filter(candidate -> candidate.getUUID().equals(owner))
            .ifPresent(candidate -> {
                SpectralEntity.applyOwnerAura(candidate, LostSoulRules.AURA_NIGHT_VISION_TICKS);
            });
    }

    // ---------------------------------------------------------------- memorial episode

    private static void tickWander(final LostSoulEntity soul, final ServerLevel level) {
        LostSoulState state = soul.lostSoulState();
        if (state.phase() == Phase.COOLDOWN && state.cadence().cooldownTicks() <= 0) {
            state = state.withPhase(Phase.WANDER);
            soul.setLostSoulState(state);
        }
        if (LostSoulRules.episodeStartAllowed(false, state.cadence().cooldownTicks(),
            state.anchor().present())
            && soul.lostSoulTransient().discoveryCooldownTicks <= 0) {
            soul.lostSoulTransient().discoveryCooldownTicks = LostSoulRules.DISCOVERY_INTERVAL_TICKS;
            if (discoverAnchor(soul, level)) {
                return;
            }
        }
        if (soul.lostSoulTransient().wanderCooldownTicks <= 0 && soul.getNavigation().isDone()) {
            soul.lostSoulTransient().wanderCooldownTicks = LostSoulRules.WANDER_INTERVAL_TICKS
                + Ticks.stableOffset(soul.getUUID(), 40);
            searchAndRoute(soul, level, soul.blockPosition(),
                ApparitionEpisodeRules.WANDER_RADIUS_HORIZONTAL, ApparitionEpisodeRules.WANDER_RADIUS_VERTICAL,
                ApparitionEpisodeRules.MAX_WANDER_CANDIDATES, Optional.empty(), true,
                SpectralEntity.ROUTE_SPEED);
        }
    }

    private static boolean discoverAnchor(final LostSoulEntity soul, final ServerLevel level) {
        final Optional<BlockPos> selected = SpectralEntity.nearestSoulLight(level, soul.blockPosition(), Integer.MAX_VALUE);
        if (selected.isEmpty()) return false;
        soul.setLostSoulState(soul.lostSoulState()
            .withAnchor(MobAnchor.at(selected.orElseThrow(), SpectralEntity.dimensionOf(level)))
            .withEpisode(LostSoulState.Episode.started())
            .withCadence(new EpisodeCadence(0, 0,
                soul.lostSoulState().cadence().routeRetryTicks()))
            .withPhase(Phase.APPROACH));
        return true;
    }

    private static void tickApproach(final LostSoulEntity soul, final ServerLevel level) {
        final LostSoulState state = soul.lostSoulState();
        if (endEpisodeIfRequired(soul, level, state)) {
            return;
        }
        final BlockPos anchor = state.anchor().position().orElseThrow();
        final double distanceSquared = soul.distanceToSqr(Vec3.atCenterOf(anchor));
        if (LostSoulRules.petitionReached(distanceSquared)) {
            soul.getNavigation().stop();
            soul.setLostSoulState(state
                .withEpisode(new LostSoulState.Episode(
                    state.episode().remainingTicks(),
                    LostSoulRules.PETITION_TICKS,
                    0,
                    LostSoulRules.PETITION_PULSE_INTERVAL_TICKS,
                    // The per-episode pulse count is carried across a band re-entry and across a
                    // reload, so the cap of three is a property of the episode rather than of the
                    // current approach.
                    state.episode().pulsesEmitted()
                ))
                .withPhase(Phase.PETITION));
            return;
        }
        if (soul.getNavigation().isDone()) {
            searchAndRoute(soul, level, anchor.above(1), 2, 2,
                ApparitionEpisodeRules.MAX_SAFE_CANDIDATES, Optional.empty(), true,
                SpectralEntity.ROUTE_SPEED);
        }
    }

    private static void tickPetition(final LostSoulEntity soul, final ServerLevel level) {
        LostSoulState state = soul.lostSoulState();
        if (endEpisodeIfRequired(soul, level, state)) {
            return;
        }
        final BlockPos anchor = state.anchor().position().orElseThrow();
        final Vec3 memorial = Vec3.atCenterOf(anchor);
        final BandAction band = LostSoulRules.petitionBand(soul.distanceToSqr(memorial));
        if (band == BandAction.WITHDRAW && soul.getNavigation().isDone()) {
            searchAndRoute(soul, level, anchor.above(1), 2, 1,
                ApparitionEpisodeRules.MAX_SAFE_CANDIDATES, Optional.of(memorial), true,
                SpectralEntity.ROUTE_SPEED);
        } else if (band != BandAction.WITHDRAW) {
            soul.getNavigation().stop();
        }
        soul.getLookControl().setLookAt(memorial);
        if (LostSoulRules.petitionPulsesRemaining(state.episode().pulsesEmitted()) > 0
            && LostSoulRules.pulseDue(state.episode().pulseRemainingTicks(),
                state.episode().pulsesEmitted(), LostSoulRules.MAX_PETITION_PULSES)) {
            state = state.withEpisode(new LostSoulState.Episode(
                state.episode().remainingTicks(),
                state.episode().petitionRemainingTicks(),
                state.episode().settleRemainingTicks(),
                LostSoulRules.PETITION_PULSE_INTERVAL_TICKS,
                state.episode().pulsesEmitted() + 1
            ));
            level.playSound(null, soul.getX(), soul.getY(), soul.getZ(),
                ModSounds.voice(CreatureKind.LOST_SOUL).ambient().get(), soul.getSoundSource(), 0.5F, 0.92F);
            level.sendParticles(ParticleTypes.SOUL, soul.getX(), soul.getY() + 0.6D, soul.getZ(),
                LostSoulRules.MAX_PETITION_PARTICLES, 0.3D, 0.4D, 0.3D, 0.005D);
        }
        if (state.episode().petitionRemainingTicks() <= 0) {
            state = state.withEpisode(new LostSoulState.Episode(
                state.episode().remainingTicks(), 0, LostSoulRules.SETTLE_TICKS, 0,
                state.episode().pulsesEmitted()
            )).withPhase(Phase.SETTLE);
        }
        soul.setLostSoulState(state);
    }

    private static void tickSettle(final LostSoulEntity soul, final ServerLevel level) {
        final LostSoulState state = soul.lostSoulState();
        if (endEpisodeIfRequired(soul, level, state)) {
            return;
        }
        if (state.episode().settleRemainingTicks() <= 0) {
            endEpisode(soul);
            return;
        }
        final BlockPos anchor = state.anchor().position().orElseThrow();
        if (!LostSoulRules.settleReached(soul.distanceToSqr(Vec3.atCenterOf(anchor)))
            && soul.getNavigation().isDone()) {
            searchAndRoute(soul, level, anchor.above(1), 2, 2,
                ApparitionEpisodeRules.MAX_SAFE_CANDIDATES, Optional.empty(), true,
                SpectralEntity.ROUTE_SPEED);
        }
    }

    private static boolean endEpisodeIfRequired(
        final LostSoulEntity soul,
        final ServerLevel level,
        final LostSoulState state
    ) {
        final Optional<BlockPos> anchor = state.anchor().position();
        final boolean sameDimension = state.anchor().dimension()
            .map(SpectralEntity.dimensionOf(level)::equals)
            .orElse(false);
        final boolean loaded = anchor.map(level::hasChunkAt).orElse(false);
        final boolean stillMemorial = loaded && anchor
            .map(position -> level.getBlockState(position).is(SpectralEntity.SOUL_LIGHTS))
            .orElse(false);
        final EpisodeEnd end = LostSoulRules.episodeEnd(new LostSoulRules.AnchorObservation(
            anchor.isPresent(), sameDimension, loaded, stillMemorial,
            state.episode().remainingTicks(), state.cadence().routeFailures(),
            CreatureBehaviorState.owner(soul).isPresent()
        ));
        if (end == EpisodeEnd.NONE) {
            return false;
        }
        endEpisode(soul);
        return true;
    }

    private static void endEpisode(final LostSoulEntity soul) {
        soul.getNavigation().stop();
        soul.setLostSoulState(soul.lostSoulState().endEpisode());
    }

    // ---------------------------------------------------------------- movement

    private static boolean searchAndRoute(
        final LostSoulEntity soul,
        final ServerLevel level,
        final BlockPos center,
        final int horizontalRadius,
        final int verticalRadius,
        final int candidateBudget,
        final Optional<Vec3> awayFrom,
        final boolean avoidHazards,
        final double speed
    ) {
        if (!ApparitionEpisodeRules.pathRequestAllowed(
            soul.lostSoulTransient().pathCooldownTicks,
            soul.lostSoulState().cadence().routeRetryTicks()
        )) {
            return false;
        }
        final Optional<BlockPos> destination = ApparitionEpisodeRuntime.findSafeDestination(
            soul, level, center, horizontalRadius, verticalRadius, candidateBudget,
            awayFrom, avoidHazards
        );
        final var state = soul.lostSoulState();
        final var cadence = state.cadence();
        soul.lostSoulTransient().pathCooldownTicks = ApparitionEpisodeRules.PATH_INTERVAL_TICKS;
        final var route = ApparitionEpisodeRuntime.attemptRoute(
            soul, destination, speed, cadence.routeFailures());
        soul.setLostSoulState(state.withCadence(cadence.afterRoute(route)));
        return route.routeFailures() == 0;
    }
}
