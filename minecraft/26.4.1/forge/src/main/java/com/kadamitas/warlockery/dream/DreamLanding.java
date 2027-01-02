package com.kadamitas.warlockery.dream;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Keep the traveler's column. Check the higher opening first when two floors are equally close. */
public final class DreamLanding {
    private DreamLanding() {}

    public static Optional<Vec3> column(final ServerLevel level, final BlockPos origin, final ServerPlayer player) {
        if (!level.getWorldBorder().isWithinBounds(origin)) return Optional.empty();
        level.getChunkAt(origin);
        final int low = level.getMinY() + 1;
        final int high = level.getMaxY() - 1;
        final int start = Math.clamp(origin.getY(), low, high);
        for (int distance = 0; start + distance <= high || start - distance >= low; distance++) {
            for (int sign = 1; sign >= -1; sign -= 2) {
                if (distance == 0 && sign < 0) continue;
                final int height = start + sign * distance;
                if (height < low || height > high) continue;
                final BlockPos feet = new BlockPos(origin.getX(), height, origin.getZ());
                if (!open(level, feet)) continue;
                final Vec3 point = Vec3.atBottomCenterOf(feet).add(0, 0.1, 0);
                if (level.noCollision(player, player.getBoundingBox().move(point.subtract(player.position())))) {
                    return Optional.of(point);
                }
            }
        }
        return Optional.empty();
    }

    static boolean open(final ServerLevel level, final BlockPos feet) {
        if (!level.isInWorldBounds(feet) || !level.isInWorldBounds(feet.above())
            || !level.isEmptyBlock(feet) || !level.isEmptyBlock(feet.above())) return false;
        final BlockPos floor = feet.below();
        final var state = level.getBlockState(floor);
        return !state.isAir() && !state.getFluidState().is(FluidTags.LAVA) && !state.is(BlockTags.FIRE)
            && !state.is(Blocks.MAGMA_BLOCK) && !state.is(Blocks.CACTUS) && !state.is(Blocks.POWDER_SNOW)
            && !state.is(BlockTags.CAMPFIRES)
            && (!state.getCollisionShape(level, floor).isEmpty() || state.getFluidState().is(FluidTags.WATER));
    }

    /** Entry and rescue must also work if an entire column is solid or void. Never clear terrain. */
    public static Optional<Vec3> near(final ServerLevel level, final BlockPos origin, final ServerPlayer player) {
        final var home = column(level, origin, player);
        if (home.isPresent()) return home;
        for (int radius = 1; radius <= 3; radius++) {
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                final var alternative = column(level, origin.relative(direction, radius), player);
                if (alternative.isPresent()) return alternative;
            }
        }
        return Optional.empty();
    }
}
