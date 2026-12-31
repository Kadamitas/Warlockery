package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.util.GameTestCleanup;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class HobgoblinProcessingGameTests {
    private HobgoblinProcessingGameTests() {}

    public static void processAndStore(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos origin = new BlockPos(7, 5, 7);
        final BlockPos furnace = helper.absolutePos(origin);
        final BlockPos heart = furnace.north(2);
        final BlockPos source = furnace.west(4);
        for (int x = -4; x <= 1; x++) {
            for (int z = -2; z <= 1; z++) {
                level.setBlockAndUpdate(furnace.offset(x, -1, z), Blocks.STONE.defaultBlockState());
            }
        }
        level.setBlockAndUpdate(heart, ModBlocks.ALL.get("statueofworship").get().defaultBlockState());
        level.setBlockAndUpdate(furnace, Blocks.DROPPER.defaultBlockState());
        level.setBlockAndUpdate(furnace.below(), Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(source, Blocks.BARREL.defaultBlockState());
        final Container input = (Container) level.getBlockEntity(source);
        final Container output = (Container) level.getBlockEntity(furnace.below());
        input.setItem(0, new ItemStack(Items.GOLD_INGOT));
        input.setItem(1, new ItemStack(Items.RAW_GOLD));
        input.setItem(2, new ItemStack(Items.RAW_IRON, 2));

        final var owner = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(heart.east()));
        final var data = BoundStatueData.get(level);
        data.bind(heart, SympatheticBinding.from(owner));
        GameTestCleanup.add(helper, passed -> data.remove(heart));
        final var worker = helper.spawn(ModEntities.HOBGOBLIN.get(), origin, EntitySpawnReason.EVENT);
        worker.setAge(0);
        worker.setNoAi(true);
        worker.snapTo(Vec3.atBottomCenterOf(source.south()));
        helper.assertTrue(worker.colony().bind(worker, level, heart, owner.getUUID(), GoblinColony.Role.PROCESS),
            "a collared adult Hobgoblin undertakes processing");
        final ItemFrame frame = new ItemFrame(level, source.north(), Direction.NORTH);
        frame.setItem(new ItemStack(Items.RAW_IRON));
        level.addFreshEntity(frame);
        HobgoblinProcessing.tick(worker, level, heart);
        helper.assertTrue(worker.getOffhandItem().isEmpty(), "a cold statue starts no work");
        helper.assertTrue(data.routeQuarryPrayer(heart, owner.getUUID(), 1), "one worshipper charges the statue");
        checkMachineOptIn(helper, worker, level, heart, furnace, output);
        worker.snapTo(Vec3.atBottomCenterOf(source.south()));
        level.setBlockAndUpdate(furnace, Blocks.FURNACE.defaultBlockState());
        final Container machine = (Container) level.getBlockEntity(furnace);
        level.setBlockAndUpdate(furnace.above(), Blocks.BARREL.defaultBlockState());
        final Container fuel = (Container) level.getBlockEntity(furnace.above());
        helper.assertValueEqual(HobgoblinProcessing.issue(worker, level, heart), "fuel", "an empty furnace needs fuel");
        fuel.setItem(0, new ItemStack(Items.COAL));
        final int initialMana = data.quarryMana(heart);
        helper.assertValueEqual(HobgoblinProcessing.issue(worker, level, heart), "ok", "the top barrel provides fuel");
        for (int slot = 0; slot < output.getContainerSize(); slot++) output.setItem(slot, new ItemStack(Items.STONE, 64));
        helper.assertValueEqual(HobgoblinProcessing.issue(worker, level, heart), "full", "valid ore has no output space");
        HobgoblinProcessing.tick(worker, level, heart);
        helper.assertTrue(worker.getOffhandItem().isEmpty(), "no fetch while output is blocked");
        output.clearContent();
        worker.snapTo(Vec3.atBottomCenterOf(furnace.south()));
        HobgoblinProcessing.tick(worker, level, heart);
        helper.assertTrue(worker.getOffhandItem().is(Items.COAL) && fuel.isEmpty(), "fuel leaves the top supply");
        helper.assertValueEqual(HobgoblinProcessing.issue(worker, level, heart), "ok", "fuel is already in transit");
        HobgoblinProcessing.tick(worker, level, heart);
        helper.assertTrue(machine.getItem(1).is(Items.COAL) && worker.getOffhandItem().isEmpty(),
            "the worker loads the furnace through its fuel face");
        worker.snapTo(Vec3.atBottomCenterOf(source.south()));
        HobgoblinProcessing.tick(worker, level, heart);
        helper.assertTrue(ItemStack.matches(worker.getOffhandItem(), new ItemStack(Items.RAW_IRON, 2)),
            "the frame selects two real raw iron for the trip");
        helper.assertTrue(input.getItem(2).isEmpty() && machine.getItem(0).isEmpty(), "the load is physically carried");
        helper.assertValueEqual(HobgoblinProcessing.issue(worker, level, heart), "ok", "a carried load counts as ore");
        HobgoblinProcessing.tick(worker, level, heart);
        helper.assertTrue(machine.getItem(0).isEmpty(), "a distant worker cannot load the furnace");
        worker.snapTo(Vec3.atBottomCenterOf(furnace.south()));
        HobgoblinProcessing.tick(worker, level, heart);
        helper.assertTrue(worker.getOffhandItem().isEmpty() && machine.countItem(Items.RAW_IRON) == 2,
            "only the two fetched ores go into the furnace");
        helper.assertValueEqual(data.quarryMana(heart), initialMana - 1, "one mana paid for the batch");
        helper.assertValueEqual(HobgoblinProcessing.issue(worker, level, heart), "ok", "a paid batch is in progress");
        helper.onEachTick(() -> {
            HobgoblinProcessing.tick(worker, level, heart);
            if (output.isEmpty()) return;
            helper.assertValueEqual(output.countItem(Items.IRON_INGOT), 3, "two smelts yield three iron ingots");
            helper.assertTrue(machine.isEmpty(), "actual fuel and both smelts were consumed");
            helper.assertTrue(input.countItem(Items.RAW_GOLD) == 1 && input.countItem(Items.GOLD_INGOT) == 1,
                "the marker protects unrelated ore and finished goods");
            helper.assertValueEqual(data.quarryMana(heart), initialMana - 1, "delivery does not charge again");
            helper.assertValueEqual(HobgoblinProcessing.issue(worker, level, heart), "ore", "no more matching ore");
            helper.succeed();
        });
    }

    /** Stand in for a powered third-party machine with an ordinary sided handler and a custom yield. */
    private static void checkMachineOptIn(final GameTestHelper helper, final HobgoblinEntity worker,
                                         final ServerLevel level, final BlockPos heart, final BlockPos pos,
                                         final Container output) {
        level.setBlockAndUpdate(pos.above(), Blocks.BARREL.defaultBlockState());
        final Container supply = (Container) level.getBlockEntity(pos.above());
        final Container machine = (Container) level.getBlockEntity(pos);
        supply.setItem(0, new ItemStack(Items.RAW_COPPER));
        worker.snapTo(Vec3.atBottomCenterOf(pos.south().above()));
        HobgoblinProcessing.tick(worker, level, heart);
        helper.assertTrue(worker.getOffhandItem().isEmpty() && !supply.isEmpty(),
            "ordinary storage is not a processing machine");
        helper.assertValueEqual(HobgoblinProcessing.issue(worker, level, heart), "station", "no marked machine");
        final ItemFrame marker = new ItemFrame(level, pos.north(), Direction.NORTH);
        marker.setItem(new ItemStack(Items.FURNACE));
        level.addFreshEntity(marker);
        final var before = WarlockeryEntityData.get(worker).copy();
        helper.assertValueEqual(HobgoblinProcessing.issue(worker, level, heart), "ok", "a marked machine can accept ore");
        helper.assertTrue(before.equals(WarlockeryEntityData.get(worker)) && supply.countItem(Items.RAW_COPPER) == 1
            && worker.getOffhandItem().isEmpty(), "inspection does not claim the machine or take supplies");
        HobgoblinProcessing.tick(worker, level, heart);
        helper.assertTrue(worker.getOffhandItem().is(Items.RAW_COPPER), "the frame opts in the machine");
        worker.snapTo(Vec3.atBottomCenterOf(pos.south()));
        HobgoblinProcessing.tick(worker, level, heart);
        helper.assertTrue(machine.countItem(Items.RAW_COPPER) == 1, "the real input enters unchanged");
        HobgoblinProcessing.tick(worker, level, heart);
        helper.assertTrue(output.isEmpty(), "the worker cannot mistake unprocessed input for output");
        machine.setItem(0, new ItemStack(Items.COPPER_NUGGET, 7));
        machine.setItem(1, new ItemStack(Items.FLINT));
        HobgoblinProcessing.tick(worker, level, heart);
        HobgoblinProcessing.tick(worker, level, heart);
        helper.assertTrue(machine.isEmpty() && output.countItem(Items.COPPER_NUGGET) == 7
            && output.countItem(Items.FLINT) == 1, "the worker passes through the machine's yield and byproduct");
        output.clearContent();

        supply.setItem(0, new ItemStack(Items.RAW_COPPER));
        worker.snapTo(Vec3.atBottomCenterOf(pos.south().above()));
        HobgoblinProcessing.tick(worker, level, heart);
        worker.snapTo(Vec3.atBottomCenterOf(pos.south()));
        HobgoblinProcessing.tick(worker, level, heart);
        helper.assertTrue(machine.countItem(Items.RAW_COPPER) == 1, "the machine accepts another order");
        machine.setItem(0, new ItemStack(Items.COPPER_INGOT));
        for (int slot = 0; slot < output.getContainerSize(); slot++) output.setItem(slot, new ItemStack(Items.STONE, 64));
        helper.assertValueEqual(HobgoblinProcessing.issue(worker, level, heart), "full", "the completed product is blocked");
        HobgoblinProcessing.tick(worker, level, heart);
        helper.assertValueEqual(machine.countItem(Items.COPPER_INGOT), 1, "a blocked product stays in its machine");
        machine.clearContent(); // An external hopper took the result.
        HobgoblinProcessing.tick(worker, level, heart);
        output.clearContent();
        marker.discard();
        level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
    }
}
