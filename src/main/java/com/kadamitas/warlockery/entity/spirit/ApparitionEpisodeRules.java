package com.kadamitas.warlockery.entity.spirit;

import com.kadamitas.warlockery.entity.behavior.Ticks;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

/** Shared spirit movement, hazard limits, and candidate ordering. */
public final class ApparitionEpisodeRules {
    /** Ordinary bounded movement speed for either apparition. */
    public static final double ROUTE_SPEED = 1.0D;
    /** Hazard escape speed. Faster than an ordinary approach, still an ordinary navigation. */
    public static final double ESCAPE_SPEED = 1.2D;

    public static final int PATH_INTERVAL_TICKS = 20;
    public static final int MAX_ROUTE_FAILURES = 3;
    public static final int ROUTE_BACKOFF_TICKS = 100;

    public static final int HAZARD_INTERVAL_TICKS = 20;
    /** Exact read ceiling of the 3 x 3 x 3 contact neighbourhood. */
    public static final int MAX_HAZARD_READS = 27;

    /**
     * The honest worst-case read cost of one destination candidate: the world-border test, the four
     * chunk-presence tests, the block state, the fluid state and the collision sweep. Charged before
     * a candidate may be filtered, so the ceiling bounds the real cost rather than the accepted
     * minority.
     */
    public static final int READS_PER_DESTINATION_CANDIDATE = 8;
    /** Charged-read ceiling of one bounded destination sweep. */
    public static final int MAX_DESTINATION_READS = 256;

    /** Players examined by one appointment sweep before it stops, qualified or not. */
    public static final int MAX_PLAYER_CANDIDATES = 8;
    /** Line-of-sight walks one appointment sweep may spend. Sensing caches these per tick. */
    public static final int MAX_LINE_OF_SIGHT_CHECKS = 4;

    private ApparitionEpisodeRules() {
    }

    /** A saved player identity is usable only when both the UUID and dimension are present. */
    public record Subject(Optional<UUID> id, Optional<String> dimension) {
        private static final Subject NONE = new Subject(Optional.empty(), Optional.empty());

        public Subject {
            if (id.isEmpty() || dimension.isEmpty() || dimension.orElseThrow().isBlank()) {
                id = Optional.empty();
                dimension = Optional.empty();
            }
        }

        static Subject none() { return NONE; }

        boolean present() { return id.isPresent(); }
    }

    // ---------------------------------------------------------------- route policy

    /** The three route facts an apparition carries. Never a live path and never a destination. */
    public record RouteLedger(int pathCooldownTicks, int routeFailures, int routeRetryTicks) {
        public RouteLedger {
            pathCooldownTicks = Ticks.clampRemaining(pathCooldownTicks, PATH_INTERVAL_TICKS);
            routeFailures = Math.clamp(routeFailures, 0, MAX_ROUTE_FAILURES);
            routeRetryTicks = Ticks.clampRemaining(routeRetryTicks, ROUTE_BACKOFF_TICKS);
        }

        RouteLedger step() {
            if (pathCooldownTicks == 0 && routeRetryTicks == 0) return this;
            return new RouteLedger(Ticks.decrementLoaded(pathCooldownTicks), routeFailures,
                Ticks.decrementLoaded(routeRetryTicks));
        }
    }

    /** Episode timers shared by the three flyers that track path cooldowns in transient state. */
    public record EpisodeCadence(int cooldownTicks, int routeFailures, int routeRetryTicks) {
        static final EpisodeCadence READY = new EpisodeCadence(0, 0, 0);

        public EpisodeCadence {
            routeFailures = Math.clamp(routeFailures, 0, MAX_ROUTE_FAILURES);
            routeRetryTicks = Ticks.clampRemaining(routeRetryTicks, ROUTE_BACKOFF_TICKS);
        }

        EpisodeCadence bounded(int maximum) {
            int bounded = Ticks.clampRemaining(cooldownTicks, maximum);
            return bounded == cooldownTicks ? this : new EpisodeCadence(bounded, routeFailures, routeRetryTicks);
        }

        EpisodeCadence step() {
            if (cooldownTicks == 0 && routeRetryTicks == 0) return this;
            return new EpisodeCadence(Ticks.decrementLoaded(cooldownTicks), routeFailures,
                Ticks.decrementLoaded(routeRetryTicks));
        }

