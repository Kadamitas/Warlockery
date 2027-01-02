package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.transformation.SupernaturalProgression;
import com.kadamitas.warlockery.transformation.SupernaturalState;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;

public final class ProgressionTokenItem extends Item {
    public ProgressionTokenItem(final Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.EPIC));
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        if (!player.hasInfiniteMaterials()) {
            if (!level.isClientSide()) {
                player.sendOverlayMessage(Component.translatable(
                    UtilityDecision.failure("creative_required").messageKey("progression_token")
                ).withStyle(ChatFormatting.RED));
            }
            return InteractionResult.FAIL;
        }
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(final ItemStack stack, final LivingEntity user) {
        return 20;
    }

    @Override
    public ItemUseAnimation getUseAnimation(final ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    @Override
    public void onUseTick(final Level level, final LivingEntity user, final ItemStack stack, final int remaining) {
        if (remaining != 1 || !(level instanceof ServerLevel server) || !(user instanceof ServerPlayer player)
            || !player.hasInfiniteMaterials()) return;
        final boolean vampire = player.isShiftKeyDown();
        final SupernaturalProgression.Path path = vampire
            ? SupernaturalProgression.Path.VAMPIRE
            : SupernaturalProgression.Path.WEREWOLF;
        final int current = SupernaturalProgression.level(player, path);
        final int next = current >= SupernaturalProgression.MAX_LEVEL ? 0 : current + 1;
        if (next == 0) {
            SupernaturalProgression.cure(player);
        } else {
            if (SupernaturalState.getForm(player) != path.form()) {
                SupernaturalProgression.cure(player);
                SupernaturalProgression.beginPath(player, path);
            }
            SupernaturalProgression.setLevel(player, path, next);
            SupernaturalProgression.setResource(player, path, SupernaturalProgression.maximumResource(path, next));
        }
        player.sendOverlayMessage(Component.translatable(
            UtilityDecision.success(next == 0 ? "cleared" : "level_changed").messageKey("progression_token"),
            vampire ? "vampire" : "werewolf", next
        ).withStyle(ChatFormatting.GREEN));
        server.sendParticles(ParticleTypes.POOF, player.getX(), player.getY() + 1, player.getZ(), 16, 0.5, 0.5, 0.5, 0);
        server.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5F, 1.5F);
    }
}
