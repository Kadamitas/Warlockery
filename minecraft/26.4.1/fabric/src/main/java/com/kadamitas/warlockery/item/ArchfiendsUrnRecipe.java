package com.kadamitas.warlockery.item;

import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.level.Level;

/** One shapeless recipe for the three upgrades. Each consumes one basic urn. */
public final class ArchfiendsUrnRecipe extends CustomRecipe {
    private static final ArchfiendsUrnRecipe INSTANCE = new ArchfiendsUrnRecipe();
    public static final RecipeSerializer<ArchfiendsUrnRecipe> SERIALIZER =
        new RecipeSerializer<>(MapCodec.unit(INSTANCE), StreamCodec.unit(INSTANCE));

    @Override
    public RecipeSerializer<ArchfiendsUrnRecipe> getSerializer() {
        return SERIALIZER;
    }

    @Override
    public boolean matches(final CraftingInput input, final Level level) {
        return !assemble(input).isEmpty();
    }

    @Override
    public ItemStack assemble(final CraftingInput input) {
        if (input.ingredientCount() != 2) return ItemStack.EMPTY;
        ItemStack first = ItemStack.EMPTY;
        for (final var stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (!(stack.getItem() instanceof ArchfiendsUrnItem)) return ItemStack.EMPTY;
            if (!first.isEmpty()) return ArchfiendsUrnState.combine(first, stack);
            first = stack;
        }
        return ItemStack.EMPTY;
    }

    @Override
    public List<RecipeDisplay> display() {
        final List<RecipeDisplay> recipes = new ArrayList<>();
        for (int i = 1; i < ArchfiendsUrnState.CAPACITY; i++) {
            recipes.add(new ShapelessCraftingRecipeDisplay(List.of(urn(i), urn(1)), urn(i + 1),
                new SlotDisplay.ItemSlotDisplay(Items.CRAFTING_TABLE)));
        }
        return recipes;
    }

    private static SlotDisplay urn(final int sockets) {
        return new SlotDisplay.ItemStackSlotDisplay(ItemStackTemplate.fromNonEmptyStack(ArchfiendsUrnState.empty(sockets)));
    }
}
