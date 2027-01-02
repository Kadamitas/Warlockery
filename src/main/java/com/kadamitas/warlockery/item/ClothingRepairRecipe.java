package com.kadamitas.warlockery.item;

import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.TransmuteRecipe;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.level.Level;

/** A vanilla transmutation with a separate visible slot for every required piece of leather. */
public record ClothingRepairRecipe(TransmuteRecipe repair) implements CraftingRecipe {
    public static final RecipeSerializer<ClothingRepairRecipe> SERIALIZER = new RecipeSerializer<>(
        TransmuteRecipe.MAP_CODEC.xmap(ClothingRepairRecipe::new, ClothingRepairRecipe::repair),
        TransmuteRecipe.STREAM_CODEC.map(ClothingRepairRecipe::new, ClothingRepairRecipe::repair)
    );

    @Override
    public boolean matches(final CraftingInput input, final Level level) {
        return repair.matches(input, level);
    }

    @Override
    public ItemStack assemble(final CraftingInput input) {
        return repair.assemble(input);
    }

    @Override
    public RecipeSerializer<ClothingRepairRecipe> getSerializer() {
        return SERIALIZER;
    }

    @Override
    public PlacementInfo placementInfo() {
        return repair.placementInfo();
    }

    @Override
    public List<RecipeDisplay> display() {
        // The 26.3 transmutation display starts at one material even when the minimum is three or four.
        final var displays = repair.display();
        if (displays.size() != 1 || !(displays.getFirst() instanceof ShapelessCraftingRecipeDisplay recipe)) {
            return displays;
        }
        final var ingredients = placementInfo().ingredients().stream().map(Ingredient::display).toList();
        return List.of(new ShapelessCraftingRecipeDisplay(ingredients, recipe.result(), recipe.craftingStation()));
    }

    @Override
    public CraftingBookCategory category() {
        return repair.category();
    }

    @Override
    public String group() {
        return repair.group();
    }

    @Override
    public boolean showNotification() {
        return repair.showNotification();
    }
}
