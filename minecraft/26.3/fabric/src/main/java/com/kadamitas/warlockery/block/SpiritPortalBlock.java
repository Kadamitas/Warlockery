package com.kadamitas.warlockery.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** Joined panes form a snow gateway. The unjoined pane beside a dreamer is a separate escape route. */
public final class SpiritPortalBlock extends InteractiveUtilityBlock {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    public static final BooleanProperty LEFT = BooleanProperty.create("left");
    public static final BooleanProperty RIGHT = BooleanProperty.create("right");
    public static final BooleanProperty UP = BlockStateProperties.UP;
    public static final BooleanProperty DOWN = BlockStateProperties.DOWN;

    public SpiritPortalBlock(final BlockBehaviour.Properties properties) {
        super(properties, UtilityDeviceProfile.SPIRIT_PORTAL);
        registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.X)
            .setValue(LEFT, false).setValue(RIGHT, false).setValue(UP, false).setValue(DOWN, false));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS, LEFT, RIGHT, UP, DOWN);
    }

    public static boolean framed(final BlockState state) {
        return state.getBlock() instanceof SpiritPortalBlock
            && (state.getValue(LEFT) || state.getValue(RIGHT) || state.getValue(UP) || state.getValue(DOWN));
    }

    @Override
    protected BlockState updateShape(final BlockState state, final LevelReader level,
        final ScheduledTickAccess ticks, final BlockPos pos, final Direction direction,
        final BlockPos neighborPos, final BlockState neighborState, final RandomSource random) {
        if (!framed(state)) return state;
        final Direction.Axis axis = state.getValue(AXIS);
        if (direction.getAxis().isHorizontal() && direction.getAxis() != axis) {
            return framed(neighborState) ? Blocks.AIR.defaultBlockState() : state;
        }
        // An edge needs snow. An inner seam needs its matching pane, so one missing support
        // also removes the other three panes when the shape update propagates.
        final BooleanProperty seam = switch (direction) {
            case UP -> UP;
            case DOWN -> DOWN;
            case WEST, NORTH -> LEFT;
            case EAST, SOUTH -> RIGHT;
        };
        final boolean supported = state.getValue(seam)
            ? framed(neighborState) && neighborState.getValue(AXIS) == axis
            : neighborState.is(Blocks.SNOW_BLOCK);
        return supported ? state : Blocks.AIR.defaultBlockState();
    }
}
