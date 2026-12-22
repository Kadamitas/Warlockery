package com.kadamitas.warlockery.crafting;

import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;

/** A furnace result and its independently collected by-product. Recompute when inputs or recipes change. */
public record OvenSmelting(int slot, String id, ItemStack result, ItemStack fume, float experience) {
    private record Product(ItemStack stack, float experience) {}

    public static boolean canCook(final ServerLevel level, final ItemStack input) {
        return furnaceResult(level, input).isPresent();
    }

    private static Optional<Product> furnaceResult(final ServerLevel level, final ItemStack input) {
        if (input.isEmpty()) return Optional.empty();
        final SingleRecipeInput recipeInput = new SingleRecipeInput(input);
        return level.recipeAccess().getRecipeFor(RecipeType.SMELTING, recipeInput, level)
            .map(holder -> new Product(holder.value().assemble(recipeInput), holder.value().experience()))
            .filter(product -> eligible(product.stack()));
    }

    private static boolean eligible(final ItemStack output) {
        // Odd pork was an edible generic ingredient. Its furnace recipe did not pass the oven's ItemFood check.
        if (output.is(ModItems.ALL.get("ingredient_odd_porkchop_cooked").get())) return false;
        return output.has(DataComponents.FOOD) || output.is(Items.COAL) || output.is(Items.CHARCOAL)
            || output.is(ModItems.ALL.get("ingredient_ash_wood").get());
    }

    public static Optional<OvenSmelting> find(
        final ServerLevel level, final MachineProfile profile, final NonNullList<ItemStack> inventory
    ) {
        final MachineRecipeManager manager = MachineRecipeManager.INSTANCE;
        for (int slot = 0; slot < profile.dedicatedInputSlot(); slot++) {
            final ItemStack input = inventory.get(slot);
            if (input.isEmpty()) continue;
            final Optional<Product> product = furnaceResult(level, input);
            if (product.isEmpty()) continue;
            final ItemStack result = product.get().stack();
            final float experience = product.get().experience() / result.getCount();
            // The oven cards select the tree's fume. The actual, component-bearing furnace result wins.
            final NonNullList<ItemStack> sample = NonNullList.withSize(profile.inputSlots(), ItemStack.EMPTY);
            final ItemStack source = fumeSource(input);
            if (source.isEmpty()) {
                return Optional.of(new OvenSmelting(slot, "warlockery:oven_no_fume", result, ItemStack.EMPTY, experience));
            }
            sample.set(0, source);
            final Optional<MachineRecipeManager.Match> card = manager.find(profile, sample);
            if (card.isPresent()) {
                final List<ItemStack> outputs = manager.createOutputs(card.get().recipe());
                final ItemStack fume = outputs.size() > 1 && outputs.get(1).is(WarlockeryTags.Items.ALCHEMICAL_FUMES)
                    ? outputs.get(1).copyWithCount(1) : ItemStack.EMPTY;
                return Optional.of(new OvenSmelting(slot, card.get().id().toString(), result, fume, experience));
            }
            final String recipe = result.has(DataComponents.FOOD) ? "warlockery:oven_food" : "warlockery:oven_logs";
            return Optional.of(new OvenSmelting(slot, recipe, result,
                new ItemStack(ModItems.ALL.get("ingredient_foul_fume").get()), experience));
        }
        return Optional.empty();
    }

    // Only change the selection of the fume. The original stack must itself have an eligible furnace recipe.
    private static ItemStack fumeSource(final ItemStack input) {
        // The old mod compared the exact unlocalized name. Its species-qualified fir misses that
        // branch and yields foul fume, as does the modern biomesoplenty:fir_sapling.
        final boolean legacySapling = "tile.bop.saplings".equals(input.getItem().getDescriptionId());
        if (!input.has(DataComponents.CUSTOM_DATA) && !legacySapling) return input;
        final var data = input.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (legacySapling && (input.getDamageValue() == 6 || data.getIntOr("Damage", -1) == 6)) {
            return new ItemStack(Items.SPRUCE_SAPLING);
        }
        final String id = BuiltInRegistries.ITEM.getKey(input.getItem()).toString();
        // Native species take precedence over Forestry tree data in the original oven.
        if (!data.contains("Genome") || input.is(Items.OAK_SAPLING) || input.is(Items.SPRUCE_SAPLING)
            || input.is(Items.BIRCH_SAPLING) || input.is(Items.ACACIA_SAPLING) || input.is(Items.DARK_OAK_SAPLING)
            || "warlockery:alder_sapling".equals(id) || "warlockery:rowan_sapling".equals(id)
            || "warlockery:hawthorn_sapling".equals(id)) return input;
        final var genes = data.getCompoundOrEmpty("Genome").getListOrEmpty("Chromosomes");
        if (genes.isEmpty()) return ItemStack.EMPTY;
        return switch (genes.getCompoundOrEmpty(0).getStringOr("UID0", "")) {
            case "forestry.treeOak" -> new ItemStack(Items.OAK_SAPLING);
            case "forestry.treeSpruce" -> new ItemStack(Items.SPRUCE_SAPLING);
            case "forestry.treeBirch" -> new ItemStack(Items.BIRCH_SAPLING);
            default -> ItemStack.EMPTY;
        };
    }

    public MachineRecipeManager.Diagnostic diagnostic(final int ticks) {
        return new MachineRecipeManager.Diagnostic(
            id, BuiltInRegistries.ITEM.getKey(result.getItem()).toString(), ticks, List.of(), List.of());
    }

    public boolean fits(final ItemStack existing) {
        return existing.isEmpty() || ItemStack.isSameItemSameComponents(existing, result)
            && existing.getCount() + result.getCount() <= existing.getMaxStackSize();
    }

    public boolean canCollect(final NonNullList<ItemStack> inventory, final MachineProfile profile) {
        if (fume.isEmpty() || !inventory.get(profile.dedicatedInputSlot()).is(ModItems.ALL.get("ingredient_clay_jar").get())) {
            return false;
        }
        final ItemStack collected = inventory.get(profile.outputStart() + 1);
        // The original collection slot keeps the last space free on an existing stack.
        return collected.isEmpty() || ItemStack.isSameItemSameComponents(collected, fume)
            && collected.getCount() + 1 < collected.getMaxStackSize();
    }

    public void finish(final NonNullList<ItemStack> inventory, final MachineProfile profile, final boolean capture) {
        final int main = profile.outputStart();
        final ItemStack product = inventory.get(main);
        if (product.isEmpty()) inventory.set(main, result.copy());
        else product.grow(result.getCount());
        inventory.get(slot).shrink(1);
        if (!capture || !canCollect(inventory, profile)) return;
        final ItemStack collected = inventory.get(main + 1);
        if (collected.isEmpty()) inventory.set(main + 1, fume.copy());
        else collected.grow(1);
        inventory.get(profile.dedicatedInputSlot()).shrink(1);
    }
}
