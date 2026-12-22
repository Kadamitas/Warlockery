package com.kadamitas.warlockery.entity.spirit;

import com.kadamitas.warlockery.entity.spirit.ApparitionEpisodeRules.BandAction;

/**
 * Pure F20 Poltergeist policy. No world, entity, block, path, level, or random state may enter this
 * class: every input is a scalar or an immutable record, so the whole contract is unit testable.
 *
 * <p>The Poltergeist is a noisy room-scale disturbance rather than a soul, a mourner, or an
 * attendant. Its one species attention is a finite disturbance episode:
 * {@code LURK -> RATTLE -> MARK -> LIFT -> THROW -> RECOVER}. It selects exactly one loaded living
 * attackable player, warns audibly, approaches into a bounded band and briefly levitates the player.
 * It throws one nearby loose item or, if unavailable, one of its own orbiting props, permits at most one
 * separately attributed hit, then recovers the lifted target and cools down.</p>
 *
 * <p>It never binds, never gains an owner, never applies an aura, never applies fear or darkness,
 * never imitates, never edits or activates a block, never touches an inventory, and never mutates
 * the thrown stack.</p>
 */
public final class PoltergeistRules {
    // ---------------------------------------------------------------- episode shape

    /**
     * Total loaded ticks one disturbance episode may occupy from acquisition.
     *
     * <p>Deliberately shorter than the sum of every phase window
     * ({@code 40 + 120 + 40 + 40 = 240}) so {@link EpisodeEnd#EXPIRED} is genuinely reachable: a
     * disturbance that spends its whole approach window closing on a retreating target runs out of
     * budget inside the lift or throw and releases, while the ordinary chain, which holds its band
     * immediately and finishes in about 121 ticks plus a 60-tick recovery, never touches it.</p>
     */
    public static final int EPISODE_TICKS = 200;
    public static final int RATTLE_TICKS = 40;
    public static final int MARK_TICKS = 120;
    /** Exactly the audited levitation window, so the lift is a preserved duration. */
    public static final int LIFT_TICKS = 40;
    public static final int THROW_TICKS = 40;
    public static final int RECOVER_TICKS = 60;
    /** The long separation between episodes that stops lift accumulation. */
    public static final int COOLDOWN_TICKS = 600;
    /** The widest single phase window, used as the persisted phase-timer clamp. */
    public static final int MAX_PHASE_TICKS = MARK_TICKS;

    // ---------------------------------------------------------------- selection

    public static final int DISCOVERY_INTERVAL_TICKS = 40;
    /** Preserved exactly from the audited eight-block player pulse. */
    public static final int TARGET_SEARCH_RANGE = 8;
    public static final double TARGET_SEARCH_RANGE_SQUARED =
        (double) TARGET_SEARCH_RANGE * TARGET_SEARCH_RANGE;
    /** Preserved exactly from the audited six-block loose-item pulse. */
    public static final int PROP_SEARCH_RANGE = 6;
    public static final double PROP_SEARCH_RANGE_SQUARED =
        (double) PROP_SEARCH_RANGE * PROP_SEARCH_RANGE;

    // ---------------------------------------------------------------- bands and effects

    /** The band the marked target must be inside before any lift is permitted. */
    public static final int MARK_BAND_MIN = 1;
    public static final int MARK_BAND_MAX = 3;
    public static final int LIFT_RANGE = 5;
    public static final double LIFT_RANGE_SQUARED = (double) LIFT_RANGE * LIFT_RANGE;

    /** Preserved exactly: Levitation I for forty ticks, applied once per episode. */
    public static final int LEVITATION_TICKS = 40;
    public static final int LEVITATION_AMPLIFIER = 0;
    /** The bounded recovery that turns the lift into displacement instead of fall damage. */
    public static final int SLOW_FALLING_TICKS = 100;
    public static final int SLOW_FALLING_AMPLIFIER = 0;

    public static final int ORBIT_PROP_COUNT = 4;
    public static final int PROP_RETURN_TICKS = 12;
    public static final double THROW_HORIZONTAL_SPEED = 0.55D;
    /** Preserved exactly from the audited radial push's vertical component. */
    public static final double THROW_VERTICAL_SPEED = 0.2D;
    public static final int MAX_VELOCITY_WRITES = 1;
    public static final int MAX_THROW_HITS = 1;
    public static final float THROW_HIT_DAMAGE = 2.0F;
    public static final double THROW_HIT_RADIUS = 1.5D;
    public static final double THROW_HIT_RADIUS_SQUARED = THROW_HIT_RADIUS * THROW_HIT_RADIUS;

