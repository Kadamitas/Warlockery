package com.kadamitas.warlockery.entity.spirit;

import com.kadamitas.warlockery.registry.ModSounds;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.behavior.Candidates;
import com.kadamitas.warlockery.entity.behavior.ScanEnvelope;
import com.kadamitas.warlockery.entity.behavior.Ticks;
import com.kadamitas.warlockery.entity.spirit.ApparitionEpisodeRules.BandAction;
import com.kadamitas.warlockery.entity.spirit.ApparitionEpisodeRules.EpisodeCadence;
import com.kadamitas.warlockery.entity.spirit.PoltergeistRules.EpisodeEnd;
import com.kadamitas.warlockery.entity.spirit.PoltergeistRules.Phase;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The only server-side Poltergeist behavior controller and the sole ordinary navigation and
 * disturbance writer for this species.
 *
 * <p>Nothing here enumerates a dimension, forces a chunk, iterates entities globally, edits or
 * replaces a block, opens a container or an inventory, mutates an item stack, changes a pickup
 * delay or a thrower, writes another entity's persistent state, sets a combat target, or binds an
 * owner to the spirit. A throw moves one already-loose item or launches one transient orbiting
 * prop. Both use the same single attributed hit budget.</p>
 */
public final class PoltergeistRuntime {
    private static final double ROUTE_SPEED = 1.0D;
    private static final double ESCAPE_SPEED = 1.2D;
    private static final int UNSEEDED_CURSOR = Integer.MIN_VALUE;

    private PoltergeistRuntime() {
    }

    /**
     * Execution scratch rebuilt after every load. Nothing here is meaning: losing it can delay work
     * by one cadence but can never replay a pulse, a lift, a velocity write, a hit, or an episode.
     * The marked target and the chosen prop live here precisely so no saved reference can be
     * resurrected into a delayed throw.
     */
    public static final class TransientState {
        boolean reconciled;
        int pathCooldownTicks;
        int hazardCooldownTicks;
        int discoveryCooldownTicks;
        int idleCooldownTicks;
        int bellScanCooldownTicks;
        boolean hazardActive;
        UUID targetId;
        UUID propId;
        PoltergeistDebris debris;
        int returnTicks;
        int nextProp;
        int bellScanCursor = UNSEEDED_CURSOR;

        public void resetForLoad() {
            reconciled = false;
            pathCooldownTicks = 0;
            hazardCooldownTicks = 0;
            discoveryCooldownTicks = 0;
            idleCooldownTicks = 0;
            bellScanCooldownTicks = 0;
            hazardActive = false;
            targetId = null;
            propId = null;
            debris = null;
            returnTicks = 0;
            nextProp = 0;
            bellScanCursor = UNSEEDED_CURSOR;
        }

        public boolean hazardActive() {
            return hazardActive;
        }

        public Optional<UUID> markedTarget() {
            return Optional.ofNullable(targetId);
        }

        public Optional<UUID> markedProp() {
            return Optional.ofNullable(propId);
        }
    }

    public static void tick(final PoltergeistEntity poltergeist, final ServerLevel level) {
        reconcileOnLoad(poltergeist, level);
        advanceLoadedTimers(poltergeist);
        if (tickHazard(poltergeist, level)) {
            return;
        }
        switch (poltergeist.poltergeistState().phase()) {
            case LURK -> tickLurk(poltergeist, level);
            case RATTLE -> tickRattle(poltergeist, level);
            case MARK -> tickMark(poltergeist, level);
            case LIFT -> tickLift(poltergeist, level);
            case THROW -> tickThrow(poltergeist, level);
            case RECOVER -> tickRecover(poltergeist, level);
        }
    }

    // ---------------------------------------------------------------- lifecycle

    private static void reconcileOnLoad(
        final PoltergeistEntity poltergeist,
        final ServerLevel level
    ) {
        final TransientState scratch = poltergeist.poltergeistTransient();
        if (scratch.reconciled) {
            return;
        }
        scratch.reconciled = true;
        scratch.discoveryCooldownTicks = Ticks.stableOffset(
            poltergeist.getUUID(), PoltergeistRules.DISCOVERY_INTERVAL_TICKS
        );
        scratch.idleCooldownTicks = Ticks.stableOffset(
            poltergeist.getUUID(), PoltergeistRules.IDLE_INTERVAL_TICKS
        );
        poltergeist.getNavigation().stop();
        poltergeist.setTarget(null);
    }

