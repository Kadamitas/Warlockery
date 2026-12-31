package com.kadamitas.warlockery.block;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.OCCUPIED;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN;

import com.kadamitas.warlockery.item.PlacementAliasItem;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public final class CoffinBlock extends FacingUtilityBlock {
    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);

    private static final Map<Direction, VoxelShape> SINGLE = Shapes.rotateHorizontal(Shapes.or(
        Block.box(4, 0, 0.25, 12, 10, 15.75),
        Block.box(2, 0, 3, 14, 10, 10),
        Block.box(3, 0, 10, 13, 10, 13.5)
    ));
    private static final Map<Direction, VoxelShape> HEAD = Shapes.rotateHorizontal(Shapes.or(
        Block.box(3, 0, 0.25, 13, 10, 3.5),
        Block.box(2, 0, 3.5, 14, 10, 6.5),
        Block.box(1.5, 0, 6.5, 14.5, 10, 13),
        Block.box(2, 0, 13, 14, 10, 16)
    ));
    private static final Map<Direction, VoxelShape> FOOT = Shapes.rotateHorizontal(Shapes.or(
        Block.box(2, 0, 0, 14, 10, 4),
        Block.box(2.5, 0, 4, 13.5, 10, 10),
        Block.box(3.5, 0, 10, 12.5, 10, 15.75)
    ));

    public CoffinBlock(final BlockBehaviour.Properties properties) {
        super(properties.noOcclusion().sound(SoundType.WOOD).pushReaction(PushReaction.IMMOVEABLE),
            UtilityDeviceProfile.COFFIN);
        // Existing worlds lack "part". Keep their compact coffin without claiming an adjacent block.
        registerDefaultState(defaultBlockState().setValue(PART, Part.SINGLE).setValue(OPEN, true).setValue(OCCUPIED, false));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(PART, OPEN, OCCUPIED);
    }

    @Override
    protected VoxelShape getShape(
        final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context
    ) {
        final var shapes = switch (state.getValue(PART)) {
            case SINGLE -> SINGLE;
            case HEAD -> HEAD;
            case FOOT -> FOOT;
        };
        return shapes.get(state.getValue(HORIZONTAL_FACING));
    }

    @Override
    public @Nullable BlockState getStateForPlacement(final BlockPlaceContext context) {
        final Level level = context.getLevel();
        final Direction facing = context.getHorizontalDirection();
        final BlockPos foot = context.getClickedPos();
        final BlockPos head = foot.relative(facing);
        final BlockState state = defaultBlockState().setValue(HORIZONTAL_FACING, facing).setValue(PART, Part.FOOT)
            .setValue(OPEN, !(context.getItemInHand().getItem() instanceof PlacementAliasItem));
        final BlockState headState = state.setValue(PART, Part.HEAD);
        if (!level.getWorldBorder().isWithinBounds(head) || !state.canSurvive(level, foot)
            || !headState.canSurvive(level, head) || !level.getBlockState(head).canBeReplaced(context)
            || !level.isUnobstructed(headState, head, CollisionContext.placementContext(context.getPlayer()))) {
            return null;
        }
        return state;
    }

    @Override
    public void setPlacedBy(
        final Level level, final BlockPos pos, final BlockState state, final @Nullable LivingEntity placer,
        final ItemStack stack
    ) {
        if (state.getValue(PART) != Part.FOOT || level.getBlockState(pos) != state) {
            return;
        }
        final BlockPos head = headPosition(state, pos);
        final BlockState headState = state.setValue(PART, Part.HEAD);
        // Placing the foot can itself trigger neighbor changes. Never overwrite a new obstruction.
        if (!level.getBlockState(head).canBeReplaced() || !headState.canSurvive(level, head)
            || !level.setBlockAndUpdate(head, headState)) {
            level.destroyBlock(pos, !(placer instanceof Player player && player.preventsBlockDrops()));
        }
    }

    static BlockPos headPosition(final BlockState state, final BlockPos pos) {
        return state.getValueOrElse(PART, Part.SINGLE) == Part.FOOT
            ? pos.relative(state.getValue(HORIZONTAL_FACING)) : pos;
    }

    @Override
    protected boolean canSurvive(final BlockState state, final LevelReader level, final BlockPos pos) {
        return state.getValue(PART) == Part.SINGLE || Block.canSupportCenter(level, pos.below(), Direction.UP);
    }

    @Override
    protected BlockState updateShape(
        final BlockState state, final LevelReader level, final ScheduledTickAccess ticks, final BlockPos pos,
        final Direction direction, final BlockPos neighborPos, final BlockState neighborState, final RandomSource random
    ) {
        return direction == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    protected void affectNeighborsAfterRemoval(
        final BlockState state, final ServerLevel level, final BlockPos pos, final boolean moved
    ) {
        super.affectNeighborsAfterRemoval(state, level, pos, moved);
        CoffinRest.forget(level, headPosition(state, pos));
        final Part part = state.getValue(PART);
        if (part == Part.SINGLE) {
            return;
        }
        final Direction facing = state.getValue(HORIZONTAL_FACING);
        final BlockPos otherPos = pos.relative(part == Part.FOOT ? facing : facing.getOpposite());
        final BlockState other = state.setValue(PART, part == Part.FOOT ? Part.HEAD : Part.FOOT);
        if (level.getBlockState(otherPos) == other) {
            // Only the original break evaluates loot, including creative and explosion rules.
            level.removeBlock(otherPos, false);
        }
    }

    @Override
    protected void tick(final BlockState state, final ServerLevel level, final BlockPos pos, final RandomSource random) {
        CoffinRest.tick(level, pos, state);
    }

    public enum Part implements StringRepresentable {
        SINGLE,
        HEAD,
        FOOT;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
