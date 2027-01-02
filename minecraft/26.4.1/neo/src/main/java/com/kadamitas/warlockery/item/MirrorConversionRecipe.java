package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.MagicMirrorMemory;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.level.Level;

/** Neither a handheld mirror nor a mirror surface can store a standing mirror's chamber or visitors. */
public record MirrorConversionRecipe(ShapelessRecipe shapeless) implements CraftingRecipe {
    public static final RecipeSerializer<MirrorConversionRecipe> SERIALIZER = new RecipeSerializer<>(
        ShapelessRecipe.MAP_CODEC.xmap(MirrorConversionRecipe::new, MirrorConversionRecipe::shapeless),
        ShapelessRecipe.STREAM_CODEC.map(MirrorConversionRecipe::new, MirrorConversionRecipe::shapeless)
    );

    private static boolean carriesMirrorState(final CraftingInput input) {
        for (final var stack : input.items()) {
            if (stack.is(ModItems.ALL.get("mirrorblock").get()) && MagicMirrorMemory.carriesState(stack)) return true;
        }
        return false;
    }

    @Override
    public boolean matches(final CraftingInput input, final Level level) {
        return shapeless.matches(input, level) && !carriesMirrorState(input);
    }

    @Override
    public ItemStack assemble(final CraftingInput input) {
        // Automation may keep the recipe selected while changing the input stack.
        return carriesMirrorState(input) ? ItemStack.EMPTY : shapeless.assemble(input);
    }

    @Override
    public RecipeSerializer<MirrorConversionRecipe> getSerializer() {
        return SERIALIZER;
    }

    @Override
    public PlacementInfo placementInfo() {
        return shapeless.placementInfo();
    }

    @Override
    public List<RecipeDisplay> display() {
        return shapeless.display();
    }

    @Override
    public CraftingBookCategory category() {
        return shapeless.category();
    }

    @Override
    public String group() {
        return shapeless.group();
    }

    @Override
    public boolean showNotification() {
        return shapeless.showNotification();
    }
}
