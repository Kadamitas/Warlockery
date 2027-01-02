package com.kadamitas.warlockery.crafting;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.brew.custom.CustomBrewDefinitionManager;
import com.kadamitas.warlockery.crafting.MachineRecipeCatalog.PreparedRecipe;
import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import com.kadamitas.warlockery.util.FluidIngredient;
import com.kadamitas.warlockery.util.IngredientAllocator.Allocation;
import com.kadamitas.warlockery.util.ItemIngredient;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

public final class MachineRecipeManager extends SimpleJsonResourceReloadListener<MachineRecipeDefinition> {
    private static final Identifier FLOWING_SPIRIT = Identifier.fromNamespaceAndPath(
        Warlockery.MOD_ID, "cauldron_flowing_spirit"
    );
    private static final Identifier FLOWING_SPIRIT_BREW = Identifier.fromNamespaceAndPath(
        Warlockery.MOD_ID, "kettle_brew_flowing_spirit"
    );
    public static final MachineRecipeManager INSTANCE = new MachineRecipeManager();
    private volatile MachineRecipeCatalog catalog = MachineRecipeCatalog.EMPTY;
    private volatile long revision;

    public static boolean allowsDimension(final Identifier recipe, final Identifier dimension) {
        return (!FLOWING_SPIRIT.equals(recipe) && !FLOWING_SPIRIT_BREW.equals(recipe))
            || SpiritWorldRuntime.SPIRIT_WORLD.identifier().equals(dimension);
    }

    private MachineRecipeManager() {
        super(MachineRecipeDefinition.CODEC, FileToIdConverter.json("warlockery_machine"));
    }

    @Override
    protected void apply(
        final Map<Identifier, MachineRecipeDefinition> definitions,
        final ResourceManager resourceManager,
        final ProfilerFiller profiler
    ) {
        final Map<Identifier, MachineRecipeDefinition> validRecipes = definitions.entrySet().stream()
            .filter(entry -> validate(entry.getKey(), entry.getValue()))
            .collect(Collectors.toUnmodifiableMap(
                Map.Entry::getKey,
                Map.Entry::getValue
            ));
        final MachineRecipeCatalog loaded = MachineRecipeCatalog.create(validRecipes);
        catalog = loaded;
        revision++;
        Warlockery.LOGGER.info("Loaded {} Warlockery machine recipes", loaded.definitions().size());
    }

    public Optional<Match> find(final MachineProfile profile, final NonNullList<ItemStack> inventory) {
        return find(profile, inventory, FluidStack.EMPTY, Integer.MAX_VALUE);
    }

    public Optional<Match> find(
        final MachineProfile profile,
        final NonNullList<ItemStack> inventory,
        final FluidStack fluid
    ) {
        return find(profile, inventory, fluid, Integer.MAX_VALUE);
    }

    public Optional<Match> find(
        final MachineProfile profile,
        final NonNullList<ItemStack> inventory,
        final FluidStack fluid,
        final int altarPower
    ) {
        return find(catalog.forMachine(profile.recipeType()), profile, inventory, fluid, altarPower);
    }

    public static java.util.function.Function<NonNullList<ItemStack>, Optional<Match>> inputMatcher(
        final List<Match> recipes, final MachineProfile profile
    ) {
        final MachineRecipeCatalog supplied = MachineRecipeCatalog.create(recipes.stream()
            .collect(Collectors.toUnmodifiableMap(Match::id, Match::recipe)));
        final List<PreparedRecipe> prepared = supplied.forMachine(profile.recipeType());
        return inventory -> find(prepared, profile, inventory, FluidStack.EMPTY, Integer.MAX_VALUE);
    }

    private static Optional<Match> find(
        final List<PreparedRecipe> recipes,
        final MachineProfile profile,
        final NonNullList<ItemStack> inventory,
        final FluidStack fluid,
        final int altarPower
    ) {
        final int slots = Math.min(profile.inputSlots(), inventory.size());
        final int count = itemCount(inventory, slots);
        if (count == 0) {
            return Optional.empty();
        }
        final List<ItemStack> inputs = machineInputs(profile, inventory.subList(0, slots));
        for (final PreparedRecipe prepared : recipes) {
            final MachineRecipeDefinition recipe = prepared.definition();
            if (count < prepared.requiredItemCount()
                || profile.rejectsUnexpectedInputs() && count != prepared.requiredItemCount()
                || mixedConversion(prepared, inputs)
                || altarPower < recipe.powerMode().requiredAvailablePower(recipe.altarPower())) {
                continue;
            }
            if (recipe.fluid().isPresent()) {
                if (fluid.getAmount() < recipe.fluid().get().amount() || !matchesFluid(prepared, fluid)) {
                    continue;
                }
            } else if (profile.rejectsUnexpectedInputs() && !fluid.isEmpty()) {
                continue;
            }
            // Every recipe requires at least one item. Reject unrelated inventories before allocating.
            final List<ItemStack> eligible = recipeInputs(profile, prepared, inputs);
            if (canUseAny(prepared, eligible)
                && prepared.allocationPlan().allocate(eligible, ItemStack::getCount).complete()) {
                return Optional.of(new Match(prepared.id(), recipe));
            }
        }
        return Optional.empty();
    }

