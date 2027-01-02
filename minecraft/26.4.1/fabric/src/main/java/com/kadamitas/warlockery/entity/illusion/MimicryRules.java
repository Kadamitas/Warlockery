package com.kadamitas.warlockery.entity.illusion;

import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.behavior.Cadence;
import com.kadamitas.warlockery.entity.behavior.RouteRequest;
import com.kadamitas.warlockery.entity.behavior.Ticks;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Common perception limits, cooldowns and per-species phase transitions for mimics. */
public final class MimicryRules {

    /** Loaded-tick freshness bound on an accepted-damage attribution. Matches F05 and F06. */
    public static final int ATTRIBUTION_FRESHNESS_TICKS = 40;

    /** Every mimic re-checks its surroundings at this cadence, staggered by identity. */
    public static final int CHECK_CADENCE_TICKS = 20;

    /**
     * Raw entities <em>one bounded check</em> may visit, qualified or not. Charged before any
     * filter.
     *
     * <p>Named for the scope it bounds. The per-level, per-tick allowance is
     * the shared level budget, four lines from the call site that reserves against it,
     * and while both were called {@code MAX_RAW_VISITS} the two were trivially confusable.</p>
     */
    public static final int MAX_RAW_VISITS_PER_CHECK = 8;

    /** Line-of-sight walks one bounded check may spend. Sensing caches these per tick. */
    public static final int MAX_SIGHT_RAYS = 2;

    /** A bound subject's sight is re-tested at most this often. */
    public static final int SIGHT_TEST_INTERVAL_TICKS = 10;

    /** Ordinary bounded movement speed for any mimic. */
    public static final double ROUTE_SPEED = 1.0D;

    /** Hazard escape speed. Faster than an ordinary approach, still an ordinary navigation. */
    public static final double ESCAPE_SPEED = 1.2D;

    public static final int PATH_INTERVAL_TICKS = 20;
    public static final int MAX_ROUTE_FAILURES = 3;
    public static final int ROUTE_BACKOFF_TICKS = 100;

    /** The shared escape destination box, expressed as an opt-in centre-out envelope. */
    public static final int ESCAPE_HORIZONTAL_RADIUS = 3;
    public static final int ESCAPE_VERTICAL_RADIUS = 1;
    /**
     * Honest worst-case charged cost of one destination candidate: the chunk presence read, then
     * the block state and fluid state of the candidate and of the block beneath it. Exactly the
     * reads {@code MimicryRuntime.safe} performs, and every one of them is charged, so
     * {@code ReadBudget.spent()} after a sweep is the real number of world reads rather than a
     * per-candidate tally that under-reports what the sweep cost.
     */
    public static final int READS_PER_DESTINATION_CANDIDATE = 8;
    public static final int MAX_DESTINATION_READS = 128;

    /**
     * How many destination candidates one escape sweep may afford. Derived from the two constants
     * above rather than written a second time at the call site, so the sweep window can never be
     * wider than the budget actually pays for.
     */
    public static int destinationCandidateCap() {
        return MAX_DESTINATION_READS / READS_PER_DESTINATION_CANDIDATE;
    }

    public static final int STATE_SCHEMA_VERSION = 1;

    /** Facing agreement required before an observer counts as looking straight at a mimic. */
    public static final double FACING_DOT = 0.85D;

    /** The one shared route failure policy. Third consecutive failure opens the backoff. */
    public static final RouteRequest.RouteBackoff ROUTE_BACKOFF =
        new RouteRequest.RouteBackoff(MAX_ROUTE_FAILURES, ROUTE_BACKOFF_TICKS, ROUTE_BACKOFF_TICKS);

    private MimicryRules() {
    }

    // ---------------------------------------------------------------- identity

