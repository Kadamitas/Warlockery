package com.kadamitas.warlockery.item;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

public final class LoadBitingBeltRecipe extends CustomRecipe {
    private static final LoadBitingBeltRecipe INSTANCE = new LoadBitingBeltRecipe();
    public static final RecipeSerializer<LoadBitingBeltRecipe> SERIALIZER =
        new RecipeSerializer<>(MapCodec.unit(INSTANCE), StreamCodec.unit(INSTANCE));

    @Override
    public RecipeSerializer<LoadBitingBeltRecipe> getSerializer() { return SERIALIZER; }

    @Override
    public boolean matches(final CraftingInput input, final Level level) {
        return !assemble(input).isEmpty();
    }

    @Override
    public ItemStack assemble(final CraftingInput input) {
        ItemStack receiver = ItemStack.EMPTY;
        ItemStack potion = ItemStack.EMPTY;
        for (int i = 0; i < input.size(); i++) {
            final ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) continue;
            if (potion.isEmpty() && stack.is(Items.POTION)) potion = stack;
            else if (receiver.isEmpty() && stack.getItem() instanceof BitingBeltItem) receiver = stack;
            else return ItemStack.EMPTY;
        }
        if (receiver.isEmpty() || potion.isEmpty()) return ItemStack.EMPTY;
        final var dose = singleDose(potion);
        if (dose.isEmpty()) return ItemStack.EMPTY;
        final var result = receiver.copyWithCount(1);
        BitingBeltState.read(result).append(BitingBeltItem.store(dose.orElseThrow())).write(result);
        return result;
    }

    // Belts and lice accept the same single-effect bottles, including custom equivalents.
    static Optional<MobEffectInstance> singleDose(final ItemStack potion) {
        final var effects = potion.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY)
            .getAllEffects().iterator();
        if (!effects.hasNext()) return Optional.empty();
        final var dose = effects.next();
        if (effects.hasNext() || dose.getDuration() < 1 || !Set.of(MobEffects.REGENERATION, MobEffects.SPEED,
            MobEffects.FIRE_RESISTANCE, MobEffects.POISON, MobEffects.INSTANT_HEALTH, MobEffects.NIGHT_VISION,
            MobEffects.WEAKNESS, MobEffects.STRENGTH, MobEffects.SLOWNESS, MobEffects.INSTANT_DAMAGE,
            MobEffects.INVISIBILITY).contains(dose.getEffect())) return Optional.empty();
        return Optional.of(dose);
    }
}