    // A partially assembled batch may already contain its prerequisite (for example
    // Sprouting for Cursed Leaping). Only re-bottle that ingredient when it is alone.
    private static boolean mixedConversion(final PreparedRecipe recipe, final List<ItemStack> inputs) {
        return recipe.requiredItemCount() == 1 && recipe.primaryOutput().startsWith("warlockery:ingredient_brew_")
            && "kettle".equals(recipe.definition().machine())
            && inputs.stream().anyMatch(stack -> !stack.isEmpty() && !recipe.ingredients().getFirst().matches(stack));
    }

    static int specificity(final MachineRecipeDefinition recipe) {
        return recipe.inputs().stream().mapToInt(input -> {
            if (!input.ingredient().startsWith("#")) {
                return 3;
            }
            return input.ingredient().startsWith("#c:") || input.ingredient().startsWith("#minecraft:") ? 1 : 2;
        }).sum();
    }

    public boolean acceptsInput(final MachineProfile profile, final ItemStack stack) {
        return acceptsInput(profile, -1, stack);
    }

    public boolean acceptsInput(final MachineProfile profile, final int slot, final ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        final MachineRecipeCatalog current = catalog;
        if (slot >= 0 && profile.hasPrimaryInputSlot() && !profile.hasDedicatedInputSlot()) {
            for (final PreparedRecipe prepared : current.forMachine(profile.recipeType())) {
                if (prepared.matchesRole(slot, stack)) {
                    return true;
                }
            }
            return false;
        }
        if (slot >= 0 && profile.hasDedicatedInputSlot()
            && profile.isDedicatedInputSlot(slot) != matchesDedicatedIngredient(profile, stack)) {
            return false;
        }
        if (profile.isDedicatedInputSlot(slot) && "alchemical_oven".equals(profile.recipeType())) {
            return matchesDedicatedIngredient(profile, stack);
        }
        for (final ItemIngredient ingredient : current.inputsFor(profile.recipeType())) {
            if (ingredient.matches(stack)) {
                return true;
            }
        }
        return "cauldron".equals(profile.recipeType()) && CustomBrewDefinitionManager.INSTANCE.acceptsInput(stack);
    }

    public Diagnostic diagnose(final MachineProfile profile, final NonNullList<ItemStack> inventory) {
        return diagnose(profile, inventory, FluidStack.EMPTY, Integer.MAX_VALUE);
    }

    public Diagnostic diagnose(
        final MachineProfile profile,
        final NonNullList<ItemStack> inventory,
        final FluidStack fluid
    ) {
        return diagnose(profile, inventory, fluid, Integer.MAX_VALUE);
    }

