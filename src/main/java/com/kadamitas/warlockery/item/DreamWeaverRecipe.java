package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.dreamweaver.DreamWeaverMode;
import com.kadamitas.warlockery.registry.ModItems;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

public final class DreamWeaverRecipe extends CustomRecipe {
    private static final DreamWeaverRecipe INSTANCE = new DreamWeaverRecipe();
    public static final RecipeSerializer<DreamWeaverRecipe> SERIALIZER =
        new RecipeSerializer<>(MapCodec.unit(INSTANCE), StreamCodec.unit(INSTANCE));

    @Override
    public RecipeSerializer<DreamWeaverRecipe> getSerializer() {
        return SERIALIZER;
    }

    @Override
    public boolean matches(final CraftingInput input, final Level level) {
        return !assemble(input).isEmpty();
    }

    @Override
    public ItemStack assemble(final CraftingInput input) {
        if (input.width() != 3 || input.height() != 3 || input.ingredientCount() != 9) return ItemStack.EMPTY;
        final var grid = input.items();
        if (!is(grid.get(1), "ingredient_diamond_vapour") || !grid.get(4).is(Items.ITEM_FRAME)
            || !grid.get(6).is(Items.FEATHER) || !is(grid.get(7), "ingredient_tormented_twine")
            || !grid.get(8).is(Items.FEATHER)) return ItemStack.EMPTY;
        final boolean nightmare = is(grid.get(3), "ingredient_tormented_twine");
        final String thread = nightmare ? "ingredient_tormented_twine" : "ingredient_fanciful_thread";
        if (!is(grid.get(3), thread) || !is(grid.get(5), thread)) return ItemStack.EMPTY;
        final ItemStack result = weave(grid.get(0), grid.get(2), nightmare);
        return result.isEmpty() ? weave(grid.get(2), grid.get(0), nightmare) : result;
    }

    private static ItemStack weave(final ItemStack left, final ItemStack right, final boolean nightmare) {
        if (nightmare) {
            return splash(left, Potions.POISON, Potions.LONG_POISON)
                && splash(right, Potions.NIGHT_VISION, Potions.LONG_NIGHT_VISION)
                ? result(DreamWeaverMode.NIGHTMARES) : ItemStack.EMPTY;
        }
        if (splash(left, Potions.SWIFTNESS, Potions.LONG_SWIFTNESS)
            && splash(right, Potions.SLOWNESS, Potions.LONG_SLOWNESS)) {
            return result(DreamWeaverMode.FLEET_FOOT);
        }
        if (splash(left, Potions.STRENGTH, Potions.LONG_STRENGTH)
            && splash(right, Potions.WEAKNESS, Potions.LONG_WEAKNESS)) {
            return result(DreamWeaverMode.IRON_ARM);
        }
        if (splash(left, Potions.STRONG_HEALING) && is(right, "ingredient_mellifluous_hunger")) {
            return result(DreamWeaverMode.FASTING);
        }
        if (is(left, "brew_flowing_spirit") && (is(right, "brew_sleeping") || is(right, "ingredient_brew_sleep"))) {
            return result(DreamWeaverMode.INTENSITY);
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack result(final DreamWeaverMode mode) {
        return new ItemStack(ModItems.ALL.get(mode.itemId()).get());
    }

    private static boolean is(final ItemStack stack, final String id) {
        return stack.is(ModItems.ALL.get(id).get());
    }

    private static boolean splash(final ItemStack stack, final Holder<Potion> normal, final Holder<Potion> extended) {
        return splash(stack, normal) || splash(stack, extended);
    }

    private static boolean splash(final ItemStack stack, final Holder<Potion> potion) {
        return stack.is(Items.SPLASH_POTION)
            && stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(potion);
    }
}