        EpisodeCadence afterRoute(RouteLedger route) {
            if (routeFailures == route.routeFailures() && routeRetryTicks == route.routeRetryTicks()) return this;
            return new EpisodeCadence(cooldownTicks, route.routeFailures(), route.routeRetryTicks());
        }

        void write(CompoundTag tag, String cooldownKey) {
            tag.putInt(cooldownKey, cooldownTicks);
            tag.putInt("RouteFail", routeFailures);
            tag.putInt("RouteRetry", routeRetryTicks);
        }

        static EpisodeCadence read(CompoundTag tag, String cooldownKey) {
            return new EpisodeCadence(tag.getIntOr(cooldownKey, 0),
                tag.getIntOr("RouteFail", 0), tag.getIntOr("RouteRetry", 0));
        }
    }

    public static boolean pathRequestAllowed(
        final int remainingPathTicks,
        final int backoffRemainingTicks
    ) {
        return remainingPathTicks <= 0 && backoffRemainingTicks <= 0;
    }

    public static boolean routeExhausted(final int failures) {
        return failures >= MAX_ROUTE_FAILURES;
    }

    // ---------------------------------------------------------------- envelope sweeps

    public enum BandAction { APPROACH, WITHDRAW, HOLD }

    static BandAction band(final double distanceSquared, final int min, final int max) {
        if (distanceSquared > (double) max * max) {
            return BandAction.APPROACH;
        }
        return distanceSquared < (double) min * min ? BandAction.WITHDRAW : BandAction.HOLD;
    }

    private static final int[][] COMPASS = {
        {1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, -1}, {1, -1}, {-1, 1}
    };
    static final int MAX_SAFE_CANDIDATES = 3 * COMPASS.length;

    // The three wandering spirits use the same eight immutable rotations. No world data is retained.
    static final int WANDER_RADIUS_HORIZONTAL = 6;
    static final int WANDER_RADIUS_VERTICAL = 3;
    static final int MAX_WANDER_CANDIDATES = 12;
    private static final List<List<BlockPos>> WANDER_OFFSETS = IntStream.range(0, COMPASS.length)
        .mapToObj(rotation -> offsets(rotation, WANDER_RADIUS_HORIZONTAL, WANDER_RADIUS_VERTICAL, MAX_WANDER_CANDIDATES)
            .stream()
            // Order only the already capped candidates. The final tie-break uses world positions.
            .sorted(Comparator.comparingDouble((BlockPos offset) -> offset.distSqr(BlockPos.ZERO))
                .thenComparingLong(BlockPos::asLong))
            .toList())
        .toList();

    static List<BlockPos> safeSearchOffsets(UUID id, int horizontalRadius, int verticalRadius, int budget) {
        final int rotation = Ticks.stableOffset(id, COMPASS.length);
        if (horizontalRadius == WANDER_RADIUS_HORIZONTAL && verticalRadius == WANDER_RADIUS_VERTICAL
                && budget == MAX_WANDER_CANDIDATES) return WANDER_OFFSETS.get(rotation);
        return offsets(rotation, horizontalRadius, verticalRadius, budget);
    }

    /** Visit the outer ring at level and alternating heights, then the half-radius ring. */
    private static List<BlockPos> offsets(int rotation, int horizontalRadius, int verticalRadius, int budget) {
        final int full = Math.max(1, horizontalRadius);
        final int half = Math.max(1, horizontalRadius / 2);
        final int vertical = Math.max(0, verticalRadius);
        final int cap = Math.clamp(budget, 0, MAX_SAFE_CANDIDATES);
        final LinkedHashSet<BlockPos> offsets = new LinkedHashSet<>();
        for (int index = 0; index < MAX_SAFE_CANDIDATES && offsets.size() < cap; index++) {
            final int[] direction = COMPASS[(index + rotation) % COMPASS.length];
            final int layer = index / COMPASS.length;
            final int radius = layer == 2 ? half : full;
            final int dy = layer == 1 ? (index % 2 == 0 ? vertical : -vertical) : 0;
            offsets.add(new BlockPos(direction[0] * radius, dy, direction[1] * radius));
        }
        return List.copyOf(offsets);
    }
}
