package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.entity.AltarBlockEntity;
import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestAltars;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import org.jspecify.annotations.Nullable;

public final class VerdantCatalystGameTests {
    private static final String CATALYST = "ingredient_verdant_catalyst";
    private static final String PRIME = "ingredient_verdant_catalyst_prime";

    private VerdantCatalystGameTests() {}

    public static void cauldronRecipes(final GameTestHelper helper) {
        brew(helper, 3, CATALYST, 6, null, item("ingredient_mandrake_root"), item("ingredient_exhale_of_the_horned_one"),
            new ItemStack(Items.EGG));
        // The shorter recipe must not take precedence when the existing full batch is present.
        brew(helper, 11, PRIME, 1, null, item(CATALYST).copyWithCount(2), item("ingredient_whiff_of_magic"),
            new ItemStack(Items.NETHER_WART), new ItemStack(Items.GHAST_TEAR));
        final var altarPos = new BlockPos(6, 1, 3);
        GameTestAltars.place(helper, altarPos);
        helper.setBlock(altarPos.above(), ModBlocks.ALL.get("paradox_egg").get());
        helper.runAfterDelay(165, () -> {
            final var altar = helper.getBlockEntity(altarPos, AltarBlockEntity.class);
            altar.consumePower(altar.availablePower());
            helper.assertValueEqual(altar.receivePower(49), 49, "charge just below the Nether Wart cost");
            brew(helper, 7, PRIME, 1, altar, new ItemStack(Items.NETHER_WART), item(CATALYST));
            helper.assertValueEqual(altar.availablePower(), 0, "Prime spends exactly fifty altar power");
            helper.succeed();
        });
    }

    private static ItemStack item(final String id) {
        return new ItemStack(ModItems.ALL.get(id).get());
    }

    private static void brew(final GameTestHelper helper, final int x, final String output, final int count,
                             final @Nullable AltarBlockEntity altar, final ItemStack... inputs) {
        final var level = helper.getLevel();
        final var relative = new BlockPos(x, 3, 7);
        final var pos = helper.absolutePos(relative);
        helper.setBlock(relative.below(2), Blocks.NETHERRACK);
        helper.setBlock(relative.below(), Blocks.FIRE);
        helper.setBlock(relative, ModBlocks.ALL.get("cauldron").get());
        final var cauldron = helper.getBlockEntity(relative, MagicMachineBlockEntity.class);
        helper.assertTrue(cauldron.fillFromEndlessWater(), "fill the cauldron for " + output);
        final int water = cauldron.getFluidAmount();
        for (int slot = 0; slot < inputs.length; slot++) {
            helper.assertTrue(cauldron.canPlaceItem(slot, inputs[slot]), "the cauldron accepts " + inputs[slot]);
            cauldron.setItem(slot, inputs[slot]);
        }
        final int result = cauldron.machineProfile().outputStart();
        if (altar != null) {
            MagicMachineBlockEntity.serverTick(level, pos, level.getBlockState(pos), cauldron);
            helper.assertTrue(cauldron.getProgress() == 0 && cauldron.getFluidAmount() == water
                && cauldron.getItem(result).isEmpty() && altar.availablePower() == 49,
                "one missing point of power leaves the Prime batch untouched");
            helper.assertValueEqual(altar.receivePower(1), 1, "supply the last point of power");
        }
        for (int tick = 0; tick < 360 && cauldron.getItem(result).isEmpty(); tick++) {
            MagicMachineBlockEntity.serverTick(level, pos, level.getBlockState(pos), cauldron);
        }
        final ItemStack brewed = cauldron.getItem(result);
        helper.assertTrue(brewed.is(ModItems.ALL.get(output).get()) && brewed.getCount() == count,
            "a heated cauldron produces " + count + " " + output);
        helper.assertTrue(cauldron.getFluidAmount() == water - 250, "one measure of water pays for the batch");
        for (int slot = 0; slot < inputs.length; slot++) {
            helper.assertTrue(cauldron.getItem(slot).isEmpty(), "consume exactly the intended ingredients for " + output);
        }
    }
}
