package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;

public final class SymbolMagicRuntime {
    private SymbolMagicRuntime() {}

    public static InteractionResult cycle(final ServerPlayer player, final ItemStack branch) {
        final SymbolSpell spell = SymbolSpell.cycle(branch);
        player.sendOverlayMessage(Component.translatable(spell.translationKey()).withStyle(ChatFormatting.LIGHT_PURPLE));
        return InteractionResult.SUCCESS;
    }

    public static void learnSoul(final ServerPlayer player, final String ingredient) {
        for (SymbolSpell spell : SymbolSpell.VALUES) {
            if (spell.soulIngredient().filter(ingredient::equals).isPresent()) {
                MagicPathState.root(WarlockeryEntityData.get(player), true).orElseThrow().putBoolean("soul_" + spell.id(), true);
                return;
            }
        }
    }

    public static boolean knowsSoul(final ServerPlayer player, final SymbolSpell spell) {
        return MagicPathState.root(WarlockeryEntityData.get(player), false)
            .map(data -> data.getBooleanOr("soul_" + spell.id(), false)).orElse(false);
    }

    static void flourish(final ServerPlayer player, final SymbolSpell spell) {
        player.level().playSound(
            null,
            player.blockPosition(),
            SoundEvents.ENCHANTMENT_TABLE_USE,
            SoundSource.PLAYERS,
            0.5F,
            0.8F + spell.ordinal() % 7 * 0.05F
        );
    }

    static void fail(final ServerPlayer player, final String message, final Object... args) {
        player.playSound(SoundEvents.NOTE_BLOCK_SNARE.value(), 0.5F, 1.0F);
        player.sendOverlayMessage(Component.translatable(message, args).withStyle(ChatFormatting.RED));
    }
}
