package com.kadamitas.warlockery.item.divination;

import com.kadamitas.warlockery.dream.SpiritManifestationState;
import com.kadamitas.warlockery.magic.MagicPath;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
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

public final class SeerStoneItem extends Item {
    public SeerStoneItem(final Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        if (!SeerCovenRuntime.isGoldenCircleCenter(context.getLevel(), context.getClickedPos())) {
            return InteractionResult.PASS;
        }
        if (context.getLevel().isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(context.getLevel() instanceof ServerLevel level) || context.getPlayer() == null) {
            return InteractionResult.FAIL;
        }
        SeerCovenRuntime.call(level, context.getClickedPos(), context.getPlayer());
        return InteractionResult.SUCCESS;
    }

    @Override
    public ItemUseAnimation getUseAnimation(final ItemStack stack) {
        return ItemUseAnimation.BLOCK;
    }

    @Override
    public int getUseDuration(final ItemStack stack, final LivingEntity user) {
        return 36_000;
    }

    @Override
    public void onUseTick(final Level level, final LivingEntity user, final ItemStack stack, final int remaining) {
        if (level instanceof ServerLevel server && user instanceof Player player) {
            final int elapsed = getUseDuration(stack, user) - remaining;
            if (elapsed > 0 && elapsed % 20 == 0) SeerCovenRuntime.callMember(server, player, elapsed / 20 - 1);
        }
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        player.startUsingItem(hand);
        if (level.isClientSide()) return InteractionResult.CONSUME;
        final InteractionHand otherHand = hand == InteractionHand.MAIN_HAND
            ? InteractionHand.OFF_HAND
            : InteractionHand.MAIN_HAND;
        final ItemStack catalyst = player.getItemInHand(otherHand);
        if (catalyst.is(WarlockeryTags.Items.DIVINATION_CATALYSTS)) {
            final DivinationRules.Prediction prediction = DivinationRuntime.predict(level, player.blockPosition());
            if (!player.hasInfiniteMaterials()) {
                catalyst.shrink(1);
            }
            player.sendSystemMessage(Component.translatable(
                "message.warlockery.divination.prediction." + prediction.name().toLowerCase(java.util.Locale.ROOT)
            ).withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        if (player instanceof ServerPlayer reader) {
            final int seconds = SpiritManifestationState.remaining(reader) / 20;
            reader.sendSystemMessage(Component.translatable("message.warlockery.manifestation.countdown", seconds)
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        final DivinationRuntime.Progression progression = DivinationRuntime.progression(player);
        final Component paths = progression.paths().isEmpty()
            ? Component.translatable("message.warlockery.divination.no_paths")
            : pathList(progression.paths());
        player.sendSystemMessage(Component.translatable(
            "message.warlockery.divination.progression",
            Component.translatable(
                "supernatural_form.warlockery."
                    + progression.form().name().toLowerCase(java.util.Locale.ROOT)
            ),
            progression.supernaturalReserve(),
            paths,
            progression.totalPathReserve()
        ).withStyle(ChatFormatting.AQUA));
        return InteractionResult.CONSUME;
    }

    private static Component pathList(final List<MagicPath> paths) {
        final var result = Component.empty();
        for (int index = 0; index < paths.size(); index++) {
            if (index > 0) {
                result.append(Component.literal(", "));
            }
            result.append(Component.translatable("magic_path.warlockery." + paths.get(index).id()));
        }
        return result;
    }
}
