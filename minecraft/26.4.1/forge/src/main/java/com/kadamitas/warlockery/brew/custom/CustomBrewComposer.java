package com.kadamitas.warlockery.brew.custom;

import com.kadamitas.warlockery.brew.BrewBehavior;
import com.kadamitas.warlockery.brew.BrewEffectSpec;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Function;
import net.minecraft.resources.Identifier;

public final class CustomBrewComposer {
    // Smallest possible portion. The bottler determines the actual measure for each draw.
    public static final int WATER_REQUIRED = 100;
    private static final int MAX_BOOSTS = 7;
    private static final int MAX_POWER_LEVEL = 8;
    private static final int MAX_DURATION_MULTIPLIER = 16;

    private CustomBrewComposer() {
    }

    public static CustomBrewCauldronState invalidInput(
        final List<Ingredient> acceptedIngredients,
        final String rejectedItem,
        final Conditions conditions
    ) {
        final List<String> accepted = acceptedIngredients.stream().map(Ingredient::id).toList();
        final List<String> selected = acceptedIngredients.stream()
            .filter(ingredient -> ingredient.definition().role() == CustomBrewComponentRole.EFFECT)
            .map(Ingredient::id)
            .toList();
        return failed(
            acceptedIngredients,
            accepted,
            selected,
            CustomBrewFailure.INVALID_INPUT,
            rejectedItem,
            0,
            0,
            conditions,
            Optional.empty()
        );
    }

    public static CustomBrewCauldronState compose(
        final List<Ingredient> ingredients,
        final Conditions conditions
    ) {
        return compose(ingredients, conditions, false);
    }

    static boolean colorsBatch(final CustomBrewComponentDefinition definition) {
        return definition != null && definition.modifier() == CustomBrewModifier.COLOR_FROM_INGREDIENT;
    }

    /** A later delivery replaces the previous one. Dyed wool only sets the appearance of the liquid. */
    static <T> void append(final List<T> batch, final T addition, final Function<T, CustomBrewComponentDefinition> resolve) {
        final var current = resolve.apply(addition);
        if (colorsBatch(current)) {
            batch.removeIf(previous -> colorsBatch(resolve.apply(previous)));
        } else if (current != null && current.role() == CustomBrewComponentRole.DELIVERY) {
            batch.removeIf(previous -> {
                final var before = resolve.apply(previous);
                return before != null && before.role() == CustomBrewComponentRole.DELIVERY;
            });
        }
        batch.add(addition);
    }

