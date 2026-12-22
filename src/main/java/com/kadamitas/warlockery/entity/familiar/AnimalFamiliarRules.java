package com.kadamitas.warlockery.entity.familiar;

import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.behavior.CreatureBehavior;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Species tuning and common ownership, search and navigation rules for familiars. */
public final class AnimalFamiliarRules {

    // ---- persistence ----

    public static final int STATE_SCHEMA_VERSION = 1;
    /** Deadlines further out than this are treated as corrupt and clamped back to the horizon. */
    public static final long FAR_FUTURE_TICKS = 20_000L;

    // ---- shared routing discipline ----

    /** A navigation request is issued at most this often, whichever rung won. */
    public static final int NAVIGATION_INTERVAL_TICKS = 20;
    /** Three consecutive failures release the destination. Shared by all three species. */
    public static final int MAX_ROUTE_FAILURES = 3;
    /** The release window after the third failure. */
    public static final int ROUTE_BACKOFF_TICKS = 100;
    /** Owner-aura pulse period. Frozen: the 1.4 companion aura pulsed every 20 ticks. */
    public static final int AURA_PULSE_INTERVAL_TICKS = 20;
    /** A defensive lease is one bounded intercept, never a standing target. */
    public static final int DEFENSE_LEASE_TICKS = 100;
    public static final double OWNER_RECALL_DISTANCE_SQUARED = CreatureBehavior.OWNER_TELEPORT_DISTANCE_SQUARED;

    // ---- shared schedule ----

    public static final long NIGHT_START_TIME = 13_000L;
    public static final long NIGHT_END_TIME = 23_000L;

    private AnimalFamiliarRules() {
    }

    enum Action {
        STOP, IDLE, DEFEND_OWNER, TETHER_RETURN, HOME_SEARCH, HOME_RETURN,
        PURSUE, REST, PATROL_TERRITORY, GLIDE_SURVEY, HOP_TO_LANDMARK
    }

    record Profile(
        double tetherRadiusSquared,
        Action activeAction,
        int homeRadiusHorizontal,
        int homeRadiusVertical,
        int homePositionsPerScan,
        int homeReadsPerPosition,
        int preyCandidateCap,
        int preyLineOfSightCap,
        int telegraphTicks,
        int signatureCooldownTicks,
        int homeSearchIntervalTicks
    ) {
        int homeReadCap() {
            return homePositionsPerScan * homeReadsPerPosition;
        }
    }

    // Home reads include footing, plus up to four neighbours for cats or sixteen water probes for toads.
    private static final Profile CAT_PROFILE = new Profile(
        144.0, Action.PATROL_TERRITORY, 5, 2, 66, 7, 12, 0, 30, 400, 300);
    private static final Profile OWL_PROFILE = new Profile(
        576.0, Action.GLIDE_SURVEY, 5, 3, 66, 5, 8, 4, 16, 300, 200);
    private static final Profile TOAD_PROFILE = new Profile(
        64.0, Action.HOP_TO_LANDMARK, 5, 2, 66, 20, 8, 4, 12, 500, 400);

    static Profile profile(final CreatureKind species) {
        return switch (species) {
            case CAT -> CAT_PROFILE;
            case OWL -> OWL_PROFILE;
            case TOAD -> TOAD_PROFILE;
            default -> throw new IllegalArgumentException("Unsupported familiar " + species);
        };
    }

    static boolean awake(final CreatureKind species, final long dayTime, final boolean raining) {
        final long clock = Math.floorMod(dayTime, 24_000L);
        final boolean night = clock >= NIGHT_START_TIME && clock <= NIGHT_END_TIME;
        return switch (species) {
            case CAT -> !night;
            case OWL -> night;
            case TOAD -> night || raining;
            default -> throw new IllegalArgumentException("Unsupported familiar " + species);
        };
    }

    // ---- ownership and target legality, shared by all three and reusable by F24 ----

    /**
     * Whether a candidate attacker may become this familiar's one defensive target.
     *
     * <p>Written against plain values so that any owner-bound creature can use it, F24 included.
     * The rejected set is the frozen one: the owner, any creature bound to the same owner, a
     * creative or spectating player, an invalid or dead entity, the familiar itself, and any
     * irritation with no attributable direct attacker.</p>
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
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(candidateOwner, "candidateOwner");
        Objects.requireNonNull(candidateId, "candidateId");
        if (!attributedDirectAttack || !candidateAlive || candidateIsSelf
            || candidateInvulnerablePlayer) {
            return false;
        }
        if (owner.isPresent() && owner.orElseThrow().equals(candidateId)) {
            return false;
        }
        return !(owner.isPresent() && candidateOwner.isPresent()
            && owner.orElseThrow().equals(candidateOwner.orElseThrow()));
    }

    /** Whether the familiar must abandon work and close the distance to its loaded owner. */
    public static boolean beyondTether(
        final CreatureKind species,
        final boolean ownerLoaded,
        final double ownerDistanceSquared
    ) {
        return ownerLoaded && ownerDistanceSquared > profile(species).tetherRadiusSquared();
    }

