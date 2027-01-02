package com.kadamitas.warlockery.item.manual;

import com.mojang.serialization.MapCodec;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

public final class VampireBookUpgradeRecipe extends CustomRecipe {
    private static final VampireBookUpgradeRecipe INSTANCE = new VampireBookUpgradeRecipe();
    public static final RecipeSerializer<VampireBookUpgradeRecipe> SERIALIZER =
        new RecipeSerializer<>(MapCodec.unit(INSTANCE), StreamCodec.unit(INSTANCE));

    @Override
    public RecipeSerializer<VampireBookUpgradeRecipe> getSerializer() {
        return SERIALIZER;
    }

    @Override
    public boolean matches(final CraftingInput input, final Level level) {
        return !assemble(input).isEmpty();
    }

    @Override
    public ItemStack assemble(final CraftingInput input) {
        if (input.ingredientCount() != 2) return ItemStack.EMPTY;
        ItemStack book = ItemStack.EMPTY;
        ItemStack page = ItemStack.EMPTY;
        for (final ItemStack stack : input.items()) {
            if (stack.getItem() instanceof ManualItem manual) {
                if (ManualProgress.isObservations(manual.profile())) book = stack;
                if (ManualProgress.isTornPage(manual.profile())) page = stack;
            }
        }
        if (book.isEmpty() || page.isEmpty()) return ItemStack.EMPTY;
        final ItemStack result = book.copyWithCount(1);
        // Run migrations on the copy. Crafting takes the page itself when the result is taken.
        final var reveal = ManualProgress.insertTornPage(((ManualItem) book.getItem()).profile(), result,
            ((ManualItem) page.getItem()).profile(), page, true);
        return reveal.status() == ManualProgress.RevealStatus.REVEALED ? result : ItemStack.EMPTY;
    }
}