    static CustomBrewCauldronState compose(
        final List<Ingredient> inputs, final Conditions conditions, final boolean ritual
    ) {
        final List<Ingredient> ingredients = new ArrayList<>(inputs.size());
        for (Ingredient input : inputs) append(ingredients, input, Ingredient::definition);
        if (ingredients.isEmpty()) {
            return CustomBrewCauldronState.EMPTY;
        }
        if (ingredients.size() > CustomBrewFormula.MAX_COMPONENTS && ingredients.stream()
            .filter(input -> !colorsBatch(input.definition())).count() > CustomBrewFormula.MAX_COMPONENTS) {
            return failed(
                ingredients,
                List.of(),
                List.of(),
                CustomBrewFailure.TOO_MANY_COMPONENTS,
                Integer.toString(CustomBrewFormula.MAX_COMPONENTS),
                0,
                0,
                conditions,
                Optional.empty()
            );
        }

        final ArrayList<String> accepted = new ArrayList<>();
        final ArrayList<String> selectedEffects = new ArrayList<>();
        final ArrayList<BrewEffectSpec> effects = new ArrayList<>();
        final ArrayList<BrewBehavior> behaviors = new ArrayList<>();
        final ArrayList<CustomBrewFormula.Step> steps = new ArrayList<>();
        final Set<String> sinceLastEffect = new HashSet<>();
        int capacity = 0;
        int capacityCost = 0;
        int requiredPower = 0;
        int powerLevel = 0;
        int durationMultiplier = 1;
        int totalPowerBoosts = 0;
        int totalDurationBoosts = 0;
        int extent = 1;
        int lingering = 1;
        int color = 0x385A46;
        OptionalInt dye = OptionalInt.empty();
        int quaff = 0;
        int containers = 0;
        boolean canAffectEntities = false;
        boolean pendingInversion = false;
        boolean hideParticles = false;
        boolean skipBlocks = false;
        boolean skipEntities = false;
        boolean uncappedDamage = false;
        boolean unlimitedBoosts = false;
        Optional<CustomBrewDelivery> explicitDelivery = Optional.empty();

        for (int index = 0; index < ingredients.size(); index++) {
            final Ingredient ingredient = ingredients.get(index);
            final CustomBrewComponentDefinition definition = ingredient.definition();
            if (colorsBatch(definition)) {
                dye = ingredient.color();
                continue;
            }
            if (definition.role() == CustomBrewComponentRole.CONTAINER && (ritual || index != ingredients.size() - 1)
                || sinceLastEffect.contains(ingredient.id())) {
                return failed(ingredients, accepted, selectedEffects, CustomBrewFailure.WRONG_ORDER,
                    ingredient.id(), capacity, capacityCost, conditions, Optional.empty());
            }
            final int threshold = definition.threshold();
            switch (definition.role()) {
                case CAPACITY -> {
                    if (threshold == 0 || capacity < threshold) {
                        capacity = Math.min(64, capacity + definition.value());
                    }
                    unlimitedBoosts |= definition.unlimitedBoosts();
                }
                case POWER -> {
                    if (threshold == 0 || powerLevel < threshold) {
                        if (powerLevel + definition.value() > MAX_POWER_LEVEL
                            || !unlimitedBoosts && totalPowerBoosts + definition.value() > MAX_BOOSTS) {
                            return failed(ingredients, accepted, selectedEffects, CustomBrewFailure.POWER_LIMIT,
                                ingredient.id(), capacity, capacityCost, conditions, Optional.empty());
                        }
                        powerLevel += definition.value();
                        totalPowerBoosts += definition.value();
                    }
                }
                case DURATION -> {
                    if (threshold == 0 || durationMultiplier - 1 < threshold) {
                        if (durationMultiplier * definition.multiplier() > MAX_DURATION_MULTIPLIER && threshold == 0
                            || !unlimitedBoosts && totalDurationBoosts >= MAX_BOOSTS) {
                            return failed(ingredients, accepted, selectedEffects, CustomBrewFailure.DURATION_LIMIT,
                                ingredient.id(), capacity, capacityCost, conditions, Optional.empty());
                        }
                        // Tiered roots add one base duration. Untiered data packs retain their multiplier.
                        durationMultiplier = threshold > 0 ? durationMultiplier + 1
                            : Math.round(durationMultiplier * definition.multiplier());
                        totalDurationBoosts++;
                    }
                }
                case EXTENT -> extent = advanceTier(extent, definition.value());
                case LINGERING -> lingering = advanceTier(lingering, definition.value());
                case DELIVERY -> explicitDelivery = definition.delivery();
                case MODIFIER -> {
                    switch (definition.modifier()) {
                        case HIDE_PARTICLES -> hideParticles = true;
                        case INVERT_NEXT -> pendingInversion = true;
                        case SKIP_BLOCKS -> skipBlocks = true;
                        case SKIP_ENTITIES -> skipEntities = true;
                        case UNCAPPED_DAMAGE -> uncappedDamage = true;
                        case QUAFF -> quaff = Math.min(8, quaff + definition.value());
                        case COLOR_FROM_INGREDIENT, NONE -> { }
                    }
                }
                case EFFECT -> {
                    final CustomBrewComponentDefinition.Payload payload = definition.payload(pendingInversion);
                    if (payload.empty()) {
                        return failed(ingredients, accepted, selectedEffects, CustomBrewFailure.INVALID_MODIFIER,
                            ingredient.id(), capacity, capacityCost, conditions, Optional.empty());
                    }
                    capacityCost += definition.capacityCost();
                    if (capacityCost > capacity) {
                        return failed(ingredients, accepted, selectedEffects, CustomBrewFailure.OVER_CAPACITY,
                            Integer.toString(capacityCost - capacity), capacity, capacityCost, conditions, Optional.empty());
                    }
                    final int oldEffects = effects.size();
                    final int oldBehaviors = behaviors.size();
                    if (!skipEntities) {
                        for (BrewEffectSpec effect : payload.effects()) {
                            effects.add(powered(effect, powerLevel, durationMultiplier, uncappedDamage));
                        }
                    }
                    for (BrewBehavior behavior : payload.behaviors()) {
                        if (behavior != BrewBehavior.FUEL && CustomBrewBehaviorTargets.allows(behavior, skipBlocks, skipEntities)) {
                            behaviors.add(behavior);
                            canAffectEntities |= !skipEntities && CustomBrewBehaviorTargets.affectsEntities(behavior);
                        }
                    }
                    if (effects.size() == oldEffects && behaviors.size() == oldBehaviors) {
                        return failed(ingredients, accepted, selectedEffects, CustomBrewFailure.NO_APPLICABLE_EFFECT,
                            ingredient.id(), capacity, capacityCost, conditions, Optional.empty());
                    }
                    if (effects.size() > CustomBrewFormula.MAX_PAYLOADS || behaviors.size() > CustomBrewFormula.MAX_PAYLOADS) {
                        return failed(ingredients, accepted, selectedEffects, CustomBrewFailure.TOO_MANY_COMPONENTS,
                            ingredient.id(), capacity, capacityCost, conditions, Optional.empty());
                    }
                    color = dye.orElse(payload.color());
                    steps.add(new CustomBrewFormula.Step(
                        effects.size() - oldEffects, behaviors.size() - oldBehaviors, powerLevel,
                        durationMultiplier, payload.behaviors().contains(BrewBehavior.APPLY_TINT_SKIN)
                            ? payload.color() : color, hideParticles, skipBlocks, skipEntities, uncappedDamage,
                        ingredient.biome()
                    ));
                    selectedEffects.add(ingredient.id());
                    sinceLastEffect.clear();
                    pendingInversion = false;
                    powerLevel = 0;
                    durationMultiplier = 1;
                    hideParticles = false;
                }
                case CONTAINER -> containers++;
            }
            requiredPower = Math.min(50_000, requiredPower + definition.altarPower());
            accepted.add(ingredient.id());
            sinceLastEffect.add(ingredient.id());
        }

        if (pendingInversion || powerLevel != 0 || durationMultiplier != 1 || hideParticles) {
            return failed(ingredients, accepted, selectedEffects, CustomBrewFailure.INVALID_MODIFIER,
                "effect", capacity, capacityCost, conditions, Optional.empty());
        }
        if (selectedEffects.isEmpty()) {
            return failed(
                ingredients,
                accepted,
                selectedEffects,
                CustomBrewFailure.MISSING_EFFECT,
                "effect",
                capacity,
                capacityCost,
                conditions,
                Optional.empty()
            );
        }
        if (!ritual && containers == 0) {
            return failed(
                ingredients,
                accepted,
                selectedEffects,
                CustomBrewFailure.MISSING_CONTAINER,
                "container",
                capacity,
                capacityCost,
                conditions,
                Optional.empty()
            );
        }
        // A biome change always uses the instant impact path, even with a gas or liquid ingredient.
        final CustomBrewDelivery delivery = behaviors.contains(BrewBehavior.SHIFT_SEASONS)
            ? CustomBrewDelivery.THROWABLE
            : explicitDelivery.orElse(ritual ? CustomBrewDelivery.THROWABLE : CustomBrewDelivery.DRINKABLE);
        // Drinking, triggers and gas contact only run the entity side of an action.
        if (!ritual && delivery != CustomBrewDelivery.THROWABLE && delivery != CustomBrewDelivery.LIQUID
            && effects.isEmpty() && !canAffectEntities) {
            return failed(ingredients, accepted, selectedEffects, CustomBrewFailure.NO_APPLICABLE_EFFECT,
                "payload", capacity, capacityCost, conditions, Optional.empty());
        }
        final int peakStrength = steps.stream().mapToInt(CustomBrewFormula.Step::powerLevel).max().orElse(0);
        final int maxDuration = steps.stream().mapToInt(CustomBrewFormula.Step::durationMultiplier).max().orElse(1);
        final CustomBrewFormula formula = new CustomBrewFormula(
            accepted, selectedEffects, delivery, effects, behaviors, capacity, capacityCost,
            peakStrength, maxDuration, extent, lingering, requiredPower, dye.orElse(color),
            3.0F + (extent - 1), 1.0F + 0.5F * peakStrength,
            steps.stream().allMatch(CustomBrewFormula.Step::hideParticles),
            steps.stream().allMatch(CustomBrewFormula.Step::skipBlocks),
            steps.stream().allMatch(CustomBrewFormula.Step::skipEntities),
            uncappedDamage, quaff, steps
        );

        final CustomBrewFailure environmentFailure;
        final String detail;
        if (!conditions.waterCompatible() && conditions.fluidAmount() > 0) {
            environmentFailure = CustomBrewFailure.WRONG_FLUID;
            detail = conditions.fluidId();
        } else if (conditions.fluidAmount() < WATER_REQUIRED) {
            environmentFailure = CustomBrewFailure.MISSING_WATER;
            detail = Integer.toString(WATER_REQUIRED - conditions.fluidAmount());
        } else if (conditions.availablePower() < requiredPower) {
            environmentFailure = CustomBrewFailure.MISSING_POWER;
            detail = Integer.toString(requiredPower - conditions.availablePower());
        } else if (!conditions.heated()) {
            environmentFailure = CustomBrewFailure.MISSING_HEAT;
            detail = "heat";
        } else if (!conditions.outputAvailable()) {
            environmentFailure = CustomBrewFailure.OUTPUT_BLOCKED;
            detail = "output";
        } else {
            environmentFailure = CustomBrewFailure.NONE;
            detail = "";
        }
        return failed(
            ingredients,
            accepted,
            selectedEffects,
            environmentFailure,
            detail,
            capacity,
            capacityCost,
            conditions,
            Optional.of(formula)
        );
    }

