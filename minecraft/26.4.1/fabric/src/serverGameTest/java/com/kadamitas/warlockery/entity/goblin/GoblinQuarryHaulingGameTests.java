package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public final class GoblinQuarryHaulingGameTests {
    private GoblinQuarryHaulingGameTests() {}

    public static void deliverToRim(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos center = helper.absolutePos(new BlockPos(7, 6, 7));
        final BlockPos outlet = center.offset(-3, 0, -4);
        for (BlockPos floor : BlockPos.betweenClosed(outlet.below(), center.east().below())) {
            level.setBlockAndUpdate(floor.immutable(), Blocks.STONE.defaultBlockState());
        }
        level.setBlockAndUpdate(outlet, Blocks.BARREL.defaultBlockState());
        final Container barrel = (Container) level.getBlockEntity(outlet);
        for (int i = 0; i < barrel.getContainerSize(); i++) barrel.setItem(i, new ItemStack(Items.STONE, 64));
        barrel.setItem(0, new ItemStack(Items.RAW_IRON, 62));

        final GoblinEntity miner = helper.spawn(ModEntities.GOBLIN.get(), new BlockPos(8, 6, 7), EntitySpawnReason.EVENT);
        final GoblinEntity hauler = helper.spawn(ModEntities.GOBLIN.get(), new BlockPos(7, 6, 7), EntitySpawnReason.EVENT);
        for (GoblinEntity worker : new GoblinEntity[]{miner, hauler}) {
            worker.setAge(0);
            worker.getInventory().clearContent();
            worker.quarry().assign(level, center.north(2).above(), center, 7, worker == miner);
            worker.getInventory().setItem(0, new ItemStack(Items.COBBLESTONE, 64));
        }
        miner.getInventory().setItem(1, new ItemStack(Items.RAW_IRON, 5));
        hauler.setOnGround(true);
        hauler.tickCount = 0;
        GoblinQuarryHauling.tick(hauler, level, center, 7);
        helper.assertValueEqual(miner.getInventory().countItem(Items.RAW_IRON), 0, "miner hands off the load");
        helper.assertValueEqual(hauler.getInventory().countItem(Items.RAW_IRON), 5, "hauler carries a real load");
        GoblinQuarryHauling.tick(hauler, level, center, 7);
        helper.assertValueEqual(barrel.countItem(Items.RAW_IRON), 62, "no remote delivery");
        helper.assertTrue(hauler.returningLoad(), "a walk back to the rim shows a load in transit");

        hauler.snapTo(outlet.getX() + 1.5, outlet.getY(), outlet.getZ() + 0.5);
        GoblinQuarryHauling.tick(hauler, level, center, 7);
        GoblinQuarryHauling.tick(hauler, level, center, 7);
        helper.assertValueEqual(barrel.countItem(Items.RAW_IRON), 64, "filled the receiving slot once");
        helper.assertTrue(!hauler.returningLoad(), "a full barrel does not leave the arrival label stuck on");
        helper.assertValueEqual(hauler.getInventory().countItem(Items.RAW_IRON), 3, "full barrel leaves the excess in hand");
        barrel.setItem(1, ItemStack.EMPTY);
        GoblinQuarryHauling.tick(hauler, level, center, 7);
        helper.assertValueEqual(barrel.countItem(Items.RAW_IRON), 67, "delivery resumes after storage clears");
        helper.assertValueEqual(hauler.getInventory().countItem(Items.RAW_IRON), 0, "all cargo delivered");
        helper.assertValueEqual(GoblinQuarrySupplies.reserve(miner), 64, "miner kept repair stone");
        helper.assertValueEqual(GoblinQuarrySupplies.reserve(hauler), 64, "hauler kept repair stone");
        helper.succeed();
    }
}
