package com.kadamitas.warlockery.brew.custom;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.brew.BrewItem;
import com.kadamitas.warlockery.brew.BrewRitual;
import com.kadamitas.warlockery.item.BiomeNoteItem;
import com.kadamitas.warlockery.item.BiomeNoteState;
import com.kadamitas.warlockery.util.FluidContents;
import com.kadamitas.warlockery.util.ItemIngredient;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.IntStream;
import java.util.stream.Collectors;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.tags.FluidTags;

public final class CustomBrewDefinitionManager extends SimpleJsonResourceReloadListener<CustomBrewComponentDefinition> {
    public static final CustomBrewDefinitionManager INSTANCE = new CustomBrewDefinitionManager();
    private volatile Map<Identifier, CustomBrewComponentDefinition> definitions = Map.of();
    private volatile List<ResolvedDefinition> resolved = List.of();
    private volatile long revision;

    private CustomBrewDefinitionManager() {
        super(CustomBrewComponentDefinition.CODEC, FileToIdConverter.json("custom_brew_component"));
    }

    @Override
    protected void apply(
        final Map<Identifier, CustomBrewComponentDefinition> loaded,
        final ResourceManager resourceManager,
        final ProfilerFiller profiler
    ) {
        final Map<Identifier, CustomBrewComponentDefinition> valid = loaded.entrySet().stream()
            .filter(entry -> validate(entry.getKey(), entry.getValue()))
            .sorted(Map.Entry.comparingByKey())
            .collect(Collectors.toMap(
                Map.Entry::getKey,
                Map.Entry::getValue,
                (_, replacement) -> replacement,
                LinkedHashMap::new
            ));
        definitions = Collections.unmodifiableMap(valid);
        resolved = valid.entrySet().stream()
            .map(entry -> new ResolvedDefinition(
                entry.getKey(),
                entry.getValue(),
                ItemIngredient.parse(entry.getValue().ingredient()).orElseThrow()
            ))
            .sorted(Comparator
                .comparingInt((ResolvedDefinition entry) -> entry.definition().priority()).reversed()
                .thenComparing(entry -> entry.ingredient().tag())
                .thenComparing(entry -> entry.id().toString()))
            .toList();
        revision++;
        Warlockery.LOGGER.info("Loaded {} custom brew components", definitions.size());
    }

    public Inspection inspect(
        final NonNullList<ItemStack> inventory,
        final int inputSlots,
        final FluidContents fluid,
        final int availablePower,
        final boolean heated,
        final boolean outputAvailable,
        final boolean previouslyEngaged
    ) {
        final List<ItemStack> orderedStacks = IntStream.range(0, Math.min(inputSlots, inventory.size()))
            .mapToObj(inventory::get)
            .filter(stack -> !stack.isEmpty())
            .toList();
        if (orderedStacks.isEmpty()) {
            return new Inspection(false, CustomBrewCauldronState.EMPTY);
        }

        final ArrayList<CustomBrewComposer.Ingredient> ingredients = new ArrayList<>();
        String invalid = "";
        for (ItemStack stack : orderedStacks) {
            final var ingredient = ingredient(stack, orderedStacks, false);
            if (ingredient.isEmpty()) {
                invalid = itemId(stack);
                break;
            }
            ingredients.add(ingredient.orElseThrow());
        }

        final boolean hasEffect = ingredients.stream()
            .anyMatch(ingredient -> ingredient.definition().role() == CustomBrewComponentRole.EFFECT);
        final boolean engaged = hasEffect || previouslyEngaged;
        if (!engaged) {
            return new Inspection(false, CustomBrewCauldronState.EMPTY);
        }
        if (!invalid.isEmpty()) {
            return new Inspection(true, CustomBrewComposer.invalidInput(
                ingredients,
                invalid,
                CustomBrewComposer.Conditions.ready(availablePower)
            ));
        }

        final Identifier fluidIdentifier = BuiltInRegistries.FLUID.getKey(fluid.getFluid());
        final CustomBrewComposer.Conditions conditions = new CustomBrewComposer.Conditions(
            fluid.getAmount(),
            fluid.isEmpty() || BuiltInRegistries.FLUID.wrapAsHolder(fluid.getFluid()).is(FluidTags.WATER),
            fluidIdentifier == null ? "minecraft:empty" : fluidIdentifier.toString(),
            availablePower,
            heated,
            outputAvailable
        );
        return new Inspection(true, CustomBrewComposer.compose(ingredients, conditions));
    }

    public List<Identifier> ids() {
        return List.copyOf(definitions.keySet());
    }

    public Optional<CustomBrewComponentDefinition> byId(final Identifier id) {
        return Optional.ofNullable(definitions.get(id));
    }

