package com.kadamitas.warlockery.item;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.level.Level;

/** Preserve vanilla grid matching, with an exact contents check for every potion bottle. */
public record PotionCraftingRecipe(CraftingRecipe grid, Holder<Potion> potion) implements CraftingRecipe {
    public static final RecipeSerializer<PotionCraftingRecipe> SHAPED = serializer(ShapedRecipe.class, ShapedRecipe.SERIALIZER);
    public static final RecipeSerializer<PotionCraftingRecipe> SHAPELESS = serializer(ShapelessRecipe.class, ShapelessRecipe.SERIALIZER);

    private static <T extends CraftingRecipe> RecipeSerializer<PotionCraftingRecipe> serializer(
        final Class<T> type, final RecipeSerializer<T> gridSerializer
    ) {
        return new RecipeSerializer<>(
            RecordCodecBuilder.mapCodec(instance -> instance.group(
                gridSerializer.codec().forGetter((PotionCraftingRecipe recipe) -> type.cast(recipe.grid())),
                Potion.CODEC.fieldOf("potion").forGetter(PotionCraftingRecipe::potion)
            ).apply(instance, PotionCraftingRecipe::new)),
            StreamCodec.composite(
                gridSerializer.streamCodec(), recipe -> type.cast(recipe.grid()),
                Potion.STREAM_CODEC, PotionCraftingRecipe::potion,
                PotionCraftingRecipe::new
            )
        );
    }

    private boolean acceptsBottles(final CraftingInput input) {
        boolean found = false;
        for (final ItemStack stack : input.items()) {
            if (!stack.is(Items.POTION)) continue;
            if (!stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(potion)) return false;
            found = true;
        }
        return found;
    }

    @Override
    public boolean matches(final CraftingInput input, final Level level) {
        return grid.matches(input, level) && acceptsBottles(input);
    }

    @Override
    public ItemStack assemble(final CraftingInput input) {
        return acceptsBottles(input) ? grid.assemble(input) : ItemStack.EMPTY;
    }

    @Override
    public RecipeSerializer<PotionCraftingRecipe> getSerializer() {
        return grid instanceof ShapedRecipe ? SHAPED : SHAPELESS;
    }

    @Override
    public PlacementInfo placementInfo() {
        return grid.placementInfo();
    }

    @Override
    public List<RecipeDisplay> display() {
        final SlotDisplay bottle = new SlotDisplay.ItemStackSlotDisplay(ItemStackTemplate.fromNonEmptyStack(
            PotionContents.createItemStack(Items.POTION, potion)));
        return grid.display().stream().<RecipeDisplay>map(display -> switch (display) {
            case ShapedCraftingRecipeDisplay shaped -> new ShapedCraftingRecipeDisplay(shaped.width(), shaped.height(),
                showBottles(shaped.ingredients(), bottle), shaped.result(), shaped.craftingStation());
            case ShapelessCraftingRecipeDisplay shapeless -> new ShapelessCraftingRecipeDisplay(
                showBottles(shapeless.ingredients(), bottle), shapeless.result(), shapeless.craftingStation());
            default -> display;
        }).toList();
    }

    private static List<SlotDisplay> showBottles(final List<SlotDisplay> inputs, final SlotDisplay bottle) {
        return inputs.stream().map(slot -> switch (slot) {
            case SlotDisplay.ItemSlotDisplay item when item.item().value() == Items.POTION -> bottle;
            case SlotDisplay.TagSlotDisplay items when items.tag().size() == 1
                && items.tag().get(0).value() == Items.POTION -> bottle;
            default -> slot;
        }).toList();
    }

    @Override
    public CraftingBookCategory category() {
        return grid.category();
    }

    @Override
    public String group() {
        return grid.group();
    }

    @Override
    public boolean showNotification() {
        return grid.showNotification();
    }
}
