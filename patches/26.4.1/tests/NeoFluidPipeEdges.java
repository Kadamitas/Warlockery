package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.registry.ModBlocks;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

public final class NeoFluidPipeEdges {
    private static ResourceHandler<FluidResource> port(GameTestHelper helper, BlockPos pos) {
        return Objects.requireNonNull(helper.getLevel().getCapability(Capabilities.Fluid.BLOCK, pos, Direction.NORTH));
    }

    public static void replacement(GameTestHelper helper) {
        var relative = new BlockPos(1, 1, 1);
        var pos = helper.absolutePos(relative);
        var water = FluidResource.of(Fluids.WATER);
        for (String id : new String[] {"kettle", "cauldron"}) {
            var block = ModBlocks.ALL.get(id).get();
            helper.setBlock(relative, block);
            var old = port(helper, pos);
            try (var tx = Transaction.openRoot()) {
                helper.assertValueEqual(old.insert(0, water, 1000, tx), 1000, "initial fill");
                tx.commit();
            }
            helper.setBlock(relative, Blocks.AIR);
            helper.setBlock(relative, block);
            var fresh = port(helper, pos);
            try (var tx = Transaction.openRoot()) {
                helper.assertValueEqual(fresh.insert(0, water, 1000, tx), 1000, "replacement fill");
                helper.assertValueEqual(old.insert(0, water, 1000, tx), 0, "removed pipe accepted water");
                helper.assertValueEqual(old.extract(0, water, 250, tx), 0, "removed pipe drained");
                tx.commit();
            }
            helper.assertValueEqual(old.getResource(0), FluidResource.EMPTY, "stale fluid");
            helper.assertValueEqual(old.getAmountAsLong(0), 0L, "stale amount");
            helper.assertTrue(!old.isValid(0, water), "stale water accepted");
            helper.assertValueEqual(old.getCapacityAsLong(0, water), 0L, "stale capacity");
            helper.assertValueEqual(fresh.getAmountAsLong(0), 1000L, "fresh contents");
            helper.setBlock(relative, Blocks.AIR);
        }
        helper.succeed();
    }
}
