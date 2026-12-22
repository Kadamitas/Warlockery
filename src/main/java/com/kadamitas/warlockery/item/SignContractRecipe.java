package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

public final class SignContractRecipe extends CustomRecipe {
    private static final SignContractRecipe INSTANCE = new SignContractRecipe();
    public static final RecipeSerializer<SignContractRecipe> SERIALIZER =
        new RecipeSerializer<>(MapCodec.unit(INSTANCE), StreamCodec.unit(INSTANCE));

    @Override
    public RecipeSerializer<SignContractRecipe> getSerializer() {
        return SERIALIZER;
    }

    @Override
    public boolean matches(final CraftingInput input, final Level level) {
        return !assemble(input).isEmpty();
    }

    @Override
    public ItemStack assemble(final CraftingInput input) {
        if (input.ingredientCount() != 2) return ItemStack.EMPTY;
        ItemStack contract = ItemStack.EMPTY;
        ItemStack vial = ItemStack.EMPTY;
        for (final var stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (stack.is(ModItems.ALL.get("sympathetic_vial").get())) {
                vial = stack;
            } else if (stack.is(WarlockeryTags.Items.INFERNAL_CONTRACTS)
                && !(stack.getItem() instanceof TormentContractItem) && SympatheticBinding.read(stack).isEmpty()) {
                contract = stack;
            }
        }
        if (contract.isEmpty() || vial.isEmpty()) return ItemStack.EMPTY;
        final var binding = SympatheticBinding.read(vial);
        if (binding.isEmpty()) return ItemStack.EMPTY;
        final ItemStack signed = contract.copyWithCount(1);
        binding.get().write(signed);
        signed.set(DataComponents.LORE, new ItemLore(List.of(Component.translatable(
            "tooltip.warlockery.sympathetic_vial.bound", binding.get().targetName()
        ))));
        return signed;
    }
}
