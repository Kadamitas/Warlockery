package com.kadamitas.warlockery.crafting;

import com.kadamitas.warlockery.config.WarlockeryConfig;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class MachineUpgradeRules {
    private MachineUpgradeRules() {}

    public enum Funnel { NONE, BASIC, FILTERED }

    public record Upgrade(int cookTicks, int capturePercent) {
        public boolean captures(final double roll) {
            return roll <= capturePercent / 100.0;
        }
    }

    public static Upgrade around(final LevelReader level, final BlockPos pos, final BlockState oven) {
        final Direction facing = oven.getValue(BlockStateProperties.HORIZONTAL_FACING);
        final Direction right = facing.getClockWise();
        return combine(
            funnel(level.getBlockState(pos.relative(right.getOpposite())), facing),
            funnel(level.getBlockState(pos.relative(right)), facing),
            funnel(level.getBlockState(pos.above()), facing),
            WarlockeryConfig.doubleFumeFilterChance()
        );
    }

    public static Funnel funnel(final BlockState state, final Direction facing) {
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
            && state.getValue(BlockStateProperties.HORIZONTAL_FACING) != facing) return Funnel.NONE;
        if (state.is(WarlockeryTags.Blocks.FILTERED_FUME_FUNNELS)) return Funnel.FILTERED;
        return state.is(WarlockeryTags.Blocks.FUME_FUNNELS) ? Funnel.BASIC : Funnel.NONE;
    }

    // All three vents draw heat. Only the side vents condense an additional share of the smoke.
    public static Upgrade combine(final Funnel left, final Funnel right, final Funnel top, final boolean doubleFilter) {
        final int count = (left == Funnel.NONE ? 0 : 1) + (right == Funnel.NONE ? 0 : 1) + (top == Funnel.NONE ? 0 : 1);
        final int chance = 30 + contribution(left, doubleFilter) + contribution(right, doubleFilter);
        return new Upgrade(180 - 20 * count, Math.min(100, chance));
    }

    private static int contribution(final Funnel funnel, final boolean doubleFilter) {
        return switch (funnel) {
            case NONE -> 0;
            case BASIC -> 25;
            case FILTERED -> doubleFilter ? 80 : 30;
        };
    }
}