    /**
     * The four mimic species. The enum exists so every internal switch is exhaustive over four
     * values with no default arm, rather than over the forty-six values of {@link CreatureKind}.
     *
     * <p>Every field here is a species constant. Nothing on this enum is shared mechanism, and
     * nothing in the rest of this class is a species constant.</p>
     */
    public enum Species {
        /** Illusion Creeper. A hollow fuse that telegraphs a blast it does not own. */
        HOLLOW_FUSE(
            CreatureKind.ILLUSION_CREEPER, Phase.LATENT, Phase.SPENT,
            10.0D, 16.0D, 600, 40, 200, 40
        ),
        /** Illusion Spider. A still shape at a threshold that closes once and lets go. */
        THRESHOLD_WEAVER(
            CreatureKind.ILLUSION_SPIDER, Phase.HIDDEN, Phase.SLACK,
            8.0D, 6.0D, 400, 40, 200, 20
        ),
        /** Illusion Zombie. A plausible body in someone else's line that answers nothing. */
        HOLLOW_DECOY(
            CreatureKind.ILLUSION_ZOMBIE, Phase.BLENDED, Phase.FADED,
            10.0D, 16.0D, 800, 60, 200, 40
        ),
        /** Glass Doppelganger. A presented likeness that shadows one subject until recognised. */
        PRESENTED_LIKENESS(
            CreatureKind.GLASS_DOPPELGANGER, Phase.UNBOUND, Phase.WITHDRAWN,
            16.0D, 24.0D, 1_200, 0, 200, 40
        );

        private final CreatureKind kind;
        private final Phase routine;
        private final Phase spent;
        private final double bindRadius;
        private final double retainRadius;
        private final int primaryCooldownTicks;
        private final int spentTicks;
        private final int episodeBudgetTicks;
        private final int sightGraceTicks;

        Species(
            final CreatureKind kind,
            final Phase routine,
            final Phase spent,
            final double bindRadius,
            final double retainRadius,
            final int primaryCooldownTicks,
            final int spentTicks,
            final int episodeBudgetTicks,
            final int sightGraceTicks
        ) {
            this.kind = kind;
            this.routine = routine;
            this.spent = spent;
            this.bindRadius = bindRadius;
            this.retainRadius = retainRadius;
            this.primaryCooldownTicks = primaryCooldownTicks;
            this.spentTicks = spentTicks;
            this.episodeBudgetTicks = episodeBudgetTicks;
            this.sightGraceTicks = sightGraceTicks;
        }

        public CreatureKind kind() {
            return kind;
        }

        /** The quiet phase a fresh, loaded or fully torn-down mimic of this species sits in. */
        public Phase routine() {
            return routine;
        }

        /** The phase a finished episode leaves behind, where the species perceives nothing. */
        public Phase spent() {
            return spent;
        }

        public double bindRadius() {
            return bindRadius;
        }

        public double bindRadiusSquared() {
            return bindRadius * bindRadius;
        }

        public double retainRadiusSquared() {
            return retainRadius * retainRadius;
        }

        /** Loaded ticks after an episode ends before another may start. */
        public int primaryCooldownTicks() {
            return primaryCooldownTicks;
        }

        /** Loaded ticks the spent phase lasts. Zero means the cooldown alone governs re-entry. */
        public int spentTicks() {
            return spentTicks;
        }

        /** Loaded ticks an episode may run before it ends itself. */
        public int episodeBudgetTicks() {
            return episodeBudgetTicks;
        }

        /** Continuous unseen loaded ticks tolerated before a bound subject is released. */
        public int sightGraceTicks() {
            return sightGraceTicks;
        }
    }

    // ---- Hollow Fuse constants
    public static final double FUSE_COMMIT_DISTANCE_SQUARED = 9.0D;
    public static final int FUSE_TELL_TICKS = 30;
    public static final int FUSE_HOLD_TICKS = 20;
    public static final int FUSE_COLLAPSE_TICKS = 10;
    public static final int FUSE_DISCOVERY_DWELL_TICKS = 20;

