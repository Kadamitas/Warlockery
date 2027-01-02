package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;

/** Exercise the live recipe manager, including collisions with vanilla and alternate grids. */
public final class WorkshopRecipesGameTests {
    private WorkshopRecipesGameTests() {}

    private static Item item(final String id) {
        return ModItems.ALL.get(id).get();
    }

    private static Item ingredient(final String id) {
        return item("ingredient_" + id);
    }

    private static CraftingInput grid(final int width, final Item... items) {
        final List<ItemStack> stacks = new ArrayList<>();
        for (Item item : items) stacks.add(item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item));
        return CraftingInput.of(width, items.length / width, stacks);
    }

    private static ItemStack craft(final GameTestHelper helper, final Item output, final int count, final CraftingInput input) {
        final var level = helper.getLevel();
        final var match = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level);
        helper.assertTrue(match.isPresent(), "No recipe for " + output + " from " + input.items());
        final var recipe = match.orElseThrow().value();
        final ItemStack result = recipe.assemble(input);
        helper.assertTrue(result.is(output) && result.getCount() == count,
            "Expected " + count + " " + output + ", got " + result + " from " + input.items());
        helper.assertTrue(!recipe.display().isEmpty() && !recipe.placementInfo().isImpossibleToPlace(), "Recipe book " + output);
        return result;
    }

    public static void cooking(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final List<Runnable> meals = new ArrayList<>();
        for (Item meat : List.of(Items.BEEF, Items.CHICKEN, Items.PORKCHOP, Items.COD, Items.MUTTON)) {
            final var stew = craft(helper, item("stewraw"), 1, grid(3, meat, Items.BOWL, Items.CARROT, item("garlic"),
                Items.BROWN_MUSHROOM, Items.POTATO));
            final var input = new SingleRecipeInput(stew);
            final var cooked = level.recipeAccess().getRecipeFor(RecipeType.SMELTING, input, level);
            helper.assertTrue(cooked.isPresent() && cooked.get().value().assemble(input).is(item("stew")), "Cook " + meat);
            final BlockPos pos = new BlockPos(2 + meals.size() * 2, 2, 3);
            helper.setBlock(pos, Blocks.FURNACE);
            helper.setBlock(pos.south(2), ModBlocks.ALL.get("alchemical_oven").get());
            final var furnace = helper.getBlockEntity(pos, FurnaceBlockEntity.class);
            final var oven = helper.getBlockEntity(pos.south(2), MagicMachineBlockEntity.class);
            furnace.setItem(0, stew.copy());
            furnace.setItem(1, new ItemStack(Items.COAL));
            oven.setItem(0, stew.copy());
            oven.setItem(oven.machineProfile().fuelSlot(), new ItemStack(Items.COAL));
            meals.add(() -> {
                helper.assertTrue(furnace.getItem(0).isEmpty() && furnace.getItem(2).is(item("stew")),
                    "Furnace cooks stew made from " + meat);
                helper.assertTrue(oven.getItem(0).isEmpty() && oven.getItem(oven.machineProfile().outputStart()).is(item("stew"))
                    && oven.getItem(oven.machineProfile().outputStart() + 1).isEmpty(),
                    "Alchemical Oven cooks stew from " + meat + " and cannot collect a fume without a clay jar");
            });
        }
        for (boolean prime : List.of(false, true)) {
            final Item catalyst = ingredient(prime ? "verdant_catalyst_prime" : "verdant_catalyst");
            final var odd = ingredient(prime ? "odd_porkchop_cooked" : "odd_porkchop_raw");
            craft(helper, odd, 1, grid(2, catalyst, Items.ROTTEN_FLESH));
            for (boolean cooked : List.of(false, true)) {
                final Item pork = cooked ? Items.COOKED_PORKCHOP : Items.PORKCHOP;
                final Item chicken = cooked ? Items.COOKED_CHICKEN : Items.CHICKEN;
                final Item beef = cooked ? Items.COOKED_BEEF : Items.BEEF;
                final Item result = prime ? Items.COOKED_PORKCHOP : pork;
                craft(helper, result, 1, grid(2, ingredient(cooked ? "odd_porkchop_cooked" : "odd_porkchop_raw"), catalyst));
                craft(helper, result, 1, grid(2, catalyst, chicken));
                craft(helper, prime ? Items.COOKED_CHICKEN : chicken, 1, grid(2, beef, catalyst));
                craft(helper, prime ? Items.COOKED_BEEF : beef, 1, grid(2, pork, catalyst));
            }
        }
        craft(helper, Items.POISONOUS_POTATO, 2, grid(3, Items.POTATO, Items.SPIDER_EYE, Items.POISONOUS_POTATO));
        craft(helper, Items.NETHERRACK, 1, grid(2, Items.GRAVEL, ingredient("infernal_blood")));
        final Item jar = ingredient("clay_jar"), purity = ingredient("odour_of_purity");
        craft(helper, ingredient("purified_milk"), 3, grid(3, Items.CAKE, purity, purity, jar, jar, jar));
        craft(helper, ingredient("purified_milk"), 3, grid(3, Items.MILK_BUCKET, purity, jar, jar, jar, Items.AIR));
        helper.succeedWhen(() -> meals.forEach(Runnable::run));
    }

    public static void brewingGrid(final GameTestHelper helper) {
        final Item lily = Items.LILY_PAD, dust = Items.GLOWSTONE_DUST, stone = Items.STONE_BRICKS;
        final Item breath = ingredient("breath_of_the_goddess"), wood = item("rowan_log");
        bottles(helper, item("altar"), 3, Potions.WATER, grid(3, breath, Items.POTION, ingredient("exhale_of_the_horned_one"),
            stone, wood, stone, stone, wood, stone));
        bottles(helper, item("leapinglily"), 5, Potions.SWIFTNESS,
            grid(3, lily, Items.POTION, lily, dust, lily, dust, lily, breath, lily));
        bottles(helper, item("universal_antidote"), 2, Potions.POISON,
            grid(3, Items.POTION, ingredient("nullcatalyst"), Items.POTION));
        final Item plain = Items.STONE;
        craft(helper, item("altar"), 3, grid(3, plain, plain, plain, plain, breath, plain, plain, plain, plain));
        helper.succeed();
    }

    private static void bottles(final GameTestHelper helper, final Item output, final int count,
                                final Holder<Potion> potion, final CraftingInput input) {
        final var level = helper.getLevel();
        final List<ItemStack> stacks = new ArrayList<>(input.items());
        int bottles = 0;
        for (int i = 0; i < stacks.size(); i++) {
            if (!stacks.get(i).is(Items.POTION)) continue;
            stacks.set(i, PotionContents.createItemStack(Items.POTION, potion));
            bottles++;
        }
        final var exact = CraftingInput.of(input.width(), input.height(), stacks);
        craft(helper, output, count, exact);
        final var recipe = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, exact, level).orElseThrow().value();
        final var slots = switch (recipe.display().getFirst()) {
            case ShapedCraftingRecipeDisplay shaped -> shaped.ingredients();
            case ShapelessCraftingRecipeDisplay shapeless -> shapeless.ingredients();
            default -> List.<SlotDisplay>of();
        };
        helper.assertTrue(slots.stream().filter(slot -> slot instanceof SlotDisplay.ItemStackSlotDisplay stack
            && stack.stack().create().getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(potion))
            .count() == bottles, "Recipe book shows the correct bottles for " + output);
        for (int i = 0; i < stacks.size(); i++) {
            if (!stacks.get(i).is(Items.POTION)) continue;
            final var wrong = new ArrayList<>(stacks);
            wrong.set(i, PotionContents.createItemStack(Items.POTION, Potions.LONG_SWIFTNESS));
            final var invalid = CraftingInput.of(input.width(), input.height(), wrong);
            helper.assertTrue(level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, invalid, level).isEmpty()
                && !recipe.matches(invalid, level) && recipe.assemble(invalid).isEmpty(), "Reject incorrect bottle " + i + " for " + output);
        }
    }

    public static void workshop(final GameTestHelper helper) {
        final Item iron = Items.IRON_INGOT, gold = Items.GOLD_INGOT, sticks = Items.STICK, string = Items.STRING;
        final Item air = Items.AIR, star = Items.NETHER_STAR, stone = Items.STONE, bars = Items.IRON_BARS;
        final Item jar = ingredient("clay_jar"), attuned = ingredient("attuned_stone"), charged = ingredient("attuned_stone_charged");
        final Item ash = ingredient("ash_wood"), gypsum = ingredient("gypsum"), tear = ingredient("tear_of_the_goddess");
        final Item bucket = Items.BUCKET, lava = Items.LAVA_BUCKET, blocks = Items.IRON_BLOCK;
        final Item frame = Items.ITEM_FRAME, planks = Items.OAK_PLANKS, wool = Items.WOOL.pick(net.minecraft.world.item.DyeColor.WHITE);
        final Item stairs = Items.STONE_BRICK_STAIRS, bricks = Items.STONE_BRICKS, goblin = ingredient("delvealloyingot");
        final Item garlic = item("garlic"), lantern = Items.JACK_O_LANTERN, twine = ingredient("tormented_twine");
        final Item feather = Items.FEATHER, oak = Items.OAK_LOG;
        craft(helper, item("statuegoddess"), 1, grid(3, star, stone, star, star, item("demonheart"), star, stone, stone, stone));
        craft(helper, item("alchemical_oven"), 1, grid(3, air, bars, air, iron, iron, iron, iron, bars, iron));
        craft(helper, item("distilleryidle"), 1, grid(3, jar, iron, jar, iron, iron, iron, gold, attuned, gold));
        craft(helper, item("kettle"), 1, grid(3, sticks, string, sticks, string, attuned, string, air, Items.CAULDRON, air));
        craft(helper, item("brazier"), 1, grid(3, iron, ingredient("necro_stone"), iron, air, sticks, air, sticks, sticks, sticks));
        craft(helper, item("chalkritual"), 2, grid(3, ash, tear, ash, ash, gypsum, ash, ash, gypsum, ash));
        craft(helper, item("fumefunnel"), 1, grid(3, bucket, lava, bucket, bucket, Items.GLOWSTONE, bucket, blocks, bars, blocks));
        craft(helper, item("spinningwheel"), 1, grid(3, frame, frame, wool, frame, frame, sticks, planks, attuned, planks));
        craft(helper, item("silvervat"), 1, grid(3, iron, Items.WATER_BUCKET, iron, iron, Items.FURNACE, iron));
        craft(helper, item("beartrap"), 1, grid(3, iron, iron, iron, Items.SHEARS, Items.HEAVY_WEIGHTED_PRESSURE_PLATE,
            Items.SHEARS, iron, iron, iron));
        craft(helper, item("bloodcrucible"), 1, grid(3, stairs, air, stairs, bricks, Items.STONE_BRICK_SLAB, bricks));
        craft(helper, item("daylightcollector"), 1, grid(3, gold, air, gold, air, Items.REPEATER, air, iron, Items.DAYLIGHT_DETECTOR, iron));
        craft(helper, item("delvealloypickaxe"), 1, grid(3, lava, charged, lava, goblin, goblin, goblin, air, sticks, air));
        final var helmet = grid(3, goblin, goblin, goblin, goblin, charged, goblin);
        final var band = grid(3, goblin, charged, goblin, goblin, goblin, goblin);
        craft(helper, item("delvealloyhelm"), 1, helmet);
        craft(helper, item("twisting_band"), 1, band);
        final var level = helper.getLevel();
        final var original = ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath("warlockery", "twisting_band"));
        final var selected = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, helmet, level, original).orElseThrow();
        helper.assertTrue(selected.id().equals(original) && selected.value().assemble(helmet).is(item("twisting_band")),
            "Selecting the original band in the recipe book still works on the shared layout");
        helper.assertTrue(CrafterBlock.getPotentialResults(level, helmet).orElseThrow().value().assemble(helmet).is(item("delvealloyhelm"))
            && CrafterBlock.getPotentialResults(level, band).orElseThrow().value().assemble(band).is(item("twisting_band")),
            "The automated Crafter can make either item by moving the stone between the two rows");
        craft(helper, item("statueofworship"), 1, grid(3, stone, goblin, stone, air, stone, air, stone, air, stone));
        craft(helper, item("garlicgarland"), 1, grid(3, string, air, string, garlic, string, garlic, garlic, garlic, garlic));
        craft(helper, item("scarecrow"), 1, grid(3, wool, lantern, wool, sticks, twine, sticks, wool, sticks, wool));
        craft(helper, item("hex_ladder"), 1, grid(3, feather, string, feather, feather, ingredient("fanciful_thread"), feather,
            feather, string, feather));
        craft(helper, item("trent"), 1, grid(3, oak, lantern, oak, twine, item("rowan_log"), twine, oak, air, oak));
        craft(helper, item("cauldronbook"), 1, grid(3, air, Items.DIRT, air, Items.DYE.pick(net.minecraft.world.item.DyeColor.BLACK), Items.BOOK, feather));
        final Item prime = ingredient("verdant_catalyst_prime"), luck = ingredient("drop_of_luck");
        craft(helper, item("voidbramble"), 4, grid(3, luck, prime, luck, star, item("bramble"), star, luck, prime, luck));
        craft(helper, ingredient("bramble_colossus_seed"), 2, grid(3, prime, ingredient("reek_of_misfortune"), prime,
            item("embermoss"), ingredient("artichoke"), ingredient("mandrake_root"), prime, tear, prime));
        final Item sapling = Items.OAK_SAPLING, wicker = item("wickerbundle");
        craft(helper, wicker, 1, grid(3, sapling, sapling, sapling, item("rowan_sapling"), sapling, sapling, sapling, sapling, sapling));
        final var stained = craft(helper, wicker, 5, grid(3, wicker, ingredient("infernal_blood"), wicker, wicker, wicker, wicker));
        helper.assertTrue(stained.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
            .copyTag().getBooleanOr("WarlockeryBloodiedWicker", false), "All five Wicker Bundles carry blood");
        helper.succeed();
    }
}
