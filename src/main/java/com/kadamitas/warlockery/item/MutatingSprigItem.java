package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.mutation.AdvancedMutationResolver;
import com.kadamitas.warlockery.mutation.AdvancedMutationTags;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class MutatingSprigItem extends Item implements BlockBreakBehavior {
    public static final int DURABILITY = 128;

    public MutatingSprigItem(final Properties properties) {
        super(properties.stacksTo(1).durability(DURABILITY));
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        final var center = AdvancedMutationResolver.findCenter(context.getLevel(), context.getClickedPos());
        if (center.isEmpty()) {
            return InteractionResult.PASS;
        }
        if (context.getLevel().isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        final Player player = context.getPlayer();
        if (!(context.getLevel() instanceof ServerLevel level) || player == null) {
            return InteractionResult.FAIL;
        }
        final AdvancedMutationResolver.Outcome outcome = AdvancedMutationResolver.attempt(
            level,
            center.orElseThrow(),
            player
        );
        if (outcome.success() && !player.hasInfiniteMaterials()) {
            context.getItemInHand().hurtAndBreak(1, player, context.getHand());
        }
        return outcome.success() ? InteractionResult.SUCCESS : InteractionResult.FAIL;
    }

    @Override
    public boolean beforeBlockBreak(final ItemStack stack, final BlockPos pos, final Player player) {
        final BlockState state = player.level().getBlockState(pos);
        final boolean immersed = player.level().getFluidState(pos.above())
            .is(AdvancedMutationTags.Fluids.MUTATION_WATER);
        final Block replacement;
        if (state.is(AdvancedMutationTags.Blocks.SPRIG_DIRT)) {
            replacement = immersed ? Blocks.CLAY : Blocks.MYCELIUM;
        } else if (state.is(immersed ? AdvancedMutationTags.Blocks.SPRIG_CLAY : AdvancedMutationTags.Blocks.SPRIG_MYCELIUM)) {
            replacement = Blocks.DIRT;
        } else {
            return false;
        }
        if (!player.level().isClientSide()) {
            player.level().setBlockAndUpdate(pos, replacement.defaultBlockState());
            if (!player.hasInfiniteMaterials()) {
                stack.hurtAndBreak(1, player, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
            }
        }
        return true;
    }
}
