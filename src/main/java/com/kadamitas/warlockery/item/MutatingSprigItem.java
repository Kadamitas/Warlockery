package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.mutation.AdvancedMutationResolver;
import com.kadamitas.warlockery.mutation.AdvancedMutationTags;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;

@EventBusSubscriber(modid = Warlockery.MOD_ID)
public final class MutatingSprigItem extends Item {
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

    @SubscribeEvent
    public static void handleBlockBreak(final BreakBlockEvent event) {
        if (MagicBlockProtection.checking(event.getPlayer(), event.getPos())) return;
        final Player player = event.getPlayer();
        final ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof MutatingSprigItem)) {
            return;
        }
        final BlockPos pos = event.getPos();
        final BlockState state = event.getState();
        final boolean immersed = event.getLevel().getFluidState(pos.above())
            .is(AdvancedMutationTags.Fluids.MUTATION_WATER);
        final Block replacement;
        if (state.is(AdvancedMutationTags.Blocks.SPRIG_DIRT)) {
            replacement = immersed ? Blocks.CLAY : Blocks.MYCELIUM;
        } else if (state.is(immersed ? AdvancedMutationTags.Blocks.SPRIG_CLAY : AdvancedMutationTags.Blocks.SPRIG_MYCELIUM)) {
            replacement = Blocks.DIRT;
        } else {
            return;
        }
        event.setCanceled(true);
        if (event.getLevel() instanceof ServerLevel level) {
            level.setBlockAndUpdate(pos, replacement.defaultBlockState());
            if (!player.hasInfiniteMaterials()) {
                stack.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
            }
        }
    }
}
