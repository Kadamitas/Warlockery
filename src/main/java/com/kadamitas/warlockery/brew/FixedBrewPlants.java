package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.brew.BrewRuntime.ImpactResult;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

final class FixedBrewPlants {
    private static final List<Direction> SIDES = List.of(Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH);

    private FixedBrewPlants() {
    }

    static ImpactResult webs(final BrewImpact c) {
        final BlockPos origin = FixedBrewRuntime.placement(c);
        final boolean enhanced = FixedBrewRuntime.enhanced(c);
        int placed = 0;
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (enhanced || x == 0 || z == 0) {
                    placed += place(c, origin.offset(x, 0, z), Blocks.COBWEB.defaultBlockState());
                }
            }
        }
        placed += place(c, origin.above(), Blocks.COBWEB.defaultBlockState());
        placed += place(c, origin.below(), Blocks.COBWEB.defaultBlockState());
        return ImpactResult.blocks(placed);
    }

    static ImpactResult vines(final BrewImpact c) {
        final BlockHitResult hit = FixedBrewRuntime.block(c);
        if (hit == null || !hit.getDirection().getAxis().isHorizontal()) {
            return ImpactResult.ZERO;
        }
        final ServerLevel level = c.level();
        final Direction face = hit.getDirection();
        final BlockState vine = Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(face.getOpposite()), true);
        final int reach = FixedBrewRuntime.enhanced(c) ? 2 : 1;
        int placed = 0;
        for (Direction vertical : List.of(Direction.DOWN, Direction.UP)) {
            final boolean down = vertical == Direction.DOWN;
            BlockPos wall = down ? hit.getBlockPos() : hit.getBlockPos().above();
            while (!level.isOutsideBuildHeight(wall)) {
                final int steps = down && wall.getY() == hit.getBlockPos().getY() ? 1 : reach;
                for (int step = 0; step < steps; step++) {
                    if (FixedBrewTerrain.solid(level.getBlockState(wall)) && (!down || open(level, wall.relative(face)))) {
                        break;
                    }
                    wall = wall.relative(down ? face : face.getOpposite());
                }
                final BlockPos cell = wall.relative(face);
                if (!FixedBrewTerrain.solid(level.getBlockState(wall)) || !open(level, cell)
                    || !FixedBrewTerrain.allowed(c, cell)) {
                    break;
                }
                placed += level.setBlockAndUpdate(cell, vine) ? 1 : 0;
                wall = wall.relative(vertical);
            }
        }
        return FixedBrewRuntime.accepted(placed);
    }

    private static boolean open(final ServerLevel level, final BlockPos pos) {
        final BlockState state = level.getBlockState(pos);
        return !FixedBrewTerrain.solid(state) || state.is(BlockTags.LEAVES);
    }

    static ImpactResult thorns(final BrewImpact c) {
        final boolean enhanced = FixedBrewRuntime.enhanced(c);
        final Entity victim = FixedBrewRuntime.victim(c);
        if (victim != null) {
            int count = 0;
            for (Direction side : SIDES) {
                final int planted = cactus(c, victim.blockPosition().relative(side), enhanced ? 2 : 1);
                if (planted < 0) {
                    return ImpactResult.ZERO;
                }
                count += planted;
            }
            return FixedBrewRuntime.accepted(count);
        }
        final BlockHitResult hit = FixedBrewRuntime.block(c);
        if (hit == null || hit.getDirection() != Direction.UP && !c.level().getBlockState(hit.getBlockPos()).is(Blocks.CACTUS)) {
            return ImpactResult.ZERO;
        }
        final int planted = cactus(c, hit.getBlockPos(), enhanced ? 4 : 3);
        return planted < 0 ? ImpactResult.ZERO : FixedBrewRuntime.accepted(planted);
    }

    private static int cactus(final BrewImpact c, final BlockPos cell, final int height) {
        final ServerLevel level = c.level();
        BlockPos base = FixedBrewTerrain.solid(level.getBlockState(cell)) ? cell : cell.below();
        final BlockState state = level.getBlockState(base);
        int placed = 0;
        if (state.is(Blocks.CACTUS)) {
            while (level.getBlockState(base.above()).is(Blocks.CACTUS)) {
                base = base.above();
            }
        } else if (!FixedBrewTerrain.allowed(c, base) || !FixedBrewTerrain.solid(state)
            || !(state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(BlockTags.MINEABLE_WITH_PICKAXE) || state.is(BlockTags.MINEABLE_WITH_SHOVEL)
                || state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS) || state.is(BlockTags.LEAVES))) {
            return -1;
        } else if (!state.is(Blocks.SAND)) {
            placed += level.setBlockAndUpdate(base, Blocks.SAND.defaultBlockState()) ? 1 : 0;
        }
        for (int y = 1; y <= height; y++) {
            if (place(c, base.above(y), Blocks.CACTUS.defaultBlockState()) == 0) {
                break;
            }
            placed++;
        }
        return placed;
    }

    static ImpactResult sprout(final BrewImpact c) {
        final BlockHitResult hit = FixedBrewRuntime.block(c);
        if (hit == null) {
            return ImpactResult.ZERO;
        }
        final ServerLevel level = c.level();
        final Direction face = hit.getDirection();
        final BlockPos root = hit.getBlockPos();
        return FixedBrewRuntime.accepted(BrewBranchGrowth.extend(level, root, face, FixedBrewRuntime.enhanced(c) ? 20 : 15,
            AABB.ofSize(c.center(), 0.25, 4.25, 0.25), c.owner(), true));
    }

    private static int place(final BrewImpact c, final BlockPos pos, final BlockState state) {
        final ServerLevel level = c.level();
        return level.isLoaded(pos) && !FixedBrewTerrain.solid(level.getBlockState(pos)) && FixedBrewTerrain.allowed(c, pos)
            && level.setBlockAndUpdate(pos, state) ? 1 : 0;
    }
}
