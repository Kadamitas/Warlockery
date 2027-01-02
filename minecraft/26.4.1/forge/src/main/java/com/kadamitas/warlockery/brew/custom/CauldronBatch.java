package com.kadamitas.warlockery.brew.custom;

import com.kadamitas.warlockery.brew.BrewRitual;
import com.kadamitas.warlockery.brew.CauldronChalkCircles;
import com.kadamitas.warlockery.crafting.MachineRecipeManager;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.component.CustomData;
import org.jspecify.annotations.Nullable;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Ordered ingredients already paid into the liquid. The machine inventory holds only
 * the next additions and glass, so emptying a bottle never withdraws the same inputs twice.
 */
public final class CauldronBatch {
    private static final int BOIL_TIME = 100;
    private static final String BUCKET_RECIPE = "WarlockeryBrewIngredients";
    private final List<ItemStack> dissolved = new ArrayList<>();
    private int heated;

    public boolean mixed() {
        return !dissolved.isEmpty();
    }

    public void empty() {
        heated = 0;
        dissolved.clear();
    }

    public boolean boiling() {
        return heated == BOIL_TIME;
    }

    public boolean heat(final boolean overFire) {
        final int previous = heated;
        heated = overFire ? Math.min(BOIL_TIME, heated + 1) : 0;
        return heated != previous;
    }

    public int signal(final boolean filled, final CustomBrewCauldronState state) {
        if (!filled) return 0;
        if (!boiling()) return 3;
        if (state.selectedEffects().isEmpty()) return 6;
        if (state.availablePower() < state.requiredPower()) return 9;
        return state.capacity() > state.capacityCost() ? 12 : 15;
    }

    private static @Nullable CustomBrewComponentDefinition definition(final ItemStack stack) {
        return CustomBrewDefinitionManager.INSTANCE.ingredient(stack)
            .map(CustomBrewComposer.Ingredient::definition).orElse(null);
    }

    public static List<ItemStack> actions(final List<ItemStack> ingredients) {
        return ingredients.stream().filter(stack -> !CustomBrewComposer.colorsBatch(definition(stack))).toList();
    }

    public float blastPower() {
        return Math.min(10.0F, 1.0F + actions(dissolved).size() * 0.5F);
    }

    public static boolean isBrewBucket(final ItemStack stack) {
        return stack.is(ModItems.ALL.get("bucketbrew").get())
            && stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().contains(BUCKET_RECIPE);
    }

    /** The same bucket item also holds plain colored water. Only a bound recipe is a brew. */
    public ItemStack bucket(final ServerLevel level) {
        if (!mixed()) return ItemStack.EMPTY;
        final ItemStack bucket = new ItemStack(ModItems.ALL.get("bucketbrew").get());
        CustomData.update(DataComponents.CUSTOM_DATA, bucket, tag ->
            tag.store(BUCKET_RECIPE, ItemStack.CODEC.listOf(),
                level.registryAccess().createSerializationContext(NbtOps.INSTANCE), dissolved));
        return isBrewBucket(bucket) ? bucket : ItemStack.EMPTY;
    }

    public Optional<List<ItemStack>> compatibleContents(final ServerLevel level, final ItemStack bucket) {
        if (!isBrewBucket(bucket)) return Optional.empty();
        return bucket.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
            .read(BUCKET_RECIPE, ItemStack.CODEC.listOf(), level.registryAccess().createSerializationContext(NbtOps.INSTANCE))
            .filter(contents -> !contents.isEmpty() && contents.size() <= CustomBrewFormula.MAX_COMPONENTS)
            .filter(contents -> MachineRecipeManager.INSTANCE.itemRitual(contents, false).isPresent()
                || contents.stream().allMatch(stack -> {
                final var ingredient = definition(stack);
                return stack.getCount() == 1 && (BrewRitual.isRitualItem(stack)
                    || ingredient != null && ingredient.role() != CustomBrewComponentRole.CONTAINER);
            }))
            .filter(contents -> !mixed() || sameActions(contents));
    }

    private boolean sameActions(final List<ItemStack> contents) {
        final var first = actions(dissolved);
        final var second = actions(contents);
        if (first.size() != second.size()) return false;
        for (int index = 0; index < first.size(); index++) {
            if (!ItemStack.isSameItemSameComponents(first.get(index), second.get(index))) return false;
        }
        return true;
    }

