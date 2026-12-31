package com.kadamitas.warlockery.item;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.alchemy.PotionContents;
import com.mojang.serialization.MapCodec;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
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
        final var contents = potion.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        if (List.of(
            Potions.WEAKNESS, Potions.LONG_WEAKNESS, Potions.SLOWNESS, Potions.LONG_SLOWNESS,
            Potions.REGENERATION, Potions.STRONG_REGENERATION, Potions.LONG_REGENERATION,
            Potions.SWIFTNESS, Potions.STRONG_SWIFTNESS, Potions.LONG_SWIFTNESS,
            Potions.POISON, Potions.LONG_POISON, Potions.STRONG_POISON, Potions.FIRE_RESISTANCE,
            Potions.LONG_FIRE_RESISTANCE, Potions.HEALING, Potions.STRONG_HEALING,
            Potions.NIGHT_VISION, Potions.LONG_NIGHT_VISION, Potions.STRENGTH,
            Potions.STRONG_STRENGTH, Potions.LONG_STRENGTH, Potions.HARMING, Potions.STRONG_HARMING,
            Potions.INVISIBILITY, Potions.LONG_INVISIBILITY
        ).stream().noneMatch(contents::is)) return ItemStack.EMPTY;
        final var effects = contents.getAllEffects().iterator();
        if (!effects.hasNext()) return ItemStack.EMPTY;
        final ItemStack result = louse.copyWithCount(1);
        ParasyticLouseItem.storeEffect(result, effects.next());
        return result;
    }
}