    public Diagnostic diagnose(
        final MachineProfile profile,
        final NonNullList<ItemStack> inventory,
        final FluidStack fluid,
        final int altarPower
    ) {
        final int slots = profile.inputSlots();
        final int count = itemCount(inventory, slots);
        if (count == 0 && fluid.isEmpty()) {
            return Diagnostic.EMPTY;
        }
        final List<ItemStack> inputs = inventory.subList(0, slots);
        final List<ItemStack> available = machineInputs(profile, inputs);
        PreparedRecipe best = null;
        Allocation bestAllocation = null;
        int bestScore = Integer.MIN_VALUE;
        for (final PreparedRecipe prepared : catalog.forMachine(profile.recipeType())) {
            final MachineRecipeDefinition recipe = prepared.definition();
            if (mixedConversion(prepared, available)) continue;
            final int power = recipe.powerMode().requiredAvailablePower(recipe.altarPower());
            final boolean fluidMatches = matchesFluid(prepared, fluid);
            final int requiredFluid = recipe.fluid().isPresent() ? recipe.fluid().get().amount() : 0;
            final int availableFluid = fluidMatches ? fluid.getAmount() : 0;
            final int bonus = (requiredFluid > 0 && availableFluid >= requiredFluid ? 1 : 0)
                + (power > 0 && altarPower >= power ? 1 : 0);
            final List<ItemStack> eligible = recipeInputs(profile, prepared, available);
            if (bonus == 0 && !canUseAny(prepared, eligible)) {
                continue;
            }
            final Allocation allocation = prepared.allocationPlan().allocate(eligible, ItemStack::getCount);
            final int matched = allocation.matchedCount();
            // Rank by totals. Build per-slot diagnostics only for the winner.
            final int missing = prepared.requiredItemCount() - matched
                + Math.max(0, requiredFluid - availableFluid) + Math.max(0, power - Math.max(0, altarPower));
            final int wrong = count - matched + (fluidMatches || fluid.isEmpty() ? 0 : fluid.getAmount());
            final int score = (matched + bonus) * 100 - missing * 12 - wrong * 20;
            if (best == null || score > bestScore || score == bestScore && prepared.id().compareTo(best.id()) < 0) {
                best = prepared;
                bestAllocation = allocation;
                bestScore = score;
            }
        }

        final List<WrongInput> wrong = new ArrayList<>();
        for (int slot = 0; slot < slots; slot++) {
            final ItemStack stack = inputs.get(slot);
            final int reserved = bestAllocation == null ? 0 : bestAllocation.reservedBySlot().get(slot);
            if (stack.getCount() > reserved) {
                wrong.add(new WrongInput(itemId(stack), stack.getCount() - reserved));
            }
        }
        if (best == null) {
            return new Diagnostic("", "", 0, List.of(), wrong);
        }
        final List<MissingInput> missing = new ArrayList<>();
        for (final var requirement : bestAllocation.requirements()) {
            if (!requirement.complete()) {
                missing.add(new MissingInput(requirement.requirement().ingredient(), requirement.missing()));
            }
        }
        final MachineRecipeDefinition recipe = best.definition();
        final boolean fluidMatches = matchesFluid(best, fluid);
        if (recipe.fluid().isPresent()) {
            final var expected = recipe.fluid().get();
            final int amount = expected.amount() - (fluidMatches ? fluid.getAmount() : 0);
            if (amount > 0) {
                missing.add(new MissingInput(expected.ingredient(), amount));
            }
        }
        if (!fluidMatches && !fluid.isEmpty()) {
            wrong.add(new WrongInput(fluidId(fluid), fluid.getAmount()));
        }
        final int power = recipe.powerMode().requiredAvailablePower(recipe.altarPower());
        if (power > altarPower) {
            missing.add(new MissingInput("warlockery:altar_power", power - Math.max(0, altarPower)));
        }
        return new Diagnostic(best.id().toString(), best.primaryOutput(), recipe.processingTime(), missing, wrong);
    }

    public void consumeInputs(
        final MachineRecipeDefinition recipe,
        final NonNullList<ItemStack> inventory,
        final int inputSlots
    ) {
        final List<ItemStack> inputs = inventory.subList(0, Math.min(inputSlots, inventory.size()));
        catalog.allocationPlan(recipe)
            .allocate(inputs, ItemStack::getCount)
            .consumeFrom(inputs);
    }

    public void consumeFluid(
        final MachineRecipeDefinition recipe,
        final ResourceHandler<FluidResource> handler
    ) {
        recipe.fluid().ifPresent(input -> {
            final FluidIngredient ingredient = FluidIngredient.parse(input.ingredient()).orElseThrow();
            try (var transaction = Transaction.openRoot()) {
                int remaining = input.amount();
                for (int index = 0; index < handler.size() && remaining > 0; index++) {
                    final FluidResource resource = handler.getResource(index);
                    if (ingredient.matches(resource)) {
                        remaining -= handler.extract(index, resource, remaining, transaction);
                    }
                }
                if (remaining == 0) {
                    transaction.commit();
                }
            }
        });
    }

    /** A loose item is paid into the boiling liquid one at a time. Never count a stack as several offerings. */
    public Optional<Match> itemRitual(final List<ItemStack> drops, final boolean completeOnly) {
        if (drops.isEmpty() || drops.size() > 6) return Optional.empty();
        for (var stack : drops) if (stack.isEmpty() || stack.getCount() != 1) return Optional.empty();
        for (var recipe : catalog.forMachine("cauldron")) {
            if (recipe.matchesItemRitual(drops, completeOnly)) {
                return Optional.of(new Match(recipe.id(), recipe.definition()));
            }
        }
        return Optional.empty();
    }

