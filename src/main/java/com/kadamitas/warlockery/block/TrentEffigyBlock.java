package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.block.fetish.FetishBlock;
import com.kadamitas.warlockery.block.fetish.FetishProjection;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;

/** The effigy keeps its facing and Ent offerings when a binding gives it a second purpose. */
final class TrentEffigyBlock extends FetishBlock implements AnimatedRelic {
    private static final com.mojang.serialization.MapCodec<TrentEffigyBlock> CODEC = simpleCodec(TrentEffigyBlock::new);

    @Override
    protected com.mojang.serialization.MapCodec<? extends Block> codec() {
        return CODEC;
    }

    TrentEffigyBlock(final Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
    }

    @Override
    protected void addVesselProperties(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.HORIZONTAL_FACING);
    }

    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context) {
        return super.getStateForPlacement(context)
            .setValue(BlockStateProperties.HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(final BlockState state, final Rotation rotation) {
        return state.setValue(BlockStateProperties.HORIZONTAL_FACING,
            rotation.rotate(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
    }

    @Override
    protected BlockState mirror(final BlockState state, final Mirror mirror) {
        return state.setValue(BlockStateProperties.HORIZONTAL_FACING,
            mirror.mirror(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
    }

    @Override
    protected InteractionResult useItemOn(final ItemStack stack, final BlockState state, final Level level,
        final BlockPos pos, final Player player, final InteractionHand hand, final BlockHitResult hit) {
        if (!FetishProjection.isSpectral(state) && stack.is(WarlockeryTags.Items.TRENT_OFFERINGS)) {
            return InteractiveUtilityBlock.awakenEnt(level, pos, player, stack);
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(final BlockState state, final Level level, final BlockPos pos,
                                               final Player player, final BlockHitResult hit) {
        if (!state.getValue(BOUND) && !FetishProjection.isSpectral(state)) {
            return InteractiveUtilityBlock.awakenEnt(level, pos, player, ItemStack.EMPTY);
        }
        return super.useWithoutItem(state, level, pos, player, hit);
    }
}
