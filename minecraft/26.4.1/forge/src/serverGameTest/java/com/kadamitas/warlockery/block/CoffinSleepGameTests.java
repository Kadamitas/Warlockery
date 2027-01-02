package com.kadamitas.warlockery.block;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.OCCUPIED;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN;

import com.kadamitas.warlockery.block.dreamweaver.DreamWeaverBlock;
import com.kadamitas.warlockery.block.dreamweaver.DreamWeaverMode;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.transformation.SupernaturalForm;
import com.kadamitas.warlockery.transformation.SupernaturalState;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Each test environment sets and restores the clock, sleep percentage and time advancement. */
public final class CoffinSleepGameTests {
    private CoffinSleepGameTests() {}

    public static void vampiresWaitForBothSleepers(final GameTestHelper helper) {
        final var first = sleeper(helper, 7, true);
        final var second = sleeper(helper, 11, false);
        GameTestMockPlayers.afterShelter(helper, () -> verifyDayVote(helper, first, second),
            first.head(), second.head(), first.foot(), second.foot());
    }

    private static void verifyDayVote(final GameTestHelper helper, final Sleeper first, final Sleeper second) {
        final var level = helper.getLevel();
        first.place(coffin());
        second.place(coffin());
        use(second.player(), second.foot());
        helper.assertTrue(second.awake() && second.occupied(false), "an ordinary player cannot start a daytime vote");
        SupernaturalState.setForm(second.player(), SupernaturalForm.VAMPIRE);
        first.enter();
        second.player().setPos(Vec3.atBottomCenterOf(first.foot().south()));
        second.player().setShiftKeyDown(true);
        use(second.player(), first.foot());
        second.player().setShiftKeyDown(false);
        use(second.player(), first.head());
        helper.assertTrue(!second.player().isSleeping() && first.occupied(true)
            && level.getBlockState(first.head()).getValue(OPEN) && level.getBlockState(first.foot()).getValue(OPEN),
            "a second player cannot close an occupied coffin or displace its sleeper");
        second.returnToFoot();

        helper.runAfterDelay(106, () -> {
            helper.assertTrue(first.player().isSleepingLongEnough() && first.occupied(true)
                && !first.player().hasEffect(MobEffects.REGENERATION) && level.getOverworldClockTime() < 13_000L,
                "one deeply sleeping vampire cannot skip daylight or receive the reward with a second player awake");
            second.enter();
        });
        helper.runAfterDelay(201, () -> {
            helper.assertTrue(first.player().isSleeping() && second.player().isSleeping()
                && !second.player().isSleepingLongEnough() && level.getOverworldClockTime() < 13_000L,
                "the vote waits for the second sleeper to finish the full rest interval");
        });
        helper.runAfterDelay(211, () -> {
            final long time = level.getOverworldClockTime();
            helper.assertTrue(time >= 13_000L && time < 13_020L,
                "one completed vampire vote moves to the same day's dusk exactly once");
            for (final Sleeper sleeper : new Sleeper[] {first, second}) {
                helper.assertTrue(sleeper.awake() && sleeper.occupied(false)
                    && sleeper.player().hasEffect(MobEffects.REGENERATION),
                    "both vampire sleepers stand up, release both halves and receive regeneration");
            }
            helper.succeed();
        });
    }

    public static void coffinAndBedShareVote(final GameTestHelper helper) {
        helper.setTime(18_000L);
        helper.startSequence()
            .thenWaitUntil(() -> helper.assertTrue(!helper.getLevel().isBrightOutside(), "waiting for the night environment"))
            .thenExecute(() -> verifyNightVote(helper));
    }