    private static void advanceLoadedTimers(final PoltergeistEntity poltergeist) {
        final TransientState scratch = poltergeist.poltergeistTransient();
        if (scratch.debris != null && scratch.debris.isRemoved()) {
            scratch.debris = null;
            scratch.returnTicks = PoltergeistRules.PROP_RETURN_TICKS;
        }
        if (scratch.returnTicks > 0 && --scratch.returnTicks == 0) {
            poltergeist.setPropHidden(false);
        }
        scratch.pathCooldownTicks = Math.max(0, scratch.pathCooldownTicks - 1);
        scratch.hazardCooldownTicks = Math.max(0, scratch.hazardCooldownTicks - 1);
        scratch.discoveryCooldownTicks = Math.max(0, scratch.discoveryCooldownTicks - 1);
        scratch.idleCooldownTicks = Math.max(0, scratch.idleCooldownTicks - 1);
        scratch.bellScanCooldownTicks = Math.max(0, scratch.bellScanCooldownTicks - 1);

        PoltergeistState state = poltergeist.poltergeistState();
        state = state.withCadence(state.cadence().step());
        if (state.phase() != Phase.LURK) {
            PoltergeistState.Episode episode = state.episode();
            episode = episode
                .withRemaining(Ticks.decrementLoaded(episode.remainingTicks()))
                .withPhaseRemaining(
                    Ticks.decrementLoaded(episode.phaseRemainingTicks())
                );
            if (state.phase() == Phase.RATTLE) {
                episode = episode.withPulse(
                    Ticks.decrementLoaded(episode.pulseRemainingTicks()),
                    episode.pulsesEmitted()
                );
            }
            state = state.withEpisode(episode);
        }
        poltergeist.setPoltergeistState(state);
    }

    // ---------------------------------------------------------------- hazard overlay

    private static boolean tickHazard(
        final PoltergeistEntity poltergeist,
        final ServerLevel level
    ) {
        final TransientState scratch = poltergeist.poltergeistTransient();
        if (scratch.hazardCooldownTicks > 0) {
            return scratch.hazardActive && !poltergeist.getNavigation().isDone();
        }
        scratch.hazardCooldownTicks = ApparitionEpisodeRules.HAZARD_INTERVAL_TICKS;
        scratch.hazardActive = ApparitionEpisodeRuntime.observeHazard(poltergeist, level);
        if (!PoltergeistRules.hazardPreempts(
            poltergeist.poltergeistState().phase(), scratch.hazardActive
        )) {
            return false;
        }
        // Only a live attack phase is cancelled. Cancelling from LURK would open a phantom recovery
        // that later armed a cooldown no episode ever earned, and cancelling from RECOVER would
        // restart the very window that is already closing the episode.
        final Phase interrupted = poltergeist.poltergeistState().phase();
        if (interrupted != Phase.LURK && interrupted != Phase.RECOVER) {
            endEpisode(poltergeist);
        }
        // The escape is exempt from the episode path quota. Hazard escape is the top priority rung,
        // so an episode that had already spent its quota must not be able to strand a burning
        // disturbance in the fire that cancelled it.
        searchAndRoute(poltergeist, level, poltergeist.blockPosition(),
            PoltergeistRules.ESCAPE_SEARCH_HORIZONTAL, PoltergeistRules.ESCAPE_SEARCH_VERTICAL,
            ApparitionEpisodeRules.MAX_SAFE_CANDIDATES, Optional.empty(), true, ESCAPE_SPEED, false);
        return true;
    }

    // ---------------------------------------------------------------- damage reaction

    /**
     * The damage-reaction rung, invoked from the very call that accepted the damage. The preserved
     * PHASED blink still displaces the disturbance, and any struck attack phase is abandoned into
     * the recovery that lands the lifted target safely, so a cancelled episode can never leave a
     * delayed lift or throw behind.
     */
    public static void onAcceptedDamage(
        final PoltergeistEntity poltergeist,
        final ServerLevel level,
        final DamageSource source,
        final float amount
    ) {
        if (PoltergeistRules.damageReactionPreempts(poltergeist.poltergeistState().phase())) {
            endEpisode(poltergeist);
        }
        if (!PoltergeistRules.blinkOnDamage(amount) || source == null) {
            return;
        }
        poltergeist.randomTeleport(
            poltergeist.getX() + level.getRandom().nextIntBetweenInclusive(
                -PoltergeistRules.BLINK_HORIZONTAL, PoltergeistRules.BLINK_HORIZONTAL),
            poltergeist.getY() + level.getRandom().nextIntBetweenInclusive(
                -PoltergeistRules.BLINK_VERTICAL, PoltergeistRules.BLINK_VERTICAL),
            poltergeist.getZ() + level.getRandom().nextIntBetweenInclusive(
                -PoltergeistRules.BLINK_HORIZONTAL, PoltergeistRules.BLINK_HORIZONTAL), true, com.kadamitas.warlockery.util.BlockSupport.NO_ADDITIONAL_TELEPORT_AVOIDANCE);
    }

