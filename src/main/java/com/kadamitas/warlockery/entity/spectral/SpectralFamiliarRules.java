package com.kadamitas.warlockery.entity.spectral;

import com.kadamitas.warlockery.entity.behavior.ScanEnvelope;
import com.kadamitas.warlockery.entity.familiar.AnimalFamiliarRules;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Rules for a spectral familiar's ore survey. It uses the shared familiar search and movement
 * limits, then signals one guide point and returns to its owner.
 */
public final class SpectralFamiliarRules {

    private SpectralFamiliarRules() {
    }

    /** Bumped only when a durable key's meaning changes. A mismatch discards rather than migrates. */
    public static final int STATE_SCHEMA_VERSION = 1;

    // ---- the bounded survey ----

    /** Horizontal half-extent of the survey box. */
    public static final int SURVEY_RADIUS_HORIZONTAL = 5;

    /** Vertical half-extent of the survey box. */
    public static final int SURVEY_RADIUS_VERTICAL = 3;

    /**
     * Block reads one survey may spend. Charged before a position is looked at, never after, so a
     * survey that qualifies nothing costs exactly this and not zero.
     */
    public static final int SURVEY_READ_CAP = 64;

    /** The approved exact cap: at most twelve loaded positions become candidates in one survey. */
    public static final int SURVEY_CANDIDATE_CAP = 12;

    /** Ticks between surveys, armed whether or not the survey qualified anything. */
    public static final int SURVEY_INTERVAL_TICKS = 200;

    /**
     * The centre-out survey box, built once. 11 x 11 x 7 = 847 offsets against a 64-read cap, which
     * is the case {@link ScanEnvelope} exists for: the near anchor is always read, the rotating page
     * covers the tail, and twenty-six successive surveys cover the whole envelope.
     */
    public static final ScanEnvelope SURVEY_ENVELOPE =
        ScanEnvelope.of(SURVEY_RADIUS_HORIZONTAL, SURVEY_RADIUS_VERTICAL);

    // ---- the one guide episode ----

    /** Ticks the approach leg may run before it is abandoned as failed. */
    public static final int APPROACH_DEADLINE_TICKS = 200;

    /** Ticks the single signal occupies. One signal per episode, and this is its whole life. */
    public static final int SIGNAL_TICKS = 20;

    /** Ticks the return leg may run before the familiar gives up and ends the episode anyway. */
    public static final int RETURN_DEADLINE_TICKS = 200;

    /** Squared distance at which the approach leg counts as arrived. */
    public static final double ARRIVAL_DISTANCE_SQUARED = 4.0;

    /** Ticks after an episode ends before another survey may open one. */
    public static final int GUIDE_COOLDOWN_TICKS = 600;

    // ---- tether and drift ----

    /**
     * Squared tether radius. Distinct from all three animal familiars on purpose: the Cat holds 144,
     * the Toad 64 and the Owl 576. A spectral guide ranges further than a household cat and less
     * than a hunting owl.
     */
    public static final double TETHER_RADIUS_SQUARED = 256.0;

    /**
     * Squared distance the return leg must reach before the familiar is back inside the band. Start
     * and stop are different numbers on purpose: one threshold makes a familiar sitting exactly on
     * the boundary flip its decision every tick.
     */
    public static final double TETHER_RELEASE_DISTANCE_SQUARED = 64.0;

    /** Hover offset above the owner's feet, in blocks. This body has no gravity and no footing. */
    public static final double HOVER_HEIGHT = 1.75;

    /** Drift speed handed to the move control. */
    public static final double DRIFT_SPEED = 1.0;

    /** The one signal's visible duration in ticks. Frozen: the 1.4 guidance used the same value. */
    public static final int SIGNAL_GLOW_TICKS = 80;

    /** What the familiar can decide to do. Fourteen fewer rungs than an animal familiar has. */
    public enum Action {
        /** Nothing at all. The rung an unbound familiar sits on: no movement, no target, no aura. */
        IDLE,
        /** Hold station near the owner. This body hovers; it never rests, roosts or curls up. */
        HOVER,
        /** The one bounded intercept of a legal direct attacker of the owner or of itself. */
        DEFEND_OWNER,
        /** Close the distance to a loaded owner that is outside the tether band. */
        TETHER_RETURN,
        /** Run one bounded survey of the loaded blocks for the sampled ore. */
        SURVEY,
        /** Drift toward the single remembered guide point. */
        APPROACH_GUIDE,
        /** Emit the single signal for this episode. */
        SIGNAL_FIND,
        /** The episode's return leg, back to the owner's tether band. */
        RETURN_TO_OWNER
    }