    public static final int MAX_LIFTS = 1;
    public static final int MAX_RECOVERIES = 1;

    // ---------------------------------------------------------------- rattle feedback

    public static final int RATTLE_PULSE_INTERVAL_TICKS = 12;
    public static final int MAX_RATTLE_PULSES = 3;
    public static final int MAX_RATTLE_PARTICLES = 6;
    public static final int MAX_BELL_RINGS = 1;
    public static final int BELL_SCAN_INTERVAL_TICKS = 20;
    public static final int BELL_SEARCH_HORIZONTAL = 4;
    public static final int BELL_SEARCH_VERTICAL = 2;
    /** Hard ceiling on charged reads per bell scan. Far below the 405-cell envelope on purpose. */
    public static final int MAX_BELL_READS = 96;
    /** Preserved exactly from the audited haunted-bell reach of sixteen squared blocks. */
    public static final double BELL_RING_RANGE_SQUARED = 16.0D;

    // ---------------------------------------------------------------- movement bounds

    /**
     * The per-episode path quota. The approved design named a per-level quota; a level-wide counter
     * needs shared saved data, which the frozen F20 scope forbids, so the same bound is enforced
     * per entity per episode where it is actually observable and testable.
     *
     * <p>Four is chosen so the quota genuinely binds. The approach window is 120 ticks and one
     * request may be issued every 20, so up to six are possible; a disturbance that has to
     * re-path four times to close on a walking target gives up instead of following forever. It
     * sits above the three-failure release so both releases stay reachable: three consecutive
     * failures release first, while four requests that each succeeded release on the quota.</p>
     */
    public static final int MAX_EPISODE_PATH_REQUESTS = 4;

    public static final int IDLE_INTERVAL_TICKS = 240;

    public static final int ESCAPE_SEARCH_HORIZONTAL = 6;
    public static final int ESCAPE_SEARCH_VERTICAL = 3;

    // ---------------------------------------------------------------- damage reaction

    /** Preserved exactly from the audited generic PHASED response: a blink past two damage. */
    public static final float BLINK_MIN_DAMAGE = 2.0F;
    public static final int BLINK_HORIZONTAL = 4;
    public static final int BLINK_VERTICAL = 2;

    /** Representative encoded-state ceiling asserted by the state tests. */
    public static final int MAX_STATE_BYTES = 512;

    private PoltergeistRules() {
    }

    /**
     * The complete Poltergeist phase set. There is deliberately no bind, attend, warn-for-owner,
     * fear, lament, or reward phase: those belong to the Spirit, Spectre and Banshee neighbours.
     */
    public enum Phase {
        LURK,
        RATTLE,
        MARK,
        LIFT,
        THROW,
        RECOVER
    }

    public enum EpisodeEnd {
        NONE,
        DIMENSION,
        TARGET_LOST,
        ROUTE_FAILURE,
        PATH_QUOTA,
        EXPIRED
    }

    /** The facts a runtime directly observed about the one marked target this decision. */
    public record TargetObservation(
        boolean present,
        boolean sameDimension,
        boolean valid,
        int episodeRemainingTicks,
        int routeFailures,
        int pathRequests
    ) {
    }

    // ---------------------------------------------------------------- episode retention

    /**
     * Exact episode-end policy. A dimension mismatch wins, then a lost or invalid target, then the
     * third route failure, then the exhausted path quota, then the loaded-time budget.
     */
    public static EpisodeEnd episodeEnd(final TargetObservation observation) {
        if (!observation.sameDimension()) {
            return EpisodeEnd.DIMENSION;
        }
        if (!observation.present() || !observation.valid()) {
            return EpisodeEnd.TARGET_LOST;
        }
        if (observation.routeFailures() >= ApparitionEpisodeRules.MAX_ROUTE_FAILURES) {
            return EpisodeEnd.ROUTE_FAILURE;
        }
        if (observation.pathRequests() >= MAX_EPISODE_PATH_REQUESTS) {
            return EpisodeEnd.PATH_QUOTA;
        }
        if (observation.episodeRemainingTicks() <= 0) {
            return EpisodeEnd.EXPIRED;
        }
        return EpisodeEnd.NONE;
    }

    public static boolean episodeStartAllowed(
        final int cooldownRemainingTicks,
        final boolean episodeActive
    ) {
        return cooldownRemainingTicks <= 0 && !episodeActive;
    }

