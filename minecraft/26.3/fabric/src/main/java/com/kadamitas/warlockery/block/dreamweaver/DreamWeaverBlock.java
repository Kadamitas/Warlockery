package com.kadamitas.warlockery.block.dreamweaver;

import com.kadamitas.warlockery.block.AnimatedRelic;
import com.kadamitas.warlockery.block.WarlockCompatibilityTags;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class DreamWeaverBlock extends Block implements AnimatedRelic {
    public static final EnumProperty<DreamWeaverMode> MODE = EnumProperty.create("mode", DreamWeaverMode.class);

    public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;
    private static final VoxelShape CENTER = Block.box(2, 0, 7, 14, 16, 9);
    private static final Map<Direction, VoxelShape> WALL = Shapes.rotateHorizontal(Block.box(2, 0, 14, 14, 16, 16));

    public DreamWeaverBlock(final BlockBehaviour.Properties properties) {
        super(properties.noCollision());
        registerDefaultState(stateDefinition.any().setValue(MODE, DreamWeaverMode.RESTORATION)
            .setValue(FACING, Direction.UP));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(MODE, FACING);
    }

    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace());
    }

    @Override
    protected VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos,
                                  final CollisionContext context) {
        return WALL.getOrDefault(state.getValue(FACING), CENTER);
    }

    @Override
    protected boolean canSurvive(final BlockState state, final LevelReader level, final BlockPos pos) {
        final Direction face = state.getValue(FACING);
        // Existing worlds have free-standing weaves with no attachment property.
        if (face == Direction.UP) return true;
        final BlockPos support = pos.relative(face.getOpposite());
        return level.getBlockState(support).isFaceSturdy(level, support, face);
    }

    @Override
    protected BlockState updateShape(final BlockState state, final LevelReader level, final ScheduledTickAccess ticks,
                                     final BlockPos pos, final Direction direction, final BlockPos neighborPos,
                                     final BlockState neighbor, final RandomSource random) {
        return direction == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos)
            ? Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    protected BlockState rotate(final BlockState state, final Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(final BlockState state, final Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }

    @Override
    protected ItemStack getCloneItemStack(final LevelReader level, final BlockPos pos, final BlockState state,
                                          final boolean includeData) {
        return new ItemStack(ModItems.ALL.get(state.getValue(MODE).itemId()).get());
    }

    @Override
    protected InteractionResult useItemOn(
        final ItemStack itemStack,
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final Player player,
        final InteractionHand hand,
        final BlockHitResult hitResult
    ) {
        if (itemStack.isEmpty()) {
            // An empty hand reads the block through useWithoutItem, as the guide promises.
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        final boolean focus = itemStack.is(WarlockCompatibilityTags.CONFIGURATION_FOCI);
        if (level.isClientSide()) {
            return focus ? InteractionResult.SUCCESS : InteractionResult.FAIL;
        }
        if (!focus) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.dream_weaver.wrong_focus")
                .withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }
        final DreamWeaverMode next = state.getValue(MODE).next();
        level.setBlockAndUpdate(pos, state.setValue(MODE, next));
        show(player, next, true);
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final Player player,
        final BlockHitResult hitResult
    ) {
        if (!level.isClientSide()) {
            show(player, state.getValue(MODE), true);
        }
        return InteractionResult.SUCCESS;
    }

    private static void show(final Player player, final DreamWeaverMode mode, final boolean ready) {
        player.sendOverlayMessage(Component.translatable(
            ready ? "message.warlockery.dream_weaver.ready" : "message.warlockery.dream_weaver.missing",
            Component.translatable("dream_weaver_mode.warlockery." + mode.getSerializedName())
        ).withStyle(ready ? ChatFormatting.GREEN : ChatFormatting.RED));
    }
}
