package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestCleanup;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

public final class HobgoblinTimberGameTests {
    private HobgoblinTimberGameTests() {}

    public static void limitedChests(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos origin = new BlockPos(7, 4, 7);
        final BlockPos heart = helper.absolutePos(origin);
        for (final var pos : BlockPos.betweenClosed(heart.offset(-3, -1, -3), heart.offset(3, -1, 3))) {
            level.setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState());
        }
        level.setBlockAndUpdate(heart, ModBlocks.ALL.get("statueofworship").get().defaultBlockState());
        final var owner = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(heart.south(2)));
        final var data = BoundStatueData.get(level);
        data.bind(heart, SympatheticBinding.from(owner));
        GameTestCleanup.add(helper, passed -> data.remove(heart));
        final var worker = helper.spawn(ModEntities.HOBGOBLIN.get(), origin, EntitySpawnReason.EVENT);
        worker.setAge(0);
        worker.snapTo(Vec3.atBottomCenterOf(heart.east().south()));
        worker.setNoAi(true);
        final var collar = new ItemStack(ModItems.ALL.get("servitude_collar").get());
        GoblinColony.interactStatue(level, heart, owner, collar);
        owner.setItemInHand(InteractionHand.MAIN_HAND, collar);
        owner.setShiftKeyDown(true);
        owner.interactOn(worker, InteractionHand.MAIN_HAND, Vec3.ZERO);
        owner.setShiftKeyDown(false);
        helper.assertTrue(collar.isEmpty() && worker.colony().role() == GoblinColony.Role.LOG,
            "a crouching player assigns a Hob to the tree farm");
        worker.equipToolSlot(new ItemStack(Items.IRON_AXE));
        data.routeQuarryPrayer(heart, owner.getUUID(), 1);
        final var first = heart.east();
        final var second = heart.west();
        HobgoblinTimber.store(worker, level, heart, new ItemStack(Items.OAK_LOG, 6));
        final var save = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        worker.colony().save(save);
        worker.colony().load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), save.buildResult()));
        helper.assertValueEqual(HobgoblinTimber.count(worker, Items.OAK_LOG), 6, "cargo survives reloading");
        HobgoblinTimber.issue(worker, level, heart);
        helper.assertTrue(level.isEmptyBlock(first) && data.timberChests(heart) == 0, "inspection cannot spend logs");
        worker.colony().tick(worker, level);
        helper.assertTrue(level.getBlockState(first).is(Blocks.CHEST) && data.timberChests(heart) == 1,
            "the first load provides its own storage");
        worker.colony().tick(worker, level);
        final var chest = (Container) level.getBlockEntity(first);
        helper.assertTrue(chest.countItem(Items.OAK_LOG) == 4 && level.isEmptyBlock(second),
            "two logs buy a chest and the remaining four go into it");
        fill(chest);
        worker.snapTo(Vec3.atBottomCenterOf(second.south()));
        HobgoblinTimber.store(worker, level, heart, new ItemStack(Items.BIRCH_LOG, 5));
        worker.colony().tick(worker, level);
        worker.colony().tick(worker, level);
        final var extra = (Container) level.getBlockEntity(second);
        helper.assertTrue(extra != null && extra.countItem(Items.BIRCH_LOG) == 3 && data.timberChests(heart) == 2,
            "a full chest permits one expansion paid for from the second harvest");
        fill(extra);
        worker.colony().release(worker);
        data.disableQuarry(heart);
        final var replacement = helper.spawn(ModEntities.HOBGOBLIN.get(), origin, EntitySpawnReason.EVENT);
        replacement.setAge(0);
        replacement.snapTo(Vec3.atBottomCenterOf(first.south()));
        helper.assertTrue(replacement.colony().bind(replacement, level, heart, owner.getUUID(), GoblinColony.Role.LOG),
            "another Hob takes the post");
        replacement.equipToolSlot(new ItemStack(Items.IRON_AXE));
        data.routeQuarryPrayer(heart, owner.getUUID(), 1);
        HobgoblinTimber.store(replacement, level, heart, new ItemStack(Items.OAK_LOG, 3));
        helper.assertValueEqual(HobgoblinTimber.issue(replacement, level, heart), "full", "two full chests pause work");
        chest.clearContent();
        level.setBlockAndUpdate(first, Blocks.AIR.defaultBlockState());
        replacement.colony().tick(replacement, level);
        helper.assertTrue(level.isEmptyBlock(first) && data.timberChests(heart) == 2
            && HobgoblinTimber.count(replacement, Items.OAK_LOG) == 3, "no third chest or lost cargo after crew change");
        level.setBlockAndUpdate(first, Blocks.BARREL.defaultBlockState());
        replacement.colony().tick(replacement, level);
        helper.assertValueEqual(((Container) level.getBlockEntity(first)).countItem(Items.OAK_LOG), 3,
            "a supplied barrel resumes delivery");
        helper.succeed();
    }

    private static void fill(final Container chest) {
        for (int slot = 0; slot < chest.getContainerSize(); slot++) chest.setItem(slot, new ItemStack(Items.STONE, 64));
    }
}