    // ---------------------------------------------------------------- idle

    private static void tickLurk(final PoltergeistEntity poltergeist, final ServerLevel level) {
        final TransientState scratch = poltergeist.poltergeistTransient();
        final PoltergeistState state = poltergeist.poltergeistState();
        if (PoltergeistRules.episodeStartAllowed(
                state.cadence().cooldownTicks(), state.episode().active())
            && scratch.discoveryCooldownTicks <= 0) {
            // The cadence is armed before the scan runs, so a scan that qualifies nothing costs the
            // same one attempt as a scan that did and can never retry every tick forever.
            scratch.discoveryCooldownTicks = PoltergeistRules.DISCOVERY_INTERVAL_TICKS;
            if (startEpisode(poltergeist, level)) {
                return;
            }
        }
        if (scratch.idleCooldownTicks <= 0 && poltergeist.getNavigation().isDone()) {
            scratch.idleCooldownTicks = PoltergeistRules.IDLE_INTERVAL_TICKS
                + Ticks.stableOffset(poltergeist.getUUID(), 40);
            searchAndRoute(poltergeist, level, poltergeist.blockPosition(),
                ApparitionEpisodeRules.WANDER_RADIUS_HORIZONTAL, ApparitionEpisodeRules.WANDER_RADIUS_VERTICAL,
                ApparitionEpisodeRules.MAX_WANDER_CANDIDATES, Optional.empty(), true, ROUTE_SPEED, false);
        }
    }

    /**
     * Opens exactly one disturbance episode. One loaded living attackable player is marked, and at
     * most one loaded loose item is chosen as the prop. A scan that qualifies no target records the
     * failure and opens nothing: the prop scan never runs without a target, so an empty room costs
     * one player query per discovery cadence and nothing else.
     */
    private static boolean startEpisode(
        final PoltergeistEntity poltergeist,
        final ServerLevel level
    ) {
        final Optional<UUID> target = selectTarget(poltergeist, level);
        if (target.isEmpty()) {
            return false;
        }
        final TransientState scratch = poltergeist.poltergeistTransient();
        scratch.targetId = target.orElseThrow();
        scratch.propId = selectProp(poltergeist, level).map(Entity::getUUID).orElse(null);
        poltergeist.setPoltergeistState(poltergeist.poltergeistState()
            .withEpisode(PoltergeistState.Episode.started())
            .withCadence(new EpisodeCadence(
                0, 0, poltergeist.poltergeistState().cadence().routeRetryTicks()
            ))
            .withPhase(Phase.RATTLE));
        return true;
    }

    /** Select the nearest eligible entity, breaking ties by the original unsigned UUID order. */
    private static boolean nearer(double distance, UUID id, double bestDistance, UUID best) {
        int comparison = Double.compare(distance, bestDistance);
        return best == null || comparison < 0 || (comparison == 0 && Candidates.unsignedUuidOrder().compare(id, best) < 0);
    }

    private static Optional<UUID> selectTarget(
        final PoltergeistEntity poltergeist,
        final ServerLevel level
    ) {
        UUID best = null;
        double bestDistance = Double.MAX_VALUE;
        for (final Player player : level.getEntitiesOfClass(
            Player.class, poltergeist.getBoundingBox().inflate(PoltergeistRules.TARGET_SEARCH_RANGE)
        )) {
            final double distanceSquared = poltergeist.distanceToSqr(player);
            if (!eligibleTarget(player, level, distanceSquared)) {
                continue;
            }
            final UUID id = player.getUUID();
            if (nearer(distanceSquared, id, bestDistance, best)) {
                best = id;
                bestDistance = distanceSquared;
            }
        }
        return Optional.ofNullable(best);
    }