    /** The episode phase. {@code DORMANT} is the only one without a frozen guide identity. */
    public enum Phase {
        /** No episode in flight. */
        DORMANT,
        /** Drifting to the remembered guide point, under {@link #APPROACH_DEADLINE_TICKS}. */
        APPROACH,
        /** The single signal is in flight, under {@link #SIGNAL_TICKS}. */
        SIGNAL,
        /** Heading back inside the owner's tether band, under {@link #RETURN_DEADLINE_TICKS}. */
        RETURN
    }

    /** Defence interrupts the current episode. A loaded owner is required to begin a survey. */
    static Action decide(
        final SpectralFamiliarState state, final boolean defending, final boolean ownerLoaded,
        final double ownerDistanceSquared, final boolean sampleHeld, final long now
    ) {
        if (defending) {
            return Action.DEFEND_OWNER;
        }
        return switch (state.phase()) {
            case APPROACH -> Action.APPROACH_GUIDE;
            case SIGNAL -> Action.SIGNAL_FIND;
            case RETURN -> Action.RETURN_TO_OWNER;
            case DORMANT -> {
                if (!ownerLoaded) {
                    yield Action.IDLE;
                }
                if (beyondTether(ownerLoaded, ownerDistanceSquared)) {
                    yield Action.TETHER_RETURN;
                }
                yield sampleHeld && state.guideReady(now) && !state.surveyBackedOff(now) && state.surveyDue(now)
                    ? Action.SURVEY : Action.HOVER;
            }
        };
    }

    // ---- shared rules, taken by call rather than by copy ----

    /** Spectral familiars have a fixed tether radius independent of the animal profiles in ArcaneCreature.CreatureKind. */
    public static boolean beyondTether(final boolean ownerLoaded, final double ownerDistanceSquared) {
        return ownerLoaded
            && Double.isFinite(ownerDistanceSquared)
            && ownerDistanceSquared > TETHER_RADIUS_SQUARED;
    }

    /** Whether the return leg has got the familiar back inside the band. Hysteresis, not a flip. */
    public static boolean insideTetherBand(
        final boolean ownerLoaded,
        final double ownerDistanceSquared
    ) {
        return ownerLoaded && ownerDistanceSquared <= TETHER_RELEASE_DISTANCE_SQUARED;
    }

    /**
     * One survey candidate, named for what this family means by it.
     *
     * <p>The carrier is {@link AnimalFamiliarRules.HomeCandidate}, whose three predicates are the
     * bounded traversal's three filters and are not home specific. The mapping is stated here once,
     * so no call site has to remember it:</p>
     *
     * <ul>
     *   <li>{@code supported} is <em>this block is the sampled block</em></li>
     *   <li>{@code clear} is <em>this block is in the frozen spectral-ore habitat tag</em></li>
     *   <li>{@code speciesQualified} is <em>a safe, visible guide point exists beside it</em></li>
     * </ul>
     *
     * <p>Stated plainly rather than left to be discovered: this family's survey establishes the
     * first of the three <em>before</em> a candidate is built, because the candidate cap must bound
     * the description work rather than the traversal, so from this family {@code supported} always
     * arrives true. The other two still decide, and both reject real candidates here: a sampled
     * block outside the frozen habitat tag and a sampled block with no safe hover point above it are
     * both read, charged, inspected and refused.</p>
     */
    public static AnimalFamiliarRules.HomeCandidate guideCandidate(
        final long packedPosition,
        final double distanceSquared,
        final boolean matchesSample,
        final boolean taggedSpectralOre,
        final boolean guidePointReachable
    ) {
        return new AnimalFamiliarRules.HomeCandidate(
            packedPosition, distanceSquared, matchesSample, taggedSpectralOre, guidePointReachable);
    }

    /**
     * The bounded traversal, at this family's cap. Every candidate is charged the moment it is
     * reached and before any of the three filters can reject it, and the cap bounds inspected
     * candidates rather than qualifying ones.
     */
    public static Optional<Long> selectGuideBlock(
        final List<AnimalFamiliarRules.HomeCandidate> candidates
    ) {
        return AnimalFamiliarRules.selectHome(candidates, SURVEY_CANDIDATE_CAP);
    }

