package com.kadamitas.warlockery.crafting;

import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

/** Shared counts for watched gold recipes. Reading one never consumes another vat's payment. */
public final class SilverFurnaceLedger {
    static final String FURNACE_ID = "WarlockerySilverFurnaceId";
    private static final String SMELTS = "WarlockerySilverSmelts";

    private SilverFurnaceLedger() {}

    static int watch(final AbstractFurnaceBlockEntity furnace, final String recipe) {
        final var data = furnace.components().getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        final var counts = data.getCompoundOrEmpty(SMELTS);
        if (!counts.contains(recipe)) save(furnace, data, counts, recipe, 0);
        return counts.getIntOr(recipe, 0);
    }

    static int completed(final AbstractFurnaceBlockEntity furnace, final String recipe) {
        final var data = furnace.components().getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return data.getCompoundOrEmpty(SMELTS).getIntOr(recipe, 0);
    }

    /** Runs after vanilla increments RecipesUsed, before a player can collect the XP and clear it. */
    public static void record(final AbstractFurnaceBlockEntity furnace, final RecipeHolder<?> recipe) {
        final var custom = furnace.components().get(DataComponents.CUSTOM_DATA);
        if (custom == null) return;
        final var data = custom.copyTag();
        if (!data.contains(FURNACE_ID)) return;
        final String id = recipe.id().identifier().toString();
        final var counts = data.getCompoundOrEmpty(SMELTS);
        // An old furnace can finish before either vat polls after an upgrade.
        // Its first completion starts at one regardless of the old XP balance.
        if (counts.isEmpty() || counts.contains(id)) {
            save(furnace, data, counts, id, counts.getIntOr(id, 0) + 1);
        }
    }

    private static void save(final AbstractFurnaceBlockEntity furnace, final CompoundTag data,
                             final CompoundTag counts, final String recipe, final int completed) {
        counts.putInt(recipe, completed);
        data.put(SMELTS, counts);
        furnace.setComponents(DataComponentMap.builder().addAll(furnace.components())
            .set(DataComponents.CUSTOM_DATA, CustomData.of(data)).build());
        furnace.setChanged();
    }
}
