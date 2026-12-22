package com.kadamitas.warlockery.entity.behavior;

import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.Comparator;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class HazardEscapeRuntime {
    public enum Hazard {
        FIRE(5, 1.35), LAVA(2, 1.5), DROWNING(2, 1.5), CONTACT(5, 1.35);

        private final int retryTicks;
        private final double speed;

        Hazard(int retryTicks, double speed) {
            this.retryTicks = retryTicks;
            this.speed = speed;
        }

        public boolean affects(final CreatureKind kind) {
            return switch (kind) {
                case CAT, OWL, TOAD, FAMILIAR -> false;
                default -> (this != FIRE && this != LAVA) || !kind.isDemonic();
            };
        }
    }

    private static final int SEARCH_RADIUS = 10;

    private HazardEscapeRuntime() {
    }

    public static boolean tick(
        final Mob creature,
        final ServerLevel level,
        final CreatureKind kind
    ) {
        return detect(creature, level, hazard -> hazard.affects(kind))
            .map(hazard -> escape(creature, level, hazard))
            .orElse(false);
    }

    public static boolean tick(final Mob creature, final ServerLevel level) {
        return currentHazard(creature, level)
            .map(hazard -> escape(creature, level, hazard))
            .orElse(false);
    }

    public static Optional<Hazard> currentHazard(final Mob creature, final ServerLevel level) {
        return detect(creature, level, hazard -> true);
    }

    private static Optional<Hazard> detect(
        final Mob creature,
        final ServerLevel level,
        final Predicate<Hazard> eligible
    ) {
        if (creature.isInLava() && eligible.test(Hazard.LAVA)) {
            return Optional.of(Hazard.LAVA);
        }
        final boolean checkFire = eligible.test(Hazard.FIRE);
        if (checkFire && creature.isOnFire()) {
            return Optional.of(Hazard.FIRE);
        }
        // Nearby fire outranks drowning and contact, even when contact is encountered first.
        final boolean drowning = eligible.test(Hazard.DROWNING)
            && creature.isUnderWater() && creature.getAirSupply() < creature.getMaxAirSupply();
        final boolean checkContact = !drowning && eligible.test(Hazard.CONTACT);
        Hazard fallback = drowning ? Hazard.DROWNING : null;
        if (checkFire || checkContact) {
            final BlockPos origin = creature.blockPosition();
            // Most scans stay inside one chunk. Cross-border scans retain normal level lookups.
            final int x = origin.getX() & 15;
            final int z = origin.getZ() & 15;
            final BlockGetter blocks = x > 0 && x < 15 && z > 0 && z < 15 ? level.getChunkAt(origin) : level;
            BlockState last = null;
            BlockState previous = null;
            // Air and floor often repeat. Only reuse tag checks within this scan.
            for (final BlockPos position : BlockPos.betweenClosed(origin.offset(-1, -1, -1), origin.offset(1, 2, 1))) {
                final BlockState state = blocks.getBlockState(position);
                if (state == last || state == previous) continue;
                previous = last;
                last = state;
                if (checkFire && isFireOrLava(state)) {
                    return Optional.of(Hazard.FIRE);
                }
                if (checkContact && fallback == null && isContactHazard(state)) {
                    fallback = Hazard.CONTACT;
                    if (!checkFire) {
                        break;
                    }
                }
            }
        }
        return Optional.ofNullable(fallback);
    }

    static Optional<BlockPos> findSafeDestination(
        final Mob creature,
        final ServerLevel level,
        final Hazard hazard
    ) {
        return TacticalCombatRuntime.nearestReachable(creature, level, SEARCH_RADIUS,
            position -> isSafe(level, position, hazard));
    }

    static boolean isSafe(final ServerLevel level, final BlockPos position, final Hazard hazard) {
        if (!level.getFluidState(position).isEmpty() || !level.getFluidState(position.above()).isEmpty()) {
            return false;
        }
        final int proximity = hazard == Hazard.LAVA || hazard == Hazard.FIRE ? 2 : 1;
        for (final BlockPos candidate : BlockPos.betweenClosed(
            position.offset(-proximity, -1, -proximity), position.offset(proximity, 2, proximity)
        )) {
            final BlockState state = level.getBlockState(candidate);
            if (isFireOrLava(state) || isContactHazard(state)) {
                return false;
            }
        }
        return true;
    }

    private static boolean escape(final Mob creature, final ServerLevel level, final Hazard hazard) {
        if (creature.tickCount % hazard.retryTicks == 0) {
            findSafeDestination(creature, level, hazard).ifPresentOrElse(
                destination -> creature.getNavigation().moveTo(
                    destination.getX() + 0.5,
                    destination.getY(),
                    destination.getZ() + 0.5,
                    hazard.speed
                ),
                () -> moveAwayFromNearestHazard(creature, level, hazard)
            );
        }
        if (hazard == Hazard.LAVA || hazard == Hazard.DROWNING) {
            creature.getJumpControl().jump();
        }
        return true;
    }

    private static void moveAwayFromNearestHazard(
        final Mob creature,
        final ServerLevel level,
        final Hazard hazard
    ) {
        final Vec3 danger = nearestHazard(level, creature.blockPosition(), hazard)
            .map(Vec3::atCenterOf)
            .orElse(creature.position().subtract(0.0, 1.0, 0.0));
        Vec3 away = creature.position().subtract(danger).multiply(1.0, 0.0, 1.0);
        if (away.lengthSqr() < 1.0E-4) {
            away = new Vec3((creature.getId() & 1) == 0 ? 1.0 : -1.0, 0.0, 1.0);
        }
        final Vec3 destination = creature.position().add(away.normalize().scale(SEARCH_RADIUS));
        creature.getNavigation().moveTo(
            destination.x,
            Math.max(destination.y, creature.getY() + (hazard == Hazard.DROWNING ? 2.0 : 0.0)),
            destination.z,
            hazard.speed
        );
    }

    private static Optional<BlockPos> nearestHazard(
        final ServerLevel level,
        final BlockPos origin,
        final Hazard hazard
    ) {
        return BlockPos.betweenClosedStream(origin.offset(-2, -2, -2), origin.offset(2, 2, 2))
            .filter(position -> hazardousBlock(level, position, hazard))
            .map(BlockPos::immutable)
            .min(Comparator.comparingDouble(origin::distSqr));
    }

    private static boolean hazardousBlock(
        final ServerLevel level,
        final BlockPos position,
        final Hazard hazard
    ) {
        final BlockState state = level.getBlockState(position);
        return switch (hazard) {
            case FIRE -> isFireOrLava(state);
            case LAVA -> state.getFluidState().is(FluidTags.LAVA);
            case DROWNING -> state.getFluidState().is(FluidTags.WATER);
            case CONTACT -> isContactHazard(state);
        };
    }

    private static boolean isFireOrLava(final BlockState state) {
        return state.is(Blocks.FIRE)
            || state.is(Blocks.SOUL_FIRE)
            || state.is(Blocks.CAMPFIRE)
            || state.is(Blocks.SOUL_CAMPFIRE)
            || state.is(Blocks.MAGMA_BLOCK)
            || state.getFluidState().is(FluidTags.LAVA);
    }

    private static boolean isContactHazard(final BlockState state) {
        return state.is(WarlockeryTags.Blocks.CONTACT_HAZARDS);
    }
}