    // ---- Threshold Weaver constants
    public static final double WEAVER_INNER_RADIUS = 3.0D;
    public static final double WEAVER_INNER_RADIUS_SQUARED = WEAVER_INNER_RADIUS * WEAVER_INNER_RADIUS;
    public static final int WEAVER_ONSET_TICKS = 40;
    public static final int WEAVER_RESOLVE_TICKS = 10;
    public static final int WEAVER_SNARE_TICKS = 40;
    public static final int WEAVER_BREAK_TICKS = 10;
    /** Exactly the effect the weaver applies, and exactly the instance its guard will remove. */
    public static final int WEAVER_SNARE_AMPLIFIER = 0;
    public static final int WEAVER_SNARE_DURATION_TICKS = 40;

    // ---- Hollow Decoy constants
    public static final double DECOY_ANCHOR_RADIUS_SQUARED = 64.0D;
    public static final double DECOY_ANCHOR_RETAIN_SQUARED = 144.0D;
    public static final int DECOY_STATION_OFFSET = 2;
    /** Distinct station slots around one anchor, so two decoys never claim the same block. */
    public static final int DECOY_STATION_SLOTS = 4;
    public static final double DECOY_STATION_ARRIVAL_SQUARED = 2.25D;
    public static final int DECOY_DRAW_TICKS = 100;
    public static final int DECOY_ABSORB_TICKS = 100;
    public static final int DECOY_DECISIVE_HITS = 2;
    public static final int DECOY_UNMASK_TICKS = 20;

    // ---- Presented Likeness constants
    public static final int LIKENESS_BIND_TICKS = 40;
    public static final int LIKENESS_SETTLE_TICKS = 40;
    public static final int LIKENESS_SHADOW_TICKS = 600;
    public static final int LIKENESS_WITHDRAW_TICKS = 60;
    public static final int LIKENESS_CONFRONT_TICKS = 120;
    public static final int LIKENESS_ATTACK_RECOVERY_TICKS = 40;
    public static final double LIKENESS_BAND_INNER = 6.0D;
    public static final double LIKENESS_BAND_OUTER = 12.0D;
    public static final double LIKENESS_CONTACT_FLOOR = 4.0D;

    public enum LikenessBand { CONTACT, RETREAT, HOLD, APPROACH, OUTER, RELEASED }

    /** Exact distance classification shared by live shadow movement and boundary fixtures. */
    public static LikenessBand likenessBand(final double distance) {
        if (!Double.isFinite(distance) || distance < 0.0D || distance > 24.0D) return LikenessBand.RELEASED;
        if (distance <= LIKENESS_CONTACT_FLOOR) return LikenessBand.CONTACT;
        if (distance < LIKENESS_BAND_INNER) return LikenessBand.RETREAT;
        if (distance <= LIKENESS_BAND_OUTER) return LikenessBand.HOLD;
        if (distance <= Species.PRESENTED_LIKENESS.bindRadius()) return LikenessBand.APPROACH;
        return LikenessBand.OUTER;
    }
    public static final int RECOGNITION_MAX = 1_000;
    public static final int RECOGNITION_CERTAIN = RECOGNITION_MAX;
    public static final int RECOGNITION_GAIN_WATCHED = 50;
    public static final int RECOGNITION_GAIN_BESIDE_SUBJECT = 500;
    public static final int RECOGNITION_DECAY = 20;

    /** Every phase any mimic may occupy. Disjoint per species apart from {@link #ESCAPE}. */
    public enum Phase {
        /** The single shared phase name. Hazard outranks every band for every species. */
        ESCAPE,
        LATENT, APPROACH, TELL, HOLD, COLLAPSE, SPENT,
        HIDDEN, LURE, RESOLVE, SNARE, BREAK, SLACK,
        BLENDED, STATION, DRAW, ABSORB, UNMASK, FADED,
        UNBOUND, BINDING, PRESENTING, SHADOWING, RECOGNISED, WITHDRAWING, WITHDRAWN, CONFRONT
    }

    public static Optional<Species> speciesOf(final CreatureKind kind) {
        if (kind == null) {
            return Optional.empty();
        }
        for (final Species species : Species.values()) {
            if (species.kind() == kind) {
                return Optional.of(species);
            }
        }
        return Optional.empty();
    }

