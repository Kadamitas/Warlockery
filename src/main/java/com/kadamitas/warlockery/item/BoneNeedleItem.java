package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.fetish.FetishRuntime;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class BoneNeedleItem extends Item {
    public BoneNeedleItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        if (!(player instanceof ServerPlayer) || !(level instanceof ServerLevel serverLevel)) {
            return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.PASS;
        }
        final ItemStack dollStack = player.getOffhandItem();
        if (!(dollStack.getItem() instanceof DollItem doll) || doll.kind() != DollKind.HEXING) {
            return fail(player, "missing_hex_doll");
        }
        final var binding = SympatheticBinding.read(dollStack);
        if (binding.isEmpty()) {
            return fail(player, "missing_binding");
        }
        final LivingEntity victim = binding.orElseThrow().resolve(serverLevel.getServer()).orElse(null);
        if (victim == null || victim == player) {
            return fail(player, "missing_remote_target");
        }
        if (FetishRuntime.protects(victim)) {
            return fail(player, "protected");
        }
        if (!(victim.level() instanceof ServerLevel victimLevel)
            || !victim.hurtServer(victimLevel, victim.damageSources().magic(), 1.0F)) {
            return fail(player, "resisted");
        }
        player.getItemInHand(hand).consume(1, player);
        player.sendOverlayMessage(Component.translatable("message.warlockery.bone_needle.success"));
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult fail(final Player player, final String reason) {
        player.sendOverlayMessage(Component.translatable("message.warlockery.bone_needle." + reason));
        return InteractionResult.FAIL;
    }
}
