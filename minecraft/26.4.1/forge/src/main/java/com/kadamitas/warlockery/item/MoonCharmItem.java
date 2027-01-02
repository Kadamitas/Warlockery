package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.brew.BrewMarkerState;
import com.kadamitas.warlockery.transformation.SupernaturalForm;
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
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;

public final class MoonCharmItem extends Item {
    public MoonCharmItem(final Properties properties) {
        super(properties.durability(49).repairable(Items.GOLD_INGOT).rarity(Rarity.RARE));
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public void onUseTick(final Level level, final LivingEntity user, final ItemStack stack, final int remaining) {
        if (!(level instanceof ServerLevel server) || !(user instanceof ServerPlayer player)) return;
        final int rank = SupernaturalProgression.level(player, SupernaturalProgression.Path.WEREWOLF);
        if (remaining != MoonCharmRules.triggerRemaining(rank)) return;

        final boolean blocked = SupernaturalState.getForm(player) != SupernaturalForm.WEREWOLF
            || BrewMarkerState.preventsWolfShift(player, rank);
        final var next = MoonCharmRules.shift(rank, blocked, SupernaturalProgression.werewolfShape(player),
            player.isShiftKeyDown());
        if (next.isPresent()) {
            final var shape = next.orElseThrow();
            SupernaturalProgression.setWerewolfShape(player, shape);
            player.sendOverlayMessage(Component.translatable("message.warlockery.moon_charm.shifted",
                Component.translatable("shape.warlockery." + shape.id())).withStyle(ChatFormatting.AQUA));
            server.sendParticles(ParticleTypes.POOF, player.getX(), player.getY() + 1, player.getZ(), 16, 0.5, 0.5, 0.5, 0);
            server.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5F, 1.5F);
        } else {
            player.sendOverlayMessage(Component.translatable("message.warlockery.moon_charm.locked")
                .withStyle(ChatFormatting.RED));
            server.sendParticles(ParticleTypes.SMOKE, player.getX(), player.getY() + 1, player.getZ(), 8, 0.25, 0.25, 0.25, 0);
            server.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 0.5F, 1.0F);
        }
        // Even a blocked attempt spends the charge when its countdown reaches the trigger.
        if (!player.hasInfiniteMaterials()) stack.hurtAndBreak(1, player, player.getUsedItemHand());
    }

    @Override
    public ItemUseAnimation getUseAnimation(final ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    @Override
    public int getUseDuration(final ItemStack stack, final LivingEntity user) {
        return MoonCharmRules.DRAW_TICKS;
    }
}