    /**
     * The one phase every attack phase resumes as after a reload. No lift, velocity write, hit, or
     * bell ring can replay, because the only phase a saved episode can wake up in is the recovery
     * that closes it.
     */
    public static Phase phaseAfterLoad(final Phase stored) {
        return switch (stored) {
            case RATTLE, MARK, LIFT, THROW, RECOVER -> Phase.RECOVER;
            case LURK -> Phase.LURK;
        };
    }

    // ---------------------------------------------------------------- bands

    public static BandAction markBand(final double distanceSquared) {
        return ApparitionEpisodeRules.band(distanceSquared, MARK_BAND_MIN, MARK_BAND_MAX);
    }

    /** A lift is never applied to a target the disturbance never actually reached. */
    public static boolean liftAllowed(final double distanceSquared) {
        return distanceSquared <= LIFT_RANGE_SQUARED;
    }

    public static boolean throwHitAllowed(final int hits, final double propToTargetSquared) {
        return hits < MAX_THROW_HITS && propToTargetSquared <= THROW_HIT_RADIUS_SQUARED;
    }

    public static boolean bellRingAllowed(final int rings, final double distanceSquared) {
        return rings < MAX_BELL_RINGS && distanceSquared <= BELL_RING_RANGE_SQUARED;
    }

    // ---------------------------------------------------------------- rattle feedback

    /**
     * A pulse is due only when its remaining window actually elapsed while loaded and the
     * per-episode cap has not been reached.
     */
    public static boolean pulseDue(final int remainingIntervalTicks, final int emittedPulses) {
        return emittedPulses < MAX_RATTLE_PULSES && remainingIntervalTicks <= 0;
    }

    public static int rattlePulsesRemaining(final int emitted) {
        return Math.max(0, MAX_RATTLE_PULSES - Math.max(0, emitted));
    }

    // ---------------------------------------------------------------- damage reaction

    /**
     * The preserved PHASED blink, retained from the generic writer that used to own it: a hit of at
     * least two damage displaces the disturbance. It is a preserved capability rather than a new
     * one, and it is the only displacement in the package.
     */
    public static boolean blinkOnDamage(final float amount) {
        return amount >= BLINK_MIN_DAMAGE;
    }

    /** A struck Poltergeist abandons whatever attack phase it held instead of finishing it. */
    public static boolean damageReactionPreempts(final Phase phase) {
        return switch (phase) {
            case RATTLE, MARK, LIFT, THROW -> true;
            case LURK, RECOVER -> false;
        };
    }

    /** A Poltergeist never acquires a combat target: its only damage is the attributed prop hit. */
    public static boolean canAttack() {
        return false;
    }

    // ---------------------------------------------------------------- movement

    public static boolean pathRequestAllowed(
        final int remainingPathTicks,
        final int backoffRemainingTicks,
        final int spentPathRequests
    ) {
        return remainingPathTicks <= 0 && backoffRemainingTicks <= 0
            && spentPathRequests < MAX_EPISODE_PATH_REQUESTS;
    }

    // ---------------------------------------------------------------- priority

    /**
     * Frozen priority for this species: an escapable hazard preempts everything, then the damage
     * reaction, then the active disturbance phases, then idle lurking. Poltergeist has no binding,
     * attendance, or defence rung at all.
     */
    public static int priority(final Phase phase, final boolean hazard, final boolean damaged) {
        if (hazard) {
            return 0;
        }
        if (damaged) {
            return 1;
        }
        return switch (phase) {
            case THROW -> 2;
            case LIFT -> 3;
            case MARK -> 4;
            case RATTLE -> 5;
            case RECOVER -> 6;
            case LURK -> 7;
        };
    }

    public static boolean hazardPreempts(final Phase phase, final boolean escapableHazard) {
        return escapableHazard && priority(phase, true, false) < priority(phase, false, false);
    }

    // ---------------------------------------------------------------- durations

    /** The window a freshly entered phase is armed with. Never read from absolute world time. */
    public static int phaseWindowTicks(final Phase phase) {
        return switch (phase) {
            case LURK -> 0;
            case RATTLE -> RATTLE_TICKS;
            case MARK -> MARK_TICKS;
            case LIFT -> LIFT_TICKS;
            case THROW -> THROW_TICKS;
            case RECOVER -> RECOVER_TICKS;
        };
    }
}
