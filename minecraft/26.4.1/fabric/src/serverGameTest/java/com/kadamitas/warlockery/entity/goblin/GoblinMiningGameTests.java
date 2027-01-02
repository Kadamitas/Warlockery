package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestCleanup;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import com.kadamitas.warlockery.util.GameTestWorldClock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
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

    static ServerPlayer connectContractor(final GameTestHelper helper) {
        return GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
    }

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
        for (final var held : List.of(Items.EMERALD, Items.LEAD)) {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(held));
            player.interactOn(merchant, InteractionHand.MAIN_HAND, Vec3.ZERO);
            helper.assertTrue(player.getMainHandItem().is(held) && merchant.getTradingPlayer() == player,
                type + " opens trade without taking " + held);
            helper.assertTrue(CreatureBehaviorState.owner(merchant).isEmpty(), type + " remains free");
            player.closeContainer();
        }
        merchant.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));

        for (final GoblinProfession job : List.of(GoblinProfession.SMITH, GoblinProfession.SHAMAN,
            GoblinProfession.PROSPECTOR, GoblinProfession.MINER)) {
            merchant.setGoblinProfession(job);
            checkJob(helper, merchant, job, name);
            merchant.setAge(-24000);
            refusePick(helper, player, merchant, new ItemStack(Items.DIAMOND_PICKAXE));
            merchant.setAge(0);
            refusePick(helper, player, merchant, new ItemStack(Items.DIAMOND_PICKAXE));

            final var registries = helper.getLevel().registryAccess();
            final var save = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
            // An old hire left both a generic owner and species-specific work fields.
            CreatureBehaviorState.bind(merchant, player.getUUID());
            merchant.saveWithoutId(save);
            CreatureBehaviorState.unbind(merchant);
            final var saved = save.buildResult();
            final boolean goblin = merchant instanceof GoblinEntity;
            final String key = goblin ? GoblinEntity.STATE_KEY : HobgoblinEntity.STATE_KEY;
            final var work = saved.getCompoundOrEmpty(key);
            work.putString(goblin ? "PatronId" : "Contractor", player.getUUID().toString());
            work.putString("ContractKind", "mining");
            work.putInt("ContractLeft", 24000);
            saved.put(key, work);
            final var loaded = type.create(helper.getLevel(), EntitySpawnReason.EVENT);
            helper.assertTrue(loaded != null, type + " can be reconstructed");
            loaded.setGoblinProfession(job == GoblinProfession.MINER ? GoblinProfession.SMITH : GoblinProfession.MINER);
            loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, registries, saved));
            helper.assertTrue(CreatureBehaviorState.owner(loaded).isEmpty(), type + " retires legacy ownership");
            helper.assertTrue(ItemStack.matches(loaded.getMainHandItem(), merchant.getMainHandItem()),
                type + " keeps the previously supplied tool");
            final var migrated = loaded instanceof GoblinEntity resident
                ? resident.goblinEnclaveState().write() : ((HobgoblinEntity) loaded).journeyState().write();
            helper.assertFalse(migrated.contains("PatronId") || migrated.contains("Contractor"),
                type + " retires legacy hiring fields");
            checkJob(helper, loaded, job, name);
        }
        if (merchant instanceof HobgoblinEntity woodcutter) {
            exerciseWoodcutterShop(helper, player, woodcutter);
        } else {
            helper.assertTrue(merchant.getOffers().stream().anyMatch(GoblinExchange::fixedPrice),
                "Goblin Miners still exchange dust");
        }
    }

    private static void exerciseWoodcutterShop(final GameTestHelper helper, final ServerPlayer player,
                                              final HobgoblinEntity worker) {
        final var stock = worker.getOffers();
        helper.assertValueEqual(stock.size(), 3, "Woodcutters start with logs, saplings and bone meal");
        final var logs = stock.getFirst();
        final var oak = stock.get(1);
        helper.assertTrue(ItemStack.matches(logs.getBaseCostA(), new ItemStack(Items.OAK_LOG, 12))
            && ItemStack.matches(logs.getResult(), new ItemStack(Items.EMERALD))
            && ItemStack.matches(oak.getBaseCostA(), new ItemStack(Items.EMERALD))
            && ItemStack.matches(oak.getResult(), new ItemStack(Items.OAK_SAPLING, 4))
            && ItemStack.matches(stock.get(2).getResult(), new ItemStack(Items.BONE_MEAL, 8)),
            "base exchanges provide replanting supplies");
        worker.setTradingPlayer(player);
        worker.notifyTrade(logs);
        worker.notifyTrade(oak);
        worker.setTradingPlayer(null);
        helper.assertValueEqual(worker.merchantLevel(), 2, "real Woodcutter trades advance the merchant");
        helper.assertValueEqual(stock.size(), 6, "second level adds birch, spruce and poplar");
        helper.assertTrue(stock.get(1) == oak && oak.getUses() == 1, "unlocking stock preserves existing uses");
        worker.awardMerchantXp(60);
        helper.assertValueEqual(stock.size(), 14, "third level adds rarer Overworld plants");
        worker.awardMerchantXp(80);
        helper.assertValueEqual(stock.size(), 17, "fourth level adds alder, hawthorn and rowan");
        worker.awardMerchantXp(100);
        checkPlantStock(helper, worker);

        // The first Woodcutters kept the old dust line alongside the oak trades.
        stock.subList(2, stock.size()).clear();
        GoblinExchange.initialize(GoblinProfession.MINER, stock);
        worker.setJourneyState(worker.journeyState().withMerchant(worker.journeyState().merchant().afterRestock()));
        final var upgraded = reloadShop(helper, worker);
        checkPlantStock(helper, upgraded);
        final var reloaded = reloadShop(helper, upgraded);
        checkPlantStock(helper, reloaded);
        helper.assertValueEqual(reloaded.getOffers().get(1).getUses(), 1, "reloading cannot refill the oak offer");
        helper.assertValueEqual(reloaded.journeyState().merchant(), worker.journeyState().merchant(),
            "Woodcutters keep XP, level and restock counters");

        // An older Hobgoblin Miner may have coal, raw ore, exchange, specialty and treasure lines.
        stock.clear();
        GoblinTradeCatalog.coreOffers(GoblinProfession.MINER).forEach(spec -> stock.add(spec.toMerchantOffer()));
        stock.add(GoblinTradeCatalog.specialty(worker.creatureKind(), 1L).toMerchantOffer());
        stock.add(GoblinTradeCatalog.treasure(1L).toMerchantOffer());
        GoblinExchange.initialize(GoblinProfession.MINER, stock);
        checkPlantStock(helper, reloadShop(helper, worker));

        worker.setGoblinProfession(GoblinProfession.SMITH);
        final var smith = worker.getOffers();
        helper.assertTrue(smith.size() == 3
            && smith.getFirst().getBaseCostA().is(ModItems.ALL.get("raw_delvealloy").get())
            && smith.get(1).getResult().is(ModItems.ALL.get("delvealloypickaxe").get())
            && smith.getLast().getBaseCostA().is(ModItems.ALL.get("ingredient_delvealloyingot").get()),
            "a level-five Smith has both Smith offers and the level reward");
        worker.setGoblinProfession(GoblinProfession.PROSPECTOR);
        helper.assertTrue(worker.getOffers().stream().anyMatch(GoblinExchange::fixedPrice),
            "Hobgoblin Prospectors keep their exchange");
        worker.setGoblinProfession(GoblinProfession.MINER);
        checkPlantStock(helper, worker);
    }

    private static HobgoblinEntity reloadShop(final GameTestHelper helper, final HobgoblinEntity worker) {
        final var registries = helper.getLevel().registryAccess();
        final var save = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        worker.saveWithoutId(save);
        final var loaded = ModEntities.HOBGOBLIN.get().create(helper.getLevel(), EntitySpawnReason.LOAD);
        helper.assertTrue(loaded != null, "Woodcutter can reload");
        loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, registries, save.buildResult()));
        return loaded;
    }

    private static void checkPlantStock(final GameTestHelper helper, final HobgoblinEntity worker) {
        helper.assertValueEqual(worker.merchantLevel(), 5, "all nursery stock unlocked");
        final var stock = worker.getOffers();
        helper.assertValueEqual(stock.size(), HobgoblinTree.values().length + 2,
            "one offer per tree plus logs and bone meal, no miner or treasure lines");
        for (final var tree : HobgoblinTree.values()) {
            helper.assertValueEqual(stock.stream().filter(offer -> offer.getBaseCostA().is(Items.EMERALD)
                && offer.getCostB().isEmpty() && offer.getResult().is(tree.sapling().asItem())).count(),
                1L, "one emerald-priced offer for " + tree);
        }
    }

    private static void checkJob(final GameTestHelper helper, final AbstractGoblinMerchantEntity merchant,
                                 final GoblinProfession job, final Component name) {
        final String label = merchant.getType() + " " + job;
        helper.assertTrue(name.equals(merchant.getCustomName()), label + " keeps the name tag");
        helper.assertValueEqual(merchant.goblinProfession(), job, label + " authoritative profession");
        helper.assertValueEqual(merchant.presentationProfession(), job, label + " synced profession");
    }

    private static void refusePick(final GameTestHelper helper, final ServerPlayer player,
                                   final AbstractGoblinMerchantEntity merchant, final ItemStack pick) {
        final String label = merchant.getType() + " " + merchant.goblinProfession()
            + (merchant.isBaby() ? " child" : " adult");
        final ItemStack previous = merchant.getMainHandItem().copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, pick.copy());
        player.interactOn(merchant, InteractionHand.MAIN_HAND, Vec3.ZERO);
        helper.assertTrue(ItemStack.matches(player.getMainHandItem(), pick), label + " leaves the pick with its owner");
        helper.assertTrue(ItemStack.matches(merchant.getMainHandItem(), previous), label + " keeps its existing equipment");
        if (merchant.isTrading()) player.closeContainer();
        if (merchant instanceof HobgoblinEntity traveler) {
            helper.assertValueEqual(traveler.journeyState().relationScore(player.getUUID()), 0,
                label + " no aid is recorded for a refused pickaxe");
        }
    }

    public static void miningWindupAndRevalidation(final GameTestHelper helper) {
        GameTestWorldClock.startAtNight(helper);
        final var level = helper.getLevel();
        final var player = connectContractor(helper);
        final BlockPos origin = new BlockPos(15, 12, 15);
        final BlockPos feet = helper.absolutePos(origin);
        level.setBlockAndUpdate(feet.below(), Blocks.GLASS.defaultBlockState());
        final var miner = helper.spawn(ModEntities.GOBLIN.get(), origin, EntitySpawnReason.EVENT);
        miner.setAge(0);
        miner.setGoblinProfession(GoblinProfession.PROSPECTOR);
        miner.getInventory().clearContent();
        player.snapTo(Vec3.atBottomCenterOf(feet.south()));
        final ItemStack gift = new ItemStack(ModItems.ALL.get("delvealloypickaxe").get());
        player.setItemInHand(InteractionHand.MAIN_HAND, gift.copy());
        player.interactOn(miner, InteractionHand.MAIN_HAND, Vec3.ZERO);
        helper.assertTrue(player.getMainHandItem().isEmpty() && ItemStack.matches(miner.getMainHandItem(), gift)
            && miner.goblinProfession() == GoblinProfession.MINER && !miner.colony().assigned(),
            "the Goblinite pick changes a free merchant's trade");
        final var shop = miner.getOffers();
        helper.assertTrue(shop.stream().anyMatch(GoblinExchange::fixedPrice), "a free Miner trades Goblinite");
        refusePick(helper, player, miner, new ItemStack(Items.DIAMOND_PICKAXE));
        refusePick(helper, player, miner, gift);
        helper.assertTrue(miner.getOffers() == shop, "a repeat gift does not refresh a Miner's shop");

        // The night fixture enables mobGriefing. The ore is exposed and within reach for several work surveys.
        level.setBlockAndUpdate(feet.south(3).below(), Blocks.GLASS.defaultBlockState());
        player.snapTo(Vec3.atBottomCenterOf(feet.south(3)));
        for (final Direction side : Direction.Plane.HORIZONTAL) {
            level.setBlockAndUpdate(feet.relative(side), Blocks.GLASS.defaultBlockState());
            level.setBlockAndUpdate(feet.relative(side).above(), Blocks.GLASS.defaultBlockState());
        }
        final BlockPos exposed = feet.east();
        level.setBlockAndUpdate(exposed, Blocks.IRON_ORE.defaultBlockState());
        final List<Strike> strikes = new ArrayList<>();
        helper.onEachTick(() -> {
            if (strikes.isEmpty()) {
                helper.assertTrue(miner.isAlive() && !miner.isNoAi() && !miner.isTrading() && !miner.colony().assigned()
                    && miner.goblinProfession() == GoblinProfession.MINER && ItemStack.matches(miner.getMainHandItem(), gift)
                    && miner.miningAge(0) < 0 && miner.miningTarget() == null && level.getBlockState(exposed).is(Blocks.IRON_ORE),
                    "an uncollared Miner never starts a swing or takes ore, even at night");
                if (helper.getTick() < 160) return;
                // Only a powered quarry may put the same merchant and its gifted tool to work.
                strikes.add(new Strike(helper, player, miner, feet.west(7), false));
                final var other = helper.spawn(ModEntities.GOBLIN.get(), origin, EntitySpawnReason.EVENT);
                strikes.add(new Strike(helper, player, other, feet.east(7), true));
            }
            strikes.removeIf(strike -> strike.check(helper));
            if (strikes.isEmpty()) helper.succeed();
        });
    }

    private static final class Strike {
        private final GoblinEntity miner;
        private final BlockPos target;
        private final boolean replace;
        private final String label;
        private long started = -1;

        Strike(final GameTestHelper helper, final ServerPlayer owner, final GoblinEntity miner,
               final BlockPos center, final boolean replace) {
            this.miner = miner;
            this.replace = replace;
            label = replace ? "interrupted" : "successful";
            final var level = helper.getLevel();
            final BlockPos heart = center.south(5);
            level.setBlockAndUpdate(heart, ModBlocks.ALL.get("statueofworship").get().defaultBlockState());
            level.setBlockAndUpdate(center.offset(-3, 0, -4), Blocks.BARREL.defaultBlockState());
            final BlockPos stair = GoblinQuarryPlan.step(center, 7, center.getY() - 1);
            target = stair.east();
            level.setBlockAndUpdate(stair, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(target, Blocks.IRON_ORE.defaultBlockState());
            level.setBlockAndUpdate(stair.west(), Blocks.GLASS.defaultBlockState());
            miner.snapTo(Vec3.atBottomCenterOf(stair.above()));
            miner.setDeltaMovement(Vec3.ZERO);
            miner.setAge(0);
            miner.getInventory().clearContent();
            owner.snapTo(Vec3.atBottomCenterOf(stair.west().above()));
            final var power = BoundStatueData.get(level);
            power.bind(heart, SympatheticBinding.from(owner));
            GameTestCleanup.add(helper, passed -> power.remove(heart));
            helper.assertTrue(miner.colony().bind(miner, level, heart, owner.getUUID(), GoblinColony.Role.MINE),
                label + " miner receives a quarry collar");
            if (replace) {
                owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
                owner.interactOn(miner, InteractionHand.MAIN_HAND, Vec3.ZERO);
                helper.assertTrue(owner.getMainHandItem().isEmpty() && miner.getMainHandItem().is(Items.DIAMOND_PICKAXE),
                    "the collared miner accepts an ordinary pick");
            }
            helper.assertTrue(power.routeQuarryPrayer(heart, owner.getUUID(), 1), label + " quarry receives prayer Mana");
        }

        boolean check(final GameTestHelper helper) {
            final var level = helper.getLevel();
            final float age = miner.miningAge(0);
            final long now = level.getGameTime();
            if (started < 0) {
                helper.assertTrue(level.getBlockState(target).is(Blocks.IRON_ORE), label + " no early break");
                if (age < 0) {
                    helper.assertTrue(helper.getTick() < 280, label + " failed to start mining");
                    return false;
                }
                started = now;
            }
            final long elapsed = now - started;
            if (elapsed < 8) {
                helper.assertTrue(level.getBlockState(target).is(Blocks.IRON_ORE), label + " intact through windup");
                helper.assertValueEqual(age, (float) elapsed, label + " windup tick");
                helper.assertTrue(target.equals(miner.miningTarget()), label + " locked to ore");
                if (elapsed == 7 && replace) {
                    level.setBlockAndUpdate(target, Blocks.DEEPSLATE_IRON_ORE.defaultBlockState());
                }
                return false;
            }
            if (elapsed == 8) {
                final int raw = miner.getInventory().countItem(Items.RAW_IRON);
                final int ingots = miner.getInventory().countItem(Items.IRON_INGOT);
                helper.assertTrue(replace ? raw == 0 && ingots == 0
                    : raw == 1 && ingots == 0 || raw == 0 && (ingots == 2 || ingots == 3),
                    label + " the Goblinite pick yields one raw iron or a smelted batch only on a real break");
            }
            if (replace) {
                helper.assertTrue(level.getBlockState(target).is(Blocks.DEEPSLATE_IRON_ORE), "replacement intact");
            } else {
                helper.assertTrue(level.isEmptyBlock(target), "ore broken at tick eight");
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
