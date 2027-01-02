package com.kadamitas.warlockery.crafting;

import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

public record MachineProfile(
    String recipeType,
    int inputSlots,
    int outputStart,
    int outputSlots,
    int fuelSlot,
    boolean requiresExternalHeat,
    boolean rejectsUnexpectedInputs,
    boolean supportsFluids,
    String displayBlock,
    Optional<String> dedicatedInputIngredient,
    boolean hasPrimaryInputSlot
) {
    public static final int INVENTORY_SIZE = 9;

    public MachineProfile {
        if (recipeType.isBlank() || inputSlots < 0 || outputStart < inputSlots || outputSlots <= 0 || fuelSlot < -1
            || outputSlots > INVENTORY_SIZE - outputStart || fuelSlot >= outputStart || displayBlock.isBlank()) {
            throw new IllegalArgumentException("Invalid machine profile");
        }
        dedicatedInputIngredient = dedicatedInputIngredient == null ? Optional.empty() : dedicatedInputIngredient;
        if (dedicatedInputIngredient.filter(String::isBlank).isPresent()
            || dedicatedInputIngredient.isPresent() && inputSlots == 0
            || hasPrimaryInputSlot && inputSlots == 0) {
            throw new IllegalArgumentException("Invalid dedicated machine input");
        }
    }

    public boolean hasFuelSlot() {
        return fuelSlot >= 0;
    }

    public boolean hasDedicatedInputSlot() {
        return dedicatedInputIngredient.isPresent();
    }

    public int dedicatedInputSlot() {
        return hasDedicatedInputSlot() ? inputSlots - 1 : -1;
    }

    public boolean isDedicatedInputSlot(final int slot) {
        return slot == dedicatedInputSlot();
    }

    public int outputEnd() {
        return outputStart + outputSlots;
    }

    public boolean acceptsItem(
        final int slot,
        final ItemStack stack,
        final boolean authoritative,
        final Predicate<ItemStack> inputPredicate,
        final Predicate<ItemStack> fuelPredicate
    ) {
        if (slot < 0 || stack.isEmpty()) {
            return false;
        }
        if (hasFuelSlot() && slot == fuelSlot()) {
            return !authoritative || fuelPredicate.test(stack);
        }
        return slot < inputSlots() && (!authoritative || inputPredicate.test(stack));
    }

    public boolean accepts(final Direction face, final int slot) {
        if ("alchemical_oven".equals(recipeType)) {
            return face == Direction.UP ? slot >= 0 && slot < inputSlots : slot == fuelSlot || isDedicatedInputSlot(slot);
        }
        if (face == Direction.DOWN || slot < 0) return false;
        return face != Direction.UP && hasFuelSlot() ? slot == fuelSlot : slot < inputSlots;
    }

    public boolean extractsOutput(final Direction face, final int slot) {
        final boolean outputFace = "alchemical_oven".equals(recipeType)
            ? face.getAxis().isHorizontal() : face == Direction.DOWN;
        return outputFace && slot >= outputStart && slot < outputEnd();
    }

    public boolean extractsFuelRemainder(final Direction face, final int slot) {
        return face == Direction.DOWN && hasFuelSlot() && slot == fuelSlot;
    }

    public int[] slotsFor(final Direction face) {
        if ("alchemical_oven".equals(recipeType)) {
            if (face == Direction.DOWN) return new int[]{dedicatedInputSlot(), fuelSlot};
            if (face != Direction.UP) return new int[]{outputStart + 1, outputStart, outputStart + 2, outputStart + 3,
                dedicatedInputSlot(), fuelSlot};
        }
        if (face == Direction.DOWN) {
            final int[] slots = new int[outputSlots + (hasFuelSlot() ? 1 : 0)];
            for (int i = 0; i < outputSlots; i++) slots[i] = outputStart + i;
            if (hasFuelSlot()) slots[outputSlots] = fuelSlot;
            return slots;
        }
        if (face != Direction.UP && hasFuelSlot()) return new int[]{fuelSlot};
        final int[] slots = new int[inputSlots];
        for (int i = 0; i < inputSlots; i++) slots[i] = i;
        return slots;
    }
}
