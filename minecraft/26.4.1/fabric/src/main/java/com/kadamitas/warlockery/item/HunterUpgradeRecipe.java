package com.kadamitas.warlockery.item;

import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.level.Level;

/** Silvering and adding garlic keep the center piece's dye, wear, enchantments and name. */
public record HunterUpgradeRecipe(ShapedRecipe shaped) implements CraftingRecipe {
    public static final RecipeSerializer<HunterUpgradeRecipe> SERIALIZER = new RecipeSerializer<>(
        ShapedRecipe.MAP_CODEC.xmap(HunterUpgradeRecipe::new, HunterUpgradeRecipe::shaped),
        ShapedRecipe.STREAM_CODEC.map(HunterUpgradeRecipe::new, HunterUpgradeRecipe::shaped)
    );

    @Override
    public boolean matches(final CraftingInput input, final Level level) {
        return input.width() == 3 && input.height() == 3 && !input.getItem(4).isEmpty() && shaped.matches(input, level);
    }

    @Override
    public ItemStack assemble(final CraftingInput input) {
        if (input.width() != 3 || input.height() != 3 || input.getItem(4).isEmpty()) return ItemStack.EMPTY;
        // Transfer only the stack's changes. The armor material and model belong to the new tier.
        return ItemStackTemplate.fromNonEmptyStack(shaped.assemble(input)).apply(input.getItem(4).getComponentsPatch());
    }

    @Override
    public RecipeSerializer<HunterUpgradeRecipe> getSerializer() {
        return SERIALIZER;
    }

    @Override
    public PlacementInfo placementInfo() {
        return shaped.placementInfo();
    }

    @Override
    public List<RecipeDisplay> display() {
        return shaped.display();
    }

    @Override
    public CraftingBookCategory category() {
        return shaped.category();
    }

    @Override
    public String group() {
        return shaped.group();
    }

    @Override
    public boolean showNotification() {
        return shaped.showNotification();
    }
}