    private static int advanceTier(final int level, final int threshold) {
        return level < Math.min(4, threshold) ? level + 1 : level;
    }

    private static BrewEffectSpec powered(
        final BrewEffectSpec effect, final int powerLevel, final int durationMultiplier,
        final boolean uncappedDamage
    ) {
        return new BrewEffectSpec(
            effect.effect(),
            Math.clamp((long) effect.duration() * durationMultiplier, 1, Integer.MAX_VALUE),
            Math.min(effect.amplifier() + powerLevel,
                CustomBrewFormula.amplifierLimit(effect.effect(), uncappedDamage))
        );
    }

    private static CustomBrewCauldronState failed(
        final List<Ingredient> ingredients,
        final List<String> accepted,
        final List<String> selectedEffects,
        final CustomBrewFailure failure,
        final String detail,
        final int capacity,
        final int capacityCost,
        final Conditions conditions,
        final Optional<CustomBrewFormula> formula
    ) {
        return new CustomBrewCauldronState(
            !ingredients.isEmpty(),
            selectedEffects,
            accepted,
            failure,
            detail,
            capacity,
            capacityCost,
            conditions.availablePower(),
            formula.map(CustomBrewFormula::altarPower).orElseGet(() -> ingredients.stream()
                .filter(input -> !colorsBatch(input.definition()))
                .limit(accepted.size()).mapToInt(i -> i.definition().altarPower()).sum()),
            formula,
            0
        );
    }

    public record Ingredient(
        String id,
        CustomBrewComponentDefinition definition,
        OptionalInt color,
        Optional<Identifier> biome
    ) {
        public Ingredient(String id, CustomBrewComponentDefinition definition, OptionalInt color) {
            this(id, definition, color, Optional.empty());
        }

        public Ingredient {
            if (id == null || id.isBlank()) {
                throw new IllegalArgumentException("Custom brew component id cannot be blank");
            }
            color = color == null ? OptionalInt.empty() : color;
        }

        public static Ingredient of(final String id, final CustomBrewComponentDefinition definition) {
            return new Ingredient(id, definition, OptionalInt.empty());
        }
    }

    public record Conditions(
        int fluidAmount,
        boolean waterCompatible,
        String fluidId,
        int availablePower,
        boolean heated,
        boolean outputAvailable
    ) {
        public static Conditions ready(final int availablePower) {
            return new Conditions(WATER_REQUIRED, true, "minecraft:water", availablePower, true, true);
        }

        public Conditions {
            fluidAmount = Math.max(0, fluidAmount);
            availablePower = Math.max(0, availablePower);
            fluidId = fluidId == null ? "" : fluidId;
        }
    }
}
