package com.kadamitas.warlockery.crafting;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.kadamitas.warlockery.util.CountedIngredient;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.Potions;

public record MachineRecipeDefinition(
    String machine,
    List<Input> inputs,
    List<Output> outputs,
    int processingTime,
    boolean requiresFuel,
    Optional<FluidInput> fluid,
    int altarPower,
    PowerMode powerMode,
    Optional<ItemRitual> itemRitual
) {
    public static final Codec<MachineRecipeDefinition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING.fieldOf("machine").forGetter(MachineRecipeDefinition::machine),
        Input.CODEC.listOf().fieldOf("inputs").forGetter(MachineRecipeDefinition::inputs),
        Output.CODEC.listOf().fieldOf("outputs").forGetter(MachineRecipeDefinition::outputs),
        Codec.INT.optionalFieldOf("processing_time", 200).forGetter(MachineRecipeDefinition::processingTime),
        Codec.BOOL.optionalFieldOf("requires_fuel", false).forGetter(MachineRecipeDefinition::requiresFuel),
        FluidInput.CODEC.optionalFieldOf("fluid").forGetter(MachineRecipeDefinition::fluid),
        Codec.INT.optionalFieldOf("altar_power", 0).forGetter(MachineRecipeDefinition::altarPower),
        PowerMode.CODEC.optionalFieldOf("power_mode").forGetter(recipe -> Optional.of(recipe.powerMode())),
        ItemRitual.CODEC.optionalFieldOf("item_ritual").forGetter(MachineRecipeDefinition::itemRitual)
    ).apply(instance, (machine, inputs, outputs, processingTime, requiresFuel, fluid, altarPower, powerMode, itemRitual) ->
        new MachineRecipeDefinition(
            machine,
            inputs,
            outputs,
            processingTime,
            requiresFuel,
            fluid,
            altarPower,
            powerMode.orElseGet(() -> PowerMode.legacyDefault(altarPower)),
            itemRitual
        )
    ));

    public MachineRecipeDefinition(
        final String machine,
        final List<Input> inputs,
        final List<Output> outputs,
        final int processingTime,
        final boolean requiresFuel,
        final Optional<FluidInput> fluid,
        final int altarPower
    ) {
        this(
            machine,
            inputs,
            outputs,
            processingTime,
            requiresFuel,
            fluid,
            altarPower,
            PowerMode.legacyDefault(altarPower)
        );
    }

    public MachineRecipeDefinition(final String machine, final List<Input> inputs, final List<Output> outputs,
                                   final int processingTime, final boolean requiresFuel, final Optional<FluidInput> fluid,
                                   final int altarPower, final PowerMode powerMode) {
        this(machine, inputs, outputs, processingTime, requiresFuel, fluid, altarPower, powerMode, Optional.empty());
    }

    /** One input finishes the physical three-bucket offering. Existing menu costs stay independent. */
    public record ItemRitual(int triggerIndex, int extraPower) {
        static final Codec<ItemRitual> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(0, 5).fieldOf("trigger_index").forGetter(ItemRitual::triggerIndex),
            Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("extra_power", 0).forGetter(ItemRitual::extraPower)
        ).apply(instance, ItemRitual::new));
    }

    public MachineRecipeDefinition {
        inputs = List.copyOf(inputs);
        outputs = List.copyOf(outputs);
        fluid = fluid == null ? Optional.empty() : fluid;
        if (inputs.isEmpty() || inputs.size() > 6) {
            throw new IllegalArgumentException("A machine recipe needs between one and six inputs");
        }
        if (outputs.isEmpty() || outputs.size() > 4) {
            throw new IllegalArgumentException("A machine recipe needs between one and four outputs");
        }
        if (itemRitual.isPresent()) {
            final var ritual = itemRitual.get();
            if (!"cauldron".equals(machine) || requiresFuel || outputs.size() != 1
                || ritual.triggerIndex() < 0 || ritual.triggerIndex() >= inputs.size()
                || inputs.stream().anyMatch(input -> input.count() != 1)
                || fluid.isEmpty() || !fluid.get().ingredient().equals("#minecraft:water") || fluid.get().amount() > 3_000
                || ritual.extraPower() < 0 || (long) altarPower + ritual.extraPower() > Integer.MAX_VALUE) {
                throw new IllegalArgumentException("An item ritual needs one result and single offerings in a water cauldron");
            }
        }
        if (processingTime <= 0) {
            throw new IllegalArgumentException("processing_time must be positive");
        }
        if (altarPower < 0 || powerMode == null) {
            throw new IllegalArgumentException("Machine altar power must be valid");
        }
        if ((altarPower == 0) != (powerMode == PowerMode.NONE)) {
            throw new IllegalArgumentException("Machine power mode must agree with altar_power");
        }
    }

    public record FluidInput(String ingredient, int amount) {
        public static final Codec<FluidInput> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("ingredient").forGetter(FluidInput::ingredient),
            Codec.INT.optionalFieldOf("amount", 250).forGetter(FluidInput::amount)
        ).apply(instance, FluidInput::new));

        public FluidInput {
            if (ingredient.isBlank() || amount <= 0) {
                throw new IllegalArgumentException("Machine fluid ingredient and amount must be valid");
            }
        }
    }

    public record Input(String ingredient, int count, Optional<Identifier> potion) implements CountedIngredient {
        public Input(final String ingredient, final int count) {
            this(ingredient, count, Optional.empty());
        }

        public static final Codec<Input> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("ingredient").forGetter(Input::ingredient),
            Codec.INT.optionalFieldOf("count", 1).forGetter(Input::count),
            Identifier.CODEC.optionalFieldOf("potion").forGetter(Input::potion)
        ).apply(instance, Input::new));

        // JSON definitions also load before registry bootstrap. Resolve IDs at catalog validation time.
        public boolean validPotion() {
            return potion.isEmpty() || BuiltInRegistries.POTION.containsKey(potion.orElseThrow());
        }

        /** The kettle and recipe viewers must agree on the exact contents of a potion bottle. */
        public Optional<Holder<Potion>> requiredPotion(final Identifier recipe) {
            if (potion.isPresent()) {
                final Identifier id = potion.orElseThrow();
                return Optional.of(BuiltInRegistries.POTION.get(id)
                    .orElseThrow(() -> new IllegalArgumentException("Unknown potion " + id)));
            }
            // Existing packs predate per-slot potion requirements.
            final boolean drink = ingredient.equals("minecraft:potion");
            if (!recipe.getNamespace().equals("warlockery") || !drink && !ingredient.equals("minecraft:splash_potion")) {
                return Optional.empty();
            }
            return switch (recipe.getPath()) {
                case "kettle_infernal_animus", "kettle_infernal_animus_splash" -> Optional.of(Potions.STRONG_HARMING);
                case "kettle_brew_revealing" -> drink ? Optional.of(Potions.NIGHT_VISION) : Optional.empty();
                case "kettle_mystic_unguent" -> drink ? Optional.of(Potions.LONG_STRENGTH) : Optional.empty();
                default -> Optional.empty();
            };
        }

        public Input {
            if (potion.isPresent() && !ingredient.equals("minecraft:potion") && !ingredient.equals("minecraft:splash_potion")) {
                throw new IllegalArgumentException("A potion requirement needs a potion bottle");
            }
            if (ingredient.isBlank() || count <= 0) {
                throw new IllegalArgumentException("Machine input ingredient and count must be valid");
            }
        }
    }

    public record Output(String item, int count) {
        public static final Codec<Output> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("item").forGetter(Output::item),
            Codec.INT.optionalFieldOf("count", 1).forGetter(Output::count)
        ).apply(instance, Output::new));

        public Output {
            if (item.isBlank() || count <= 0) {
                throw new IllegalArgumentException("Machine output item and count must be valid");
            }
        }
    }
}
