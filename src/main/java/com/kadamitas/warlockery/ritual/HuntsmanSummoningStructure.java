package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.block.WickerBundleBlock;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.registry.ModEntities;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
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

    /** The horn has no effigy. First look ahead on the player's footing, including single steps. */
    public static Optional<BlockPos> hornSpawnPoint(final ServerLevel level, final BlockPos origin,
                                                     final Direction facing) {
        final EntityType<?> type = ModEntities.ALL.get("thorned_pursuer").get();
        // A distant open site must not let the call escape through a low roof.
        // Check the calling column too, both on first use and at the end of the hold.
        final AABB clearance = new AABB(origin).expandTowards(0.0, 5.0, 0.0);
        if (level.getBlockCollisions(null, clearance).iterator().hasNext()) return Optional.empty();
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