    public boolean acceptsInput(final ItemStack stack) {
        return !stack.isEmpty() && (match(stack).isPresent() || BrewRitual.isRitualItem(stack));
    }

    /** Called after the ritual handler separates the terminal item from its brew. */
    public CustomBrewCauldronState composeRitual(
        final List<ItemStack> components, final CustomBrewComposer.Conditions conditions
    ) {
        final List<CustomBrewComposer.Ingredient> ingredients = new ArrayList<>();
        for (ItemStack stack : components) {
            if (stack.isEmpty()) {
                continue;
            }
            final var ingredient = ingredient(stack, components, false);
            if (ingredient.isEmpty()) {
                return CustomBrewComposer.invalidInput(ingredients, itemId(stack), conditions);
            }
            ingredients.add(ingredient.orElseThrow());
        }
        return CustomBrewComposer.compose(ingredients, conditions, true);
    }

    Optional<CustomBrewComposer.Ingredient> ingredient(final ItemStack stack) {
        return ingredient(stack, List.of(), false);
    }

    Optional<CustomBrewComposer.Ingredient> ingredient(
        final ItemStack stack, final List<ItemStack> batch, final boolean pendingBrew
    ) {
        return match(stack).map(match -> {
            final var entry = contextualIngredient(match, stack, batch, pendingBrew);
            return new CustomBrewComposer.Ingredient(
                entry.id().toString(), entry.definition(), color(stack), BiomeNoteState.read(stack)
            );
        });
    }

    // The same item can stand for an effect or for a modifier of a prepared brew.
    // Resolve from the whole batch so buckets, menu slots and thrown items agree.
    private ResolvedDefinition contextualIngredient(
        final ResolvedDefinition entry, final ItemStack stack, final List<ItemStack> batch, final boolean pendingBrew
    ) {
        if (entry.definition().role() != CustomBrewComponentRole.EFFECT || stack.getItem() instanceof BrewItem) return entry;
        final String effect = entry.definition().sourceBrew().orElse("");
        final boolean fish = effect.equals("water_breathing");
        if (!fish && !effect.equals("sinking")) return entry;
        if (!pendingBrew && batch.stream().noneMatch(other -> other.getItem() instanceof BrewItem
            || (fish ? other.is(Items.GLISTERING_MELON_SLICE) : isExtent(other)))) return entry;

        // Respect tag removals and do not reinterpret a prepared effect or an unrelated pack ingredient.
        return resolved.stream().filter(option -> fish
                ? option.definition().modifier() == CustomBrewModifier.UNCAPPED_DAMAGE
                : option.definition().role() == CustomBrewComponentRole.EXTENT && option.definition().value() == 4)
            .filter(option -> option.ingredient().matches(stack)).findFirst().orElse(entry);
    }

    private boolean isExtent(final ItemStack stack) {
        return match(stack).filter(option -> option.definition().role() == CustomBrewComponentRole.EXTENT).isPresent();
    }

    public long revision() {
        return revision;
    }

    private Optional<ResolvedDefinition> match(final ItemStack stack) {
        if (stack.getItem() instanceof BiomeNoteItem && BiomeNoteState.read(stack).isEmpty()) {
            return Optional.empty();
        }
        return resolved.stream().filter(entry -> entry.ingredient().matches(stack)).findFirst();
    }

    private static OptionalInt color(final ItemStack stack) {
        final Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null) {
            return OptionalInt.empty();
        }
        final String path = id.getPath();
        return java.util.Arrays.stream(DyeColor.values())
            .filter(dye -> path.equals(dye.getName() + "_wool") || path.startsWith(dye.getName() + "_"))
            .mapToInt(dye -> net.minecraft.util.CommonColors.TEXTURE_TINT_COLORS.pick(dye) & 0xFFFFFF)
            .findFirst();
    }

    private static String itemId(final ItemStack stack) {
        final Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id == null ? "minecraft:air" : id.toString();
    }

    private static boolean validate(final Identifier id, final CustomBrewComponentDefinition definition) {
        final boolean effectsResolvable = definition.effects().stream().allMatch(effect -> {
            final Identifier effectId = Identifier.tryParse(effect.effect());
            return effectId != null && BuiltInRegistries.MOB_EFFECT.containsKey(effectId);
        });
        final boolean valid = definition.structurallyValid() && definition.resolvable() && effectsResolvable;
        if (!valid) {
            Warlockery.LOGGER.error("Skipping invalid custom brew component {}", id);
        }
        return valid;
    }

    public record Inspection(boolean engaged, CustomBrewCauldronState state) {
    }

    private record ResolvedDefinition(
        Identifier id,
        CustomBrewComponentDefinition definition,
        ItemIngredient ingredient
    ) {
    }
}
