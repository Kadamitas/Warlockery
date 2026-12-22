package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class AnointingPasteItem extends Item {
    public AnointingPasteItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        final BlockPos pos = context.getClickedPos();
        final BlockState state = context.getLevel().getBlockState(pos);
        final Block cauldron = ModBlocks.ALL.get("cauldron").get();
        final Player player = context.getPlayer();
        final boolean alreadyAnointed = state.is(cauldron);
        if (alreadyAnointed || !state.is(WarlockeryTags.Blocks.ANOINTABLE_CAULDRONS)) {
            if (player != null && context.getLevel() instanceof ServerLevel) {
                player.sendOverlayMessage(Component.translatable(alreadyAnointed
                    ? "message.warlockery.anointing_paste.already_anointed"
                    : "message.warlockery.anointing_paste.not_anointable")
                    .withStyle(alreadyAnointed ? ChatFormatting.YELLOW : ChatFormatting.RED));
            }
            return InteractionResult.FAIL;
        }
        if (!(context.getLevel() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }
        level.setBlockAndUpdate(pos, cauldron.defaultBlockState());
        if (player == null || !player.hasInfiniteMaterials()) {
            context.getItemInHand().shrink(1);
        }
        level.playSound(null, pos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 0.9F, 1.15F);
        level.sendParticles(
            ParticleTypes.WITCH,
            pos.getX() + 0.5,
            pos.getY() + 0.65,
            pos.getZ() + 0.5,
            24,
            0.45,
            0.35,
            0.45,
            0.02
        );
        if (player != null) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.anointing_paste.success")
                .withStyle(ChatFormatting.GREEN));
        }
        return InteractionResult.SUCCESS;
    }
}
