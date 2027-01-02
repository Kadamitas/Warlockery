package com.kadamitas.warlockery.block;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.OCCUPIED;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN;

import com.kadamitas.warlockery.block.entity.CoffinBlockEntity;
import com.kadamitas.warlockery.item.PlacementAliasItem;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.CommonColors;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public final class CoffinBlock extends FacingUtilityBlock implements AnimatedCoffin {
    // The bed recipe places closed. Remember its item independently of the current lid position.
    public static final BooleanProperty TRADITIONAL = BooleanProperty.create("traditional");
    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);

    static final int MATTRESS_HEIGHT = 4;
    private static final Map<Direction, VoxelShape> SINGLE = Shapes.rotateHorizontal(Shapes.or(
        Block.box(4, 0, 0.25, 12, 10, 15.75),
        Block.box(2, 0, 3, 14, 10, 10),
        Block.box(3, 0, 10, 13, 10, 13.5)
    ));
    private static final Map<Direction, VoxelShape> HEAD = openShape(true);
    private static final Map<Direction, VoxelShape> FOOT = openShape(false);

    private static Map<Direction, VoxelShape> openShape(final boolean head) {
        // North is the head. The left side of the open coffin is its upright lid.
        return Shapes.rotateHorizontal(Shapes.or(
            Block.box(0, 0, 0, 16, MATTRESS_HEIGHT, 16),
            Block.box(0, MATTRESS_HEIGHT, 0, 0.8, 32, 16),
            Block.box(15.2, MATTRESS_HEIGHT, 0, 16, 16, 16),
            head ? Block.box(0, MATTRESS_HEIGHT, 0, 16, 16, 0.8) : Block.box(0, MATTRESS_HEIGHT, 15.2, 16, 16, 16)
        ));
    }

    @Override
    protected RenderShape getRenderShape(final BlockState state) {
        return RenderShape.INVISIBLE;
    }

    public CoffinBlock(final BlockBehaviour.Properties properties) {
        super(properties.noOcclusion().sound(BlockSoundSets.WOOD).pushReaction(PushReaction.IMMOVEABLE),
            UtilityDeviceProfile.COFFIN);
        // Existing worlds lack "part". Keep their compact coffin without claiming an adjacent block.
        registerDefaultState(defaultBlockState().setValue(PART, Part.SINGLE).setValue(OPEN, true)
            .setValue(OCCUPIED, false).setValue(TRADITIONAL, false));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(PART, OPEN, OCCUPIED, TRADITIONAL);
    }

    @Override
    protected VoxelShape getShape(
        final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context
    ) {
        if (state.getValue(PART) != Part.SINGLE && !state.getValue(OPEN)) return Shapes.block();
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
        final boolean traditional = context.getItemInHand().getItem() instanceof PlacementAliasItem;
        if (!level.isLoaded(head) || !level.isInWorldBounds(head)
            || traditional && (context.getClickedFace() != Direction.UP
                || !level.isEmptyBlock(foot) || !level.isEmptyBlock(head))) return null;
        if (context.getPlayer() != null && !context.getPlayer().mayUseItemAt(head, Direction.UP, context.getItemInHand())) {
            return null;
        }
        final BlockState state = defaultBlockState().setValue(HORIZONTAL_FACING, facing).setValue(PART, Part.FOOT)
            .setValue(TRADITIONAL, traditional).setValue(OPEN, !traditional);
        final BlockState headState = state.setValue(PART, Part.HEAD);
        if (!level.getWorldBorder().isWithinBounds(head) || !state.canSurvive(level, foot)
            || !headState.canSurvive(level, head) || !level.getBlockState(head).canBeReplaced(context)
            || !level.isUnobstructed(headState, head, CollisionContext.placementContext(context.getPlayer()))) {
            return null;
        }
        return state;
    }

    @Override
    protected ItemStack getCloneItemStack(final LevelReader level, final BlockPos pos, final BlockState state,
                                          final boolean includeData) {
        final var stack = state.getValue(TRADITIONAL) ? new ItemStack(ModItems.ALL.get("coffin").get())
            : super.getCloneItemStack(level, pos, state, includeData);
        if (level.getBlockEntity(pos) instanceof CoffinBlockEntity coffin) {
            stack.copyFrom(DataComponents.DYED_COLOR, coffin.components());
        }
        return stack;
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
        } else if (stack.has(DataComponents.DYED_COLOR) && level.getBlockEntity(head) instanceof CoffinBlockEntity coffin) {
            coffin.setLining(stack.get(DataComponents.DYED_COLOR));
        }
    }

    @Override
    protected InteractionResult useItemOn(final ItemStack stack, final BlockState state, final Level level,
        final BlockPos pos, final Player player, final InteractionHand hand, final BlockHitResult hit) {
        final var dye = stack.get(DataComponents.DYE);
        if (dye == null) return super.useItemOn(stack, state, level, pos, player, hand, hit);
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;

        final Part part = state.getValue(PART);
        final BlockPos head = headPosition(state, pos);
        final BlockPos foot = part == Part.HEAD ? pos.relative(state.getValue(HORIZONTAL_FACING).getOpposite()) : pos;
        // Validate the whole pair before spending a dye. A legacy one-block coffin has no mate.
        if (state.getValue(OCCUPIED) || !MagicBlockProtection.mayUse(server, head, player)
            || part != Part.SINGLE && !MagicBlockProtection.mayUse(server, foot, player)
            || server.getBlockState(head) != state.setValue(PART, part == Part.SINGLE ? Part.SINGLE : Part.HEAD)
            || part != Part.SINGLE && server.getBlockState(foot) != state.setValue(PART, Part.FOOT)
            || !(server.getBlockEntity(head) instanceof CoffinBlockEntity top)
            || !(server.getBlockEntity(foot) instanceof CoffinBlockEntity bottom)) {
            return InteractionResult.FAIL;
        }
        final var color = new DyedItemColor(CommonColors.TEXTURE_TINT_COLORS.pick(dye) & 0xFFFFFF);
        if (top.liningColor() != color.rgb() || bottom.liningColor() != color.rgb()) {
            top.setLining(color);
            if (top != bottom) bottom.setLining(color);
            stack.consume(1, player);
            server.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        return InteractionResult.SUCCESS;
    }

    public static BlockPos headPosition(final BlockState state, final BlockPos pos) {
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
        CoffinRest.removed(level, headPosition(state, pos), state);
        final Part part = state.getValue(PART);
        if (part == Part.SINGLE) {
            return;
        }
        final Direction facing = state.getValue(HORIZONTAL_FACING);
        final BlockPos otherPos = pos.relative(part == Part.FOOT ? facing : facing.getOpposite());
        // Waking the sleeper may already have cleared the other half's occupied flag.
        final BlockState other = level.getBlockState(otherPos);
        if (other.is(state.getBlock()) && other.getValue(HORIZONTAL_FACING) == facing
            && other.getValue(PART) == (part == Part.FOOT ? Part.HEAD : Part.FOOT)) {
            // Only the original break evaluates loot, including creative and explosion rules.
            level.removeBlock(otherPos, false);
        }
    }

    @Override
    protected void tick(final BlockState state, final ServerLevel level, final BlockPos pos, final RandomSource random) {
        CoffinRest.tick(level, pos, state);
    }

    @Override
    public boolean isBed(final BlockState state, final BlockGetter level, final BlockPos pos,
                         final @Nullable Entity entity) {
        return true;
    }

    @Override
    public java.util.OptionalDouble getBedHeight(final BlockState state, final Level level, final BlockPos pos) {
        return CoffinRest.canLieDown(state) ? java.util.OptionalDouble.of(CoffinRest.mattress(state))
            : java.util.OptionalDouble.empty();
    }

    @Override
    public void setBedOccupied(final BlockState state, final Level level, final BlockPos pos,
                               final LivingEntity sleeper, final boolean occupied) {
        if (!(level instanceof ServerLevel server)) return;
        if (occupied) CoffinRest.occupy(server, pos, state);
        else CoffinRest.release(server, pos);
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
