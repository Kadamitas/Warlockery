package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.brew.custom.CauldronBatch;
import com.kadamitas.warlockery.brew.custom.CustomBrewFailure;
import com.kadamitas.warlockery.crafting.MachineRecipeManager;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class CauldronOfferingGameTests {
    private CauldronOfferingGameTests() {}

    private static Item item(final String id) {
        return ModItems.ALL.get(id).get();
    }

    public static void itemOfferings(final GameTestHelper helper) {
        final var root = item("ingredient_mandrake_root");
        final var tear = item("ingredient_tear_of_the_goddess");
        final var chalk = item("chalkritual");
        final var catalyst = item("ingredient_verdant_catalyst");
        final var prime = item("ingredient_verdant_catalyst_prime");
        final var twine = item("ingredient_tormented_twine");
        final var wart = Items.NETHER_WART;
        check(helper, item("chalk_veil"), 1, 3150, tear, Items.ENDER_PEARL, wart, chalk);
        check(helper, item("chalkheart"), 1, 2050, Items.GOLD_NUGGET, root, chalk);
        check(helper, item("chalkinfernal"), 1, 2250, Items.BLAZE_POWDER, wart, chalk);
        check(helper, catalyst, 6, 0, item("ingredient_exhale_of_the_horned_one"), root, Items.EGG);
        check(helper, prime, 1, 50, wart, catalyst);
        check(helper, wart, 1, 1250, Items.WHEAT, root, item("ingredient_diamond_vapour"), Items.ENDER_PEARL, tear, catalyst);
        check(helper, Items.END_STONE, 2, 1950, Items.END_STONE, Items.STONE, root, prime);
        check(helper, item("mutator"), 1, 2200, item("ingredient_heartwood_splinter"), wart, prime);
        check(helper, item("ingredient_drop_of_luck"), 1, 4950, item("ingredient_refined_evil"), root, wart, tear, prime);
        check(helper, item("playercompass"), 1, 5300, Items.VINE, Items.SPIDER_EYE, wart, tear, Items.COMPASS);
        check(helper, item("pitdirt"), 4, 4000, Items.DIRT, root, twine);
        check(helper, item("pitgrass"), 4, 4250, Items.DIRT, Items.DANDELION, wart, twine);
        check(helper, Items.ROTTEN_FLESH, 6, 0, item("arcane_focus"));
        check(helper, Items.COOKED_PORKCHOP, 1, 0, Items.PORKCHOP);
        check(helper, Items.COOKED_BEEF, 1, 0, Items.BEEF);
        check(helper, Items.COOKED_CHICKEN, 1, 0, Items.CHICKEN);
        check(helper, Items.COOKED_MUTTON, 1, 0, Items.MUTTON);
        check(helper, item("ingredient_odd_porkchop_cooked"), 1, 0, item("ingredient_odd_porkchop_raw"));
        final var manager = MachineRecipeManager.INSTANCE;
        helper.assertTrue(manager.itemRitual(List.of(new ItemStack(chalk), new ItemStack(root),
            new ItemStack(Items.GOLD_NUGGET)), true).isEmpty(), "Ritual Chalk has to go in last");
        helper.assertTrue(manager.itemRitual(List.of(new ItemStack(root), new ItemStack(root),
            new ItemStack(chalk)), true).isEmpty(), "an extra root cannot stand in for a nugget");
        final var partial = new CauldronBatch();
        helper.assertFalse(partial.dissolve(new ItemStack(Items.DIRT), BrewRitual.WATER - 1),
            "loose dirt needs a full cauldron");
        helper.assertTrue(partial.dissolve(new ItemStack(Items.DIRT), BrewRitual.WATER)
            && !partial.dissolve(new ItemStack(Items.IRON_DOOR), BrewRitual.WATER),
            "only compatible intermediate ingredients may be taken");
        final var transfer = partial.bucket(helper.getLevel());
        final var restored = new CauldronBatch();
        restored.restoreContents(restored.compatibleContents(helper.getLevel(), transfer).orElseThrow());
        helper.assertTrue(restored.dissolve(new ItemStack(root), BrewRitual.WATER)
            && restored.dissolve(new ItemStack(twine), BrewRitual.WATER)
            && restored.itemRitual().orElseThrow().id().getPath().equals("cauldron_pitdirt"),
            "a bucket preserves partial pit ingredients");
        helper.assertTrue(manager.itemRitual(List.of(new ItemStack(Items.BEEF, 2)), true).isEmpty(),
            "a single action cannot consume a whole dropped stack");
        helper.succeed();
    }

    private static void check(final GameTestHelper helper, final Item output, final int count,
                              final int price, final Item... ingredients) {
        final var batch = new CauldronBatch();
        for (Item ingredient : ingredients) {
            helper.assertTrue(batch.dissolve(new ItemStack(ingredient), BrewRitual.WATER),
                "cauldron must accept " + ingredient + " when making " + output);
        }
        final var match = batch.itemRitual();
        helper.assertTrue(match.isPresent(), "missing full cauldron offering for " + output);
        helper.assertFalse(batch.dissolve(new ItemStack(Items.PORKCHOP), BrewRitual.WATER),
            "a completed batch cannot swallow another offering");
        final var recipe = match.orElseThrow();
        final var rings = CauldronChalkCircles.State.EMPTY;
        final int required = (int) Math.ceil(price * rings.ritualPowerMultiplier());
        if (required > 0) {
            final var waiting = BrewRitual.prepareItem(recipe, BrewRitual.WATER, true, true, required - 1, rings);
            helper.assertTrue(!waiting.ready() && waiting.state().failure() == CustomBrewFailure.MISSING_POWER,
                "the last point of power is required for " + output);
        }
        helper.assertFalse(BrewRitual.prepareItem(recipe, BrewRitual.WATER - 1, true, true, required, rings).ready(),
            "a full cauldron is required");
        helper.assertFalse(BrewRitual.prepareItem(recipe, BrewRitual.WATER, true, false, required, rings).ready(),
            "water must be boiling");
        final var plan = BrewRitual.prepareItem(recipe, BrewRitual.WATER, true, true, required, rings);
        helper.assertTrue(plan.ready() && plan.state().requiredPower() == required
            && plan.product().is(output) && plan.product().getCount() == count, "wrong yield or price for " + output);
    }

    public static void looseIngredients(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var relative = new BlockPos(6, 4, 6);
        final var pos = helper.absolutePos(relative);
        helper.setBlock(relative.below(2), Blocks.NETHERRACK);
        helper.setBlock(relative.below(), Blocks.FIRE);
        helper.setBlock(relative, ModBlocks.ALL.get("cauldron").get());
        final var pot = helper.getBlockEntity(relative, MagicMachineBlockEntity.class);
        helper.assertTrue(pot.fillFromEndlessWater(), "full cauldron for the dropped ingredients");
        for (int i = 0; i < 100; i++) MagicMachineBlockEntity.serverTick(level, pos, level.getBlockState(pos), pot);
        for (var ingredient : List.of(item("ingredient_mandrake_root"), item("ingredient_exhale_of_the_horned_one"), Items.EGG)) {
            final var drop = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5,
                new ItemStack(ingredient));
            drop.setDeltaMovement(Vec3.ZERO);
            level.addFreshEntity(drop);
            MagicMachineBlockEntity.serverTick(level, pos, level.getBlockState(pos), pot);
            helper.assertTrue(drop.isRemoved(), "boiling water takes " + ingredient);
        }
        pot.setItem(0, new ItemStack(Items.BEEF));
        for (int i = 0; i < BrewRitual.WARMUP + BrewRitual.INTERVAL + 4; i++) {
            MagicMachineBlockEntity.serverTick(level, pos, level.getBlockState(pos), pot);
        }
        final var output = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos.above()));
        helper.assertTrue(output.size() == 1 && output.getFirst().getItem().is(item("ingredient_verdant_catalyst"))
            && output.getFirst().getItem().getCount() == 6, "the finished ritual ejects exactly six catalysts");
        helper.assertTrue(pot.getFluidAmount() == 0 && !pot.hasMixedBrew() && pot.getItem(0).is(Items.BEEF),
            "one batch consumes all water without taking a waiting menu ingredient");
        pot.setItem(0, ItemStack.EMPTY);
        helper.assertTrue(pot.fillFromEndlessWater(), "refill the cauldron before the next recipe");
        for (int i = 0; i < 100; i++) MagicMachineBlockEntity.serverTick(level, pos, level.getBlockState(pos), pot);
        final var dirt = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5,
            new ItemStack(Items.DIRT));
        level.addFreshEntity(dirt);
        MagicMachineBlockEntity.serverTick(level, pos, level.getBlockState(pos), pot);
        helper.assertTrue(dirt.isRemoved() && pot.hasMixedBrew() && pot.getCustomBrewState().failure() == CustomBrewFailure.NONE,
            "the overlay should not flag a valid unfinished pit recipe as an invalid potion");
        helper.succeed();
    }

    public static void wolfTrapUpgrades(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var catalyst = new ItemStack(item("ingredient_nullcatalyst"));
        final var wolf = new ItemStack(item("ingredient_wolfsbane"));
        final var trap = new ItemStack(item("beartrap"));
        final var dust = new ItemStack(item("ingredient_silverdust"));
        final var empty = ItemStack.EMPTY;
        final var cross = CraftingInput.of(3, 3, List.of(empty, dust, empty, dust, trap, dust, empty, dust, empty));
        for (var silver : List.of(dust, new ItemStack(item("silver_ingot")))) {
            final var upgraded = CraftingInput.of(3, 3, List.of(silver, catalyst, silver, wolf, trap, wolf,
                silver, catalyst, silver));
            for (final var input : List.of(cross, upgraded)) {
                final var recipe = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level);
                helper.assertTrue(recipe.isPresent() && recipe.get().value().assemble(input).is(item("wolftrap")),
                    "silver dust and ingots both upgrade a Bear Trap, alongside the cross of dust");
            }
        }
        helper.succeed();
    }
}
