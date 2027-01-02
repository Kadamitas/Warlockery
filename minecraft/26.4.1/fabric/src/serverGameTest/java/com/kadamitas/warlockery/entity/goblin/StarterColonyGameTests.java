package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.item.WaystoneState;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestCleanup;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class StarterColonyGameTests {
    private StarterColonyGameTests() {}

    public static void mineToIngots(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos heart = helper.absolutePos(new BlockPos(15, 6, 15));
        // A short rim and a nearly excavated top layer. Only two iron ores are left to mine.
        for (int x = -5; x <= 2; x++) {
            for (int z = -1; z <= 1; z++) {
                level.setBlockAndUpdate(heart.offset(x, -1, z), Blocks.STONE.defaultBlockState());
            }
        }
        final var owner = placeStatue(helper, heart);
        final var data = BoundStatueData.get(level);

        final BlockPos step = heart.offset(-2, -1, 2);
        final BlockPos ore = step.east();
        level.setBlockAndUpdate(step, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(ore, Blocks.IRON_ORE.defaultBlockState());
        level.setBlockAndUpdate(ore.east(), Blocks.IRON_ORE.defaultBlockState());
        final BlockPos rim = heart.west(3).south();
        final BlockPos furnace = rim.west();
        final var frame = buildWorkshop(helper, rim);
        final var chest = (Container) level.getBlockEntity(rim);
        final var machine = (Container) level.getBlockEntity(furnace);
        final var output = (Container) level.getBlockEntity(furnace.below());
        machine.setItem(1, new ItemStack(Items.COAL));

        final var prayer = ModEntities.HOBGOBLIN.get().spawn(level, heart.south(), EntitySpawnReason.EVENT);
        final var miner = ModEntities.GOBLIN.get().spawn(level, step.above(), EntitySpawnReason.EVENT);
        helper.assertTrue(prayer != null && miner != null, "the starter crew spawns by the statue");
        miner.getInventory().clearContent();
        fit(helper, owner, heart, prayer, false);
        fit(helper, owner, heart, miner, true);
        final var pick = new ItemStack(Items.DIAMOND_PICKAXE);
        owner.setItemInHand(InteractionHand.MAIN_HAND, pick);
        owner.interactOn(miner, InteractionHand.MAIN_HAND, Vec3.ZERO);
        helper.assertTrue(pick.isEmpty() && miner.getMainHandItem().is(Items.DIAMOND_PICKAXE)
            && miner.isQuarryWorker() && prayer.colony().prayingAt(heart), "the two workers take their orders");
        helper.assertValueEqual(data.quarryMana(heart), 0, "prayer must start the quarry from zero");

        helper.onEachTick(new Runnable() {
            private GoblinEntity smith;
            private boolean awaitingTrip;
            private boolean carried;
            private boolean cooking;
            private int deliveredDust;

            @Override
            public void run() {
                if (smith == null) {
                    if (chest.countItem(Items.RAW_IRON) < 2) {
                        if (!awaitingTrip && miner.getInventory().countItem(Items.RAW_IRON) > 0) {
                            helper.assertValueEqual(GoblinColony.issue(level, heart, owner, java.util.Optional.empty()),
                                "carrying", "the statue explains why the first drops are still in the miner's pack");
                            awaitingTrip = true;
                        }
                        helper.assertTrue(helper.getTick() < 850, "the miner failed to deliver two raw iron");
                        return;
                    }
                    helper.assertTrue(awaitingTrip && !miner.returningLoad(), "delivery clears the travel status");
                    helper.assertTrue(level.isEmptyBlock(ore) && level.isEmptyBlock(ore.east())
                        && level.getBlockState(step).is(Blocks.STONE) && miner.getInventory().isEmpty()
                        && chest.countItem(Items.RAW_IRON) == 2, "both real drops reach the rim and the step remains");
                    // Each strike can also drop one dust. The raw iron frame must leave it in the chest.
                    deliveredDust = chest.countItem(ModItems.ALL.get("ingredient_delvealloydust").get());
                    helper.assertTrue(deliveredDust <= 2 && itemCount(chest) == 2 + deliveredDust,
                        "only the two ores and their optional bonus dust reach the rim");
                    // Wait for delivery before adding the third worker so pickup cannot hide the chest transfer.
                    smith = ModEntities.GOBLIN.get().spawn(level, rim.north(), EntitySpawnReason.EVENT);
                    helper.assertTrue(smith != null, "the smith arrives beside the rim chest");
                    fit(helper, owner, heart, smith, true);
                    helper.assertValueEqual(smith.getName(), Component.translatable("message.warlockery.colony.smelter"),
                        "the furnace worker displays its assigned job");
                    return;
                }
                if (smith.getOffhandItem().is(Items.RAW_IRON) && smith.getOffhandItem().getCount() == 2) carried = true;
                if (machine.countItem(Items.RAW_IRON) == 2) cooking = true;
                if (output.isEmpty()) {
                    helper.assertTrue(helper.getTick() < 1350, "the smith failed to complete both smelts");
                    return;
                }
                helper.assertTrue(carried && cooking && machine.isEmpty() && smith.getOffhandItem().isEmpty(),
                    "the smith carries both ores and the furnace consumes the coal");
                helper.assertValueEqual(chest.countItem(ModItems.ALL.get("ingredient_delvealloydust").get()),
                    deliveredDust, "the smith leaves the miner's bonus dust alone");
                helper.assertValueEqual(itemCount(chest), deliveredDust, "no ore or other item remains in the rim chest");
                helper.assertValueEqual(output.countItem(Items.IRON_INGOT), 3, "two mined ores yield three stored ingots");
                helper.assertTrue(frame.isAlive() && frame.getItem().is(Items.RAW_IRON), "the sample is never consumed");
                helper.succeed();
            }
        });
    }

    private static int itemCount(final Container container) {
        int count = 0;
        for (int slot = 0; slot < container.getContainerSize(); slot++) count += container.getItem(slot).getCount();
        return count;
    }

    public static void smithAtChestCorner(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos heart = helper.absolutePos(new BlockPos(15, 8, 12));
        for (final var pos : BlockPos.betweenClosed(heart.offset(-6, -1, -2), heart.offset(4, -1, 3))) {
            level.setBlockAndUpdate(pos.immutable(), Blocks.STONE.defaultBlockState());
        }
        final var owner = placeStatue(helper, heart);
        owner.snapTo(Vec3.atBottomCenterOf(heart.east(3)));
        final BlockPos rim = heart.west(3).south();
        final BlockPos furnace = rim.west();
        final var frame = buildWorkshop(helper, rim);
        level.setBlockAndUpdate(furnace.above(), Blocks.BARREL.defaultBlockState());
        final var chest = (Container) level.getBlockEntity(rim);
        final var machine = (Container) level.getBlockEntity(furnace);
        final var output = (Container) level.getBlockEntity(furnace.below());
        chest.setItem(0, new ItemStack(Items.RAW_IRON));
        machine.setItem(1, new ItemStack(Items.COAL));

        final var prayer = ModEntities.HOBGOBLIN.get().spawn(level, heart.east(), EntitySpawnReason.EVENT);
        final var smith = ModEntities.GOBLIN.get().spawn(level, rim.north(), EntitySpawnReason.EVENT);
        helper.assertTrue(prayer != null && smith != null, "the workshop has a worker and a worshipper");
        fit(helper, owner, heart, prayer, false);
        fit(helper, owner, heart, smith, true);
        helper.startSequence().thenWaitUntil(() ->
            helper.assertTrue(smith.getOffhandItem().is(Items.RAW_IRON), "the smith takes the ore")
        ).thenExecute(() -> {
            // The chest blocks sight of the furnace while navigation considers the last node reached.
            smith.getNavigation().stop();
            smith.snapTo(Vec3.atBottomCenterOf(furnace).add(1.614D, 0, -0.6875D));
            smith.setDeltaMovement(Vec3.ZERO);
        }).thenWaitUntil(() ->
            helper.assertTrue(machine.getItem(0).is(Items.RAW_IRON), "step around the chest to load the furnace")
        ).thenWaitUntil(() ->
            helper.assertTrue(output.countItem(Items.IRON_INGOT) == 1, "deliver one finished ingot below the furnace")
        ).thenExecute(() -> {
            helper.assertTrue(chest.isEmpty() && machine.isEmpty() && smith.getOffhandItem().isEmpty()
                && frame.getItem().is(Items.RAW_IRON), "only the actual ore and fuel were consumed");
        }).thenSucceed();
    }

    public static void crewMineAndSmelt(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos heart = helper.absolutePos(new BlockPos(15, 8, 12));
        for (final var pos : BlockPos.betweenClosed(heart.offset(-6, -4, -2), heart.offset(5, -1, 10))) {
            level.setBlockAndUpdate(pos.immutable(), Blocks.STONE.defaultBlockState());
        }
        final var owner = placeStatue(helper, heart);
        owner.snapTo(Vec3.atBottomCenterOf(heart.east(3)));
        final BlockPos center = GoblinQuarryPlan.starter(level, heart);
        final BlockPos ore = center.below(2);
        level.setBlockAndUpdate(ore, Blocks.IRON_ORE.defaultBlockState());
        final BlockPos rim = center.offset(-3, 0, -4);
        final BlockPos furnace = rim.west();
        buildWorkshop(helper, rim);
        level.setBlockAndUpdate(furnace.above(), Blocks.BARREL.defaultBlockState());
        final var fuel = (Container) level.getBlockEntity(furnace.above());
        final var chest = (Container) level.getBlockEntity(rim);
        final var machine = (Container) level.getBlockEntity(furnace);
        final var output = (Container) level.getBlockEntity(furnace.below());
        fuel.setItem(0, new ItemStack(Items.COAL));

        final var prayer = ModEntities.HOBGOBLIN.get().spawn(level, heart.east(), EntitySpawnReason.EVENT);
        // Reproduce climbing onto the fuel barrel. The smith must walk down to see the furnace.
        final var smith = ModEntities.GOBLIN.get().spawn(level, furnace.above(2), EntitySpawnReason.EVENT);
        helper.assertTrue(prayer != null && smith != null, "the worshipper and smith spawn at separate posts");
        fit(helper, owner, heart, prayer, false);
        fit(helper, owner, heart, smith, true);
        final var west = quarryWorker(helper, owner, heart, center.west(2), true);
        final var east = quarryWorker(helper, owner, heart, center.east(2), true);
        // The waiting hauler starts on a required cut and has to step aside before any ore is exposed.
        final var hauler = quarryWorker(helper, owner, heart, center.south(2), false);

        helper.startSequence().thenWaitUntil(() ->
            helper.assertTrue(level.isEmptyBlock(ore) && hauler.getInventory().countItem(Items.RAW_IRON) == 1,
                "waiting for the empty-handed hauler to collect the mined iron")
        ).thenWaitUntil(() ->
            helper.assertTrue(chest.countItem(Items.RAW_IRON) == 1 && hauler.getInventory().countItem(Items.RAW_IRON) == 0,
                "waiting for the hauler to deliver the iron to the rim")
        ).thenWaitUntil(() ->
            helper.assertTrue(smith.getOffhandItem().is(Items.COAL) && fuel.isEmpty(), "waiting for the smith to fetch fuel")
        ).thenWaitUntil(() ->
            helper.assertTrue(machine.getItem(1).is(Items.COAL), "the smith must step off the barrel to load coal")
        ).thenWaitUntil(() ->
            helper.assertTrue(output.countItem(Items.IRON_INGOT) == 1, "waiting for the ingot below the furnace")
        ).thenWaitUntil(() ->
            helper.assertTrue(west.quarry().workY() < center.getY() - 1 && east.quarry().workY() < center.getY() - 1,
                "waiting for both miners to clear the first layer")
        ).thenExecute(() -> {
            helper.assertTrue(GoblinQuarrySupplies.reserve(west) > 0 && GoblinQuarrySupplies.reserve(east) > 0,
                "both miners collected stone from their cuts");
            helper.assertTrue(machine.isEmpty() && smith.getOffhandItem().isEmpty() && chest.countItem(Items.RAW_IRON) == 0,
                "the furnace consumed the single ore and coal");
            helper.assertTrue(prayer.isAlive() && smith.isAlive() && west.isAlive() && east.isAlive() && hauler.isAlive(),
                "the entire crew survived");
        }).thenSucceed();
    }

    private static GoblinEntity quarryWorker(final GameTestHelper helper, final ServerPlayer owner,
                                             final BlockPos heart, final BlockPos pos, final boolean mining) {
        final var worker = ModEntities.GOBLIN.get().spawn(helper.getLevel(), pos, EntitySpawnReason.EVENT);
        helper.assertTrue(worker != null, "the Goblin spawns at its post");
        worker.getInventory().clearContent();
        worker.equipToolSlot(mining ? new ItemStack(Items.DIAMOND_PICKAXE) : ItemStack.EMPTY);
        fit(helper, owner, heart, worker, true);
        return worker;
    }

    private static ServerPlayer placeStatue(final GameTestHelper helper, final BlockPos heart) {
        final var level = helper.getLevel();
        final var owner = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(heart.west(2).south()));
        owner.setYRot(Direction.NORTH.toYRot());
        final var data = BoundStatueData.get(level);
        GameTestCleanup.add(helper, passed -> data.remove(heart));
        final var statue = new ItemStack(ModBlocks.ALL.get("statueofworship").get());
        SympatheticBinding.from(owner).write(statue);
        owner.setItemInHand(InteractionHand.MAIN_HAND, statue);
        owner.gameMode.useItemOn(owner, level, statue, InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atBottomCenterOf(heart), Direction.UP, heart.below(), false));
        helper.assertTrue(statue.isEmpty() && GoblinQuarryPlan.starter(level, heart).equals(heart.south(5)),
            "a south-facing statue gives a seven-block starter site without a Crown");
        return owner;
    }

    private static ItemFrame buildWorkshop(final GameTestHelper helper, final BlockPos rim) {
        final var level = helper.getLevel();
        final BlockPos furnace = rim.west();
        level.setBlockAndUpdate(rim, Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(furnace, Blocks.FURNACE.defaultBlockState());
        level.setBlockAndUpdate(furnace.below(), Blocks.BARREL.defaultBlockState());
        final var frame = new ItemFrame(level, rim.north(), Direction.NORTH);
        frame.setItem(new ItemStack(Items.RAW_IRON));
        helper.assertTrue(frame.survives() && level.addFreshEntity(frame), "the iron sample hangs on the rim chest");
        return frame;
    }

    private static void fit(final GameTestHelper helper, final ServerPlayer owner, final BlockPos heart,
                            final AbstractGoblinMerchantEntity worker, final boolean job) {
        worker.setAge(0);
        final var collar = new ItemStack(ModItems.ALL.get("servitude_collar").get());
        owner.setItemInHand(InteractionHand.MAIN_HAND, collar);
        owner.gameMode.useItemOn(owner, helper.getLevel(), collar, InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(heart), Direction.SOUTH, heart, false));
        helper.assertTrue(WaystoneState.read(collar).filter(target -> target.position().equals(heart)).isPresent(),
            "the statue attunes the collar");
        owner.setShiftKeyDown(job);
        owner.interactOn(worker, InteractionHand.MAIN_HAND, Vec3.ZERO);
        owner.setShiftKeyDown(false);
        helper.assertTrue(collar.isEmpty() && worker.colony().assigned(), "the " + worker.creatureKind()
            + " at " + worker.blockPosition().subtract(heart) + " takes its collar");
    }
}