    private static void verifyNightVote(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var ordinary = sleeper(helper, 7, false);
        final var bed = sleeper(helper, 11, false);
        final var observer = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        observer.setPos(Vec3.atBottomCenterOf(ordinary.foot().north(2)));
        ordinary.place(coffin());
        SupernaturalState.setForm(observer, SupernaturalForm.VAMPIRE);
        use(observer, ordinary.foot());
        helper.assertTrue(!observer.isSleeping() && ordinary.occupied(false),
            "a vampire cannot use the coffin at night to vote for dawn");
        bed.place(BuiltInRegistries.BLOCK.getValue(Identifier.parse("minecraft:red_bed")));
        level.setBlockAndUpdate(ordinary.head().south(2), ModBlocks.ALL.get("dreamcatcher").get().defaultBlockState()
            .setValue(DreamWeaverBlock.MODE, DreamWeaverMode.FLEET_FOOT));
        ordinary.enter();
        helper.runAfterDelay(105, () -> {
            helper.assertTrue(ordinary.player().isSleepingLongEnough() && level.getOverworldClockTime() < 24_000L,
                "50 percent of three players rounds up to two, even with one deep sleeper");
            bed.enter();
        });
        helper.runAfterDelay(210, () -> {
            final long time = level.getOverworldClockTime();
            helper.assertTrue(time >= 24_000L && time < 24_020L,
                "a normal coffin and a bed together reach dawn while the third player stays awake");
            helper.assertTrue(ordinary.awake() && bed.awake() && !observer.isSleeping()
                && ordinary.occupied(false) && !level.getBlockState(bed.head()).getValue(OCCUPIED),
                "the vanilla and coffin sleepers both leave their beds");
            helper.assertTrue(ordinary.player().hasEffect(MobEffects.SPEED)
                && !ordinary.player().hasEffect(MobEffects.REGENERATION),
                "ordinary coffin sleep still wakes nearby Dream Weavers without granting vampire regeneration");
            helper.succeed();
        });
    }

    public static void interruptedCoffinReleasesSleeper(final GameTestHelper helper) {
        final var sleeper = sleeper(helper, 7, true);
        GameTestMockPlayers.afterShelter(helper, () -> verifyInterruption(helper, sleeper), sleeper.head(), sleeper.foot());
    }

    private static void verifyInterruption(final GameTestHelper helper, final Sleeper sleeper) {
        final var level = helper.getLevel();
        sleeper.place(coffin());
        sleeper.enter();
        helper.runAfterDelay(55, () -> {
            helper.assertTrue(sleeper.player().isSleeping() && sleeper.occupied(true),
                "the shelter protected the vampire through the first half of the vote");
            sleeper.player().stopSleepInBed(true, true);
            helper.assertTrue(sleeper.awake() && sleeper.occupied(false),
                "Leave Bed releases the sleeper and both halves immediately");
            sleeper.returnToFoot();
            sleeper.enter();
            helper.assertTrue(sleeper.player().getSleepTimer() == 0, "re-entering starts a fresh sleep interval");
        });
        helper.runAfterDelay(106, () -> {
            helper.assertTrue(sleeper.player().isSleeping() && !sleeper.player().isSleepingLongEnough(),
                "the interrupted vote cannot finish a later rest");
            level.setBlockAndUpdate(sleeper.foot().above(2), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(sleeper.head().above(2), Blocks.STONE.defaultBlockState());
            level.destroyBlock(sleeper.foot(), false);
            sleeper.checkExit();
        });
        helper.runAfterDelay(110, () -> {
            helper.assertTrue(sleeper.awake() && level.isEmptyBlock(sleeper.foot()) && level.isEmptyBlock(sleeper.head()),
                "breaking the foot clears the sleeping pose and removes the matching head");
            sleeper.returnToFoot();
            sleeper.place(coffin());
            sleeper.enter();
            level.destroyBlock(sleeper.head(), false);
            sleeper.checkExit();
        });
        helper.runAfterDelay(116, () -> {
            helper.assertTrue(sleeper.awake() && level.isEmptyBlock(sleeper.foot()) && level.isEmptyBlock(sleeper.head())
                && !sleeper.player().hasEffect(MobEffects.REGENERATION) && level.getOverworldClockTime() < 13_000L,
                "removing a replacement coffin by its head clears the vote without healing or skipping time");
            helper.succeed();
        });
    }

    public static void coffinRespectsFrozenTime(final GameTestHelper helper) {
        final var sleeper = sleeper(helper, 7, true);
        GameTestMockPlayers.afterShelter(helper, () -> verifyFrozenTime(helper, sleeper), sleeper.head(), sleeper.foot());
    }

    private static void verifyFrozenTime(final GameTestHelper helper, final Sleeper sleeper) {
        final long before = helper.getLevel().getOverworldClockTime();
        sleeper.place(coffin());
        sleeper.enter();
        helper.runAfterDelay(95, () -> helper.assertTrue(sleeper.player().isSleeping() && sleeper.occupied(true),
            "frozen time still allows the full sleep interval"));
        helper.runAfterDelay(105, () -> {
            helper.assertTrue(sleeper.awake() && sleeper.occupied(false)
                && helper.getLevel().getOverworldClockTime() == before,
                "a completed sleep releases the coffin without moving a world clock with advance_time disabled");
            helper.succeed();
        });
    }

    private static Block coffin() {
        return ModBlocks.ALL.get("coffinblock").get();
    }

    private static Sleeper sleeper(final GameTestHelper helper, final int row, final boolean vampire) {
        final var level = helper.getLevel();
        final var foot = helper.absolutePos(new BlockPos(8, 3, row));
        for (final var pos : BlockPos.betweenClosed(foot.offset(-2, 0, -2), foot.offset(3, 0, 2))) {
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos.above(3), Blocks.STONE.defaultBlockState());
        }
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var sleeper = new Sleeper(helper, player, foot);
        sleeper.returnToFoot();
        if (vampire) SupernaturalState.setForm(player, SupernaturalForm.VAMPIRE);
        GameTestMockPlayers.tickWhileSleeping(helper, player);
        return sleeper;
    }

