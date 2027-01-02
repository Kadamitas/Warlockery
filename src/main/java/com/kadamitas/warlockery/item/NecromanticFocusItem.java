package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class NecromanticFocusItem extends Item {
    public NecromanticFocusItem(final Properties properties) {
        super(properties.stacksTo(1).durability(256));
    }

    @Override
    public InteractionResult useOn(final net.minecraft.world.item.context.UseOnContext context) {
        if (context.getPlayer() == null || !context.isSecondaryUseActive()) return InteractionResult.PASS;
        final var level = context.getLevel();
        final var pos = context.getClickedPos();
        final var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof com.kadamitas.warlockery.block.AlluringSkullBlock)) return InteractionResult.PASS;
        // Sneaking normally bypasses the block interaction. Forward that click to preserve the on/off toggle.
        final var hit = new net.minecraft.world.phys.BlockHitResult(
            context.getClickLocation(), context.getClickedFace(), pos, false);
        return state.useItemOn(context.getItemInHand(), level, context.getPlayer(), context.getHand(), hit);
    }

    @Override
    public InteractionResult use(final net.minecraft.world.level.Level level, final Player player, final InteractionHand hand) {
        final var start = player.getEyePosition();
        final var hit = player.pick(15.0, 1.0F, false);
        final var end = hit.getLocation();
        final var bounds = player.getBoundingBox().expandTowards(end.subtract(start)).inflate(1.0);
        LivingEntity found = null;
        double nearest = start.distanceToSqr(end);
        for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, bounds,
            entity -> entity != player && entity.isPickable() && entity.isAlive())) {
            final var intercept = mob.getBoundingBox().inflate(mob.getPickRadius()).clip(start, end);
            if (intercept.isPresent() && start.distanceToSqr(intercept.get()) < nearest) {
                nearest = start.distanceToSqr(intercept.get());
                found = mob;
            }
        }
        if (found != null) return interactLivingEntity(player.getItemInHand(hand), player, found, hand);
        if (!(hit instanceof net.minecraft.world.phys.BlockHitResult block)
            || block.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK
            || block.getDirection() != net.minecraft.core.Direction.UP
            || level.getBlockState(block.getBlockPos()).getBlock() instanceof com.kadamitas.warlockery.block.AlluringSkullBlock) {
            return InteractionResult.PASS;
        }
        final var destination = block.getBlockPos().above();
        final var minions = level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(50, 15, 50),
            mob -> mob.typeHolder().is(net.minecraft.tags.EntityTypeTags.UNDEAD)
                && CreatureBehaviorState.isOwnedBy(mob, player.getUUID()));
        if (!level.isClientSide()) {
            for (final Mob mob : minions) {
                mob.setTarget(null);
                mob.setLastHurtByMob(null);
                mob.getNavigation().moveTo(destination.getX() + 0.5, destination.getY(), destination.getZ() + 0.5, 1.0);
            }
        }
        return minions.isEmpty() ? InteractionResult.PASS : InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult interactLivingEntity(
        final ItemStack stack,
        final Player player,
        final LivingEntity target,
        final InteractionHand hand
    ) {
        if (player.isSecondaryUseActive()) {
            if (player.level().isClientSide()) {
                return InteractionResult.SUCCESS;
            }
            final long now = InfusedBrewItem.serverTicks();
            final var data = WarlockeryEntityData.get(player);
            if (!InfusedBrewItem.grave(player) || !(target instanceof Mob mob)
                || !target.typeHolder().is(net.minecraft.tags.EntityTypeTags.UNDEAD)
                || CreatureBehaviorState.isOwnedBy(target, player.getUUID())
                || now - data.getLongOr("WarlockeryLastGraveUseAt", 0L) <= 200
                || player.level().getGameTime() - data.getLongOr("WarlockeryLastGraveUse", -201L) <= 200) {
                return InteractionResult.FAIL;
            }
            if (!CreatureBehaviorState.bind(target, player.getUUID())) {
                return InteractionResult.FAIL;
            }
            mob.setTarget(null);
            mob.setPersistenceRequired();
            mob.addTag("warlockery_raised");
            data.remove("WarlockeryLastGraveUse");
            data.putLong("WarlockeryLastGraveUseAt", now);
            return InteractionResult.SUCCESS;
        }
        final var commanded = player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(50, 15, 50),
            mob -> mob != target && mob.typeHolder().is(net.minecraft.tags.EntityTypeTags.UNDEAD)
                && CreatureBehaviorState.isOwnedBy(mob, player.getUUID()));
        if (!commanded.isEmpty()) {
            if (!player.level().isClientSide()) {
                commanded.forEach(mob -> mob.setTarget(target));
            }
            return InteractionResult.SUCCESS;
        }
        if (InfusedBrewItem.grave(player)) {
            return InteractionResult.PASS;
        }
        if (!target.typeHolder().is(WarlockeryTags.EntityTypes.NECROMANTIC_COMMANDABLES)) {
            show(player, UtilityDecision.failure("invalid_target"));
            return InteractionResult.FAIL;
        }
        if (CreatureBehaviorState.owner(target).filter(owner -> !owner.equals(player.getUUID())).isPresent()) {
            show(player, UtilityDecision.failure("bound_elsewhere"));
            return InteractionResult.FAIL;
        }
        if (!player.level().isClientSide()) {
            CreatureBehaviorState.bind(target, player.getUUID());
            target.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 600, 0));
            if (target instanceof Mob mob) {
                mob.setTarget(null);
                mob.setPersistenceRequired();
            }
            stack.hurtAndBreak(1, player, hand);
            show(player, UtilityDecision.success("commanded"));
        }
        return InteractionResult.SUCCESS;
    }

    private static void show(final Player player, final UtilityDecision decision) {
        if (!player.level().isClientSide()) {
            player.sendOverlayMessage(Component.translatable(decision.messageKey("necromancy"))
                .withStyle(decision.success() ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
    }
}
