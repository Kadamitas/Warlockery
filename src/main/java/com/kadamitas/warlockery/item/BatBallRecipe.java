package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.trap.CritterSnareBlock;
import com.kadamitas.warlockery.block.trap.CritterSnarePayload;
import com.kadamitas.warlockery.registry.ModItems;
import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.level.Level;

/** Only a snare carrying a bat can occupy an edge of this recipe. */
public final class BatBallRecipe extends CustomRecipe {
    private static final BatBallRecipe INSTANCE = new BatBallRecipe();
    public static final RecipeSerializer<BatBallRecipe> SERIALIZER =
        new RecipeSerializer<>(MapCodec.unit(INSTANCE), StreamCodec.unit(INSTANCE));

    @Override
    public RecipeSerializer<BatBallRecipe> getSerializer() {
        return SERIALIZER;
    }

    @Override
    public boolean matches(final CraftingInput input, final Level level) {
        return matchesPattern(input);
    }

    private static boolean matchesPattern(final CraftingInput input) {
        if (input.width() != 3 || input.height() != 3 || !input.getItem(4).isEmpty()) return false;
        final Item snare = ModItems.ALL.get("crittersnare").get();
        for (int slot = 0; slot < 9; slot++) {
            if (slot == 4) continue;
            final ItemStack stack = input.getItem(slot);
            if (slot % 2 == 0) {
                if (!stack.is(Items.SLIME_BALL)) return false;
            } else if (!stack.is(snare) || CritterSnareBlock.storedCritter(stack) != CritterSnarePayload.BAT) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack assemble(final CraftingInput input) {
        return matchesPattern(input)
            ? new ItemStack(ModItems.ALL.get("ingredient_bat_ball").get()) : ItemStack.EMPTY;
    }

    @Override
    public List<RecipeDisplay> display() {
        final var slime = new SlotDisplay.ItemSlotDisplay(Items.SLIME_BALL);
        final ItemStack filled = CritterSnareBlock.snareStack(ModItems.ALL.get("crittersnare").get(), CritterSnarePayload.BAT);
        final var bat = new SlotDisplay.ItemStackSlotDisplay(ItemStackTemplate.fromNonEmptyStack(filled));
        return List.of(new ShapedCraftingRecipeDisplay(3, 3, List.of(
            slime, bat, slime,
            bat, SlotDisplay.Empty.INSTANCE, bat,
            slime, bat, slime
        ), new SlotDisplay.ItemSlotDisplay(ModItems.ALL.get("ingredient_bat_ball").get()),
            new SlotDisplay.ItemSlotDisplay(Items.CRAFTING_TABLE)));
    }
}
