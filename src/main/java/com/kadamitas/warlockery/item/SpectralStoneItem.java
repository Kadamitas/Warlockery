package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.spirit.SpectreEntity;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class SpectralStoneItem extends Item {
    public SpectralStoneItem(final Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResult interactLivingEntity(
        final ItemStack stack,
        final Player player,
        final LivingEntity target,
        final InteractionHand hand
    ) {
        final SpectralStoneState state = SpectralStoneState.read(stack);
        if (!target.typeHolder().is(WarlockeryTags.EntityTypes.SPECTRAL)
            || target instanceof SpectreEntity spectre && spectre.isDefender()) {
            show(player, UtilityDecision.failure("not_spectral"));
            return InteractionResult.CONSUME;
        }
        if (state.captured().size() >= SpectralStoneState.CAPACITY) {
            show(player, UtilityDecision.failure("full"));
            return InteractionResult.CONSUME;
        }
        final var targetType = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        if (!state.canCapture(targetType)) {
            show(player, target.getDisplayName(), false);
            return InteractionResult.CONSUME;
        }
        if (!player.level().isClientSide()) {
            state.with(targetType).write(stack);
            target.discard();
            show(player, UtilityDecision.success("captured"));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        final ItemStack stack = player.getItemInHand(hand);
        final SpectralStoneState state = SpectralStoneState.read(stack);
        if (state.captured().isEmpty()) {
            show(player, UtilityDecision.failure("empty"));
            return InteractionResult.FAIL;
        }
        player.startUsingItem(hand);
        return InteractionResult.SUCCESS;
    }

    @Override
    public int getUseDuration(final ItemStack stack, final LivingEntity user) {
        return 72_000;
    }

    @Override
    public net.minecraft.world.item.ItemUseAnimation getUseAnimation(final ItemStack stack) {
        return net.minecraft.world.item.ItemUseAnimation.BLOCK;
    }

    @Override
    public boolean releaseUsing(final ItemStack stack, final Level level, final LivingEntity user, final int remaining) {
        if (!(user instanceof Player player) || getUseDuration(stack, user) - remaining < 40) return false;
        if (!(level instanceof ServerLevel server)) return true;
        final var hit = player.pick(16, 1.0F, false);
        final var start = player.getEyePosition();
        final var end = hit.getLocation();
        final var bounds = player.getBoundingBox().expandTowards(end.subtract(start)).inflate(1);
        final var entityHit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(
            player, start, end, bounds, entity -> entity != player && entity.isPickable(), start.distanceToSqr(end));
        final net.minecraft.core.BlockPos spawn;
        if (entityHit != null) spawn = entityHit.getEntity().blockPosition();
        else if (hit instanceof net.minecraft.world.phys.BlockHitResult block
            && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
            spawn = block.getBlockPos().relative(block.getDirection());
        } else return false;
        if (!server.isLoaded(spawn) || !server.mayInteract(player, spawn)) return false;
        final var stored = SpectralStoneState.read(stack);
        int released = 0;
        for (final var id : stored.captured()) {
            final var type = BuiltInRegistries.ENTITY_TYPE.getValue(id);
            if (type == null || !(type.create(server, EntitySpawnReason.EVENT) instanceof Mob mob)
                || !mob.typeHolder().is(WarlockeryTags.EntityTypes.SPECTRAL)) break;
            mob.snapTo(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5);
            CreatureBehaviorState.bind(mob, player.getUUID());
            mob.setTarget(null);
            mob.setPersistenceRequired();
            if (!server.addFreshEntity(mob)) break;
            released++;
        }
        if (released == 0) return false;
        if (!player.hasInfiniteMaterials()) {
            new SpectralStoneState(stored.captured().subList(released, stored.captured().size())).write(stack);
        }
        show(player, UtilityDecision.success("released"));
        return true;
    }

    @Override
    public boolean isFoil(final ItemStack stack) {
        return !SpectralStoneState.read(stack).captured().isEmpty() || super.isFoil(stack);
    }

    private static void show(final Player player, final UtilityDecision decision) {
        if (!player.level().isClientSide()) {
            player.sendOverlayMessage(Component.translatable(decision.messageKey("spectral_stone"))
                .withStyle(decision.success() ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
    }

    private static void show(final Player player, final Component subject, final boolean success) {
        if (!player.level().isClientSide()) {
            player.sendOverlayMessage(Component.empty()
                .append(success ? Component.literal("✓ ") : Component.literal("✗ "))
                .append(subject)
                .withStyle(success ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
    }
}