    /** Only hazard escape is shared across species. */
    public static boolean owns(final Species species, final Phase phase) {
        Objects.requireNonNull(species, "species");
        Objects.requireNonNull(phase, "phase");
        return switch (phase) {
            case ESCAPE -> true;
            case LATENT, APPROACH, TELL, HOLD, COLLAPSE, SPENT -> species == Species.HOLLOW_FUSE;
            case HIDDEN, LURE, RESOLVE, SNARE, BREAK, SLACK -> species == Species.THRESHOLD_WEAVER;
            case BLENDED, STATION, DRAW, ABSORB, UNMASK, FADED -> species == Species.HOLLOW_DECOY;
            case UNBOUND, BINDING, PRESENTING, SHADOWING, RECOGNISED, WITHDRAWING, WITHDRAWN,
                 CONFRONT -> species == Species.PRESENTED_LIKENESS;
        };
    }

    /** Whether the phase is an episode phase rather than a routine or hazard one. */
    public static boolean inEpisode(final Species species, final Phase phase) {
        return owns(species, phase) && phase != Phase.ESCAPE
            && phase != species.routine() && phase != species.spent();
    }

    // ---------------------------------------------------------------- clocks

    /**
     * DC1. A stored cooldown of zero means <em>ready</em>, never "fired at world tick 0". Every
     * cadence and cooldown in this family is a remaining loaded-tick count, so no comparison
     * against absolute world time exists anywhere and a mimic created at world tick 0 behaves
     * exactly like one created at world tick 30000.
     */
    public static boolean due(final int remainingTicks) {
        return remainingTicks <= 0;
    }

    public static int decrementLoaded(final int remaining) {
        return Ticks.decrementLoaded(remaining);
    }

    public static int clampRemaining(final int stored, final int maximum) {
        return Ticks.clampRemaining(stored, maximum);
    }

    /** DC6. Deterministic per-identity stagger that never consults absolute world time. */
    public static int stagger(final UUID identity, final int span) {
        return Ticks.stableOffset(identity, span);
    }

    /** DC3. An attribution older than the shared bound may not mint a reaction. */
    public static boolean attributionFresh(final int ageTicks) {
        return ageTicks >= 0 && ageTicks <= ATTRIBUTION_FRESHNESS_TICKS;
    }

    /** The check cadence every species arms after a check <em>ran</em>, qualified or not. */
    public static Cadence checkCadence() {
        return Cadence.every(CHECK_CADENCE_TICKS);
    }

    /** The one route pacing shape. Failure policy is {@link #ROUTE_BACKOFF} for every species. */
    public static RouteRequest routeRequest() {
        return RouteRequest.every(PATH_INTERVAL_TICKS);
    }

    // ---------------------------------------------------------------- perception

    /** Whether an observer's look direction agrees closely enough to count as looking at a mimic. */
    public static boolean facing(final double lookDot) {
        return Double.isFinite(lookDot) && lookDot >= FACING_DOT;
    }

    /** The clamped recognition scalar of the Presented Likeness. Never persisted. */
    public static int recognitionAfter(
        final int current,
        final boolean watched,
        final boolean besideSubject,
        final boolean acceptedHit
    ) {
        if (acceptedHit) {
            return RECOGNITION_CERTAIN;
        }
        final int delta = besideSubject ? RECOGNITION_GAIN_BESIDE_SUBJECT
            : watched ? RECOGNITION_GAIN_WATCHED
            : -RECOGNITION_DECAY;
        return Math.clamp(current + delta, 0, RECOGNITION_MAX);
    }

    // ---------------------------------------------------------------- the scheduler

