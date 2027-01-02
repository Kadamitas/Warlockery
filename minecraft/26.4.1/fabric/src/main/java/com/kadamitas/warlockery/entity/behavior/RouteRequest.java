package com.kadamitas.warlockery.entity.behavior;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;

/** Navigation retry timing in loaded ticks. A failed search consumes the same attempt as a failed path. */
public record RouteRequest(Cadence cadence, int consecutiveFailures, int backoffRemaining) {

    public RouteRequest {
        if (cadence == null) {
            throw new IllegalArgumentException("a route request needs a cadence");
        }
        consecutiveFailures = Math.max(0, consecutiveFailures);
        backoffRemaining = Math.max(0, backoffRemaining);
    }

    /** How long to wait after a run of failures. Geometric growth, clamped. */
    public record RouteBackoff(int failuresBeforeBackoff, int baseTicks, int maxTicks) {

        public RouteBackoff {
            if (failuresBeforeBackoff < 1 || baseTicks < 1 || maxTicks < baseTicks) {
                throw new IllegalArgumentException(
                    "a backoff policy needs at least one failure before it engages, a positive base"
                        + " and a maximum no smaller than the base");
            }
        }

        /** Whether this many consecutive failures is enough to stop requesting for a while. */
        public boolean engagedAt(final int failures) {
            return failures >= failuresBeforeBackoff;
        }

        /** The backoff window after this many consecutive failures, zero while not engaged. */
        public int windowAfter(final int failures) {
            if (!engagedAt(failures)) {
                return 0;
            }
            final int doublings = Math.min(failures - failuresBeforeBackoff, 30);
            final long window = (long) baseTicks << doublings;
            return (int) Math.min(window, maxTicks);
        }
    }

    public static RouteRequest every(final int period) {
        return new RouteRequest(Cadence.every(period), 0, 0);
    }

    /** Whether a request may be made now: the cadence is due and no backoff is running. */
    public boolean mayRequest() {
        return cadence.due() && backoffRemaining == 0;
    }

    /** Advances one loaded tick. */
    public RouteRequest step() {
        if (mayRequest()) return this;
        return new RouteRequest(cadence.step(), consecutiveFailures,
            Ticks.decrementLoaded(backoffRemaining));
    }

    /** Records an accepted route: cadence armed, failure run cleared, backoff dropped. */
    public RouteRequest succeeded() {
        return new RouteRequest(cadence.arm(), 0, 0);
    }

    /**
     * Records a failed route. The cadence is armed whatever the reason, which is the property the
     * hand-rolled versions lost when they armed inside the success branch.
     */
    public RouteRequest failed(final RouteBackoff policy) {
        final int failures = consecutiveFailures + 1;
        return new RouteRequest(cadence.arm(), failures, policy.windowAfter(failures));
    }

    public RouteRequest afterAttempt(final boolean accepted, final RouteBackoff policy) {
        return accepted ? succeeded() : failed(policy);
    }

    /** Retain path progress and stuck detection when the target block has not changed. */
    public static boolean continuePath(final Mob mob, final BlockPos destination, final double speed) {
        final var navigation = mob.getNavigation();
        final var path = navigation.getPath();
        if (path == null || path.isDone() || !path.canReach() || navigation.isStuck()
            || !destination.equals(path.getTarget())) return false;
        navigation.setSpeedModifier(speed);
        return true;
    }

    public static boolean moveToReachable(final Mob mob, final BlockPos destination, final double speed) {
        if (continuePath(mob, destination, speed)) return true;
        final var navigation = mob.getNavigation();
        final var path = navigation.createPath(destination, 0);
        return path != null && path.canReach() && navigation.moveTo(path, speed);
    }
}
