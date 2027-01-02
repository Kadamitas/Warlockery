package com.kadamitas.warlockery.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.material.Fluid;

public final class FluidDivinerItem extends Item {
    private final TagKey<Fluid> target;
    private final String fluidName;

    public FluidDivinerItem(final Properties properties, final TagKey<Fluid> target, final String fluidName) {
        super(properties);
        this.target = target;
        this.fluidName = fluidName;
    }

    @Override
    public int getUseDuration(final ItemStack stack, final LivingEntity user) {
        return 400;
    }

    @Override
    public ItemUseAnimation getUseAnimation(final ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        final var player = context.getPlayer();
        if (player == null || context.getClickedFace() != Direction.UP) return InteractionResult.FAIL;
        if (player.isSecondaryUseActive()) {
            // Crouching retains the instant, fluid-tag scan including flowing and waterlogged blocks.
            if (!context.getLevel().isClientSide()) {
                final BlockPos origin = context.getClickedPos();
                final var cursor = origin.mutable();
                while (cursor.getY() >= context.getLevel().getMinY()) {
                    if (context.getLevel().getFluidState(cursor).is(target)) {
                        report(player, context.getHand(), origin, origin.getY() - cursor.getY(), true);
                        return InteractionResult.SUCCESS;
                    }
                    cursor.move(Direction.DOWN);
                }
                report(player, context.getHand(), origin, 0, false);
            }
            return InteractionResult.SUCCESS;
        }
        return use(context.getLevel(), player, context.getHand());
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public void onUseTick(final Level level, final LivingEntity user, final ItemStack stack, final int remaining) {
        if (level.isClientSide() || !(user instanceof Player player)) return;
        if (!(player.pick(6.0, 1.0F, true) instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK || hit.getDirection() != Direction.UP) {
            player.stopUsingItem();
            return;
        }
        final int depth = getUseDuration(stack, user) - remaining;
        final BlockPos origin = hit.getBlockPos();
        final BlockPos cursor = origin.below(depth);
        final var block = level.getBlockState(cursor);
        final boolean found = block.is(target == net.minecraft.tags.FluidTags.WATER ? Blocks.WATER : Blocks.LAVA)
            && block.getFluidState().isSource();
        if (found || block.is(Blocks.BEDROCK) || cursor.getY() <= level.getMinY() + 1 || remaining == 1) {
            final var hand = player.getUsedItemHand();
            player.stopUsingItem();
            report(player, hand, origin, depth, found);
        }
    }

    private void report(final Player player, final InteractionHand hand, final BlockPos pos,
                        final int depth, final boolean found) {
        player.sendSystemMessage(found
            ? Component.translatable("message.warlockery.diviner.found", fluidName, depth)
            : Component.translatable("message.warlockery.diviner.missing", fluidName));
        if (player.level() instanceof net.minecraft.server.level.ServerLevel server) {
            server.sendParticles(found ? net.minecraft.core.particles.ParticleTypes.ENCHANTED_HIT
                : net.minecraft.core.particles.ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 1.1,
                pos.getZ() + 0.5, 8, 0.25, 0.2, 0.25, 0);
            server.playSound(null, pos, found ? net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP
                : net.minecraft.sounds.SoundEvents.NOTE_BLOCK_SNARE.value(), net.minecraft.sounds.SoundSource.PLAYERS, 1, 1);
        }
        player.getItemInHand(hand).hurtAndBreak(1, player, hand);
    }
}
