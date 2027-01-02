package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.util.GameTestCleanup;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.Vec3;

public final class HobgoblinForestryGameTests {
    private HobgoblinForestryGameTests() {}

    public static void harvestAndReplant(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos origin = new BlockPos(7, 4, 7);
        final BlockPos root = helper.absolutePos(origin);
        final BlockPos heart = root.south(5);
        for (final BlockPos floor : BlockPos.betweenClosed(root.offset(-4, -1, -4), root.offset(4, -1, 6))) {
            level.setBlockAndUpdate(floor, Blocks.DIRT.defaultBlockState());
        }
        level.setBlockAndUpdate(heart, ModBlocks.ALL.get("statueofworship").get().defaultBlockState());
        level.setBlockAndUpdate(heart.west(), Blocks.BARREL.defaultBlockState());
        final Container barrel = (Container) level.getBlockEntity(heart.west());
        barrel.setItem(0, new ItemStack(Items.BIRCH_SAPLING));
        barrel.setItem(1, new ItemStack(Items.OAK_SAPLING));
        final var owner = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(root.north(2)));
        final var power = BoundStatueData.get(level);
        power.bind(heart, SympatheticBinding.from(owner));
        GameTestCleanup.add(helper, passed -> power.remove(heart));

        final var worker = helper.spawn(ModEntities.HOBGOBLIN.get(), origin, EntitySpawnReason.EVENT);
        worker.setAge(0);
        worker.snapTo(Vec3.atBottomCenterOf(root.west()));
        worker.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.assertTrue(worker.colony().bind(worker, level, heart, owner.getUUID(), GoblinColony.Role.LOG),
            "a collared adult Hob can tend a grove");
        helper.assertValueEqual(HobgoblinForestry.issue(worker, level, heart), "axe", "a logger needs an axe");
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        owner.interactOn(worker, InteractionHand.MAIN_HAND, Vec3.ZERO);
        helper.assertTrue(worker.getMainHandItem().is(Items.IRON_AXE) && owner.getMainHandItem().isEmpty(),
            "the owner's axe is physically equipped");
        helper.assertTrue(power.routeQuarryPrayer(heart, owner.getUUID(), 2), "the grove uses prayer Mana");
        final int before = power.quarryMana(heart);

        // These neighboring trees keep the low leaves alive through the return trip.
        oak(level, root.west(4));
        oak(level, root.east(4));
        level.setBlockAndUpdate(root, Blocks.OAK_SAPLING.defaultBlockState());
        final var snapshot = WarlockeryEntityData.get(worker).copy();
        helper.assertValueEqual(HobgoblinForestry.issue(worker, level, heart), "ok", "the sapling is growing");
        helper.assertTrue(snapshot.equals(WarlockeryEntityData.get(worker)), "inspection never registers trees for cutting");
        worker.colony().tick(worker, level);
        owner.snapTo(Vec3.atBottomCenterOf(root.north(3)));
        worker.snapTo(Vec3.atBottomCenterOf(root.south(3)));
        oak(level, root);
        final var foliage = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
        for (final var leaf : BlockPos.betweenClosed(root.offset(-2, 1, -2), root.offset(2, 1, 2))) {
            if (!leaf.equals(root.above())) level.setBlockAndUpdate(leaf, foliage);
        }
        // Keep the low canopy connected to the outside oaks after the middle tree falls.
        level.setBlockAndUpdate(root.west(3).above(), foliage);
        level.setBlockAndUpdate(root.east(3).above(), foliage);
        level.setBlockAndUpdate(root.south(2), Blocks.STONE.defaultBlockState());
        worker.colony().tick(worker, level);
        helper.assertTrue(level.getBlockState(root).is(Blocks.OAK_LOG) && power.quarryMana(heart) == before,
            "the logger cannot cut through a wall beneath the leaves");
        level.setBlockAndUpdate(root.south(2), Blocks.AIR.defaultBlockState());
        worker.colony().tick(worker, level);
        helper.assertTrue(level.isEmptyBlock(root) && level.isEmptyBlock(root.above(3)),
            "the logger fells the observed tree from the edge of the low canopy");
        helper.assertTrue(level.getBlockState(root.south(2).above()).is(Blocks.OAK_LEAVES),
            "getting to the trunk does not cut a path through the canopy");
        helper.assertValueEqual(HobgoblinTimber.count(worker, Items.OAK_LOG), 4, "the logger carries actual drops");
        helper.assertValueEqual(power.quarryMana(heart), before - 4, "only harvested logs cost Mana");
        // Remove only the isolated crown to rule out a random extra sapling. Keep the low leaves in place.
        level.setBlockAndUpdate(root.above(4), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(root.above(3).north(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(root.above(3).south(), Blocks.AIR.defaultBlockState());

        // The worker must navigate to storage and back under its normal server AI.
        helper.succeedWhen(() -> {
            helper.assertValueEqual(barrel.countItem(Items.OAK_LOG), 4, "all timber reaches the barrel");
            helper.assertTrue(level.getBlockState(root).is(Blocks.OAK_SAPLING), "a matching sapling replaces the oak");
            helper.assertTrue(barrel.countItem(Items.OAK_SAPLING) == 0 && barrel.countItem(Items.BIRCH_SAPLING) == 1,
                "exactly one matching sapling leaves storage");
            helper.assertValueEqual(power.quarryMana(heart), before - 5, "delivery is free and planting costs one Mana");
            helper.assertTrue(level.getBlockState(root.south().above()).is(Blocks.OAK_LEAVES),
                "the logger can replant beneath the low leaves");
            helper.assertTrue(level.getBlockState(root.west(4)).is(Blocks.OAK_LOG),
                "the logger leaves a tree rooted outside the plot intact");
        });
    }

    private static void oak(final ServerLevel level, final BlockPos root) {
        for (int i = 0; i < 4; i++) level.setBlockAndUpdate(root.above(i), Blocks.OAK_LOG.defaultBlockState());
        level.setBlockAndUpdate(root.above(4), Blocks.OAK_LEAVES.defaultBlockState());
        level.setBlockAndUpdate(root.above(3).north(), Blocks.OAK_LEAVES.defaultBlockState());
        level.setBlockAndUpdate(root.above(3).south(), Blocks.OAK_LEAVES.defaultBlockState());
    }
}
