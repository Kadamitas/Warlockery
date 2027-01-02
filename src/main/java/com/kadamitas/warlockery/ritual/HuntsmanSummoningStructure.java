package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.block.WickerBundleBlock;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.entity.guardian.ThornedPursuerEntity;
import com.kadamitas.warlockery.registry.ModEntities;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

public final class HuntsmanSummoningStructure {
    public static final int REQUIRED_BUNDLES = 4;

    private HuntsmanSummoningStructure() {
    }

    public static List<BlockPos> positions(final BlockPos center) {
        return List.of(
            center.offset(2, 0, 0),
            center.offset(-2, 0, 0),
            center.offset(0, 0, 2),
            center.offset(0, 0, -2)
        );
    }

    public static int completedBundles(final ServerLevel level, final BlockPos center) {
        return (int) positions(center).stream()
            .map(level::getBlockState)
            .filter(state -> state.getBlock() instanceof WickerBundleBlock)
            .filter(state -> state.getValue(WickerBundleBlock.BLOODIED))
            .count();
    }

    public static boolean ready(final int completedBundles) {
        return completedBundles >= REQUIRED_BUNDLES;
    }

    /** Keep the hunter off the effigy and its fire. The circle's four bundles leave diagonal gaps. */
    public static Optional<BlockPos> spawnPoint(final ServerLevel level, final BlockPos center) {
        final EntityType<?> type = ModEntities.ALL.get("thorned_pursuer").get();
        for (final Direction side : Direction.Plane.HORIZONTAL) {
            final BlockPos corner = center.relative(side, 2).relative(side.getClockWise(), 2);
            if (clear(level, corner, type)) return Optional.of(corner);
            final BlockPos outside = center.relative(side, 4);
            if (clear(level, outside, type)) return Optional.of(outside);
        }
        return Optional.empty();
    }

    /** Try the horn's random ground column, then the existing forward and circle fallbacks. */
    public static Optional<BlockPos> hornSpawnPoint(final ServerLevel level, final BlockPos origin,
                                                     final Direction facing) {
        final EntityType<?> type = ModEntities.ALL.get("thorned_pursuer").get();
        // A distant open site must not let the call escape through a low roof.
        // Check the calling column too, both on first use and at the end of the hold.
        final AABB clearance = new AABB(origin).expandTowards(0.0, 5.0, 0.0);
        if (level.getBlockCollisions(null, clearance).iterator().hasNext()) return Optional.empty();
        final BlockPos column = origin.offset(hornOffset(level), 0, hornOffset(level));
        if (level.isLoaded(column)) {
            BlockPos feet = column;
            while (feet.getY() < origin.getY() + 8 && !level.isEmptyBlock(feet)) feet = feet.above();
            while (feet.getY() > level.getMinY() && level.isEmptyBlock(feet.below())) feet = feet.below();
            if (clear(level, feet, type)) return Optional.of(feet);
        }
        final int first = level.getRandom().nextInt(7);
        for (int step = 0; step < 7; step++) {
            final int distance = 2 + (first + step) % 7;
            final BlockPos ahead = origin.relative(facing, distance);
            if (clear(level, ahead, type)) return Optional.of(ahead);
            if (clear(level, ahead.above(), type)) return Optional.of(ahead.above());
            if (clear(level, ahead.below(), type)) return Optional.of(ahead.below());
        }
        return spawnPoint(level, origin);
    }

    private static int hornOffset(final ServerLevel level) {
        // The original horn rolls each axis independently, skipping the four central columns.
        final int roll = level.getRandom().nextInt(13);
        return roll <= 6 ? roll - 8 : roll - 4;
    }