    /**
     * Everything the scheduler is allowed to know, for every species. One shape, because four
     * shapes is how the same field drifts four ways.
     *
     * @param species              the mimic asking
     * @param phase                its current phase
     * @param phaseTicks           loaded ticks already spent in that phase
     * @param episodeTicks         loaded ticks already spent in the whole episode
     * @param hazard               a live fire, lava or contact hazard flag
     * @param boundPresent         a bound subject resolves to a legal, loaded, living entity
     * @param boundVisible         that subject passed the most recent sight test
     * @param boundDistanceSquared squared distance to that subject
     * @param freshAttribution     an accepted-damage attribution within the DC3 bound
     * @param acceptedHits         accepted hits taken inside the current episode
     * @param facingDwellTicks     continuous loaded ticks the bound observer has faced the mimic
     * @param recognition          the Presented Likeness recognition scalar, zero for the others
     * @param primaryCooldown      remaining loaded ticks before another episode may start
     * @param candidateFound       the due check qualified a candidate this tick
     * @param routeFailures        consecutive route failures already recorded
     * @param subjectActed         the bound subject committed a deliberate act within the DC3 bound
     */
    public record Facts(
        Species species,
        Phase phase,
        int phaseTicks,
        int episodeTicks,
        boolean hazard,
        boolean boundPresent,
        boolean boundVisible,
        double boundDistanceSquared,
        boolean freshAttribution,
        int acceptedHits,
        int facingDwellTicks,
        int recognition,
        int primaryCooldown,
        boolean candidateFound,
        int routeFailures,
        boolean subjectActed
    ) {
        public Facts {
            species = Objects.requireNonNull(species, "species");
            phase = Objects.requireNonNull(phase, "phase");
            if (!owns(species, phase)) {
                throw new IllegalArgumentException(
                    species + " cannot occupy the phase " + phase + " of another species"
                );
            }
            if (!Double.isFinite(boundDistanceSquared) || boundDistanceSquared < 0.0D) {
                throw new IllegalArgumentException("bound distance must be finite and positive");
            }
            phaseTicks = Math.max(0, phaseTicks);
            episodeTicks = Math.max(0, episodeTicks);
            acceptedHits = Math.max(0, acceptedHits);
            facingDwellTicks = Math.max(0, facingDwellTicks);
            recognition = Math.clamp(recognition, 0, RECOGNITION_MAX);
            primaryCooldown = Math.max(0, primaryCooldown);
            routeFailures = Math.clamp(routeFailures, 0, MAX_ROUTE_FAILURES);
        }
    }

    /** Null returns to the routine phase without executing its action on this tick. */
    public static @Nullable Phase next(final Facts facts) {
        Objects.requireNonNull(facts, "facts");
        if (facts.hazard()) {
            return Phase.ESCAPE;
        }
        if (facts.phase() == Phase.ESCAPE) {
            return null;
        }
        return switch (facts.species()) {
            case HOLLOW_FUSE -> hollowFuse(facts);
            case THRESHOLD_WEAVER -> thresholdWeaver(facts);
            case HOLLOW_DECOY -> hollowDecoy(facts);
            case PRESENTED_LIKENESS -> presentedLikeness(facts);
        };
    }

    /**
     * Illusion Creeper. Recognition ends the deception: sustained facing with sight, or one
     * accepted hit, collapses the episode from any phase, and the collapse carries no payload.
     */
    private static @Nullable Phase hollowFuse(final Facts facts) {
        final boolean discovered = facts.freshAttribution()
            || (facts.boundVisible() && facts.facingDwellTicks() >= FUSE_DISCOVERY_DWELL_TICKS);
        return switch (facts.phase()) {
            case LATENT -> {
                if (!due(facts.primaryCooldown())) {
                    yield null;
                }
                yield facts.candidateFound()
                    ? Phase.APPROACH
                    : Phase.LATENT;
            }
            case APPROACH -> {
                if (discovered || !facts.boundPresent() || facts.routeFailures() >= MAX_ROUTE_FAILURES
                    || facts.episodeTicks() >= facts.species().episodeBudgetTicks()) {
                    yield Phase.COLLAPSE;
                }
                yield facts.boundDistanceSquared() <= FUSE_COMMIT_DISTANCE_SQUARED
                    ? Phase.TELL
                    : Phase.APPROACH;
            }
            case TELL -> {
                if (discovered) {
                    yield Phase.COLLAPSE;
                }
                yield facts.phaseTicks() >= FUSE_TELL_TICKS
                    ? Phase.HOLD
                    : Phase.TELL;
            }
            case HOLD -> discovered || facts.phaseTicks() >= FUSE_HOLD_TICKS
                ? Phase.COLLAPSE : Phase.HOLD;
            case COLLAPSE -> facts.phaseTicks() >= FUSE_COLLAPSE_TICKS
                ? Phase.SPENT
                : Phase.COLLAPSE;
            case SPENT -> facts.phaseTicks() >= facts.species().spentTicks()
                ? null
                : Phase.SPENT;
            default -> throw new IllegalStateException("unreachable fuse phase " + facts.phase());
        };
    }

