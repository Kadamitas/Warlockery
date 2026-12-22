package com.kadamitas.warlockery.block;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;

public final class FumeFunnelBlock extends Block {
    public static final MapCodec<FumeFunnelBlock> CODEC = simpleCodec(FumeFunnelBlock::new);

    public FumeFunnelBlock(final BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(HORIZONTAL_FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(HORIZONTAL_FACING);
    }

    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context) {
        return defaultBlockState().setValue(HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(final BlockState state, final Rotation rotation) {
        return state.setValue(HORIZONTAL_FACING, rotation.rotate(state.getValue(HORIZONTAL_FACING)));
    }

    @Override
    protected BlockState mirror(final BlockState state, final Mirror mirror) {
        return state.setValue(HORIZONTAL_FACING, mirror.mirror(state.getValue(HORIZONTAL_FACING)));
    }

    private static BlockPos findOven(final Level level, final BlockPos pos, final BlockState state) {
        final Direction facing = state.getValue(HORIZONTAL_FACING);
        final Direction side = facing.getAxis() == Direction.Axis.Z ? Direction.EAST : Direction.SOUTH;
        for (final Direction direction : new Direction[]{side, side.getOpposite(), Direction.DOWN}) {
            final BlockPos at = pos.relative(direction);
            if (level.getBlockState(at).getBlock() instanceof AlchemicalOvenBlock) return at;
        }
        return pos;
    }

    @Override
    protected InteractionResult useWithoutItem(
        final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hit
    ) {
        final BlockPos oven = findOven(level, pos, state);
        return oven.equals(pos) ? InteractionResult.SUCCESS
            : level.getBlockState(oven).useWithoutItem(level, player, hit.withPosition(oven));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    public void animateTick(final BlockState state, final Level level, final BlockPos pos, final RandomSource random) {
        if (!(level.getBlockEntity(findOven(level, pos, state)) instanceof MagicMachineBlockEntity machine)
            || machine.getBlockState().getValue(HORIZONTAL_FACING) != state.getValue(HORIZONTAL_FACING)
            || !machine.getBlockState().getValue(MagicMachineBlock.LIT)) {
            return;
        }
        final String id = BuiltInRegistries.BLOCK.getKey(this).getPath();
        final int interval = "filteredfumefunnel".equals(id) ? 7 : 2;
        if (random.nextInt(interval) != 0) {
            return;
        }
        level.addParticle(
            ParticleTypes.SMOKE,
            pos.getX() + 0.5D + random.nextGaussian() * 0.04D,
            pos.getY() + 0.9D,
            pos.getZ() + 0.5D + random.nextGaussian() * 0.04D,
            0,
            "filteredfumefunnel".equals(id) ? 0.025D : 0.055D,
            0
        );
    }
}
