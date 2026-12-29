package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Exercise the loader's stack-dependent crafting remainder on a real oven tick. */
public final class OvenFuel {
    public static void run(final GameTestHelper helper) {
        final var point = new BlockPos(1, 1, 1);
        helper.setBlock(point, ModBlocks.ALL.get("alchemical_oven").get());
        final var oven = helper.getBlockEntity(point, MagicMachineBlockEntity.class);
        final int fuel = oven.machineProfile().fuelSlot();
        oven.setItem(0, new ItemStack(Items.BEEF));
        oven.setItem(fuel, new ItemStack(Items.LAVA_BUCKET));
        MagicMachineBlockEntity.serverTick(helper.getLevel(), oven.getBlockPos(), oven.getBlockState(), oven);
        helper.assertTrue(oven.getBurnTime() > 0, "oven did not light");
        helper.assertTrue(oven.getItem(fuel).is(Items.BUCKET), "oven must return the empty bucket");
        helper.assertValueEqual(oven.getItem(fuel).getCount(), 1, "one empty bucket");
        helper.succeed();
    }
}