    private static boolean eligibleTarget(
        final Player player,
        final ServerLevel level,
        final double distanceSquared
    ) {
        return player.isAlive()
            && !player.isSpectator()
            && !player.isCreative()
            && !player.isInvulnerable()
            && player.level() == level
            && distanceSquared <= PoltergeistRules.TARGET_SEARCH_RANGE_SQUARED;
    }

    /**
     * A player thrower takes precedence over unmarked loot (including death drops). Within
     * each tier, rank by distance and UUID as for the target. Pickup rules stay untouched.
     */
    private static Optional<ItemEntity> selectProp(
        final PoltergeistEntity poltergeist,
        final ServerLevel level
    ) {
        ItemEntity best = null;
        boolean bestPlayerDrop = false;
        double bestDistance = Double.MAX_VALUE;
        for (final ItemEntity item : level.getEntitiesOfClass(
            ItemEntity.class, poltergeist.getBoundingBox().inflate(PoltergeistRules.PROP_SEARCH_RANGE)
        )) {
            final double distanceSquared = poltergeist.distanceToSqr(item);
            if (!eligibleProp(item, level, distanceSquared)) {
                continue;
            }
            // ItemEntity.getOwner resolves the thrower, independently of the pickup target.
            final boolean playerDrop = item.getOwner() instanceof Player;
            if (bestPlayerDrop && !playerDrop) {
                continue;
            }
            if (playerDrop != bestPlayerDrop
                || nearer(distanceSquared, item.getUUID(), bestDistance, best == null ? null : best.getUUID())) {
                best = item;
                bestPlayerDrop = playerDrop;
                bestDistance = distanceSquared;
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * Keep a valid player drop. Recheck a lesser claim only at windup and release so a late
     * player drop can take priority without scanning every tick.
     */
    private static Optional<ItemEntity> prepareProp(final PoltergeistEntity poltergeist, final ServerLevel level) {
        final Optional<ItemEntity> drop = resolveProp(poltergeist, level)
            .filter(item -> item.getOwner() instanceof Player)
            .or(() -> selectProp(poltergeist, level));
        if (drop.isPresent()) {
            poltergeist.poltergeistTransient().propId = drop.orElseThrow().getUUID();
            poltergeist.clearProp();
        } else {
            poltergeist.selectOrbitProp();
        }
        return drop;
    }

    private static boolean eligibleProp(
        final ItemEntity item,
        final ServerLevel level,
        final double distanceSquared
    ) {
        return item.isAlive()
            && !item.getItem().isEmpty()
            && item.level() == level
            && distanceSquared <= PoltergeistRules.PROP_SEARCH_RANGE_SQUARED;
    }

    // ---------------------------------------------------------------- disturbance episode

    private static void tickRattle(final PoltergeistEntity poltergeist, final ServerLevel level) {
        if (endEpisodeIfRequired(poltergeist, level)) {
            return;
        }
        PoltergeistState state = poltergeist.poltergeistState();
        final LivingEntity target = resolveTarget(poltergeist, level).orElseThrow();
        poltergeist.getNavigation().stop();
        poltergeist.getLookControl().setLookAt(target, 30.0F, 30.0F);
        if (PoltergeistRules.rattlePulsesRemaining(state.episode().pulsesEmitted()) > 0
            && PoltergeistRules.pulseDue(
                state.episode().pulseRemainingTicks(), state.episode().pulsesEmitted())) {
            state = state.withEpisode(state.episode().withPulse(
                PoltergeistRules.RATTLE_PULSE_INTERVAL_TICKS, state.episode().pulsesEmitted() + 1
            ));
            level.playSound(null, poltergeist.getX(), poltergeist.getY(), poltergeist.getZ(),
                ModSounds.voice(CreatureKind.POLTERGEIST).ambient().get(), poltergeist.getSoundSource(), 0.6F, 1.17F);
            level.sendParticles(ParticleTypes.SOUL, poltergeist.getX(),
                poltergeist.getY() + 0.6D, poltergeist.getZ(),
                PoltergeistRules.MAX_RATTLE_PARTICLES, 0.3D, 0.4D, 0.3D, 0.005D);
        }
        poltergeist.setPoltergeistState(state);
        maybeRingBell(poltergeist, level);
        state = poltergeist.poltergeistState();
        if (state.episode().phaseRemainingTicks() <= 0) {
            poltergeist.setPoltergeistState(state
                .withEpisode(state.episode().withPhaseRemaining(PoltergeistRules.MARK_TICKS))
                .withPhase(Phase.MARK));
        }
    }

    private static void tickMark(final PoltergeistEntity poltergeist, final ServerLevel level) {
        if (endEpisodeIfRequired(poltergeist, level)) {
            return;
        }
        final PoltergeistState state = poltergeist.poltergeistState();
        final LivingEntity target = resolveTarget(poltergeist, level).orElseThrow();
        poltergeist.getLookControl().setLookAt(target, 30.0F, 30.0F);
        final double distanceSquared = poltergeist.distanceToSqr(target);
        // The mark band is strictly inside the lift reach, so holding the band is on its own the
        // proof that the lift is legal here; re-testing the reach would be a branch that can never
        // be false. The reach is re-tested in the lift window, where the target has had forty ticks
        // to walk away from it.
        if (PoltergeistRules.markBand(distanceSquared) == BandAction.HOLD) {
            poltergeist.getNavigation().stop();
            prepareProp(poltergeist, level);
            poltergeist.setPoltergeistState(state
                .withEpisode(state.episode().withPhaseRemaining(PoltergeistRules.LIFT_TICKS))
                .withPhase(Phase.LIFT));
            return;
        }
        if (state.episode().phaseRemainingTicks() <= 0) {
            // The approach window is finite. A disturbance that never reached its band recovers
            // instead of levitating a target it never actually closed on.
            endEpisode(poltergeist);
            return;
        }
        if (!poltergeist.getNavigation().isDone()) {
            return;
        }
        final Vec3 toTarget = target.position().subtract(poltergeist.position());
        final Vec3 direction = toTarget.lengthSqr() < 1.0E-4D
            ? new Vec3(1.0D, 0.0D, 0.0D)
            : toTarget.normalize();
        final double band =
            (PoltergeistRules.MARK_BAND_MIN + PoltergeistRules.MARK_BAND_MAX) / 2.0D;
        final Vec3 goal = target.position().subtract(direction.scale(band));
        searchAndRoute(poltergeist, level, BlockPos.containing(goal.x, goal.y + 1.0D, goal.z),
            2, 2, ApparitionEpisodeRules.MAX_SAFE_CANDIDATES, Optional.empty(), false, ROUTE_SPEED, true);
    }

    private static void tickLift(final PoltergeistEntity poltergeist, final ServerLevel level) {
        if (endEpisodeIfRequired(poltergeist, level)) {
            return;
        }
        PoltergeistState state = poltergeist.poltergeistState();
        final LivingEntity target = resolveTarget(poltergeist, level).orElseThrow();
        poltergeist.getNavigation().stop();
        poltergeist.getLookControl().setLookAt(target, 30.0F, 30.0F);
        if (state.episode().lifts() < PoltergeistRules.MAX_LIFTS
            && PoltergeistRules.liftAllowed(poltergeist.distanceToSqr(target))) {
            target.addEffect(new MobEffectInstance(
                MobEffects.LEVITATION,
                PoltergeistRules.LEVITATION_TICKS,
                PoltergeistRules.LEVITATION_AMPLIFIER
            ));
            state = state.withEpisode(state.episode().withLifts(state.episode().lifts() + 1));
            poltergeist.setPoltergeistState(state);
        }
        // A player can reclaim the drop at any point. Fall back to the orbit without a new scan.
        if (poltergeist.propIndex() < 0 && resolveProp(poltergeist, level).isEmpty()) {
            poltergeist.selectOrbitProp();
        }
        if (state.episode().phaseRemainingTicks() <= 0) {
            poltergeist.setPoltergeistState(state
                .withEpisode(state.episode().withPhaseRemaining(PoltergeistRules.THROW_TICKS))
                .withPhase(Phase.THROW));
        }
    }

    private static void tickThrow(final PoltergeistEntity poltergeist, final ServerLevel level) {
        if (endEpisodeIfRequired(poltergeist, level)) {
            return;
        }
        PoltergeistState state = poltergeist.poltergeistState();
        final LivingEntity target = resolveTarget(poltergeist, level).orElseThrow();
        poltergeist.getNavigation().stop();
        poltergeist.getLookControl().setLookAt(target, 30.0F, 30.0F);
        final boolean release = state.episode().velocityWrites() < PoltergeistRules.MAX_VELOCITY_WRITES;
        final Optional<ItemEntity> drop = release ? prepareProp(poltergeist, level) : resolveProp(poltergeist, level);
        if (release) {
            if (drop.isPresent()) {
                throwDrop(drop.orElseThrow(), target);
            } else if (!PoltergeistDebris.launch(level, poltergeist, target)) {
                endEpisode(poltergeist);
                return;
            }
            state = state.withEpisode(
                state.episode().withVelocityWrites(state.episode().velocityWrites() + 1)
            );
            poltergeist.setPoltergeistState(state);
            level.playSound(null, poltergeist.getX(), poltergeist.getY(), poltergeist.getZ(),
                SoundEvents.WIND_CHARGE_THROW, poltergeist.getSoundSource(), 0.6F, 0.8F);
        }
        if (drop.isPresent()) {
            final ItemEntity thrown = drop.orElseThrow();
            if (PoltergeistRules.throwHitAllowed(state.episode().hits(), thrown.distanceToSqr(target))
                && level.clip(new ClipContext(thrown.position(), target.getBoundingBox().getCenter(),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, thrown)).getType() == HitResult.Type.MISS) {
                hitTarget(poltergeist, level, thrown, target);
            }
        } else if (poltergeist.propIndex() < 0) {
            // A drop reclaimed after release already spent the throw.
            endEpisode(poltergeist);
            return;
        }
        if (poltergeist.poltergeistState().episode().phaseRemainingTicks() <= 0) {
            endEpisode(poltergeist);
        }
    }

    private static void throwDrop(final ItemEntity thrown, final LivingEntity target) {
        final Vec3 toTarget = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D)
            .subtract(thrown.position());
        final Vec3 direction = toTarget.lengthSqr() < 1.0E-4D
            ? new Vec3(1.0D, 0.0D, 0.0D)
            : toTarget.normalize();
        // Velocity only. The stack, its count, its age, its pickup delay, its owner and its
        // thrower are never written, so the prop stays exactly the item the player dropped.
        thrown.setDeltaMovement(direction
            .scale(PoltergeistRules.THROW_HORIZONTAL_SPEED)
            .add(0.0D, PoltergeistRules.THROW_VERTICAL_SPEED, 0.0D));
        thrown.syncVelocity = true;
    }

    static void hitTarget(
        final PoltergeistEntity poltergeist, final ServerLevel level, final Entity prop, final LivingEntity target
    ) {
        final PoltergeistState state = poltergeist.poltergeistState();
        if (state.phase() != Phase.THROW || state.episode().hits() >= PoltergeistRules.MAX_THROW_HITS
            || !target.getUUID().equals(poltergeist.poltergeistTransient().targetId)
            || target.isSpectator() || target.isInvulnerable() || target instanceof Player player && player.isCreative()) {
            return;
        }
        poltergeist.setPoltergeistState(state.withEpisode(state.episode().withHits(state.episode().hits() + 1)));
        target.hurtServer(level, poltergeist.damageSources().thrown(prop, poltergeist),
            PoltergeistRules.THROW_HIT_DAMAGE);
    }

    /**
     * The single episode exit. The lifted target receives one bounded Slow Falling recovery while it
     * is still valid, navigation stops, the transient target and prop claims are dropped and the
     * long cooldown is armed. Nothing else in the package arms that cooldown, so an episode that
     * skipped this branch would be observable as a Poltergeist that never rests.
     */
    private static void tickRecover(final PoltergeistEntity poltergeist, final ServerLevel level) {
        PoltergeistState state = poltergeist.poltergeistState();
        poltergeist.getNavigation().stop();
        if (state.episode().recoveries() < PoltergeistRules.MAX_RECOVERIES
            && state.episode().lifts() > 0) {
            resolveTarget(poltergeist, level).ifPresent(recovered -> recovered.addEffect(
                new MobEffectInstance(
                    MobEffects.SLOW_FALLING,
                    PoltergeistRules.SLOW_FALLING_TICKS,
                    PoltergeistRules.SLOW_FALLING_AMPLIFIER
                )
            ));
            state = state.withEpisode(
                state.episode().withRecoveries(state.episode().recoveries() + 1)
            );
            poltergeist.setPoltergeistState(state);
        }
        if (state.episode().phaseRemainingTicks() > 0) {
            return;
        }
        final TransientState scratch = poltergeist.poltergeistTransient();
        scratch.targetId = null;
        scratch.propId = null;
        poltergeist.setPoltergeistState(state.finishEpisode());
    }

    /**
     * Exact end policy for the four attack phases. It is deliberately never consulted from the
     * recovery, because the recovery is what every end transitions into: consulting it there would
     * re-enter the recovery forever and the cooldown would never be armed.
     */
    private static boolean endEpisodeIfRequired(
        final PoltergeistEntity poltergeist,
        final ServerLevel level
    ) {
        final PoltergeistState state = poltergeist.poltergeistState();
        final Optional<ServerPlayer> marked = resolveMarkedPlayer(poltergeist, level);
        final EpisodeEnd end = PoltergeistRules.episodeEnd(new PoltergeistRules.TargetObservation(
            poltergeist.poltergeistTransient().markedTarget().isPresent(),
            // A player who is still connected but walked into another dimension is genuinely
            // observable, so the dimension release is a reachable branch rather than a synonym for
            // a lost target: only the level-wide lookup would have collapsed the two.
            marked.map(player -> player.level() == level).orElse(true),
            marked.filter(ServerPlayer::isAlive)
                .filter(player -> player.level() == level)
                .isPresent(),
            state.episode().remainingTicks(),
            state.cadence().routeFailures(),
            state.episode().pathRequests()
        ));
        if (end == EpisodeEnd.NONE) {
            return false;
        }
        endEpisode(poltergeist);
        return true;
    }

    private static void endEpisode(final PoltergeistEntity poltergeist) {
        poltergeist.getNavigation().stop();
        final PoltergeistDebris debris = poltergeist.poltergeistTransient().debris;
        if (debris != null && !debris.isRemoved()) {
            debris.discard();
        }
        poltergeist.setPoltergeistState(poltergeist.poltergeistState().enterRecovery());
    }

    /** The marked player wherever it currently is, including another dimension. */
    private static Optional<ServerPlayer> resolveMarkedPlayer(
        final PoltergeistEntity poltergeist,
        final ServerLevel level
    ) {
        return poltergeist.poltergeistTransient().markedTarget()
            .map(id -> level.getServer().getPlayerList().getPlayer(id));
    }

    private static Optional<LivingEntity> resolveTarget(
        final PoltergeistEntity poltergeist,
        final ServerLevel level
    ) {
        return resolveMarkedPlayer(poltergeist, level)
            .filter(ServerPlayer::isAlive)
            .filter(candidate -> candidate.level() == level)
            .map(LivingEntity.class::cast);
    }

    private static Optional<ItemEntity> resolveProp(
        final PoltergeistEntity poltergeist,
        final ServerLevel level
    ) {
        return poltergeist.poltergeistTransient().markedProp()
            .map(level::getEntity)
            .filter(ItemEntity.class::isInstance)
            .map(ItemEntity.class::cast)
            .filter(Entity::isAlive)
            .filter(candidate -> !candidate.getItem().isEmpty())
            .filter(candidate -> poltergeist.poltergeistState().episode().velocityWrites() > 0
                || poltergeist.distanceToSqr(candidate) <= PoltergeistRules.PROP_SEARCH_RANGE_SQUARED);
    }

    // ---------------------------------------------------------------- bell rattling

    /**
     * At most one already-loaded nearby bell rings once per episode. The bell's block state is never
     * written: the preserved {@link BellBlock#attemptToRing} call only starts the block entity's own
     * ringing animation, exactly as the generic ambient routine that used to own this did.
     */
    private static void maybeRingBell(
        final PoltergeistEntity poltergeist,
        final ServerLevel level
    ) {
        final PoltergeistState state = poltergeist.poltergeistState();
        if (state.episode().bellRings() >= PoltergeistRules.MAX_BELL_RINGS
            || poltergeist.poltergeistTransient().bellScanCooldownTicks > 0) {
            return;
        }
        // Armed before the scan: a scan that finds no bell costs one attempt per cadence instead of
        // one attempt per tick for the whole rattle window.
        poltergeist.poltergeistTransient().bellScanCooldownTicks =
            PoltergeistRules.BELL_SCAN_INTERVAL_TICKS;
        final Optional<BlockPos> bell = scanForBell(poltergeist, level);
        if (bell.isEmpty()) {
            return;
        }
        final BlockPos position = bell.orElseThrow();
        final double distanceSquared = poltergeist.distanceToSqr(Vec3.atCenterOf(position));
        if (!PoltergeistRules.bellRingAllowed(state.episode().bellRings(), distanceSquared)) {
            return;
        }
        final BlockState blockState = level.getBlockState(position);
        if (!(blockState.getBlock() instanceof BellBlock ringable)) {
            return;
        }
        ringable.attemptToRing(poltergeist, level, position, Direction.UP);
        level.sendParticles(ParticleTypes.SOUL, position.getX() + 0.5D, position.getY() + 1.0D,
            position.getZ() + 0.5D, PoltergeistRules.MAX_RATTLE_PARTICLES, 0.35D, 0.35D, 0.35D, 0.01D);
        poltergeist.setPoltergeistState(state.withEpisode(
            state.episode().withBellRings(state.episode().bellRings() + 1)
        ));
    }

    /**
     * One charged bell scan. The whole envelope must already be loaded before a single read happens,
     * the read count can never exceed {@link PoltergeistRules#MAX_BELL_READS}, and the fixed near
     * anchor plus rotating far page make the complete envelope reachable across successive scans
     * rather than burning the whole budget on the innermost ring.
     */
    private static Optional<BlockPos> scanForBell(
        final PoltergeistEntity poltergeist,
        final ServerLevel level
    ) {
        final BlockPos origin = poltergeist.blockPosition();
        if (!SpectralEntity.envelopeLoaded(level, origin, PoltergeistRules.BELL_SEARCH_HORIZONTAL,
            PoltergeistRules.BELL_SEARCH_VERTICAL)) {
            return Optional.empty();
        }
        final ScanEnvelope envelope = ScanEnvelope.of(
            PoltergeistRules.BELL_SEARCH_HORIZONTAL, PoltergeistRules.BELL_SEARCH_VERTICAL
        );
        final TransientState scratch = poltergeist.poltergeistTransient();
        if (scratch.bellScanCursor == UNSEEDED_CURSOR) {
            scratch.bellScanCursor = Ticks.stableOffset(
                poltergeist.getUUID(), envelope.tailSize(PoltergeistRules.MAX_BELL_READS));
        }
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        final BlockPos.MutableBlockPos candidate = new BlockPos.MutableBlockPos();
        for (final BlockPos offset : envelope.window(PoltergeistRules.MAX_BELL_READS, scratch.bellScanCursor)) {
            candidate.setWithOffset(origin, offset);
            if (!level.getWorldBorder().isWithinBounds(candidate)) {
                continue;
            }
            // Charged before the filter: a candidate that turns out not to be a bell spent this
            // read too, so the ceiling binds the real cost instead of only the accepted minority.
            if (!(level.getBlockState(candidate).getBlock() instanceof BellBlock)) {
                continue;
            }
            final double distanceSquared = poltergeist.distanceToSqr(Vec3.atCenterOf(candidate));
            if (best == null || distanceSquared < bestDistance
                || (distanceSquared == bestDistance && candidate.asLong() < best.asLong())) {
                best = candidate.immutable();
                bestDistance = distanceSquared;
            }
        }
        scratch.bellScanCursor = envelope.advanceCursor(
            PoltergeistRules.MAX_BELL_READS, scratch.bellScanCursor
        );
        return Optional.ofNullable(best);
    }

    // ---------------------------------------------------------------- movement

    private static boolean searchAndRoute(
        final PoltergeistEntity poltergeist,
        final ServerLevel level,
        final BlockPos center,
        final int horizontalRadius,
        final int verticalRadius,
        final int candidateBudget,
        final Optional<Vec3> awayFrom,
        final boolean avoidHazards,
        final double speed,
        final boolean chargeEpisodeQuota
    ) {
        PoltergeistState state = poltergeist.poltergeistState();
        if (!PoltergeistRules.pathRequestAllowed(
            poltergeist.poltergeistTransient().pathCooldownTicks,
            state.cadence().routeRetryTicks(),
            chargeEpisodeQuota && state.episode().active() ? state.episode().pathRequests() : 0
        )) {
            return false;
        }
        final Optional<BlockPos> destination = ApparitionEpisodeRuntime.findSafeDestination(
            poltergeist, level, center, horizontalRadius, verticalRadius, candidateBudget,
            awayFrom, avoidHazards
        );
        final var cadence = state.cadence();
        poltergeist.poltergeistTransient().pathCooldownTicks = ApparitionEpisodeRules.PATH_INTERVAL_TICKS;
        final var route = ApparitionEpisodeRuntime.attemptRoute(
            poltergeist, destination, speed, cadence.routeFailures());
        state = state.withCadence(cadence.afterRoute(route));
        if (destination.isPresent() && chargeEpisodeQuota && state.episode().active()) {
            state = state.withEpisode(state.episode().withPathRequests(state.episode().pathRequests() + 1));
        }
        poltergeist.setPoltergeistState(state);
        return route.routeFailures() == 0;
    }
}
