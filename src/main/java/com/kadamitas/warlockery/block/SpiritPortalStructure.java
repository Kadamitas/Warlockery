package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.registry.ModBlocks;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public final class SpiritPortalStructure {
    private SpiritPortalStructure() {
    }

    public static Optional<Layout> find(final LevelReader level, final BlockPos flowingSpirit) {
        final boolean x = snow(level, flowingSpirit.west()) || snow(level, flowingSpirit.east());
        final boolean z = snow(level, flowingSpirit.north()) || snow(level, flowingSpirit.south());
        if (x == z) return Optional.empty();
        final Direction right = x ? Direction.EAST : Direction.SOUTH;
        final BlockPos left = flowingSpirit.relative(right.getOpposite());
        final Layout candidate = layout(snow(level, left) ? flowingSpirit : left, right);
        if (!candidate.frame().stream().allMatch(pos -> snow(level, pos))) return Optional.empty();
        final Block spirit = ModBlocks.ALL.get("spiritflowing").get();
        return candidate.interior().stream().allMatch(pos -> level.isEmptyBlock(pos)
            || level.getBlockState(pos).is(spirit)) ? Optional.of(candidate) : Optional.empty();
    }

    private static boolean snow(final LevelReader level, final BlockPos pos) {
        return level.hasChunkAt(pos) && level.getBlockState(pos).is(Blocks.SNOW_BLOCK);
    }

    static void open(final Level level, final Layout layout) {
        final var cells = layout.interior();
        final Direction.Axis axis = cells.get(0).getX() == cells.get(1).getX() ? Direction.Axis.Z : Direction.Axis.X;
        final var portal = ModBlocks.ALL.get("spiritportal").get().defaultBlockState()
            .setValue(SpiritPortalBlock.AXIS, axis);
        // Install the four joined pieces without asking a half-built frame to validate itself.
        for (int index = 0; index < cells.size(); index++) {
            final var state = portal.setValue(SpiritPortalBlock.LEFT, index % 2 == 1)
                .setValue(SpiritPortalBlock.RIGHT, index % 2 == 0)
                .setValue(SpiritPortalBlock.DOWN, index >= 2)
                .setValue(SpiritPortalBlock.UP, index < 2);
            level.setBlock(cells.get(index), state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    static Layout layout(final BlockPos lowerLeftInterior, final Direction horizontal) {
        if (!horizontal.getAxis().isHorizontal()) {
            throw new IllegalArgumentException("Spirit portal width must be horizontal");
        }
        final BlockPos lowerRightInterior = lowerLeftInterior.relative(horizontal);
        final BlockPos leftFrame = lowerLeftInterior.relative(horizontal.getOpposite());
        final BlockPos rightFrame = lowerLeftInterior.relative(horizontal, 2);
        return new Layout(
            List.of(
                lowerLeftInterior.below(),
                lowerRightInterior.below(),
                lowerLeftInterior.above(2),
                lowerRightInterior.above(2),
                leftFrame,
                leftFrame.above(),
                rightFrame,
                rightFrame.above()
            ),
            List.of(
                lowerLeftInterior,
                lowerRightInterior,
                lowerLeftInterior.above(),
                lowerRightInterior.above()
            )
        );
    }

    public record Layout(List<BlockPos> frame, List<BlockPos> interior) {
        public Layout {
            frame = List.copyOf(frame);
            interior = List.copyOf(interior);
        }
    }
}
