package com.kadamitas.warlockery.item;

import com.mojang.serialization.MapCodec;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

public final class ParasyticLouseRecipe extends CustomRecipe {
    private static final ParasyticLouseRecipe INSTANCE = new ParasyticLouseRecipe();
    public static final RecipeSerializer<ParasyticLouseRecipe> SERIALIZER =
        new RecipeSerializer<>(MapCodec.unit(INSTANCE), StreamCodec.unit(INSTANCE));

    @Override
    public RecipeSerializer<ParasyticLouseRecipe> getSerializer() {
        return SERIALIZER;
    }

    @Override
    public boolean matches(final CraftingInput input, final Level level) {
        return !assemble(input).isEmpty();
    }

    @Override
    public ItemStack assemble(final CraftingInput input) {
        if (input.ingredientCount() != 2) return ItemStack.EMPTY;
        ItemStack louse = ItemStack.EMPTY;
        ItemStack potion = ItemStack.EMPTY;
        for (final ItemStack stack : input.items()) {
            if (stack.getItem() instanceof ParasyticLouseItem) louse = stack;
            else if (stack.is(Items.POTION)) potion = stack;
        }
        if (louse.isEmpty() || potion.isEmpty()) return ItemStack.EMPTY;
        final var dose = LoadBitingBeltRecipe.singleDose(potion);
        if (dose.isEmpty()) return ItemStack.EMPTY;
        final ItemStack result = louse.copyWithCount(1);
        ParasyticLouseItem.storeEffect(result, dose.orElseThrow());
        return result;
    }
}