    /** Whether the frozen 1.4 emergency recall applies. Unchanged distance, no new cadence. */
    public static boolean recallRequired(
        final boolean ownerLoaded,
        final double ownerDistanceSquared
    ) {
        return ownerLoaded && ownerDistanceSquared >= OWNER_RECALL_DISTANCE_SQUARED;
    }

    public record HomeCandidate(
        long packedPosition,
        double distanceSquared,
        boolean supported,
        boolean clear,
        boolean speciesQualified
    ) {
    }

    public static Optional<Long> selectHome(final List<HomeCandidate> candidates, final int cap) {
        HomeCandidate best = null;
        final int limit = Math.min(candidates.size(), cap);
        for (int index = 0; index < limit; index++) {
            final HomeCandidate candidate = candidates.get(index);
            if (candidate.supported() && candidate.clear() && candidate.speciesQualified()
                && (best == null || candidate.distanceSquared() < best.distanceSquared()
                    || candidate.distanceSquared() == best.distanceSquared()
                        && Long.compareUnsigned(candidate.packedPosition(), best.packedPosition()) < 0)) {
                best = candidate;
            }
        }
        return best == null ? Optional.empty() : Optional.of(best.packedPosition());
    }

    /** What one completed search costs: a re-armed cadence and a recorded failure count. */
    public record SearchOutcome(long nextDueAt, int consecutiveFailures) {
    }

    /**
     * Closes out one search, whatever it found.
     *
     * <p>Both halves are unconditional by construction. The cadence is re-armed on the same line
     * for both outcomes, so a search that qualifies nothing cannot leave itself due and spin every
     * tick; and the failure count is recorded rather than discarded, so three fruitless searches in
     * a row are visible to {@link #backoffTicks(int)}. A caller that wanted to arm only on success
     * would have to delete the arming, not merely skip a branch.</p>
     */
    public static SearchOutcome recordSearch(
        final long now,
        final int intervalTicks,
        final boolean qualified,
        final int failuresBefore
    ) {
        final int interval = Math.max(1, intervalTicks);
        final long nextDueAt = saturatingAdd(Math.max(0L, now), interval);
        final int failures = qualified
            ? 0
            : Math.min(MAX_ROUTE_FAILURES, Math.max(0, failuresBefore) + 1);
        return new SearchOutcome(nextDueAt, failures);
    }

    /** Whether a navigation request may be issued now. */
    public static boolean mayRoute(final long now, final long nextNavigationAt, final long backoffUntil) {
        return now >= nextNavigationAt && now >= backoffUntil;
    }

    /** The backoff window a given consecutive-failure count has earned. */
    public static int backoffTicks(final int consecutiveFailures) {
        return consecutiveFailures >= MAX_ROUTE_FAILURES ? ROUTE_BACKOFF_TICKS : 0;
    }

    // ---- clamps shared by the state record ----

    public static long saturatingAdd(final long base, final long delta) {
        final long sum = base + delta;
        return sum < base ? Long.MAX_VALUE : sum;
    }

    /** Clamps a loaded absolute deadline into {@code [now, now + horizon]}, zero meaning unset. */
    public static long clampDeadline(final long stored, final long now, final long horizon) {
        if (stored <= 0L) {
            return 0L;
        }
        final long ceiling = saturatingAdd(Math.max(0L, now), Math.min(horizon, FAR_FUTURE_TICKS));
        return Math.clamp(stored, 0L, ceiling);
    }

    /** A stable per-entity schedule offset so a crowd of familiars does not pulse in lockstep. */
    public static int stableOffset(final UUID identity, final int span) {
        Objects.requireNonNull(identity, "identity");
        if (span <= 1) {
            return 0;
        }
        long mixed = identity.getMostSignificantBits() ^ identity.getLeastSignificantBits();
        mixed ^= mixed >>> 33;
        mixed *= 0xff51afd7ed558ccdL;
        mixed ^= mixed >>> 33;
        return (int) Math.floorMod(mixed, span);
    }
}
