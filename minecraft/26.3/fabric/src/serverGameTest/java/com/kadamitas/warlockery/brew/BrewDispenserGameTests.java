package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;

public final class BrewDispenserGameTests {
    private BrewDispenserGameTests() {}

    public static void dispenserPoursOneMeasure(final GameTestHelper helper) {
        final var kettle = new BlockPos(5, 3, 5);
        final var cauldron = new BlockPos(5, 3, 10);
        final var blocked = new BlockPos(5, 3, 15);
        final var spring = new BlockPos(5, 3, 20);
        helper.setBlock(kettle, ModBlocks.ALL.get("kettle").get());
        helper.setBlock(cauldron, ModBlocks.ALL.get("cauldron").get());
        helper.setBlock(blocked, Blocks.STONE);
        helper.setBlock(spring.below(), Blocks.STONE);
        for (final var pos : new BlockPos[] {kettle, cauldron, blocked, spring}) {
            helper.setBlock(pos.west(), Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST));
            final var item = ModItems.ALL.get(pos.equals(cauldron) ? "brew.water" : "brew_endless_water").get();
            helper.getBlockEntity(pos.west(), DispenserBlockEntity.class).setItem(0, new ItemStack(item));
            helper.pulseRedstone(pos.west(2), 2);
        }
        helper.runAfterDelay(6, () -> {
            helper.assertValueEqual(helper.getBlockEntity(kettle, MagicMachineBlockEntity.class).getFluidAmount(), 1000, "one bucket in a kettle");
            helper.assertValueEqual(helper.getBlockEntity(cauldron, MagicMachineBlockEntity.class).getFluidAmount(), 3000, "three buckets in a cauldron");
            helper.assertTrue(helper.getBlockState(spring).is(Blocks.WATER), "place a water source in empty space");
            helper.assertTrue(helper.getBlockState(blocked).is(Blocks.STONE), "solid blocks are safe");
            for (final var pos : new BlockPos[] {kettle, cauldron, blocked, spring}) {
                final var bottle = helper.getBlockEntity(pos.west(), DispenserBlockEntity.class).getItem(0);
                helper.assertTrue(!bottle.isEmpty() && bottle.getDamageValue() == (pos.equals(blocked) ? 0 : 1),
                    "keep the bottle and charge only successful pours");
            }
            helper.succeed();
        });
    }
}
