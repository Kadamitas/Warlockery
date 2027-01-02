package com.kadamitas.warlockery.compat.jei;

import com.kadamitas.warlockery.item.BindDollRecipe;
import com.kadamitas.warlockery.item.DollKind;
import com.kadamitas.warlockery.item.SpecialCraftDisplays;
import com.kadamitas.warlockery.item.SpecialCraftDisplays.Example;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IIngredientAcceptor;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import mezz.jei.api.runtime.IIngredientManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.display.SlotDisplay;

/** Give JEI a crafting layout for the actual synced recipe, preserving its server ID and special status. */
final class SpecialCraftExtension implements ICraftingCategoryExtension<CustomRecipe> {
    private final IIngredientManager ingredients;
    private final List<List<ItemStack>> inputs;
    private final List<ItemStack> outputs;
    private final int width;
    private final int height;

    static void register(final IVanillaCategoryExtensionRegistration registration) {
        final var category = registration.getCraftingCategory();
        for (final var display : SpecialCraftDisplays.values()) {
            final var examples = display.examples();
            if (!examples.isEmpty()) {
                category.addExtension(display.recipeClass(),
                    new SpecialCraftExtension(registration.getJeiHelpers().getIngredientManager(), examples));
            }
        }
    }

    private SpecialCraftExtension(final IIngredientManager ingredients, final List<Example> examples) {
        this.ingredients = ingredients;
        final var first = examples.getFirst();
        width = first.shapeless() ? 0 : first.width();
        height = first.shapeless() ? 0 : first.height();
        final int size = examples.stream().mapToInt(row -> row.inputs().size()).max().orElseThrow();
        inputs = IntStream.range(0, size).mapToObj(index -> examples.stream()
            .map(row -> index < row.inputs().size() ? row.inputs().get(index) : ItemStack.EMPTY).toList()).toList();
        outputs = examples.stream().map(Example::output).toList();
    }

    @Override
    public int getWidth(final RecipeHolder<CustomRecipe> holder) {
        return width;
    }

    @Override
    public int getHeight(final RecipeHolder<CustomRecipe> holder) {
        return height;
    }

    @Override
    public List<SlotDisplay> getIngredients(final RecipeHolder<CustomRecipe> holder) {
        return inputs.stream().map(column -> {
            final var choices = column.stream().filter(stack -> !stack.isEmpty())
                .<SlotDisplay>map(stack -> new SlotDisplay.ItemStackSlotDisplay(ItemStackTemplate.fromNonEmptyStack(stack)))
                .distinct().toList();
            return switch (choices.size()) {
                case 0 -> SlotDisplay.Empty.INSTANCE;
                case 1 -> choices.getFirst();
                default -> new SlotDisplay.Composite(choices);
            };
        }).toList();
    }

    @Override
    public void setRecipe(final RecipeHolder<CustomRecipe> holder, final IRecipeLayoutBuilder layout,
                          final ICraftingGridHelper grid, final IFocusGroup focuses) {
        final var slots = grid.createAndSetInputs(layout, List.of(), width, height);
        final var linked = new ArrayList<IIngredientAcceptor<?>>();
        for (int i = 0; i < inputs.size(); i++) {
            final var column = inputs.get(i);
            if (column.stream().allMatch(ItemStack::isEmpty)) continue;
            final var slot = slots.get(i);
            describe(slot);
            if (column.stream().allMatch(stack -> ItemStack.matches(column.getFirst(), stack))) {
                slot.add(column.getFirst());
            } else {
                // Blood Link takes two samples. Leave the second slot blank on every other doll.
                slot.addOptionalTypedIngredients(column.stream().map(this::ingredient).toList());
                linked.add(slot);
            }
        }
        final var output = grid.createAndSetOutputs(layout, outputs);
        describe(output);
        if (holder.value() instanceof BindDollRecipe) {
            // Only this variant of the shapeless family is sensitive to vial order.
            output.addRichTooltipCallback((view, tooltip) -> view.getDisplayedItemStack()
                .filter(stack -> stack.is(ModItems.ALL.get(DollKind.BLOOD_LINK.id()).get()))
                .ifPresent(stack -> tooltip.add(Component.translatable("screen.warlockery.manual.special.blood_link")
                    .withStyle(ChatFormatting.GRAY))));
        }
        if (!linked.isEmpty()) {
            // A focused ingredient must select a complete row, especially for two-potion Dream Weavers.
            linked.add(output);
            layout.createFocusLink(linked.toArray(IIngredientAcceptor<?>[]::new));
        }
    }

    private Optional<ITypedIngredient<?>> ingredient(final ItemStack stack) {
        if (stack.isEmpty()) return Optional.empty();
        return ingredients.createTypedIngredient(VanillaTypes.ITEM_STACK, stack).map(value -> value);
    }

    private static void describe(final IRecipeSlotBuilder slot) {
        slot.addRichTooltipCallback((view, tooltip) -> view.getDisplayedItemStack()
            .flatMap(SpecialCraftDisplays::detail)
            .ifPresent(text -> tooltip.add(text.copy().withStyle(ChatFormatting.GRAY))));
    }
}
