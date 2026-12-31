package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.item.manual.ManualItem;
import com.mojang.serialization.MapCodec;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

public final class CopyBiomeNoteRecipe extends CustomRecipe {
    private static final CopyBiomeNoteRecipe INSTANCE = new CopyBiomeNoteRecipe();
    public static final RecipeSerializer<CopyBiomeNoteRecipe> SERIALIZER =
        new RecipeSerializer<>(MapCodec.unit(INSTANCE), StreamCodec.unit(INSTANCE));

    @Override
    public RecipeSerializer<CopyBiomeNoteRecipe> getSerializer() {
        return SERIALIZER;
    }

    @Override
    public boolean matches(final CraftingInput input, final Level level) {
        return !assemble(input).isEmpty();
    }

    @Override
    public ItemStack assemble(final CraftingInput input) {
        if (input.ingredientCount() != 2) return ItemStack.EMPTY;
        ItemStack source = ItemStack.EMPTY;
        boolean paper = false;
        for (final ItemStack stack : input.items()) {
            if (stack.is(net.minecraft.world.item.Items.PAPER)) paper = true;
            if (stack.getItem() instanceof ManualItem manual && manual.recordsBiomes()) source = stack;
        }
        if (!paper || source.isEmpty()) return ItemStack.EMPTY;
        final var biome = BiomeNoteState.read(source);
        if (biome.isEmpty()) return ItemStack.EMPTY;
        final ItemStack note = new ItemStack(ModItems.ALL.get("biomenote").get());
        BiomeNoteItem.record(note, biome.orElseThrow());
        return note;
    }

    @Override
    public net.minecraft.core.NonNullList<ItemStack> getRemainingItems(final CraftingInput input) {
        final var left = net.minecraft.core.NonNullList.withSize(input.items().size(), ItemStack.EMPTY);
        for (int i = 0; i < left.size(); i++) {
            final var stack = input.items().get(i);
            if (stack.getItem() instanceof ManualItem manual && manual.recordsBiomes()) {
                left.set(i, stack.copyWithCount(1));
            }
        }
        return left;
    }
}
