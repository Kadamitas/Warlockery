package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class AltarChaliceBlock extends Block {
    public static final MapCodec<AltarChaliceBlock> CODEC = simpleCodec(AltarChaliceBlock::new);
    public static final BooleanProperty FILLED = BooleanProperty.create("filled");
    private static final VoxelShape SHAPE = Block.box(4.0, 0.0, 4.0, 12.0, 12.0, 12.0);

    public AltarChaliceBlock(final BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FILLED, false));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FILLED);
    }

    @Override
    protected VoxelShape getShape(
        final BlockState state,
        final BlockGetter level,
        final BlockPos pos,
        final CollisionContext context
    ) {
        return SHAPE;
    }

    @Override
    public void animateTick(final BlockState state, final Level level, final BlockPos pos, final RandomSource random) {
        if (!state.getValue(FILLED) || random.nextInt(4) != 0) return;
        level.addParticle(
            new DustColorTransitionOptions(0xFFB359, 0xC61646, 0.46F),
            pos.getX() + 0.38 + random.nextDouble() * 0.24, pos.getY() + 0.74,
            pos.getZ() + 0.38 + random.nextDouble() * 0.24, 0, 0.016, 0
        );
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
        final boolean filler = itemStack.is(WarlockeryTags.Items.CHALICE_FILLERS);
        final boolean filled = state.getValue(FILLED);
        if (level.isClientSide()) {
            return filler || filled ? InteractionResult.SUCCESS : InteractionResult.FAIL;
        }
        if (filled) {
            showContents(player, true);
            return InteractionResult.SUCCESS;
        }
        if (!filler) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.chalice.wrong_filler")
                .withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }
        level.setBlockAndUpdate(pos, state.setValue(FILLED, true));
        if (!player.hasInfiniteMaterials()) {
            itemStack.shrink(1);
        }
        level.playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 0.8F, 0.9F);
        showContents(player, true);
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
            showContents(player, state.getValue(FILLED));
        }
        return InteractionResult.SUCCESS;
    }

    private static void showContents(final Player player, final boolean filled) {
        final String key = filled ? "message.warlockery.chalice.filled" : "message.warlockery.chalice.empty";
        player.sendOverlayMessage(Component.translatable(key)
            .withStyle(filled ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
    }
}