    /**
     * Illusion Spider. It never approaches and never pursues. It waits at a threshold, closes once
     * on a subject that crosses the inner radius, and lets go the moment the subject acts.
     */
    private static @Nullable Phase thresholdWeaver(final Facts facts) {
        return switch (facts.phase()) {
            case HIDDEN -> {
                if (!due(facts.primaryCooldown())) {
                    yield null;
                }
                yield facts.candidateFound()
                    ? Phase.LURE
                    : Phase.HIDDEN;
            }
            case LURE -> {
                if (facts.freshAttribution()) {
                    yield Phase.BREAK;
                }
                if (!facts.boundPresent()
                    || facts.boundDistanceSquared() > facts.species().bindRadiusSquared()
                    || facts.episodeTicks() >= facts.species().episodeBudgetTicks()) {
                    yield null;
                }
                final boolean crossed = facts.boundVisible()
                    && facts.boundDistanceSquared() <= WEAVER_INNER_RADIUS_SQUARED;
                yield crossed && facts.phaseTicks() >= WEAVER_ONSET_TICKS
                    ? Phase.RESOLVE
                    : Phase.LURE;
            }
            case RESOLVE -> {
                if (facts.freshAttribution()) {
                    yield Phase.BREAK;
                }
                if (facts.phaseTicks() < WEAVER_RESOLVE_TICKS) {
                    yield Phase.RESOLVE;
                }
                final boolean committable = facts.boundPresent() && facts.boundVisible()
                    && facts.boundDistanceSquared() <= WEAVER_INNER_RADIUS_SQUARED;
                // A commit that qualifies nothing still consumes the cooldown, so the weaver
                // cannot re-attempt on the very next tick forever.
                yield committable
                    ? Phase.SNARE
                    : Phase.SLACK;
            }
            case SNARE -> facts.freshAttribution() || facts.subjectActed() || !facts.boundPresent()
                || facts.boundDistanceSquared() > facts.species().retainRadiusSquared()
                || facts.phaseTicks() >= WEAVER_SNARE_TICKS ? Phase.BREAK : Phase.SNARE;
            case BREAK -> facts.phaseTicks() >= WEAVER_BREAK_TICKS
                ? Phase.SLACK
                : Phase.BREAK;
            case SLACK -> facts.phaseTicks() >= facts.species().spentTicks()
                ? null
                : Phase.SLACK;
            default -> throw new IllegalStateException("unreachable weaver phase " + facts.phase());
        };
    }

