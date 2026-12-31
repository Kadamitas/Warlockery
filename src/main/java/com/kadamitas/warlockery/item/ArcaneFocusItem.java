package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.network.ModNetwork;
import com.kadamitas.warlockery.magic.MagicPathRuntime;
import com.kadamitas.warlockery.magic.BranchDrawing;
import net.minecraft.core.registries.BuiltInRegistries;
import com.kadamitas.warlockery.registry.ModBlocks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public final class ArcaneFocusItem extends Item {
    public ArcaneFocusItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        final Player user = context.getPlayer();
        if (user == null) return InteractionResult.PASS;
        if (context.getLevel().getBlockState(context.getClickedPos()).is(ModBlocks.ALL.get("circle").get())) {
            if (user instanceof ServerPlayer player) ModNetwork.openRitualScreen(player, context.getClickedPos());
            return InteractionResult.SUCCESS;
        }
        if (isMysticBranch(context.getItemInHand())) {
            return BranchDrawing.begin(user, context.getHand());
        }
        return MagicPathRuntime.begin(user, context.getHand(), new net.minecraft.world.phys.BlockHitResult(
            context.getClickLocation(), context.getClickedFace(), context.getClickedPos(), context.isInside()));
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        if (isMysticBranch(player.getItemInHand(hand))) {
            return BranchDrawing.begin(player, hand);
        }
        return MagicPathRuntime.begin(player, hand, null);
    }

    @Override
    public InteractionResult interactLivingEntity(
        final ItemStack stack,
        final Player player,
        final LivingEntity target,
        final InteractionHand hand
    ) {
        if (isMysticBranch(stack)) {
            return BranchDrawing.begin(player, hand);
        }
        if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.SUCCESS;
        return MagicPathRuntime.useTarget(serverPlayer, target, player.isSecondaryUseActive());
    }

    @Override
    public ItemUseAnimation getUseAnimation(final ItemStack stack) {
        return isMysticBranch(stack) ? ItemUseAnimation.BLOCK : super.getUseAnimation(stack);
    }

    @Override
    public boolean isFoil(final ItemStack stack) {
        return isMysticBranch(stack) || super.isFoil(stack);
    }

    @Override
    public int getUseDuration(final ItemStack stack, final LivingEntity user) {
        return isMysticBranch(stack) ? 36_000 : 400;
    }

    @Override
    public void onUseTick(final Level level, final LivingEntity user, final ItemStack stack, final int remaining) {
        if (user instanceof ServerPlayer player) {
            if (isMysticBranch(stack)) BranchDrawing.tick(player, stack);
            else MagicPathRuntime.hold(player, getUseDuration(stack, user) - remaining);
        }
    }

    @Override
    public boolean releaseUsing(final ItemStack stack, final Level level, final LivingEntity user, final int remaining) {
        if (!(user instanceof ServerPlayer player)) return false;
        return isMysticBranch(stack) ? BranchDrawing.release(player, stack)
            : MagicPathRuntime.release(player, getUseDuration(stack, user) - remaining);
    }

    static boolean isMysticBranch(final ItemStack stack) {
        return !stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().equals("mysticbranch");
    }
}
