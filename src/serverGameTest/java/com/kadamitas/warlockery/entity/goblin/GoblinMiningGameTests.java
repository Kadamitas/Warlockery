package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

public final class GoblinMiningGameTests {
    private GoblinMiningGameTests() {}

    public static void professionsAndPickOffers(final GameTestHelper helper) {
        final ServerPlayer player = connectContractor(helper);
        final BlockPos center = new BlockPos(15, 12, 15);
        helper.setBlock(center.below(), Blocks.GLASS);
        final BlockPos stand = helper.absolutePos(center);
        player.snapTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
        exerciseJobs(helper, player, ModEntities.GOBLIN.get(), center.west());
        exerciseJobs(helper, player, ModEntities.HOBGOBLIN.get(), center.east());
        helper.succeed();
    }

    private static void exerciseJobs(final GameTestHelper helper, final ServerPlayer player,
                                     final EntityType<? extends AbstractGoblinMerchantEntity> type,
                                     final BlockPos feet) {
        helper.setBlock(feet.below(), Blocks.GLASS);
        final var merchant = helper.spawn(type, feet, EntitySpawnReason.EVENT);
        merchant.setAge(0);
        merchant.setGoblinProfession(GoblinProfession.PROSPECTOR);
        final Component name = Component.literal("Miner");
        final ItemStack tag = new ItemStack(Items.NAME_TAG);
        tag.set(DataComponents.CUSTOM_NAME, name);
        player.setItemInHand(InteractionHand.MAIN_HAND, tag);
        player.interactOn(merchant, InteractionHand.MAIN_HAND, Vec3.ZERO);
        checkJob(helper, merchant, GoblinProfession.PROSPECTOR, name);
        merchant.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));

        // Test the only accepted offer last, so a previous aid credit cannot mask a rejected gift.
        for (final GoblinProfession job : List.of(GoblinProfession.SMITH, GoblinProfession.SHAMAN,
            GoblinProfession.PROSPECTOR, GoblinProfession.MINER)) {
            merchant.setGoblinProfession(job);
            checkJob(helper, merchant, job, name);
            merchant.setAge(-24000);
            offerPick(helper, player, merchant, false);
            merchant.setAge(0);
            offerPick(helper, player, merchant, job == GoblinProfession.MINER);

            final var registries = helper.getLevel().registryAccess();
            final var save = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
            merchant.saveWithoutId(save);
            final var loaded = type.create(helper.getLevel(), EntitySpawnReason.EVENT);
            helper.assertTrue(loaded != null, type + " can be reconstructed");
            loaded.setGoblinProfession(job == GoblinProfession.MINER ? GoblinProfession.SMITH : GoblinProfession.MINER);
            loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, registries, save.buildResult()));
            checkJob(helper, loaded, job, name);
        }
    }

    private static void checkJob(final GameTestHelper helper, final AbstractGoblinMerchantEntity merchant,
                                 final GoblinProfession job, final Component name) {
        final String label = merchant.getType() + " " + job;
        helper.assertTrue(name.equals(merchant.getCustomName()), label + " keeps the name tag");
        helper.assertValueEqual(merchant.goblinProfession(), job, label + " authoritative profession");
        helper.assertValueEqual(merchant.presentationProfession(), job, label + " synced profession");
    }

    private static void offerPick(final GameTestHelper helper, final ServerPlayer player,
                                  final AbstractGoblinMerchantEntity merchant, final boolean accepts) {
        final String label = merchant.getType() + " " + merchant.goblinProfession()
            + (merchant.isBaby() ? " child" : " adult");
        final ItemStack pick = new ItemStack(ModItems.ALL.get("delvealloypickaxe").get());
        final ItemStack previous = merchant.getMainHandItem().copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, pick.copy());
        player.interactOn(merchant, InteractionHand.MAIN_HAND, Vec3.ZERO);
        helper.assertTrue(ItemStack.matches(player.getMainHandItem(), accepts ? ItemStack.EMPTY : pick),
            label + " takes a pick only when eligible");
        helper.assertTrue(ItemStack.matches(merchant.getMainHandItem(), accepts ? pick : previous),
            label + " changes held equipment only on acceptance");
        if (merchant instanceof HobgoblinEntity traveler) {
            helper.assertValueEqual(traveler.journeyState().relationScore(player.getUUID()), accepts ? 1 : 0,
                label + " records aid only on acceptance");
        }
    }

    public static void miningWindupAndRevalidation(final GameTestHelper helper) {
        final BlockPos center = new BlockPos(15, 12, 15);
        helper.setBlock(center.below(), Blocks.GLASS);
        final ServerPlayer contractor = connectContractor(helper);
        final BlockPos stand = helper.absolutePos(center);
        contractor.snapTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);

        // Keep members of each species beyond one another's enclave or caravan survey.
        final List<Strike> strikes = new ArrayList<>(List.of(
            new Strike(helper, new BlockPos(2, 12, 2), ModEntities.GOBLIN.get(), false, contractor),
            new Strike(helper, new BlockPos(28, 12, 28), ModEntities.GOBLIN.get(), true, contractor),
            new Strike(helper, new BlockPos(2, 12, 28), ModEntities.HOBGOBLIN.get(), false, contractor),
            new Strike(helper, new BlockPos(28, 12, 2), ModEntities.HOBGOBLIN.get(), true, contractor)
        ));
        helper.onEachTick(() -> {
            // The workers find their own blocks on staggered schedules. Observe each real server tick.
            strikes.removeIf(strike -> strike.check(helper));
            if (strikes.isEmpty()) helper.succeed();
        });
    }

    static ServerPlayer connectContractor(final GameTestHelper helper) {
        final ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player,
            CommonListenerCookie.createInitial(player.getGameProfile(), false));
        return GameTestMockPlayers.autoDisconnect(helper, player);
    }

    private static final class Strike {
        private final AbstractGoblinMerchantEntity miner;
        private final BlockPos target;
        private final boolean replace;
        private final String label;
        private long started = -1;

        Strike(final GameTestHelper helper, final BlockPos feet,
               final EntityType<? extends AbstractGoblinMerchantEntity> type,
               final boolean replace, final ServerPlayer contractor) {
            this.replace = replace;
            label = type + (replace ? " interrupted" : " successful");
            // Glass confines the worker until its survey runs and leaves just one mineable block.
            helper.setBlock(feet.below(), Blocks.GLASS);
            for (final Direction side : Direction.Plane.HORIZONTAL) {
                helper.setBlock(feet.relative(side), Blocks.GLASS);
                helper.setBlock(feet.relative(side).above(), Blocks.GLASS);
            }
            helper.setBlock(feet.east(), Blocks.STONE);
            target = helper.absolutePos(feet.east());
            miner = helper.spawn(type, feet, EntitySpawnReason.EVENT);
            miner.setAge(0);
            miner.setGoblinProfession(GoblinProfession.MINER);
            miner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.ALL.get("delvealloypickaxe").get()));
            if (miner instanceof HobgoblinEntity traveler) {
                HobgoblinJourneyRuntime.onContractAccepted(traveler, contractor);
                helper.assertTrue(traveler.journeyState().contract().active(), label + " accepts contract");
            }
        }

        boolean check(final GameTestHelper helper) {
            final var level = helper.getLevel();
            final float age = miner.miningAge(0);
            final long now = level.getGameTime();
            if (started < 0) {
                helper.assertTrue(level.getBlockState(target).is(Blocks.STONE), label + " no early break");
                if (age < 0) {
                    helper.assertTrue(helper.getTick() < 120, label + " failed to start mining");
                    return false;
                }
                started = now;
            }
            final long elapsed = now - started;
            if (elapsed < 8) {
                helper.assertTrue(level.getBlockState(target).is(Blocks.STONE), label + " intact through windup");
                helper.assertValueEqual(age, (float) elapsed, label + " windup tick");
                helper.assertTrue(target.equals(miner.miningTarget()), label + " locked to stone");
                if (elapsed == 7 && replace) {
                    // Another valid mining target must still invalidate a swing aimed at the old block.
                    level.setBlockAndUpdate(target, Blocks.DEEPSLATE.defaultBlockState());
                }
                return false;
            }
            if (elapsed == 8) {
                final int units = miner instanceof HobgoblinEntity traveler
                    ? traveler.journeyState().contract().completedUnits()
                    : miner.getInventory().countItem(Items.COBBLESTONE);
                helper.assertValueEqual(units, replace ? 0 : 1, label + " work credited only on a real break");
            }
            if (replace) {
                helper.assertTrue(level.getBlockState(target).is(Blocks.DEEPSLATE), label + " replacement intact");
            } else {
                helper.assertTrue(level.getBlockState(target).isAir(), label + " stone broken at tick eight");
                if (elapsed < 15) {
                    helper.assertValueEqual(age, (float) elapsed, label + " follow-through tick");
                    helper.assertTrue(target.equals(miner.miningTarget()), label + " follow-through target");
                    return false;
                }
            }
            helper.assertTrue(age == -1 && miner.miningTarget() == null, label + " swing cleared");
            return true;
        }
    }
}