    /**
     * Illusion Zombie. It stands where a hostile mob already stands, draws one observer's attention,
     * and answers a hit with nothing at all. The second accepted hit unmasks it.
     */
    private static @Nullable Phase hollowDecoy(final Facts facts) {
        if (facts.freshAttribution() && facts.phase() != Phase.ABSORB
            && facts.phase() != Phase.UNMASK && facts.phase() != Phase.FADED) {
            return Phase.ABSORB;
        }
        return switch (facts.phase()) {
            case BLENDED -> {
                if (!due(facts.primaryCooldown())) {
                    yield null;
                }
                if (!facts.candidateFound()) {
                    yield Phase.BLENDED;
                }
                yield facts.boundDistanceSquared() <= DECOY_ANCHOR_RADIUS_SQUARED
                    ? Phase.STATION
                    : Phase.DRAW;
            }
            case STATION -> {
                if (!facts.boundPresent()
                    || facts.boundDistanceSquared() > DECOY_ANCHOR_RETAIN_SQUARED
                    || facts.routeFailures() >= MAX_ROUTE_FAILURES) {
                    yield null;
                }
                yield facts.episodeTicks() >= facts.species().episodeBudgetTicks()
                    ? Phase.DRAW
                    : Phase.STATION;
            }
            case DRAW -> {
                if (!facts.boundPresent() || facts.phaseTicks() >= DECOY_DRAW_TICKS) {
                    // Released with no cooldown consumed: drawing an eye costs the decoy nothing.
                    yield null;
                }
                yield Phase.DRAW;
            }
            case ABSORB -> {
                if (facts.acceptedHits() >= DECOY_DECISIVE_HITS) {
                    yield Phase.UNMASK;
                }
                yield facts.phaseTicks() >= DECOY_ABSORB_TICKS
                    ? Phase.UNMASK
                    : Phase.ABSORB;
            }
            case UNMASK -> facts.phaseTicks() >= DECOY_UNMASK_TICKS
                ? Phase.FADED
                : Phase.UNMASK;
            case FADED -> facts.phaseTicks() >= facts.species().spentTicks()
                ? null
                : Phase.FADED;
            default -> throw new IllegalStateException("unreachable decoy phase " + facts.phase());
        };
    }

    /**
     * Glass Doppelganger. It presents one bound subject's name from a deliberate band,
     * and it is the only mimic that ever answers a hit with an ordinary attack.
     */
    private static @Nullable Phase presentedLikeness(final Facts facts) {
        if (facts.freshAttribution() && facts.phase() != Phase.CONFRONT) {
            return Phase.CONFRONT;
        }
        return switch (facts.phase()) {
            case UNBOUND -> {
                if (!due(facts.primaryCooldown())) {
                    yield null;
                }
                yield facts.candidateFound()
                    ? Phase.BINDING
                    : Phase.UNBOUND;
            }
            case BINDING -> {
                if (!facts.boundPresent() || !facts.boundVisible()
                    || facts.boundDistanceSquared() > facts.species().bindRadiusSquared()) {
                    yield null;
                }
                yield facts.phaseTicks() >= LIKENESS_BIND_TICKS
                    ? Phase.PRESENTING
                    : Phase.BINDING;
            }
            case PRESENTING -> {
                if (!facts.boundPresent()
                    || facts.boundDistanceSquared() > facts.species().retainRadiusSquared()) {
                    yield null;
                }
                yield facts.phaseTicks() >= LIKENESS_SETTLE_TICKS
                    ? Phase.SHADOWING
                    : Phase.PRESENTING;
            }
            case SHADOWING -> facts.recognition() >= RECOGNITION_CERTAIN || !facts.boundPresent()
                || facts.boundDistanceSquared() > facts.species().retainRadiusSquared()
                || facts.routeFailures() >= MAX_ROUTE_FAILURES || facts.phaseTicks() >= LIKENESS_SHADOW_TICKS
                ? Phase.RECOGNISED : Phase.SHADOWING;
            case RECOGNISED -> Phase.WITHDRAWING;
            case WITHDRAWING -> facts.phaseTicks() >= LIKENESS_WITHDRAW_TICKS
                || facts.routeFailures() >= MAX_ROUTE_FAILURES
                ? Phase.WITHDRAWN
                : Phase.WITHDRAWING;
            case WITHDRAWN -> due(facts.primaryCooldown())
                ? null
                : Phase.WITHDRAWN;
            case CONFRONT -> {
                if (!facts.boundPresent()
                    || facts.boundDistanceSquared() > facts.species().retainRadiusSquared()
                    || facts.phaseTicks() >= LIKENESS_CONFRONT_TICKS) {
                    yield Phase.WITHDRAWN;
                }
                yield Phase.CONFRONT;
            }
            default -> throw new IllegalStateException("unreachable likeness phase " + facts.phase());
        };
    }
}