    public List<ItemStack> createOutputs(final MachineRecipeDefinition recipe) {
        return recipe.outputs().stream().map(output -> {
            final Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(output.item()));
            return item == null ? ItemStack.EMPTY : new ItemStack(item, output.count());
        }).toList();
    }

    private static int itemCount(final List<ItemStack> inventory, final int slots) {
        int total = 0;
        for (int slot = 0; slot < slots; slot++) {
            total += inventory.get(slot).getCount();
        }
        return total;
    }

    private static boolean matchesFluid(final PreparedRecipe recipe, final FluidStack fluid) {
        return recipe.fluid().isPresent() && recipe.fluid().get().matches(fluid);
    }

    private static boolean canUseAny(final PreparedRecipe recipe, final List<ItemStack> inputs) {
        for (final ItemIngredient ingredient : recipe.ingredients()) {
            for (final ItemStack stack : inputs) {
                if (ingredient.matches(stack)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<ItemStack> machineInputs(final MachineProfile profile, final List<ItemStack> inputs) {
        if (!profile.hasDedicatedInputSlot()) {
            return inputs;
        }
        final ItemIngredient dedicated = profile.dedicatedInputIngredient().flatMap(ItemIngredient::parse).orElse(null);
        return filterSlots(inputs, (slot, stack) ->
            profile.isDedicatedInputSlot(slot) == (dedicated != null && dedicated.matches(stack)));
    }

    private static List<ItemStack> recipeInputs(
        final MachineProfile profile, final PreparedRecipe recipe, final List<ItemStack> inputs
    ) {
        return profile.hasPrimaryInputSlot() ? filterSlots(inputs, recipe::matchesRole) : inputs;
    }

    private static List<ItemStack> filterSlots(
        final List<ItemStack> inputs, final BiPredicate<Integer, ItemStack> allowed
    ) {
        List<ItemStack> filtered = inputs;
        for (int slot = 0; slot < inputs.size(); slot++) {
            final ItemStack stack = inputs.get(slot);
            if (!stack.isEmpty() && !allowed.test(slot, stack)) {
                if (filtered == inputs) {
                    filtered = new ArrayList<>(inputs);
                }
                filtered.set(slot, ItemStack.EMPTY);
            }
        }
        return filtered;
    }

    public static boolean matchesDedicatedIngredient(final MachineProfile profile, final ItemStack stack) {
        return profile.dedicatedInputIngredient()
            .flatMap(ItemIngredient::parse)
            .filter(ingredient -> ingredient.matches(stack))
            .isPresent();
    }

    /**
     * Uses the same parsed item/tag semantics as live slot validation so JEI also handles
     * datapack aliases that resolve to a machine's dedicated ingredient.
     */
    public static boolean ingredientUsesDedicatedSlot(
        final MachineProfile profile,
        final String recipeIngredient
    ) {
        if (!profile.hasDedicatedInputSlot()) {
            return false;
        }
        if (profile.dedicatedInputIngredient().filter(recipeIngredient::equals).isPresent()) {
            return true;
        }
        return profile.dedicatedInputIngredient()
            .flatMap(ItemIngredient::parse)
            .flatMap(dedicated -> ItemIngredient.parse(recipeIngredient)
                .map(ingredient -> ingredientsOverlap(ingredient, dedicated)))
            .orElse(false);
    }

    private static boolean ingredientsOverlap(
        final ItemIngredient left,
        final ItemIngredient right
    ) {
        if (!left.tag() && !right.tag()) {
            return left.id().equals(right.id());
        }
        if (left.tag() && right.tag()) {
            final TagKey<Item> rightTag = TagKey.create(Registries.ITEM, right.id());
            return StreamSupport.stream(BuiltInRegistries.ITEM
                    .getTagOrEmpty(TagKey.create(Registries.ITEM, left.id()))
                    .spliterator(), false)
                .anyMatch(holder -> holder.is(rightTag));
        }
        final ItemIngredient tag = left.tag() ? left : right;
        final ItemIngredient exact = left.tag() ? right : left;
        final TagKey<Item> tagKey = TagKey.create(Registries.ITEM, tag.id());
        return BuiltInRegistries.ITEM.get(exact.id()).filter(holder -> holder.is(tagKey)).isPresent();
    }

    private static String itemId(final ItemStack stack) {
        final Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id == null ? "minecraft:air" : id.toString();
    }

    private static String fluidId(final FluidStack stack) {
        final Identifier id = BuiltInRegistries.FLUID.getKey(stack.getFluid());
        return id == null ? "minecraft:empty" : id.toString();
    }

    private static boolean validate(final Identifier id, final MachineRecipeDefinition recipe) {
        final Optional<MachineProfile> profile = MachineProfiles.forRecipeType(recipe.machine());
        final boolean machineValid = profile
            .filter(value -> value.hasFuelSlot() == recipe.requiresFuel())
            .filter(value -> recipe.inputs().size() <= value.inputSlots())
            .filter(value -> recipe.outputs().size() <= value.outputSlots())
            .isPresent();
        final boolean countsValid = recipe.processingTime() > 0 && recipe.altarPower() >= 0
            && recipe.inputs().stream().allMatch(input -> input.count() > 0)
            && recipe.outputs().stream().allMatch(output -> output.count() > 0);
        final boolean inputsValid = recipe.inputs().stream()
            .allMatch(input -> input.validPotion()
                && ItemIngredient.parse(input.ingredient()).filter(ItemIngredient::isResolvable).isPresent());
        final boolean fluidValid = recipe.fluid()
            .map(input -> profile.filter(MachineProfile::supportsFluids).isPresent()
                && FluidIngredient.parse(input.ingredient()).filter(FluidIngredient::isResolvable).isPresent())
            .orElse(true);
        final boolean outputsValid = recipe.outputs().stream().allMatch(output -> {
            final Identifier itemId = Identifier.tryParse(output.item());
            return itemId != null && BuiltInRegistries.ITEM.containsKey(itemId);
        });
        if (!machineValid || !countsValid || !inputsValid || !fluidValid || !outputsValid) {
            Warlockery.LOGGER.error("Skipping invalid Warlockery machine recipe {}", id);
            return false;
        }
        return true;
    }

    public List<Identifier> ids() {
        return List.copyOf(catalog.definitions().keySet());
    }

    public Optional<Match> byId(final Identifier id) {
        return catalog.definition(id).map(recipe -> new Match(id, recipe));
    }

    public List<Match> all() {
        return catalog.definitions().entrySet().stream()
            .map(entry -> new Match(entry.getKey(), entry.getValue()))
            .toList();
    }

    public long revision() {
        return revision;
    }

    public record Match(Identifier id, MachineRecipeDefinition recipe) {
    }

    public record MissingInput(String ingredient, int count) {
        public static final Codec<MissingInput> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("ingredient").forGetter(MissingInput::ingredient),
            Codec.INT.fieldOf("count").forGetter(MissingInput::count)
        ).apply(instance, MissingInput::new));
    }

    public record WrongInput(String item, int count) {
        public static final Codec<WrongInput> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("item").forGetter(WrongInput::item),
            Codec.INT.fieldOf("count").forGetter(WrongInput::count)
        ).apply(instance, WrongInput::new));
    }

    public record Diagnostic(
        String recipe,
        String output,
        int processingTime,
        List<MissingInput> missing,
        List<WrongInput> wrong
    ) {
        public static final Diagnostic EMPTY = new Diagnostic("", "", 0, List.of(), List.of());
        public static final Codec<Diagnostic> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("recipe").forGetter(Diagnostic::recipe),
            Codec.STRING.fieldOf("output").forGetter(Diagnostic::output),
            Codec.INT.fieldOf("processing_time").forGetter(Diagnostic::processingTime),
            MissingInput.CODEC.listOf().fieldOf("missing").forGetter(Diagnostic::missing),
            WrongInput.CODEC.listOf().fieldOf("wrong").forGetter(Diagnostic::wrong)
        ).apply(instance, Diagnostic::new));

        public Diagnostic {
            missing = List.copyOf(missing);
            wrong = List.copyOf(wrong);
        }

        public boolean isEmpty() {
            return recipe.isEmpty() && missing.isEmpty() && wrong.isEmpty();
        }

        public boolean showGreenCheck(final MachineProfile profile, final MachineStatus status) {
            return inputsReady(profile) && status.canRun();
        }

        public boolean inputsReady(final MachineProfile profile) {
            return !recipe.isEmpty() && missing.isEmpty() && (!profile.rejectsUnexpectedInputs() || wrong.isEmpty());
        }
    }
}
