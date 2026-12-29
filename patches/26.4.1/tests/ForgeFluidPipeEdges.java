package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

public final class ForgeFluidPipeEdges {
    private static IFluidHandler port(GameTestHelper helper, BlockPos relative) {
        return helper.getBlockEntity(relative, MagicMachineBlockEntity.class)
            .getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.NORTH)
            .orElseThrow(() -> new IllegalStateException("Missing fluid handler"));
    }

    public static void replacement(GameTestHelper helper) {
        var relative = new BlockPos(1, 1, 1);
        var water = new FluidStack(Fluids.WATER, 1000);
        var execute = IFluidHandler.FluidAction.EXECUTE;
        for (String id : new String[] {"kettle", "cauldron"}) {
            var block = ModBlocks.ALL.get(id).get();
            helper.setBlock(relative, block);
            var old = port(helper, relative);
            helper.assertValueEqual(old.fill(water, execute), 1000, "initial fill");
            helper.setBlock(relative, Blocks.AIR);
            helper.setBlock(relative, block);
            var fresh = port(helper, relative);
            helper.assertValueEqual(fresh.fill(water, execute), 1000, "replacement fill");
            for (var action : IFluidHandler.FluidAction.values()) {
                helper.assertValueEqual(old.fill(water, action), 0, "removed pipe accepted water");
                helper.assertTrue(old.drain(250, action).isEmpty(), "removed pipe drained by amount");
                helper.assertTrue(old.drain(water, action).isEmpty(), "removed pipe drained by resource");
            }
            helper.assertTrue(old.getFluidInTank(0).isEmpty(), "stale fluid");
            helper.assertTrue(!old.isFluidValid(0, water), "stale water accepted");
            helper.assertValueEqual(old.getTankCapacity(0), 0, "stale capacity");
            helper.assertValueEqual(fresh.getFluidInTank(0).getAmount(), 1000, "fresh contents");
            helper.setBlock(relative, Blocks.AIR);
        }
        helper.succeed();
    }
}
