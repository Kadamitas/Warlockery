package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.util.GameTestCleanup;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class GoblinQuarryCaveGameTests {
    private GoblinQuarryCaveGameTests() {}

    public static void repairStairsOnReturn(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos heart = helper.absolutePos(new BlockPos(15, 12, 15));
        level.setBlockAndUpdate(heart, ModBlocks.ALL.get("statueofworship").get().defaultBlockState());
        final BlockPos center = GoblinQuarryPlan.starter(level, heart);
        // Vertical walls rule out an alternate exit. The surviving steps stop four treads above the floor.
        for (final var pos : BlockPos.betweenClosed(center.offset(-5, -8, -5), center.offset(5, -1, 5))) {
            if (pos.getY() == center.getY() - 8 || !GoblinQuarryPlan.contains(center, 7, pos)) {
                level.setBlockAndUpdate(pos.immutable(), Blocks.STONE.defaultBlockState());
            }
        }
        for (int depth = 1; depth <= 3; depth++) {
            level.setBlockAndUpdate(GoblinQuarryPlan.step(center, 7, center.getY() - depth), Blocks.STONE.defaultBlockState());
        }
        final BlockPos outlet = center.offset(-3, 0, -4);
        level.setBlockAndUpdate(outlet, Blocks.CHEST.defaultBlockState());
        final var chest = (Container) level.getBlockEntity(outlet);
        final var owner = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(heart.west()));
        final var data = BoundStatueData.get(level);
        data.bind(heart, SympatheticBinding.from(owner));
        GameTestCleanup.add(helper, passed -> data.remove(heart));
        final BlockPos feet = GoblinQuarryPlan.step(center, 7, center.getY() - 8).above();
        final var miner = ModEntities.GOBLIN.get().spawn(level, feet, EntitySpawnReason.EVENT);
        helper.assertTrue(miner != null && miner.blockPosition().equals(feet), "the miner starts on the cave floor");
        miner.setAge(0);
        miner.equipToolSlot(new ItemStack(Items.DIAMOND_PICKAXE));
        miner.getInventory().clearContent();
        miner.getInventory().addItem(new ItemStack(Items.COBBLESTONE, 16));
        miner.getInventory().addItem(new ItemStack(Items.RAW_IRON, 2));
        helper.assertTrue(miner.colony().bind(miner, level, heart, owner.getUUID(), GoblinColony.Role.MINE),
            "the stranded miner belongs to this quarry");

        // With no power the miner starts its delivery before it can scan or rebuild stairs from above.
        helper.startSequence().thenExecuteAfter(40, () -> {
            final var prayer = ModEntities.HOBGOBLIN.get().spawn(level, heart.east(), EntitySpawnReason.EVENT);
            helper.assertTrue(prayer != null, "the worshipper spawns at the rim");
            prayer.setAge(0);
            helper.assertTrue(prayer.colony().bind(prayer, level, heart, owner.getUUID(), GoblinColony.Role.PRAY),
                "prayer restores power for repairs during the return trip");
        }).thenWaitUntil(() ->
            helper.assertTrue(chest.countItem(Items.RAW_IRON) == 2, "waiting for the stranded miner to reach the rim chest"
                + ", position " + miner.blockPosition().subtract(center) + ", reserve " + GoblinQuarrySupplies.reserve(miner)
                + ", status " + miner.quarry().issue(miner, level) + ", power " + data.quarryMana(heart))
        ).thenExecute(() -> {
            for (int depth = 4; depth <= 7; depth++) {
                final BlockPos stair = GoblinQuarryPlan.step(center, 7, center.getY() - depth);
                helper.assertTrue(level.getBlockState(stair).is(Blocks.COBBLESTONE), "unrepaired stair at depth " + depth);
            }
            helper.assertTrue(miner.isAlive() && outlet.distToCenterSqr(miner.position()) <= 9,
                "the miner climbed back within reach of the chest");
            helper.assertTrue(!GoblinQuarryHauling.hasCargo(miner)
                && GoblinQuarrySupplies.reserve(miner) <= 12, "the miner spent repair stone and unloaded both iron");
        }).thenSucceed();
    }

    public static void crossCaveAndHaul(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos heart = helper.absolutePos(new BlockPos(15, 12, 15));
        level.setBlockAndUpdate(heart, ModBlocks.ALL.get("statueofworship").get().defaultBlockState());
        final BlockPos center = GoblinQuarryPlan.starter(level, heart);
        // Leave two air layers across the entire pit under a single layer of stone.
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-5, -6, -5), center.offset(5, -1, 5))) {
            if ((pos.getY() == center.getY() - 2 || pos.getY() == center.getY() - 3)
                && GoblinQuarryPlan.contains(center, 7, pos)) continue;
            level.setBlockAndUpdate(pos.immutable(), Blocks.STONE.defaultBlockState());
        }
        final BlockPos floor = center.below(4);
        final BlockPos water = floor.west(2).south();
        final BlockPos lava = floor.east(2).south();
        final BlockPos ore = floor.south(3).below();
        level.setBlockAndUpdate(water, Blocks.WATER.defaultBlockState());
        level.setBlockAndUpdate(lava, Blocks.LAVA.defaultBlockState());
        level.setBlockAndUpdate(ore, Blocks.IRON_ORE.defaultBlockState());
        final BlockPos outlet = center.offset(-3, 0, -4);
        level.setBlockAndUpdate(outlet, Blocks.CHEST.defaultBlockState());
        final var chest = (Container) level.getBlockEntity(outlet);

        final var owner = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(heart.west()));
        final var data = BoundStatueData.get(level);
        data.bind(heart, SympatheticBinding.from(owner));
        GameTestCleanup.add(helper, passed -> data.remove(heart));
        final var worshipper = ModEntities.HOBGOBLIN.get().spawn(level, heart.east(), EntitySpawnReason.EVENT);
        final var miner = ModEntities.GOBLIN.get().spawn(level, outlet.east(), EntitySpawnReason.EVENT);
        helper.assertTrue(worshipper != null && miner != null, "the crew spawns on the rim");
        worshipper.setAge(0);
        miner.setAge(0);
        miner.getInventory().clearContent();
        miner.getInventory().addItem(new ItemStack(Items.COBBLESTONE, 8));
        miner.equipToolSlot(new ItemStack(Items.DIAMOND_PICKAXE));
        helper.assertTrue(worshipper.colony().bind(worshipper, level, heart, owner.getUUID(), GoblinColony.Role.PRAY)
            && miner.colony().bind(miner, level, heart, owner.getUUID(), GoblinColony.Role.MINE),
            "one worshipper powers the lone miner");

        helper.startSequence().thenWaitUntil(() ->
            helper.assertTrue(miner.quarry().workY() <= floor.getY(), "waiting for the miner to cross the cave")
        ).thenExecute(() -> {
            for (int depth = 2; depth <= 3; depth++) {
                final BlockPos stair = GoblinQuarryPlan.step(center, 7, center.getY() - depth);
                helper.assertTrue(level.getBlockState(stair).is(Blocks.COBBLESTONE), "missing stair at depth " + depth);
            }
        }).thenWaitUntil(() ->
            helper.assertTrue(miner.quarry().workY() < floor.getY(), "waiting for the miner to clear the cave floor")
        ).thenExecute(() -> {
            helper.assertTrue(level.getBlockState(water).is(Blocks.COBBLESTONE), "the miner plugged the water");
            helper.assertTrue(level.getBlockState(lava).is(Blocks.COBBLESTONE), "the miner plugged the lava");
        }).thenWaitUntil(() ->
            helper.assertTrue(level.isEmptyBlock(ore) && miner.getInventory().countItem(Items.RAW_IRON) == 1,
                "waiting for the miner to collect the iron beneath the cave")
        ).thenWaitUntil(() ->
            helper.assertTrue(chest.countItem(Items.RAW_IRON) == 1 && miner.isAlive(),
                "waiting for the miner to carry the iron back to the rim")
        ).thenSucceed();
    }
}
