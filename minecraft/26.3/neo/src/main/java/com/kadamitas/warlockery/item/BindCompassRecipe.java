package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.registry.ModItems;
import com.mojang.serialization.MapCodec;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

public final class BindCompassRecipe extends CustomRecipe {
    private static final BindCompassRecipe INSTANCE = new BindCompassRecipe();
    public static final RecipeSerializer<BindCompassRecipe> SERIALIZER =
        new RecipeSerializer<>(MapCodec.unit(INSTANCE), StreamCodec.unit(INSTANCE));

    @Override
    public RecipeSerializer<BindCompassRecipe> getSerializer() {
        return SERIALIZER;
    }

    @Override
    public boolean matches(final CraftingInput input, final Level level) {
        return !assemble(input).isEmpty();
    }

    @Override
    public ItemStack assemble(final CraftingInput input) {
        if (input.ingredientCount() != 2) return ItemStack.EMPTY;
        ItemStack compass = ItemStack.EMPTY;
        ItemStack vial = ItemStack.EMPTY;
        for (final ItemStack stack : input.items()) {
            if (stack.getItem() instanceof PlayerCompassItem) compass = stack;
            else if (stack.is(ModItems.ALL.get("sympathetic_vial").get())) vial = stack;
        }
        if (compass.isEmpty() || vial.isEmpty()) return ItemStack.EMPTY;
        final var target = SympatheticBinding.read(vial);
        if (target.isEmpty()) return ItemStack.EMPTY;
        final ItemStack result = compass.copyWithCount(1);
        PlayerCompassItem.bind(result, target.orElseThrow());
        return result;
    }
}
