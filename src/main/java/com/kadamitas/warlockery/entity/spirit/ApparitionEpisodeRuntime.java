package com.kadamitas.warlockery.entity.spirit;

import com.kadamitas.warlockery.entity.behavior.RouteRequest;
import com.kadamitas.warlockery.entity.behavior.ScanEnvelope;
import com.kadamitas.warlockery.entity.behavior.Ticks;
import com.kadamitas.warlockery.entity.spirit.ApparitionEpisodeRules.RouteLedger;
import com.kadamitas.warlockery.entity.spirit.ApparitionEpisodeRules.Subject;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Shared searches and navigation for spirits. Each species chooses when and where to move. */
public final class ApparitionEpisodeRuntime {

    private ApparitionEpisodeRuntime() {
    }

    // ---------------------------------------------------------------- world facts

    public static String dimensionOf(final ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    public static Optional<ServerPlayer> resolvePlayer(final ServerLevel level, final UUID id) {
        final var resolved = level.getPlayerByUUID(id);
        return resolved instanceof ServerPlayer player && player.level() == level && player.isAlive()
            ? Optional.of(player)
            : Optional.empty();
    }

    static boolean isHazardBlock(final BlockState state) {
        return state.is(Blocks.FIRE)
            || state.is(Blocks.SOUL_FIRE)
            || state.is(Blocks.CAMPFIRE)
            || state.is(Blocks.SOUL_CAMPFIRE)
            || state.is(Blocks.LAVA)
            || state.is(WarlockeryTags.Blocks.CONTACT_HAZARDS);
    }

    static boolean footprintLoaded(final ServerLevel level, final AABB box) {
        return level.hasChunksAt(Mth.floor(box.minX), Mth.floor(box.minZ),
            Mth.floor(box.maxX), Mth.floor(box.maxZ));
    }

    /**
     * Bounded local hazard observation over the 3 x 3 x 3 contact neighbourhood. Reads stop at the
     * declared ceiling and an unloaded footprint is never forced: it simply reports no hazard.
     */
    public static boolean observeHazard(
        final Mob apparition,
        final ServerLevel level
    ) {
        if (apparition.isOnFire() || apparition.isInLava()) {
            return true;
        }
        if (apparition.isUnderWater()
            && apparition.getAirSupply() < apparition.getMaxAirSupply()) {
            return true;
        }
        if (!footprintLoaded(level, apparition.getBoundingBox().inflate(1.0D))) {
            return false;
        }
        final BlockPos center = apparition.blockPosition();
        int reads = 0;
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (reads >= ApparitionEpisodeRules.MAX_HAZARD_READS) {
                        return false;
                    }
                    reads++;
                    cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    if (isHazardBlock(level.getBlockState(cursor))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- destination sweep

    /** The mutable sweep cursor an apparition carries so successive sweeps rotate its far page. */
    public static final class SweepCursor {
        private static final int UNSEEDED = Integer.MIN_VALUE;

        private int value = UNSEEDED;

        public void reset() {
            value = UNSEEDED;
        }

        List<BlockPos> next(final UUID id, final ScanEnvelope envelope, final int cap) {
            if (value == UNSEEDED) {
                value = Ticks.stableOffset(id, envelope.tailSize(cap));
            }
            final List<BlockPos> window = envelope.window(cap, value);
            value = envelope.advanceCursor(cap, value);
            return window;
        }
    }

    static Optional<BlockPos> findSafeDestination(
        final Mob mob, final ServerLevel level, final BlockPos center,
        final int horizontalRadius, final int verticalRadius, final int candidateBudget,
        final Optional<Vec3> awayFrom, final boolean avoidHazards
    ) {
        final List<BlockPos> offsets = ApparitionEpisodeRules.safeSearchOffsets(
            mob.getUUID(), horizontalRadius, verticalRadius, candidateBudget
        );
        return bestDestination(mob, level, center, offsets, awayFrom, avoidHazards);
    }

    private static Optional<BlockPos> findDestination(
        final Mob mob, final ServerLevel level, final BlockPos center,
        final int horizontalRadius, final int verticalRadius, final SweepCursor cursor,
        final Optional<Vec3> awayFrom, final boolean avoidHazards
    ) {
        final ScanEnvelope envelope = ScanEnvelope.of(Math.max(0, horizontalRadius), Math.max(0, verticalRadius));
        final int cap = ApparitionEpisodeRules.MAX_DESTINATION_READS
            / ApparitionEpisodeRules.READS_PER_DESTINATION_CANDIDATE;
        return bestDestination(mob, level, center, cursor.next(mob.getUUID(), envelope, cap),
            awayFrom, avoidHazards);
    }

    private static Optional<BlockPos> bestDestination(
        final Mob mob, final ServerLevel level, final BlockPos center, final List<BlockPos> offsets,
        final Optional<Vec3> awayFrom, final boolean avoidHazards
    ) {
        final BlockPos origin = mob.blockPosition();
        int remaining = ApparitionEpisodeRules.MAX_DESTINATION_READS;
        BlockPos best = null;
        boolean bestSafe = false;
        double bestSeparation = Double.NEGATIVE_INFINITY;
        double bestDistance = Double.POSITIVE_INFINITY;
        final var dimensions = mob.getType().getDimensions();
        final Vec3 threat = awayFrom.orElse(null);
        for (final BlockPos offset : offsets) {
            if (remaining < ApparitionEpisodeRules.READS_PER_DESTINATION_CANDIDATE) break;
            final BlockPos candidate = center.offset(offset);
            if (candidate.equals(origin)) continue;
            remaining -= ApparitionEpisodeRules.READS_PER_DESTINATION_CANDIDATE;

            // Rank by separation, safety, distance and finally the signed packed position.
            // Charge every candidate, but skip world queries if even a safe result would lose.
            final double separation = threat == null ? 0.0D : Vec3.atCenterOf(candidate).distanceToSqr(threat);
            final int order = Double.compare(separation, bestSeparation);
            if (order < 0) continue;
            final double distance = candidate.distSqr(origin);
            final boolean closer = best == null || distance < bestDistance
                || distance == bestDistance && candidate.asLong() < best.asLong();
            if (order == 0 && bestSafe && !closer) continue;

            final AABB box = dimensions.makeBoundingBox(Vec3.atBottomCenterOf(candidate));
            if (!level.getWorldBorder().isWithinBounds(box) || !footprintLoaded(level, box)) continue;
            final BlockState block = level.getBlockState(candidate);
            final var fluid = level.getFluidState(candidate);
            if (block.is(Blocks.LAVA) || fluid.is(FluidTags.LAVA)) continue;
            final boolean safe = !isHazardBlock(block) && fluid.isEmpty();
            if (!safe && (avoidHazards || order == 0 && (bestSafe || !closer))) continue;
            if (!level.noCollision(mob, box)) continue;
            best = candidate;
            bestSafe = safe;
            bestSeparation = separation;
            bestDistance = distance;
        }
        return Optional.ofNullable(best);
    }

    // ---------------------------------------------------------------- routing

    /** Failed searches and rejected paths use the same retry policy. */
    static RouteLedger attemptRoute(Mob apparition, Optional<BlockPos> destination, double speed, int failures) {
        final boolean accepted = destination.isPresent()
            && RouteRequest.moveToReachable(apparition, destination.get(), speed);
        int next = accepted ? 0 : Math.clamp(failures + 1, 0, ApparitionEpisodeRules.MAX_ROUTE_FAILURES);
        int retry = 0;
        if (ApparitionEpisodeRules.routeExhausted(next)) {
            apparition.getNavigation().stop();
            retry = ApparitionEpisodeRules.ROUTE_BACKOFF_TICKS;
        }
        return new RouteLedger(ApparitionEpisodeRules.PATH_INTERVAL_TICKS, next, retry);
    }

    static RouteLedger sweepAndRoute(
        final Mob apparition,
        final ServerLevel level,
        final BlockPos center,
        final int horizontalRadius,
        final int verticalRadius,
        final SweepCursor cursor,
        final RouteLedger ledger,
        final Optional<Vec3> awayFrom,
        final boolean avoidHazards,
        final double speed
    ) {
        if (!ApparitionEpisodeRules.pathRequestAllowed(
            ledger.pathCooldownTicks(), ledger.routeRetryTicks()
        )) {
            return ledger;
        }
        final Optional<BlockPos> destination = findDestination(
            apparition, level, center, horizontalRadius, verticalRadius, cursor,
            awayFrom, avoidHazards
        );
        return attemptRoute(apparition, destination, speed, ledger.routeFailures());
    }

    /** Count every player in range before filtering, and charge sight checks separately. */
    static Subject nearestVisiblePlayer(Mob apparition, ServerLevel level, double rangeSquared) {
        UUID nearest = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        int visited = 0;
        int sightChecks = 0;
        for (ServerPlayer player : level.players()) {
            if (visited >= ApparitionEpisodeRules.MAX_PLAYER_CANDIDATES) break;
            double distance = apparition.distanceToSqr(player);
            if (distance > rangeSquared) continue;
            visited++;
            if (!player.isAlive() || player.level() != level || player.isCreative() || player.isSpectator()
                    || player.isInvulnerable() || !(distance <= rangeSquared)
                    || sightChecks >= ApparitionEpisodeRules.MAX_LINE_OF_SIGHT_CHECKS) continue;
            sightChecks++;
            if (!apparition.getSensing().hasLineOfSight(player)) continue;
            UUID id = player.getUUID();
            int comparison = Double.compare(distance, bestDistance);
            if (nearest == null || comparison < 0 || comparison == 0 && id.compareTo(nearest) < 0) {
                nearest = id;
                bestDistance = distance;
            }
        }
        return nearest == null ? Subject.none() : new Subject(Optional.of(nearest), Optional.of(dimensionOf(level)));
    }
}
