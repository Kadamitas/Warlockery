package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.entity.guard.VillageGuardEntity;
import com.kadamitas.warlockery.transformation.SupernaturalForm;
import com.kadamitas.warlockery.transformation.SupernaturalProgressionRuntime;
import com.kadamitas.warlockery.transformation.SupernaturalState;
import com.kadamitas.warlockery.transformation.SupernaturalProgression;
import com.kadamitas.warlockery.transformation.SupernaturalPower;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class BloodGobletItem extends Item {
    public BloodGobletItem(final Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    // Every refusal must consume the action: FAIL would let vanilla fall through to use() and drink the goblet.
    public InteractionResult interactLivingEntity(
        final ItemStack stack,
        final Player player,
        final LivingEntity target,
        final InteractionHand hand
    ) {
        if (!BloodGobletState.isFull(stack)) {
            if (target.level() instanceof ServerLevel level) {
                target.hurtServer(level, target.damageSources().playerAttack(player), 2.0F);
                SympatheticBinding.from(target).write(stack);
                BloodGobletState.setFull(stack, true);
                show(player, UtilityDecision.success("filled"));
            }
            return InteractionResult.SUCCESS;
        }
        // In the watch, the contents of a filled goblet suffice. Its owner only matters for advancement.
        if (target instanceof VillageGuardEntity) {
            if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                if (!SupernaturalProgressionRuntime.tryCreateVampire(serverPlayer, target, stack)) {
                    show(player, UtilityDecision.failure("creation_conditions"));
                    return InteractionResult.CONSUME;
                }
                show(player, UtilityDecision.success("converted"));
            }
            return InteractionResult.SUCCESS;
        }
        if (SupernaturalState.getForm(player) != SupernaturalForm.VAMPIRE) {
            show(player, UtilityDecision.failure("vampire_required"));
            return InteractionResult.CONSUME;
        }
        if (!player.level().isClientSide() && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            final int level = SupernaturalProgression.level(player, SupernaturalProgression.Path.VAMPIRE);
            if (level < 9) {
                show(player, UtilityDecision.failure("creation_locked"));
                return InteractionResult.CONSUME;
            }
            if (SupernaturalProgression.resource(player, SupernaturalProgression.Path.VAMPIRE) < 125
                || !SupernaturalProgressionRuntime.tryCreateVampire(serverPlayer, target, stack)) {
                show(player, UtilityDecision.failure("creation_conditions"));
                return InteractionResult.CONSUME;
            }
            SupernaturalProgression.spend(player, SupernaturalProgression.Path.VAMPIRE, 125);
            show(player, UtilityDecision.success("converted"));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(final ItemStack stack, final LivingEntity user) {
        return 32;
    }

    @Override
    public net.minecraft.world.item.ItemUseAnimation getUseAnimation(final ItemStack stack) {
        return BloodGobletState.isFull(stack) ? net.minecraft.world.item.ItemUseAnimation.DRINK
            : net.minecraft.world.item.ItemUseAnimation.BLOCK;
    }

    @Override
    public ItemStack finishUsingItem(final ItemStack stack, final Level level, final LivingEntity user) {
        if (!(level instanceof ServerLevel server) || !(user instanceof Player player)) return stack;
        final SupernaturalForm form = SupernaturalState.getForm(player);
        if (!BloodGobletState.isFull(stack)) {
            if (form != SupernaturalForm.VAMPIRE) {
                show(player, UtilityDecision.failure("empty"));
            } else if (SupernaturalProgression.level(player, SupernaturalProgression.Path.VAMPIRE) < 9) {
                show(player, UtilityDecision.failure("creation_locked"));
            } else if (!SupernaturalProgression.spend(player, SupernaturalProgression.Path.VAMPIRE, 125)) {
                show(player, UtilityDecision.failure("creation_conditions"));
            } else {
                SympatheticBinding.from(player).write(stack);
                BloodGobletState.setFull(stack, true);
                show(player, UtilityDecision.success("filled"));
            }
            return stack;
        }
        if (form == SupernaturalForm.VAMPIRE) {
            player.heal(6.0F);
            SupernaturalState.addReserve(player, 30);
        } else if (SympatheticBinding.read(stack).filter(b -> b.targetType().equals("minecraft:chicken")).isEmpty()) {
            if (form == SupernaturalForm.WEREWOLF) {
                show(player, UtilityDecision.failure("initiation_required"));
                return stack;
            }
            final var data = com.kadamitas.warlockery.data.WarlockeryEntityData.get(player);
            final String drained = "WarlockeryCreationTargetDrained";
            if (data.getBooleanOr(drained, false)) {
                if (!com.kadamitas.warlockery.transformation.SupernaturalAdvancement.beginVampire(player)) return stack;
                data.remove(drained);
            } else if (server.isBrightOutside() && !player.isInWater() && server.canSeeSky(player.blockPosition())) {
                player.igniteForSeconds(5.0F);
            } else {
                player.addEffect(new MobEffectInstance(MobEffects.HUNGER, 600));
                player.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 600, 1));
            }
        }
        BloodGobletState.setFull(stack, false);
        show(player, UtilityDecision.success("consumed"));
        return stack;
    }

    @Override
    public boolean isFoil(final ItemStack stack) {
        return BloodGobletState.isFull(stack) || super.isFoil(stack);
    }

    private static void show(final Player player, final UtilityDecision decision) {
        if (!player.level().isClientSide()) {
            player.sendOverlayMessage(Component.translatable(decision.messageKey("blood_goblet"))
                .withStyle(decision.success() ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
    }
}