    /**
     * Whether a candidate attacker may become this familiar's one defensive target. Delegated whole
     * to {@link AnimalFamiliarRules#mayDefendAgainst}; the legality list is the frozen one and this
     * family adds nothing to it and removes nothing from it.
     */
    public static boolean mayDefendAgainst(
        final Optional<UUID> owner,
        final UUID candidateId,
        final Optional<UUID> candidateOwner,
        final boolean candidateAlive,
        final boolean candidateIsSelf,
        final boolean candidateInvulnerablePlayer,
        final boolean attributedDirectAttack
    ) {
        return AnimalFamiliarRules.mayDefendAgainst(owner, candidateId, candidateOwner,
            candidateAlive, candidateIsSelf, candidateInvulnerablePlayer, attributedDirectAttack);
    }

    /** The frozen 1.4 emergency recall, unchanged distance and no new cadence. */
    public static boolean recallRequired(
        final boolean ownerLoaded,
        final double ownerDistanceSquared
    ) {
        return AnimalFamiliarRules.recallRequired(ownerLoaded, ownerDistanceSquared);
    }

    /**
     * Whether a running episode has stopped being this familiar's episode.
     *
     * <p>Four ways, and all four are identity rather than timing: the owner stopped being resolvable,
     * the owner passed the emergency recall distance, the sample was removed, or the sample was
     * replaced with a different one while the episode was in flight. The fourth is why the episode
     * freezes the sample identity it opened with instead of re-reading it every tick.</p>
     */
    public static boolean episodeInvalidated(
        final boolean ownerLoaded,
        final double ownerDistanceSquared,
        final Optional<String> episodeSample,
        final Optional<String> currentSample
    ) {
        Objects.requireNonNull(episodeSample, "episodeSample");
        Objects.requireNonNull(currentSample, "currentSample");
        return !ownerLoaded
            || recallRequired(true, ownerDistanceSquared)
            || currentSample.isEmpty()
            || !episodeSample.equals(currentSample);
    }

    /**
     * Whether a drift request may be issued now.
     *
     * <p>{@link AnimalFamiliarRules#mayRoute} takes a second window for route-failure backoff. This
     * chassis has no such window and the zero is explicit rather than accidental: it is steered
     * through the move control, which returns nothing and cannot refuse, so there is no per-request
     * failure to count. The failure this family really has is an episode that never reaches its
     * guide point, and that is recorded against the survey's own consecutive-failure count by
     * {@code SpectralFamiliarRuntime.endEpisode}, where three in a row earn the one real backoff.</p>
     */
    public static boolean mayDrift(final long now, final long nextDriftAt) {
        return AnimalFamiliarRules.mayRoute(now, nextDriftAt, 0L);
    }

    /** Ticks between drift requests. Shared with the animal familiars; twenty is twenty. */
    public static final int DRIFT_INTERVAL_TICKS = AnimalFamiliarRules.NAVIGATION_INTERVAL_TICKS;

    /** Consecutive fruitless surveys that earn a backoff window. */
    public static final int MAX_SURVEY_FAILURES = AnimalFamiliarRules.MAX_ROUTE_FAILURES;

    /** The backoff window a given consecutive-failure count has earned. */
    public static int backoffTicks(final int consecutiveFailures) {
        return AnimalFamiliarRules.backoffTicks(consecutiveFailures);
    }

    /** Whether three fruitless surveys in a row are currently holding a backoff window open. */
    public static boolean surveyBackedOff(final long now, final long backoffUntil) {
        return now < backoffUntil;
    }

    /** Closes out one survey, whatever it found: cadence re-armed, failure count recorded. */
    public static AnimalFamiliarRules.SearchOutcome recordSurvey(
        final long now,
        final boolean qualified,
        final int failuresBefore
    ) {
        return AnimalFamiliarRules.recordSearch(
            now, SURVEY_INTERVAL_TICKS, qualified, failuresBefore);
    }

    /**
     * How long the given phase is allowed to run. Zero for {@link Phase#DORMANT}.
     *
     * <p>The single source of every phase deadline, so the exhaustive switch is what a new phase
     * has to satisfy rather than three scattered constants at three call sites.</p>
     */
    public static int phaseDuration(final Phase phase) {
        return switch (phase) {
            case DORMANT -> 0;
            case APPROACH -> APPROACH_DEADLINE_TICKS;
            case SIGNAL -> SIGNAL_TICKS;
            case RETURN -> RETURN_DEADLINE_TICKS;
        };
    }
}
