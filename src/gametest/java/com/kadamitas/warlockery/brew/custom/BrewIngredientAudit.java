package com.kadamitas.warlockery.brew.custom;

import com.kadamitas.warlockery.item.BiomeNoteItem;
import com.kadamitas.warlockery.item.BiomeNoteState;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Ask the real resolver about each advertised ingredient, both alone and with a prepared brew. */
public final class BrewIngredientAudit {
    private BrewIngredientAudit() {}

    public static List<String> selections(final ItemStack sample) {
        final ItemStack input = sample.copy();
        if (input.getItem() instanceof BiomeNoteItem) {
            BiomeNoteState.write(input, Identifier.withDefaultNamespace("plains"));
        }
        final var resolver = CustomBrewDefinitionManager.INSTANCE;
        final var prepared = new ItemStack(ModItems.ALL.get("brew_fast_movement").get());
        return Stream.of(resolver.ingredient(input), resolver.ingredient(input, List.of(input, prepared), false))
            .flatMap(java.util.Optional::stream).map(CustomBrewComposer.Ingredient::id).distinct().toList();
    }
}
