package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.magic.BranchWorship;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestCleanup;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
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

public final class GoblinQuarryGameTests {
    private GoblinQuarryGameTests() {}

    public static void quarryDigsAndPersists(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        // Compute north after applying the fixture's rotation. The single-piece statue faces world north.
        final BlockPos origin = new BlockPos(15, 10, 15);
        final BlockPos center = helper.absolutePos(origin);
        final BlockPos heart = center.north(2).above();
        buildCrown(level, center, heart);
        checkTiers(helper, level, center, heart);
        level.setBlockAndUpdate(center.offset(-3, 0, -4), Blocks.CHEST.defaultBlockState());
        // A nearly finished layer lets the real miner clear the final block and start descending.
        final BlockPos step = GoblinQuarryPlan.step(center, 7, center.getY() - 1);
        final BlockPos last = step.east();
        level.setBlockAndUpdate(step, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(last, Blocks.STONE.defaultBlockState());

        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        player.snapTo(Vec3.atBottomCenterOf(heart.west()));
        final BoundStatueData power = BoundStatueData.get(level);
        power.bind(heart, SympatheticBinding.from(player));
        GameTestCleanup.add(helper, passed -> power.remove(heart));
        final GoblinEntity miner = helper.spawn(ModEntities.GOBLIN.get(), origin, EntitySpawnReason.EVENT);
        miner.snapTo(Vec3.atBottomCenterOf(step.above()));
        miner.setAge(0);
        miner.setGoblinProfession(GoblinProfession.SMITH);
        miner.getInventory().clearContent();
        final ItemStack collar = new ItemStack(ModItems.ALL.get("servitude_collar").get());
        player.setItemInHand(InteractionHand.MAIN_HAND, collar);
        GoblinColony.interactStatue(level, heart, player, collar);
        player.setShiftKeyDown(true);
        player.interactOn(miner, InteractionHand.MAIN_HAND, Vec3.ZERO);
        player.setShiftKeyDown(false);
        helper.assertTrue(miner.isQuarryWorker() && collar.isEmpty(), "the fitted collar assigns a miner");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.ALL.get("delvealloypickaxe").get()));
        player.interactOn(miner, InteractionHand.MAIN_HAND, Vec3.ZERO);
        helper.assertValueEqual(miner.getName(), Component.translatable("entity.warlockery.goblin.profession.miner"),
            "the pick changes the visible job without changing the underlying Smith profession");
        helper.assertValueEqual(miner.quarry().workY(), last.getY(), "the first layer is immediately below the Crown");
        helper.assertValueEqual(power.quarryMana(heart), 0, "the ring alone supplies no power");
        final BlockPos prayer = center.north(5).above();
        level.setBlockAndUpdate(prayer.below(), Blocks.STONE.defaultBlockState());
        final var worshipper = helper.spawn(ModEntities.HOBGOBLIN.get(), origin, EntitySpawnReason.EVENT);
        worshipper.snapTo(Vec3.atBottomCenterOf(prayer));
        worshipper.setAge(0);
        helper.assertTrue(worshipper.colony().bind(worshipper, level, heart, player.getUUID(), GoblinColony.Role.PRAY),
            "either species can pray");
        helper.assertValueEqual(GoblinColony.issue(level, heart, player, HollowCrown.find(level, heart)), "prayer",
            "the statue detects an absent prayer");
        BranchWorship.tickPrayer(worshipper, level, heart);
        helper.assertValueEqual(GoblinColony.issue(level, heart, player, HollowCrown.find(level, heart)), "power",
            "the statue distinguishes a missing worshipper from waiting for power");
        BranchWorship.pulse(level, heart, player.getUUID());
        helper.assertValueEqual(power.quarryMana(heart), 6, "a single worshipper charges the quarry");
        helper.assertTrue(GoblinColony.inspect(level, heart, player), "the owner may check problems at the statue");
        helper.assertValueEqual(power.quarryMana(heart), 6, "diagnosis spends no power");
        helper.onEachTick(() -> {
            helper.assertTrue(level.getBlockState(step).is(Blocks.STONE), "the worker never cuts through its staircase");
            if (miner.quarry().workY() >= last.getY()) return;
            helper.assertTrue(level.isEmptyBlock(last), "a real swing removed the last stone");
            helper.assertValueEqual(miner.getInventory().countItem(Items.COBBLESTONE), 1, "exactly one mining drop");
            helper.assertValueEqual(miner.getMainHandItem().getDamageValue(), 0, "the miner does not wear out its pick");
            checkReload(helper, miner);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHEARS));
            player.interactOn(miner, InteractionHand.MAIN_HAND, Vec3.ZERO);
            helper.assertTrue(!miner.isQuarryWorker() && !miner.colony().assigned(), "shears dismiss the worker");
            helper.assertValueEqual(miner.getName(), Component.translatable("entity.warlockery.goblin.profession.smith"),
                "shearing restores the original trade title");
            helper.succeed();
        });
    }

    public static void starterColony(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos origin = new BlockPos(15, 8, 15);
        final BlockPos heart = helper.absolutePos(origin);
        level.setBlockAndUpdate(heart, ModBlocks.ALL.get("statueofworship").get().defaultBlockState());
        final BlockPos center = GoblinQuarryPlan.starter(level, heart);
        final BlockPos stair = GoblinQuarryPlan.step(center, 7, heart.getY() - 1);
        final BlockPos ore = stair.east();
        level.setBlockAndUpdate(stair, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(ore, Blocks.IRON_ORE.defaultBlockState());
        level.setBlockAndUpdate(heart.east(2).below(), Blocks.STONE.defaultBlockState());
        final var owner = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var rival = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(heart.east(2)));
        final var data = BoundStatueData.get(level);
        data.bind(heart, SympatheticBinding.from(owner));
        GameTestCleanup.add(helper, passed -> data.remove(heart));
        final var miner = helper.spawn(ModEntities.GOBLIN.get(), origin, EntitySpawnReason.EVENT);
        final var worshipper = helper.spawn(ModEntities.HOBGOBLIN.get(), origin, EntitySpawnReason.EVENT);
        miner.snapTo(Vec3.atBottomCenterOf(stair.above()));
        worshipper.snapTo(Vec3.atBottomCenterOf(heart.east(2)));
        miner.setAge(0);
        worshipper.setAge(0);
        miner.getInventory().clearContent();
        helper.assertTrue(!miner.colony().bind(miner, level, heart, owner.getUUID(), GoblinColony.Role.LOG)
            && !worshipper.colony().bind(worshipper, level, heart, owner.getUUID(), GoblinColony.Role.PROCESS)
            && !worshipper.colony().bind(worshipper, level, heart, owner.getUUID(), GoblinColony.Role.MINE),
            "workers cannot take the other species' job");
        final var collar = new ItemStack(ModItems.ALL.get("servitude_collar").get());
        owner.setItemInHand(InteractionHand.MAIN_HAND, collar);
        owner.interactOn(worshipper, InteractionHand.MAIN_HAND, Vec3.ZERO);
        helper.assertTrue(!collar.isEmpty() && !worshipper.colony().assigned(), "unattuned collar stays in hand");
        GoblinColony.interactStatue(level, heart, owner, collar);
        owner.interactOn(worshipper, InteractionHand.MAIN_HAND, Vec3.ZERO);
        helper.assertTrue(worshipper.colony().prayingAt(heart) && collar.isEmpty(), "normal use assigns prayer");
        helper.assertValueEqual(worshipper.getName(), Component.translatable("message.warlockery.colony.hobgoblin_prayer"),
            "prayer replaces the old profession label");
        miner.setCustomName(Component.literal("Pip"));
        miner.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.assertTrue(miner.colony().bind(miner, level, heart, owner.getUUID(), GoblinColony.Role.MINE),
            "a starter quarry needs neither a Crown nor markers");
        helper.assertValueEqual(miner.getName(), Component.literal("Pip").append(" · ").append(
            Component.translatable("message.warlockery.colony.hauler")), "empty hands show a hauler beside a personal name");
        miner.equipToolSlot(new ItemStack(Items.DIAMOND_PICKAXE));
        helper.assertValueEqual(miner.getName(), Component.literal("Pip").append(" · ").append(
            Component.translatable("entity.warlockery.goblin.profession.miner")), "a pick changes the label immediately");
        final BlockPos outlet = center.offset(-3, 0, -4);
        miner.getInventory().addItem(new ItemStack(Items.COBBLESTONE, 12));
        // Give each obstruction a full storage check interval with power and the ore within reach.
        helper.startSequence().thenWaitUntil(() ->
            helper.assertTrue(data.quarryMana(heart) > 0, "waiting for the first prayer")
        ).thenExecuteAfter(20, () -> {
            helper.assertValueEqual(miner.quarry().issue(miner, level), "outlet", "the rim needs storage");
            helper.assertTrue(level.getBlockState(ore).is(Blocks.IRON_ORE), "no mining without storage");
            level.setBlockAndUpdate(outlet, Blocks.CHEST.defaultBlockState());
            final var chest = (Container) level.getBlockEntity(outlet);
            for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                chest.setItem(slot, new ItemStack(Items.STONE, 64));
            }
            miner.getInventory().addItem(new ItemStack(Items.RAW_IRON));
        }).thenExecuteAfter(20, () -> {
            helper.assertValueEqual(miner.quarry().issue(miner, level), "quarry_full", "the rim chest is full");
            helper.assertTrue(level.getBlockState(ore).is(Blocks.IRON_ORE), "no mining while storage is full");
            helper.assertValueEqual(miner.getInventory().countItem(Items.RAW_IRON), 1, "the rejected load stays on the miner");
            helper.assertValueEqual(GoblinQuarrySupplies.reserve(miner), 12, "the repair reserve stays on the miner");
            ((Container) level.getBlockEntity(outlet)).setItem(0, ItemStack.EMPTY);
        }).thenWaitUntil(() ->
            helper.assertTrue(level.isEmptyBlock(ore), "mining resumes when a chest slot opens")
        ).thenExecute(() -> {
            final var chest = (Container) level.getBlockEntity(outlet);
            helper.assertValueEqual(miner.getInventory().countItem(Items.RAW_IRON) + chest.countItem(Items.RAW_IRON),
                2, "real worship funded exactly one new drop");
            helper.assertValueEqual(GoblinQuarrySupplies.reserve(miner), 12, "resuming keeps the repair reserve");
            rival.snapTo(Vec3.atBottomCenterOf(stair.above()));
            final ItemStack shears = new ItemStack(Items.SHEARS);
            rival.setItemInHand(InteractionHand.MAIN_HAND, shears);
            rival.interactOn(miner, InteractionHand.MAIN_HAND, Vec3.ZERO);
            helper.assertTrue(!miner.colony().assigned() && !miner.isQuarryWorker()
                && shears.getDamageValue() == 1, "a rival can shear the collar without taking ownership");
            helper.assertValueEqual(miner.getName(), Component.literal("Pip"), "the name tag survives release");
        }).thenSucceed();
    }

    private static void checkTiers(final GameTestHelper helper, final ServerLevel level,
                                   final BlockPos center, final BlockPos heart) {
        final var tiers = java.util.List.of(Blocks.COPPER_BLOCK.weathering().unaffected(), Blocks.IRON_BLOCK, Blocks.GOLD_BLOCK,
            Blocks.EMERALD_BLOCK, Blocks.DIAMOND_BLOCK);
        final var baseCorner = center.offset(2, 0, 2);
        level.setBlockAndUpdate(baseCorner, Blocks.IRON_BLOCK.defaultBlockState());
        helper.assertTrue(HollowCrown.find(level, heart).isEmpty() && HollowCrown.started(level, heart),
            "a mixed first ring is an unfinished Crown, never a second starter pit");
        final var hint = HollowCrown.guide(level, heart, HollowCrown.find(level, heart));
        helper.assertTrue(hint.repair().isPresent(), "the statue identifies a misplaced block");
        level.setBlockAndUpdate(baseCorner, Blocks.COPPER_BLOCK.weathering().oxidized().defaultBlockState());
        helper.assertValueEqual(HollowCrown.find(level, heart).orElseThrow().layers(), 1, "copper can age in place");
        for (int n = 1; n < tiers.size(); n++) {
            final int radius = n + 2;
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) == radius) {
                        level.setBlockAndUpdate(center.offset(x, n, z), tiers.get(n).defaultBlockState());
                    }
                }
            }
            helper.assertValueEqual(HollowCrown.find(level, heart).orElseThrow().layers(), n + 1,
                "each prescribed ring increases the tier once");
        }
        final var mixed = center.offset(0, 2, 4);
        level.setBlockAndUpdate(mixed, Blocks.DIAMOND_BLOCK.defaultBlockState());
        final var broken = HollowCrown.find(level, heart);
        helper.assertValueEqual(broken.orElseThrow().layers(), 2, "a better material cannot bypass a broken gold tier");
        helper.assertTrue(HollowCrown.guide(level, heart, broken).repair().isPresent(), "third ring needs repair");
        // Return to a single ring before exercising the working seven-block pit.
        for (int n = 1; n < tiers.size(); n++) {
            final int radius = n + 2;
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) == radius) {
                        level.setBlockAndUpdate(center.offset(x, n, z), Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }
    }

    private static void buildCrown(final ServerLevel level, final BlockPos center, final BlockPos heart) {
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                final BlockPos pos = center.offset(x, 0, z);
                level.setBlockAndUpdate(pos.below(2), Blocks.STONE.defaultBlockState());
                if (Math.max(Math.abs(x), Math.abs(z)) == 2) {
                    level.setBlockAndUpdate(pos, Blocks.COPPER_BLOCK.weathering().unaffected().defaultBlockState());
                } else if (Math.abs(x) == 3 && Math.abs(z) == 3) {
                    level.setBlockAndUpdate(pos, Blocks.OAK_FENCE.defaultBlockState());
                }
            }
        }
        level.setBlockAndUpdate(heart, ModBlocks.ALL.get("statueofworship").get().defaultBlockState());
    }

    private static void checkReload(final GameTestHelper helper, final GoblinEntity miner) {
        final var registry = helper.getLevel().registryAccess();
        final var save = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registry);
        miner.saveWithoutId(save);
        final var copy = ModEntities.GOBLIN.get().create(helper.getLevel(), EntitySpawnReason.EVENT);
        helper.assertTrue(copy != null, "a worker can be reconstructed");
        copy.load(TagValueInput.create(ProblemReporter.DISCARDING, registry, save.buildResult()));
        helper.assertTrue(copy.isQuarryWorker(), "reloaded worker retains its assignment");
        helper.assertValueEqual(copy.getName(), miner.getName(), "the active label returns after loading");
        helper.assertValueEqual(copy.goblinProfession(), GoblinProfession.SMITH, "the worker still knows its old trade");
        helper.assertValueEqual(copy.quarry().workY(), miner.quarry().workY(), "reloaded worker retains depth");
        helper.assertValueEqual(GoblinQuarrySupplies.reserve(copy), 1, "reloaded worker keeps its supply");
    }
}
