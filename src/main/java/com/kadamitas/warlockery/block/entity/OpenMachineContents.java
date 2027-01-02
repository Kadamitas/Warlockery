package com.kadamitas.warlockery.block.entity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/** What can be seen in an open vessel. Inventory counts, item data and output slots stay private. */
public record OpenMachineContents(List<Item> ingredients, Fluid fluid, int amount) {
    static final OpenMachineContents EMPTY = new OpenMachineContents(List.of(), Fluids.EMPTY, 0);
    static final Codec<OpenMachineContents> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        BuiltInRegistries.ITEM.byNameCodec().listOf(0, 6).fieldOf("ingredients").forGetter(OpenMachineContents::ingredients),
        BuiltInRegistries.FLUID.byNameCodec().fieldOf("fluid").forGetter(OpenMachineContents::fluid),
        Codec.intRange(0, 4000).fieldOf("amount").forGetter(OpenMachineContents::amount)
    ).apply(instance, OpenMachineContents::new));

    public OpenMachineContents {
        ingredients = List.copyOf(ingredients);
    }

    // Keep the previous snapshot across idle ticks and stack count changes.
    OpenMachineContents sample(final List<ItemStack> slots, final int inputs, final Fluid liquid, final int volume) {
        int seen = 0;
        for (int i = 0; i < inputs; i++) {
            final ItemStack stack = slots.get(i);
            if (stack.isEmpty()) continue;
            if (seen == ingredients.size() || ingredients.get(seen) != stack.getItem()) {
                final List<Item> updated = new ArrayList<>(inputs);
                for (int j = 0; j < inputs; j++) {
                    if (!slots.get(j).isEmpty()) updated.add(slots.get(j).getItem());
                }
                return new OpenMachineContents(updated, liquid, volume);
            }
            seen++;
        }
        if (seen == ingredients.size() && fluid == liquid && amount == volume) return this;
        return new OpenMachineContents(ingredients.subList(0, seen), liquid, volume);
    }
}
