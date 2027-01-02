package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.registry.ModItems;
import com.mojang.serialization.MapCodec;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

public final class CombineRowanKeysRecipe extends CustomRecipe {
    private static final CombineRowanKeysRecipe INSTANCE = new CombineRowanKeysRecipe();
    public static final RecipeSerializer<CombineRowanKeysRecipe> SERIALIZER =
        new RecipeSerializer<>(MapCodec.unit(INSTANCE), StreamCodec.unit(INSTANCE));

    @Override
    public RecipeSerializer<CombineRowanKeysRecipe> getSerializer() {
        return SERIALIZER;
    }

    @Override
    public boolean matches(final CraftingInput input, final Level level) {
        return !assemble(input).isEmpty();
    }

    @Override
    public ItemStack assemble(final CraftingInput input) {
        if (input.ingredientCount() != 2) return ItemStack.EMPTY;
        ItemStack ring = ItemStack.EMPTY;
        RowanKeyState state = new RowanKeyState(java.util.List.of());
        for (final ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (!(stack.getItem() instanceof RowanKeyItem key)) return ItemStack.EMPTY;
            if (key.isKeyring()) {
                if (!ring.isEmpty()) return ItemStack.EMPTY;
                ring = stack.copyWithCount(1);
            }
            final var binding = RowanKeyState.read(stack);
            if (!key.isKeyring() && binding.doors().isEmpty()) return ItemStack.EMPTY;
            state = state.merge(binding, RowanKeyItem.UNLIMITED_CAPACITY);
        }
        if (ring.isEmpty()) ring = new ItemStack(ModItems.ALL.get("ingredient_door_keyring").get());
        else if (RowanKeyState.read(ring).doors().size() == state.doors().size()) return ItemStack.EMPTY;
        state.write(ring);
        return ring;
    }
}
