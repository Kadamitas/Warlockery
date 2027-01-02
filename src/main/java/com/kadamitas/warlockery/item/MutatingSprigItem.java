package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.trap.CritterSnareBlock;
import com.kadamitas.warlockery.mutation.AdvancedMutationResolver;
import com.kadamitas.warlockery.mutation.SprigArrangements;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.mutation.AdvancedMutationTags;
import com.kadamitas.warlockery.block.MagicBlockProtection;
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
    public static final int DURABILITY = 15;

    public MutatingSprigItem(final Properties properties) {
        super(properties.stacksTo(1).durability(DURABILITY));
    }

    @Override
    public InteractionResult onItemUseFirst(final ItemStack stack, final UseOnContext context) {
        return useBeforeBlock(context);
    }

    /** Let complete patterns take precedence over opening a chest or releasing a captured silverfish. */
    public InteractionResult useBeforeBlock(final UseOnContext context) {
        final BlockPos pos = context.getClickedPos();
        final BlockState state = context.getLevel().getBlockState(pos);
        if (state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST) || state.is(ModBlocks.ALL.get("leechchest").get())
            || state.getBlock() instanceof CritterSnareBlock) {
            return SprigArrangements.tryUse(context, pos);
        }
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        final BlockPos root = context.getClickedPos();
        final var world = context.getLevel();
        final var state = world.getBlockState(root);
        final boolean clay = state.is(Blocks.DIRT) && world.getBlockState(root.above()).is(Blocks.WATER);
        if (clay || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.MYCELIUM)) {
            if (!(world instanceof ServerLevel server)) return InteractionResult.SUCCESS;
            final var actor = context.getPlayer();
            if (actor == null || !MagicBlockProtection.mayReplace(server, root, actor)) return InteractionResult.FAIL;
            boolean changed = false;
            if (clay) {
                for (final BlockPos pos : java.util.List.of(root, root.north(), root.south(), root.west(), root.east())) {
                    if (server.isLoaded(pos) && server.getBlockState(pos).is(Blocks.DIRT)
                        && server.getBlockState(pos.above()).is(Blocks.WATER)
                        && MagicBlockProtection.mayReplace(server, pos, actor)) {
                        changed |= server.setBlockAndUpdate(pos, Blocks.CLAY.defaultBlockState());
                    }
                }
            } else {
                final Block replacement = state.is(Blocks.GRASS_BLOCK) ? Blocks.MYCELIUM : Blocks.GRASS_BLOCK;
                changed = server.setBlockAndUpdate(root, replacement.defaultBlockState());
            }
            if (!changed) return InteractionResult.FAIL;
            if (!actor.hasInfiniteMaterials()) context.getItemInHand().hurtAndBreak(1, actor, context.getHand().asEquipmentSlot());
            return InteractionResult.SUCCESS;
        }
        if (WormwoodMutation.matches(world, root)) return WormwoodMutation.apply(context);
        final InteractionResult direct = SprigArrangements.tryUse(context, root);
        if (direct != InteractionResult.PASS) return direct;
        final var center = AdvancedMutationResolver.findCenter(context.getLevel(), context.getClickedPos());
        if (center.isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!root.equals(center.orElseThrow())) {
            final InteractionResult nearby = SprigArrangements.tryUse(context, center.orElseThrow());
            if (nearby != InteractionResult.PASS) return nearby;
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