    public void restoreContents(final List<ItemStack> contents) {
        dissolved.clear();
        for (ItemStack stack : contents) CustomBrewComposer.append(dissolved, stack, CauldronBatch::definition);
    }

    public Optional<MachineRecipeManager.Match> itemRitual() {
        return MachineRecipeManager.INSTANCE.itemRitual(dissolved, true);
    }

    /** Check the candidate before replacing anything in the current mixture. */
    public boolean dissolve(final ItemStack next, final int liquid) {
        if (BrewRitual.matches(dissolved) || itemRitual().isPresent()) return false;
        final List<ItemStack> trial = new ArrayList<>(dissolved);
        if (liquid == BrewRitual.WATER) {
            final ItemStack offering = next.copyWithCount(1);
            trial.add(offering);
            if (MachineRecipeManager.INSTANCE.itemRitual(trial, false).isPresent()) {
                dissolved.add(offering);
                return true;
            }
            trial.removeLast();
        }
        CustomBrewComposer.append(trial, next.copyWithCount(1), CauldronBatch::definition);
        final var actions = actions(trial);
        if (actions.size() >= CustomBrewFormula.MAX_COMPONENTS) return false;
        if (BrewRitual.matches(List.of(next))) {
            if (!BrewRitual.prepare(actions, liquid, true, true, Integer.MAX_VALUE, CauldronChalkCircles.State.EMPTY).ready()) {
                return false;
            }
        } else if (waystone(next)) {
            if (dissolved.stream().filter(CauldronBatch::waystone).count() >= 2) return false;
        } else {
            final var manager = CustomBrewDefinitionManager.INSTANCE;
            final var ingredient = manager.ingredient(next);
            if (ingredient.isEmpty() || ingredient.get().definition().role() == CustomBrewComponentRole.CONTAINER) return false;
            if (trial.size() == dissolved.size() && dissolved.stream().anyMatch(prior ->
                ItemStack.isSameItemSameComponents(prior, next))) return false;
            if (!acceptsActions(actions, false)) return false;
        }
        dissolved.clear();
        dissolved.addAll(trial);
        return true;
    }

    private static boolean acceptsActions(final List<ItemStack> actions, final boolean pendingBrew) {
        final List<CustomBrewComposer.Ingredient> recipe = new ArrayList<>();
        for (ItemStack stack : actions) {
            if (waystone(stack)) continue;
            final var action = CustomBrewDefinitionManager.INSTANCE.ingredient(stack, actions, pendingBrew);
            if (action.isEmpty()) return false;
            recipe.add(action.get());
        }
        final var preview = CustomBrewComposer.compose(recipe, CustomBrewComposer.Conditions.ready(50_000));
        if (preview.acceptedInputs().size() == recipe.size()) return true;
        // A modifier can go in before the prepared brew which identifies its role.
        // This only admits an intermediate addition. Bottling always checks the actual ingredients again.
        return !pendingBrew && preview.failure() == CustomBrewFailure.OVER_CAPACITY && acceptsActions(actions, true);
    }

    private static boolean waystone(final ItemStack stack) {
        return stack.is(ModItems.ALL.get("ingredient_waystone_bound").get());
    }

    /** A shallow copy lets a completed ritual consume the physical inputs. */
    public NonNullList<ItemStack> inputs(final List<ItemStack> inventory) {
        final NonNullList<ItemStack> result = NonNullList.create();
        result.addAll(dissolved);
        for (ItemStack stack : inventory) if (!stack.isEmpty()) result.add(stack);
        return result;
    }

    public void payIngredients(final List<ItemStack> additions, final boolean saveRemainder) {
        for (ItemStack stack : additions) {
            if (stack.isEmpty()) continue;
            if (saveRemainder) CustomBrewComposer.append(dissolved, stack.copyWithCount(1), CauldronBatch::definition);
            stack.shrink(1);
        }
    }

    public void removeSpentTrigger() {
        dissolved.removeIf(ItemStack::isEmpty);
    }

    public void save(final ValueOutput output) {
        if (heated > 0) output.putInt("CauldronHeat", heated);
        if (mixed()) output.store("DissolvedBrew", ItemStack.CODEC.listOf(), dissolved);
    }

    public void load(final ValueInput input) {
        heated = Math.clamp(input.getIntOr("CauldronHeat", 0), 0, BOIL_TIME);
        dissolved.clear();
        input.read("DissolvedBrew", ItemStack.CODEC.listOf()).ifPresent(dissolved::addAll);
    }
}
