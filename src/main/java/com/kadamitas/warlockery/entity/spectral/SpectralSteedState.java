package com.kadamitas.warlockery.entity.spectral;

import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.behavior.Cadence;
import com.kadamitas.warlockery.entity.behavior.PhaseTimer;
import com.kadamitas.warlockery.entity.behavior.RouteRequest;
import com.kadamitas.warlockery.entity.behavior.Ticks;
import com.kadamitas.warlockery.entity.spectral.SpectralSteedRules.Gait;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;

/**
 * The durable state one spectral steed owns.
 *
 * <p>Every schedule here is a loaded countdown, never an absolute deadline, because a mount spends
 * long stretches unloaded in a chunk nobody is standing in and must not come back with a schedule
 * that elapsed while it was gone.</p>
 *
 * <p>The canonical constructor reconciles exactly one thing, and it is the identity shape: a rest
 * position and its dimension are one fact, so losing either drops both and the cooldown that
 * belongs to a site nobody holds. It deliberately does not reconcile any timer against its
 * dependents. A balk whose timer reaches zero becomes an expired timer and stays there
 * until the tick branch that owns ending a balk calls {@code endExpired}, because that branch is
 * what re-arms the gait ceiling.</p>
 */
public record SpectralSteedState(
    int schemaVersion,
    int bond,
    int fatigue,
    Gait gait,
    int gaitHold,
    PhaseTimer<Phase> phase,
    Optional<BlockPos> rest,
    Optional<String> restDimension,
    RouteRequest restRequest,
    int restCursor,
    Cadence hazardScan,
    int fearCooldown,
    int restCooldown,
    int episode,
    int bondThisEpisode,
    long warningTelegraphs
) {
    public static final int SCHEMA_VERSION = 1;
    private static final int MAX_COOLDOWN_TICKS = 20_000;

    /** The phases a steed runs. Each has exactly one tick branch that ends it. */
    public enum Phase {
        /** A startle: the steed is held and accepts no steering until it passes. */
        BALK,
        /** Standing down at a rest site; completing it is the second and last way to earn bond. */
        RESTING
    }

    public SpectralSteedState {
        gait = Objects.requireNonNull(gait, "gait");
        phase = Objects.requireNonNull(phase, "phase");
        rest = Objects.requireNonNull(rest, "rest").map(BlockPos::immutable);
        restDimension = Objects.requireNonNull(restDimension, "restDimension");
        restRequest = Objects.requireNonNull(restRequest, "restRequest");
        hazardScan = Objects.requireNonNull(hazardScan, "hazardScan");
        bond = Math.clamp(bond, 0, SpectralSteedRules.MAX_BOND);
        fatigue = Math.clamp(fatigue, 0, SpectralSteedRules.MAX_FATIGUE);
        gaitHold = Ticks.clampRemaining(gaitHold, SpectralSteedRules.GAIT_HOLD_TICKS);
        fearCooldown = Ticks.clampRemaining(fearCooldown, MAX_COOLDOWN_TICKS);
        restCooldown = Ticks.clampRemaining(restCooldown, MAX_COOLDOWN_TICKS);
        episode = Math.max(0, episode);
        restCursor = Math.max(0, restCursor);
        bondThisEpisode = Math.clamp(bondThisEpisode, 0, SpectralSteedRules.MAX_BOND_PER_EPISODE);
        // The one reconciliation, and it is an identity: a site without its dimension is not a
        // site, and a cooldown that belongs to a site nobody holds is not a cooldown.
        if (rest.isEmpty() || restDimension.isEmpty()) {
            rest = Optional.empty();
            restDimension = Optional.empty();
        }
    }

    public static SpectralSteedState empty() {
        return new SpectralSteedState(
            SCHEMA_VERSION, 0, 0, Gait.HALT, 0, PhaseTimer.none(),
            Optional.empty(), Optional.empty(),
            RouteRequest.every(SpectralSteedRules.REST_SEARCH_INTERVAL_TICKS),
            0,
            Cadence.every(SpectralSteedRules.HAZARD_SCAN_INTERVAL_TICKS),
            0, 0, 0, 0, 0L
        );
    }

    public boolean balking() {
        return phase.activePhase().filter(Phase.BALK::equals).isPresent();
    }

    public boolean resting() {
        return phase.activePhase().filter(Phase.RESTING::equals).isPresent();
    }

    /** One loaded tick of every countdown this state owns. Nothing here ends anything. */
    public SpectralSteedState step() {
        return with(bond, fatigue, gait, Ticks.decrementLoaded(gaitHold), phase.step(),
            rest, restDimension, restRequest.step(), restCursor, hazardScan.step(),
            Ticks.decrementLoaded(fearCooldown), Ticks.decrementLoaded(restCooldown),
            episode, bondThisEpisode, warningTelegraphs);
    }

    public SpectralSteedState withBond(final int updated) {
        return with(updated, fatigue, gait, gaitHold, phase, rest, restDimension, restRequest, restCursor,
            hazardScan, fearCooldown, restCooldown, episode, bondThisEpisode, warningTelegraphs);
    }

    public SpectralSteedState withFatigue(final int updated) {
        return with(bond, updated, gait, gaitHold, phase, rest, restDimension, restRequest, restCursor,
            hazardScan, fearCooldown, restCooldown, episode, bondThisEpisode, warningTelegraphs);
    }

    /** Changing gait starts a new hold window. */
    public SpectralSteedState withGait(final Gait updated) {
        if (updated == gait) {
            return this;
        }
        return with(bond, fatigue, updated, SpectralSteedRules.GAIT_HOLD_TICKS, phase, rest,
            restDimension, restRequest, restCursor, hazardScan, fearCooldown, restCooldown, episode,
            bondThisEpisode, warningTelegraphs);
    }

    /**
     * Earns one point of bond. Ride-earned bond charges the per-episode accumulator; rest-earned
     * bond does not, because the rest cooldown already limits it and only a ride resets the
     * accumulator.
     */
    public SpectralSteedState withBondGain(final int amount, final boolean chargesEpisode) {
        if (amount <= 0) {
            return this;
        }
        return with(bond + amount, fatigue, gait, gaitHold, phase, rest, restDimension,
            restRequest, restCursor, hazardScan, fearCooldown, restCooldown, episode,
            chargesEpisode ? bondThisEpisode + amount : bondThisEpisode, warningTelegraphs);
    }

    public SpectralSteedState startingBalk(final int ticks) {
        return with(bond, fatigue, gait, gaitHold, PhaseTimer.start(Phase.BALK, ticks), rest,
            restDimension, restRequest, restCursor, hazardScan, fearCooldown, restCooldown, episode,
            bondThisEpisode, warningTelegraphs);
    }

    public SpectralSteedState startingRest(final int ticks) {
        return with(bond, fatigue, gait, gaitHold, PhaseTimer.start(Phase.RESTING, ticks), rest,
            restDimension, restRequest, restCursor, hazardScan, fearCooldown, restCooldown, episode,
            bondThisEpisode, warningTelegraphs);
    }

    public SpectralSteedState withPhase(final PhaseTimer<Phase> updated) {
        return with(bond, fatigue, gait, gaitHold, updated, rest, restDimension, restRequest, restCursor,
            hazardScan, fearCooldown, restCooldown, episode, bondThisEpisode, warningTelegraphs);
    }

    /** Records that a rest ran to its end, arming the cooldown the ending implies. */
    public SpectralSteedState withRestCompleted() {
        return with(bond, fatigue, gait, gaitHold, PhaseTimer.none(), rest, restDimension,
            restRequest, restCursor, hazardScan, fearCooldown, SpectralSteedRules.REST_COOLDOWN_TICKS,
            episode, bondThisEpisode, warningTelegraphs);
    }

    public SpectralSteedState withRest(
        final Optional<BlockPos> position,
        final Optional<String> dimension
    ) {
        return with(bond, fatigue, gait, gaitHold, phase, position, dimension, restRequest, restCursor,
            hazardScan, fearCooldown, restCooldown, episode, bondThisEpisode, warningTelegraphs);
    }

    public SpectralSteedState withRestRequest(final RouteRequest updated) {
        return with(bond, fatigue, gait, gaitHold, phase, rest, restDimension, updated, restCursor,
            hazardScan, fearCooldown, restCooldown, episode, bondThisEpisode, warningTelegraphs);
    }

    public SpectralSteedState withRestCursor(final int nextCursor) {
        return with(bond, fatigue, gait, gaitHold, phase, rest, restDimension, restRequest,
            nextCursor, hazardScan, fearCooldown, restCooldown, episode, bondThisEpisode, warningTelegraphs);
    }

    public SpectralSteedState withRestNavigationStarted() {
        return with(bond, fatigue, gait, gaitHold, phase, rest, restDimension,
            restRequest.succeeded(), restCursor, hazardScan, fearCooldown, restCooldown, episode,
            bondThisEpisode, warningTelegraphs);
    }

    public SpectralSteedState withHazardScan(final Cadence updated) {
        return with(bond, fatigue, gait, gaitHold, phase, rest, restDimension, restRequest, restCursor,
            updated, fearCooldown, restCooldown, episode, bondThisEpisode, warningTelegraphs);
    }

    public SpectralSteedState withWarningIssued() {
        return with(bond, fatigue, gait, gaitHold, phase, rest, restDimension, restRequest, restCursor,
            hazardScan, SpectralSteedRules.FEAR_COOLDOWN_TICKS,
            restCooldown, episode, bondThisEpisode, warningTelegraphs + 1);
    }

    /**
     * Begins a ride.
     *
     * <p>Per-episode accumulators reset here and the transient band and phase are dropped, but the
     * rest request keeps its consecutive failures and any open backoff window. A steed that has just
     * failed three rest searches in unusable terrain must not get a fresh allowance simply because
     * somebody climbed on and off again.</p>
     */
    public SpectralSteedState episodeStart() {
        return with(bond, fatigue, Gait.HALT, 0, PhaseTimer.none(), rest, restDimension,
            restRequest, restCursor, hazardScan, fearCooldown, restCooldown, episode + 1, 0, warningTelegraphs);
    }

    /** Ends a ride, leaving the steed halted and un-phased but keeping every durable fact. */
    public SpectralSteedState episodeEnd() {
        return with(bond, fatigue, Gait.HALT, 0, PhaseTimer.none(), rest, restDimension,
            restRequest, restCursor, hazardScan, fearCooldown, restCooldown, episode, 0, warningTelegraphs);
    }

    public CompoundTag write(final CreatureKind kind) {
        final CompoundTag tag = new CompoundTag();
        tag.putInt("Version", SCHEMA_VERSION);
        tag.putString("Kind", kind.name().toLowerCase(Locale.ROOT));
        tag.putInt("Bond", bond);
        tag.putInt("Fatigue", fatigue);
        tag.putString("Gait", gait.name().toLowerCase(Locale.ROOT));
        tag.putInt("GaitHold", gaitHold);
        tag.putInt("FearCooldown", fearCooldown);
        tag.putInt("RestCooldown", restCooldown);
        tag.putInt("Episode", episode);
        tag.putInt("RestFailures", restRequest.consecutiveFailures());
        tag.putInt("RestBackoff", restRequest.backoffRemaining());
        tag.putInt("RestCursor", restCursor);
        rest.ifPresent(position -> tag.putLong("Rest", position.asLong()));
        restDimension.ifPresent(dimension -> tag.putString("RestDimension", dimension));
        return tag;
    }

    /**
     * Reads durable facts and starts every transient one over.
     *
     * <p>A stored kind that is not this steed's kind keeps only bond and fatigue, which are mount
     * maturity rather than species, and drops every kind-shaped fact: the site a Nightmare chose and
     * the cooldown of a warning a Pale Steed cannot issue are not inheritable. Identity itself is
     * never converted; the kind comes from the registered type and this only decides what of the
     * stored data may be believed.</p>
     *
     * <p>Band, hold window, phase, per-episode bond credit and the hazard cadence are all dropped:
     * a steed must not come back mid-canter, mid-balk or mid-rest, and no bond, fatigue or warning
     * may be credited for time that merely elapsed. The rest site, its cooldown and the rest
     * request's failure run and backoff window do survive, because they describe the world rather
     * than the moment.</p>
     */
    public static SpectralSteedState read(final CompoundTag tag, final CreatureKind kind) {
        if (!SpectralSteedRules.isSteed(kind)) {
            throw new IllegalArgumentException("not a spectral steed: " + kind);
        }
        if (tag.getIntOr("Version", 0) != SCHEMA_VERSION) {
            return empty();
        }
        final boolean sameKind =
            kind.name().equalsIgnoreCase(tag.getStringOr("Kind", kind.name()));
        final Optional<BlockPos> rest = tag.getLongOr("Rest", Long.MIN_VALUE) == Long.MIN_VALUE
            ? Optional.empty()
            : Optional.of(BlockPos.of(tag.getLongOr("Rest", 0L)));
        final String storedDimension = tag.getStringOr("RestDimension", "");
        final Optional<String> restDimension =
            storedDimension.isEmpty() || Identifier.tryParse(storedDimension) == null
                ? Optional.empty()
                : Optional.of(storedDimension);
        final int backoff = Ticks.clampRemaining(tag.getIntOr("RestBackoff", 0), MAX_COOLDOWN_TICKS);
        final RouteRequest restRequest = new RouteRequest(
            Cadence.every(SpectralSteedRules.REST_SEARCH_INTERVAL_TICKS),
            Math.max(0, tag.getIntOr("RestFailures", 0)),
            backoff
        );
        return new SpectralSteedState(
            SCHEMA_VERSION,
            tag.getIntOr("Bond", 0),
            tag.getIntOr("Fatigue", 0),
            Gait.HALT,
            0,
            PhaseTimer.none(),
            sameKind ? rest : Optional.empty(),
            sameKind ? restDimension : Optional.empty(),
            sameKind
                ? restRequest
                : RouteRequest.every(SpectralSteedRules.REST_SEARCH_INTERVAL_TICKS),
            sameKind ? Math.max(0, tag.getIntOr("RestCursor", 0)) : 0,
            Cadence.every(SpectralSteedRules.HAZARD_SCAN_INTERVAL_TICKS),
            0,
            sameKind ? tag.getIntOr("RestCooldown", 0) : 0,
            Math.max(0, tag.getIntOr("Episode", 0)),
            0,
            0L
        );
    }

    private SpectralSteedState with(
        final int newBond,
        final int newFatigue,
        final Gait newGait,
        final int newGaitHold,
        final PhaseTimer<Phase> newPhase,
        final Optional<BlockPos> newRest,
        final Optional<String> newRestDimension,
        final RouteRequest newRestRequest,
        final int newRestCursor,
        final Cadence newHazardScan,
        final int newFearCooldown,
        final int newRestCooldown,
        final int newEpisode,
        final int newBondThisEpisode,
        final long newWarningTelegraphs
    ) {
        return new SpectralSteedState(SCHEMA_VERSION, newBond, newFatigue, newGait, newGaitHold,
            newPhase, newRest, newRestDimension, newRestRequest, newRestCursor, newHazardScan,
            newFearCooldown,
            newRestCooldown, newEpisode, newBondThisEpisode, newWarningTelegraphs);
    }
}
