package com.kadamitas.warlockery.item.manual;

import com.kadamitas.warlockery.item.BiomeNoteState;
import com.mojang.brigadier.CommandDispatcher;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

public final class BiomeBookSelection {
    private BiomeBookSelection() {}

    public static boolean extended(final ItemStack stack) {
        return stack.getItem() instanceof ManualItem manual && manual.profile().id().equals("bookbiomes2");
    }

    public static void register(final CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("warlockery")
            .then(Commands.literal("biome_page").requires(CommandSourceStack::isPlayer)
                .then(Commands.argument("biome", IdentifierArgument.id()).executes(context ->
                    select(context.getSource().getPlayerOrException(), IdentifierArgument.getId(context, "biome")) ? 1 : 0))));
    }

    public static boolean select(final ServerPlayer player, final Identifier biome) {
        final ItemStack stack = extended(player.getMainHandItem()) ? player.getMainHandItem() : player.getOffhandItem();
        if (!extended(stack) || player.level().registryAccess().lookupOrThrow(Registries.BIOME).get(biome).isEmpty()) {
            return false;
        }
        BiomeNoteState.write(stack, biome);
        stack.set(DataComponents.LORE, new ItemLore(List.of(
            Component.translatable("tooltip.warlockery.biome_note", BiomeNoteState.displayName(biome)))));
        player.sendOverlayMessage(Component.translatable("message.warlockery.biome_note.recorded",
            BiomeNoteState.displayName(biome)));
        return true;
    }
}