    private static void use(final ServerPlayer player, final BlockPos pos) {
        final var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        player.gameMode.useItemOn(player, player.level(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
    }

    private record Sleeper(GameTestHelper helper, ServerPlayer player, BlockPos foot) {
        BlockPos head() {
            return foot.east();
        }

        void returnToFoot() {
            player.setPos(Vec3.atBottomCenterOf(foot.west()));
            player.setYRot(Direction.EAST.toYRot());
        }

        void place(final Block block) {
            final var stack = new ItemStack(block);
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            final var floor = new BlockHitResult(Vec3.atBottomCenterOf(foot), Direction.UP, foot.below(), false);
            player.gameMode.useItemOn(player, helper.getLevel(), stack, InteractionHand.MAIN_HAND, floor);
            helper.assertTrue(stack.isEmpty() && helper.getLevel().getBlockState(head()).is(block),
                "placement creates a complete pair");
            if (block instanceof CoffinBlock) {
                final var level = helper.getLevel();
                final var state = level.getBlockState(head());
                final var drops = Block.getDrops(state, level, head(), level.getBlockEntity(head()), null, ItemStack.EMPTY);
                helper.assertTrue(state.getValue(OPEN) && state.getCloneItemStack(level, head(), false).is(block.asItem())
                    && drops.size() == 1 && drops.getFirst().is(block.asItem()) && drops.getFirst().getCount() == 1,
                    "the alternate recipe places open and keeps its own item on pick-block and break");
            }
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }

        void enter() {
            use(player, foot);
            helper.assertTrue(player.isSleeping() && player.getPose() == Pose.SLEEPING
                && player.getSleepingPos().filter(head()::equals).isPresent() && player.getBedOrientation() == Direction.EAST,
                "using the foot enters the sleeping pose aligned with the head");
        }

        boolean occupied(final boolean expected) {
            return helper.getLevel().getBlockState(foot).getValue(OCCUPIED) == expected
                && helper.getLevel().getBlockState(head()).getValue(OCCUPIED) == expected;
        }

        void checkExit() {
            helper.assertTrue(awake() && helper.getLevel().noCollision(player, player.getBoundingBox())
                && !player.blockPosition().equals(foot) && !player.blockPosition().equals(head()),
                "a broken coffin wakes its occupant in a clear aisle even under a two-block ceiling");
        }

        boolean awake() {
            return !player.isSleeping() && player.getPose() != Pose.SLEEPING && !CoffinRest.isResting(player);
        }
    }
}
