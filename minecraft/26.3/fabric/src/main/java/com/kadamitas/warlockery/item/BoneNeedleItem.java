package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.transformation.SupernaturalProgression;
import com.kadamitas.warlockery.transformation.SupernaturalState;
import com.kadamitas.warlockery.transformation.SupernaturalForm;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

public final class BoneNeedleItem extends Item {
    public BoneNeedleItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        final var pos = context.getClickedPos();
        if (!context.getLevel().getBlockState(pos).is(Blocks.WOOL.white())) return InteractionResult.PASS;
        if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        final var path = SupernaturalProgression.Path.VAMPIRE;
        if (!(context.getPlayer() instanceof ServerPlayer player)
            || SupernaturalState.getForm(player) != SupernaturalForm.VAMPIRE
            || SupernaturalProgression.level(player, path) < 4
            || !MagicBlockProtection.mayReplace(level, pos, player)
            || !SupernaturalProgression.spend(player, path, 125)) return InteractionResult.FAIL;
        if (!level.setBlockAndUpdate(pos, ModBlocks.ALL.get("bloodedwool").get().defaultBlockState())) {
            SupernaturalProgression.addResource(player, path, 125);
            return InteractionResult.FAIL;
        }
        level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5,
            16, 0.35, 0.25, 0.35, 0);
        level.playSound(null, pos, SoundEvents.GENERIC_DRINK.value(), SoundSource.PLAYERS, 0.5F, 1.0F);
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        if (!(player instanceof ServerPlayer server)) {
            return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.PASS;
        }
        final var dollStack = player.getOffhandItem();
        if (!(dollStack.getItem() instanceof DollItem doll) || doll.kind() != DollKind.HEXING) {
            return fail(player, "missing_hex_doll");
        }
        if (!DollItem.isBound(dollStack)) return fail(player, "missing_binding");
        return DollItem.prick(server, dollStack, player.getItemInHand(hand), 1.0F);
    }

    static InteractionResult fail(final Player player, final String reason) {
        player.sendOverlayMessage(Component.translatable("message.warlockery.bone_needle." + reason));
        return InteractionResult.FAIL;
    }
}