    private static boolean clear(final ServerLevel level, final BlockPos feet, final EntityType<?> type) {
        final AABB body = type.getSpawnAABB(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
        final BlockPos low = BlockPos.containing(body.getMinPosition());
        final BlockPos high = BlockPos.containing(body.getMaxPosition());
        final BlockPos floor = feet.below();
        if (!level.isInWorldBounds(floor) || !level.isInWorldBounds(high) || !level.hasChunksAt(low, high)
            || !level.getWorldBorder().isWithinBounds(low) || !level.getWorldBorder().isWithinBounds(high)) {
            return false;
        }
        final var support = level.getBlockState(floor);
        return support.isFaceSturdy(level, floor, Direction.UP) && !type.isBlockDangerous(support)
            && level.noCollision(null, body) && !level.containsAnyLiquid(body)
            && !BoundedEntityQuery.any(level, LivingEntity.class, body, living -> living.isAlive() && !living.isSpectator());
    }

    /** Flint and steel and Kindle share the same figure. A blocked summon must not fall back to ordinary fire. */
    public static InteractionResult igniteEffigy(final ServerLevel level, final Player player, final BlockPos pos) {
        if (!bloodied(level, pos)) return InteractionResult.PASS;
        if (!MagicBlockProtection.accessible(level, pos, player)) return InteractionResult.FAIL;
        for (Direction direction : List.of(Direction.EAST, Direction.SOUTH)) {
            for (int y = 0; y < 7; y++) {
                final int arm = y >= 2 && y <= 4 ? 1 : 0;
                for (int x = -arm; x <= 1 + arm; x++) {
                    final BlockPos foot = pos.below(y).relative(direction, -x);
                    if (matches(level, foot, direction)) {
                        return awaken(level, player, foot, direction) ? InteractionResult.SUCCESS : InteractionResult.FAIL;
                    }
                }
            }
        }
        return InteractionResult.PASS;
    }

    private static boolean bloodied(final ServerLevel level, final BlockPos pos) {
        if (!level.isInWorldBounds(pos) || !level.isLoaded(pos)) return false;
        final BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof WickerBundleBlock && state.getValue(WickerBundleBlock.BLOODIED);
    }

    // The two middle bundles run through all seven courses. Rows 2 to 4 have a bundle on each side.
    private static boolean matches(final ServerLevel level, final BlockPos foot, final Direction direction) {
        for (int y = 0; y < 7; y++) {
            final int arm = y >= 2 && y <= 4 ? 1 : 0;
            for (int x = -arm - 1; x <= 2 + arm; x++) {
                if (bloodied(level, foot.above(y).relative(direction, x)) != (x >= -arm && x <= 1 + arm)) return false;
            }
        }
        return !bloodied(level, foot.above(7)) && !bloodied(level, foot.above(7).relative(direction));
    }

    private static boolean awaken(final ServerLevel level, final Player player, final BlockPos foot,
        final Direction direction) {
        final List<BlockPos> burning = new ArrayList<>(12);
        for (int y : new int[]{0, 1, 2, 3, 6}) {
            burning.add(foot.above(y));
            burning.add(foot.above(y).relative(direction));
        }
        burning.add(foot.above(4).relative(direction, -1));
        burning.add(foot.above(4).relative(direction, 2));
        for (BlockPos pos : burning) {
            if (!MagicBlockProtection.mayReplace(level, pos, player)) return false;
        }
        final var site = spawnPoint(level, foot);
        if (site.isEmpty()) return false;
        if (!(ModEntities.ALL.get("thorned_pursuer").get().create(level, EntitySpawnReason.EVENT) instanceof ThornedPursuerEntity pursuer)) {
            return false;
        }
        final BlockPos feet = site.orElseThrow();
        pursuer.snapTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, player.getYRot() + 180.0F, 0.0F);
        pursuer.setPersistenceRequired();
        pursuer.beginWickerEntrance();
        if (!level.addFreshEntity(pursuer)) return false;
        burning.forEach(pos -> level.setBlockAndUpdate(pos, Blocks.FIRE.defaultBlockState()));
        level.sendParticles(ParticleTypes.POOF, foot.getX() + 0.5, foot.getY(), foot.getZ() + 0.5, 120, 0.5, 1.0, 0.5, 0.0);
        return true;
    }

    public static boolean summon(final ServerLevel level, final BlockPos center) {
        if (!ready(completedBundles(level, center))) return false;
        final var site = spawnPoint(level, center);
        if (site.isEmpty()) return false;
        final var hunter = ModEntities.ALL.get("thorned_pursuer").get().create(level, EntitySpawnReason.COMMAND);
        if (hunter == null) return false;
        final BlockPos feet = site.orElseThrow();
        hunter.snapTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
        if (!level.addFreshEntity(hunter)) return false;
        clearBundles(level, center);
        return true;
    }

    public static boolean consume(final ServerLevel level, final BlockPos center) {
        if (!ready(completedBundles(level, center))) {
            return false;
        }
        clearBundles(level, center);
        return true;
    }

    private static void clearBundles(final ServerLevel level, final BlockPos center) {
        positions(center).forEach(position -> level.setBlockAndUpdate(position, Blocks.AIR.defaultBlockState()));
    }
}
