package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.goblin.AbstractGoblinMerchantEntity.WorkGesture;
import com.kadamitas.warlockery.entity.goblin.HobgoblinJourneyRules.CampPhase;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.util.GameTestWorldClock;
import com.kadamitas.warlockery.world.GoblinEnclaveData;
import com.kadamitas.warlockery.world.HobgoblinJourneyData;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class GoblinBuildingGameTests {
    private static final BlockPos CENTER = new BlockPos(15, 12, 15);

    private GoblinBuildingGameTests() {}

    public static void naturalFoundersShareOneKit(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final BlockPos first = helper.absolutePos(CENTER);
        // A test may land at a region boundary. Pick a neighbour on this side of it.
        final int size = GoblinEnclaveRules.REGION_SIZE;
        final BlockPos second = Math.floorMod(first.getX(), size) < size / 2 ? CENTER.east(3) : CENTER.west(3);
        final long key = GoblinEnclaveRules.enclaveKey(first.getX(), first.getZ(), CreatureKind.GOBLIN);
        final var data = GoblinEnclaveData.get(level);
        data.clearForGameTest(key);
        final var smith = founder(helper, CENTER, GoblinProfession.SMITH);
        final var partner = founder(helper, second, GoblinProfession.PROSPECTOR);
        checkSupplies(helper, smith, 0, 0);
        checkSupplies(helper, partner, 0, 0);
        helper.onEachTick(() -> {
            if (!data.record(key).provisioned()) {
                helper.assertTrue(helper.getTick() < 150, "natural pair did not provision its enclave");
                return;
            }
            helper.assertValueEqual(data.population(key), 2, "both founders joined the same region");
            checkSupplies(helper, smith, 18, 3);
            checkSupplies(helper, partner, 0, 0);
            helper.assertFalse(data.claimStarterKit(key), "one provision per enclave");
            data.clearForGameTest(key);
            helper.succeed();
        });
    }

    private static GoblinEntity founder(final GameTestHelper helper, final BlockPos feet, final GoblinProfession job) {
        // Isolate enrolment from roaming, tunnelling and building without disabling AI or faking its timers.
        helper.setBlock(feet.below(), Blocks.GLASS);
        for (final Direction direction : Direction.Plane.HORIZONTAL) {
            helper.setBlock(feet.relative(direction), Blocks.GLASS);
            helper.setBlock(feet.relative(direction).above(), Blocks.GLASS);
        }
        final var founder = helper.spawn(ModEntities.GOBLIN.get(), feet, EntitySpawnReason.NATURAL);
        helper.assertValueEqual(founder.blockPosition(), helper.absolutePos(feet), "founder starts in its stall");
        founder.setGoblinProfession(job);
        return founder;
    }

    public static void hutCommitsOnLastStrike(final GameTestHelper helper) {
        buildHut(helper, false);
    }

    public static void hutAbortsOnObstruction(final GameTestHelper helper) {
        buildHut(helper, true);
    }

    private static void buildHut(final GameTestHelper helper, final boolean obstruct) {
        GameTestWorldClock.startAtNight(helper);
        final ServerLevel level = helper.getLevel();
        final BlockPos site = helper.absolutePos(CENTER);
        final BlockPos feet = site.west(7);
        floor(level, site.west(3), 10);
        final var smith = helper.spawn(ModEntities.GOBLIN.get(), CENTER.west(7), EntitySpawnReason.EVENT);
        helper.assertValueEqual(smith.blockPosition(), feet, "smith starts on the approach to its hut");
        supply(smith);
        final long key = GoblinEnclaveRules.enclaveKey(feet.getX(), feet.getZ(), CreatureKind.GOBLIN);
        final var data = GoblinEnclaveData.get(level);
        data.clearForGameTest(key);
        helper.assertTrue(data.joinEnclave(key, smith.getUUID()), "smith joins the enclave");
        smith.setGoblinEnclaveState(smith.goblinEnclaveState().withAnchor(
            GoblinEnclaveState.Anchor.at(key, feet, GoblinEnclaveRuntime.dimensionOf(level))));

        // The smith surveys the site and walks up to it on its own decision cadence.
        helper.onEachTick(new Runnable() {
            private long start = -1;
            private GoblinEntity partner;

            @Override
            public void run() {
                if (start < 0 && smith.workGesture() == WorkGesture.EARTH) start = level.getGameTime();
                final long age = start < 0 ? -1 : level.getGameTime() - start;
                final var record = data.record(key);
                if (age < 0) {
                    helper.assertTrue(helper.getTick() < 160, "smith failed to approach the hut site");
                }
                if (age < 75) {
                    helper.assertTrue(record.huts().isEmpty() && record.ownedEdits() == 0, "no early hut reservation");
                    checkSupplies(helper, smith, 18, 3);
                    helper.assertTrue(airExcept(level, site, obstruct && age > 33 ? site : null),
                        "preview never edits the world");
                }
                if (age == 5) {
                    helper.assertValueEqual(previews(level, site), 5, "first strike stages the hut at " + site
                        + " builder=" + smith.position() + " gesture=" + smith.workGesture() + " age=" + smith.workAge(0)
                        + " target=" + smith.workTarget() + " intent=" + smith.goblinEnclaveState().action().intent()
                        + " plan=" + smith.goblinTransient().plan().hutSite() + " claims=" + record.claims());
                }
                if (obstruct && age == 33) {
                    level.setBlockAndUpdate(site, Blocks.EMERALD_BLOCK.defaultBlockState());
                }
                if (obstruct && age == 35) {
                    helper.assertTrue(level.getBlockState(site).is(Blocks.EMERALD_BLOCK), "player block survived");
                    helper.assertTrue(record.claims().isEmpty(), "obstruction releases the work claim");
                    finish();
                } else if (!obstruct && age == 75) {
                    helper.assertValueEqual(record.huts(), List.of(site.asLong()), "one completed hut");
                    helper.assertValueEqual(record.ownedEdits(), 32, "committed edit accounting");
                    checkSupplies(helper, smith, 0, 0);
                    final var cells = BlockPos.betweenClosedStream(site.offset(-1, 0, -2), site.offset(1, 2, 2))
                        .map(level::getBlockState).toList();
                    helper.assertValueEqual(cells.stream().filter(s -> s.is(Blocks.DIRT)).count(), 18L, "earth walls");
                    helper.assertValueEqual(cells.stream().filter(s -> s.is(Blocks.OAK_PLANKS)).count(), 12L, "roof");
                    helper.assertTrue(level.getBlockState(site).is(Blocks.BED.brown())
                        && level.getBlockState(site.north()).is(Blocks.BED.brown()), "complete bed");
                    helper.assertValueEqual(previews(level, site), 0, "all temporary displays retired on commit");
                    partner = feedPair(helper, smith, feet, key);
                } else if (partner != null && age > 75) {
                    // No artificial family intent or timer changes. The next survey has to discover the bed.
                    final var babies = level.getEntitiesOfClass(GoblinEntity.class, new AABB(site).inflate(12),
                        GoblinEntity::isBaby);
                    if (babies.isEmpty()) {
                        final boolean waiting = data.population(key) == 2 && smith.goblinEnclaveState().foodPoints() == 12
                            && partner.goblinEnclaveState().foodPoints() == 12;
                        helper.assertTrue(waiting, waiting ? "" : "expected two fed parents until birth, age=" + age
                            + " members=" + record.members() + " smith=" + smith.position() + " "
                            + smith.goblinEnclaveState().foodPoints() + " partner=" + partner.position() + " "
                            + partner.goblinEnclaveState().foodPoints());
                        helper.assertTrue(age < 300, "fed pair failed to discover the new bed and have a child");
                        return;
                    }
                    helper.assertValueEqual(babies.size(), 1, "one baby from the fed pair");
                    final var baby = babies.getFirst();
                    helper.assertTrue(baby.isAlive() && record.hasMember(baby.getUUID()), "living baby enrolled");
                    helper.assertValueEqual(baby.goblinEnclaveState().anchor().enclaveKey().orElseThrow(), key,
                        "baby inherits the parents' enclave");
                    helper.assertValueEqual(data.population(key), 3, "parents and one baby");
                    helper.assertValueEqual(smith.goblinEnclaveState().foodPoints(), 0, "smith spent twelve points");
                    helper.assertValueEqual(partner.goblinEnclaveState().foodPoints(), 0, "partner spent twelve points");
                    finish();
                }
            }

            private void finish() {
                helper.assertValueEqual(previews(level, site), 0, "no abandoned construction displays");
                data.clearForGameTest(key);
                helper.succeed();
            }
        });
    }

    private static GoblinEntity feedPair(final GameTestHelper helper, final GoblinEntity smith,
                                         final BlockPos home, final long key) {
        final var level = helper.getLevel();
        // Feed the pair together at the smith's home, away from the hut doorway and within reach.
        smith.snapTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5);
        final var partner = helper.spawn(ModEntities.GOBLIN.get(), CENTER.west(6), EntitySpawnReason.EVENT);
        partner.setAge(0);
        partner.setGoblinProfession(GoblinProfession.SHAMAN);
        final var data = GoblinEnclaveData.get(level);
        helper.assertTrue(data.joinEnclave(key, partner.getUUID()), "second adult joins the household");
        group(partner, key, level);
        helper.assertValueEqual(data.population(key), 2, "both adults enrolled");
        final var player = GoblinMiningGameTests.connectContractor(helper);
        player.snapTo(home.getX() + 1.0, home.getY(), home.getZ() + 1.5);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 6));
        for (final var parent : List.of(smith, partner)) {
            for (int loaf = 0; loaf < 3; loaf++) {
                player.interactOn(parent, InteractionHand.MAIN_HAND, Vec3.ZERO);
            }
            helper.assertValueEqual(parent.goblinEnclaveState().foodPoints(), 12, "three loaves feed one adult");
        }
        helper.assertTrue(player.getMainHandItem().isEmpty(), "six loaves consumed by the pair");
        return partner;
    }

    private static boolean airExcept(final ServerLevel level, final BlockPos site, final BlockPos exception) {
        return BlockPos.betweenClosedStream(site.offset(-1, 0, -2), site.offset(1, 2, 2))
            .allMatch(p -> p.equals(exception) || level.getBlockState(p).isAir());
    }

    private static int previews(final ServerLevel level, final BlockPos site) {
        // Block displays are points with zero-sized collision boxes. Match positions directly.
        int count = 0;
        for (final var entity : level.getAllEntities()) {
            if (entity instanceof Display.BlockDisplay && entity.isAlive() && entity.blockPosition().closerThan(site, 5)) {
                count++;
            }
        }
        return count;
    }

    public static void campBuildAndTeardown(final GameTestHelper helper) {
        GameTestWorldClock.startAtNight(helper);
        final ServerLevel level = helper.getLevel();
        final BlockPos site = helper.absolutePos(CENTER);
        floor(level, site, 6);
        final long key = HobgoblinJourneyRules.caravanKey(site.getX(), site.getZ());
        final long campKey = HobgoblinJourneyRules.campKey(key);
        final var data = HobgoblinJourneyData.get(level);
        data.clearForGameTest(key);
        final var first = helper.spawn(ModEntities.HOBGOBLIN.get(), CENTER, EntitySpawnReason.NATURAL);
        final var second = helper.spawn(ModEntities.HOBGOBLIN.get(), CENTER.south(2), EntitySpawnReason.NATURAL);
        final var adults = List.of(first, second);
        for (final var adult : adults) {
            adult.setAge(0);
            helper.assertTrue(data.joinCaravan(key, adult.getUUID()), "both adults join one caravan");
        }
        final var leader = data.electLeader(key, List.of(first.getUUID(), second.getUUID()));
        final var smith = leader.orElseThrow().equals(first.getUUID()) ? first : second;
        smith.setGoblinProfession(GoblinProfession.SMITH);
        for (final var adult : adults) {
            adult.setJourneyState(adult.journeyState().withCaravan(
                adult.journeyState().caravan().withKey(key).withLeader(leader)));
        }
        GoblinFamily.provisionCaravan(first, level);
        GoblinFamily.provisionCaravan(second, level);
        checkSupplies(helper, smith, 18, 3);
        checkSupplies(helper, smith == first ? second : first, 0, 0);
        helper.assertFalse(data.claimStarterKit(key), "a caravan cannot claim another starter kit");
        helper.assertTrue(HobgoblinCamp.propose(smith, level, key, site), "valid camp proposed");
        helper.assertTrue(data.campJournal(campKey).isEmpty(), "no blocks on proposal");
        helper.onEachTick(new Runnable() {
            private List<BlockPos> built = List.of();
            private int previous;

            @Override
            public void run() {
                final var record = data.camp(campKey);
                final int size = record.journal().size();
                if (built.isEmpty()) {
                    final boolean building = record.present() && helper.getTick() < 650;
                    helper.assertTrue(building, building ? "" : "camp stalled at " + site + " time=" + level.getGameTime()
                        + " clock=" + level.getOverworldClockTime() + " phase=" + record.phase() + " size=" + size
                        + " held=" + record.eventHeld() + " claimed=" + data.siteClaimed(site) + " claims=" + data.claimCount()
                        + " members=" + data.members(key) + " leader=" + leader
                        + " adults=" + adults.stream().map(adult -> adult.getUUID() + " " + adult.position()
                            + " " + adult.journeyState().mode() + " " + adult.journeyState().job()
                            + " work=" + adult.workGesture() + " target=" + adult.workTarget()).toList());
                    helper.assertTrue(size == previous || size == previous + 1, "camp grows one block at a time");
                    if (size > previous) {
                        final BlockPos added = record.journal().getLast().position();
                        helper.assertTrue(adults.stream().anyMatch(adult -> adult.workAge(0) == 5
                            && added.equals(adult.workTarget())), "only a work impact can add a camp block");
                    }
                    if (record.phase() == CampPhase.ACTIVE) {
                        built = record.journal().stream().map(HobgoblinJourneyData.CampEdit::position).distinct().toList();
                        helper.assertValueEqual(built.size(), 30, "all camp placements owned exactly once");
                        checkSupplies(helper, smith, 0, 0);
                        helper.assertValueEqual(built.stream().filter(p -> level.getBlockState(p).is(Blocks.COARSE_DIRT)).count(),
                            18L, "compacted camp earth");
                        helper.assertValueEqual(built.stream().filter(p -> level.getBlockState(p).is(Blocks.OAK_PLANKS)).count(),
                            12L, "camp timber");
                        level.setBlockAndUpdate(built.getFirst(), Blocks.EMERALD_BLOCK.defaultBlockState());
                        level.setBlockAndUpdate(site.west(2), Blocks.GRASS_BLOCK.defaultBlockState());
                        data.setCampPhase(campKey, CampPhase.TEARDOWN);
                    }
                } else {
                    helper.assertTrue(size <= previous, "teardown only releases camp edits");
                    if (!record.present()) {
                        helper.assertTrue(!data.caravanHasCamp(key), "teardown releases the camp");
                        helper.assertTrue(level.getBlockState(built.getFirst()).is(Blocks.EMERALD_BLOCK),
                            "teardown preserves a player's replacement");
                        helper.assertTrue(level.getBlockState(site.west(2)).is(Blocks.GRASS_BLOCK),
                            "teardown preserves a player's grass block in place of a bench");
                        helper.assertTrue(built.stream().skip(1).filter(pos -> !pos.equals(site.west(2)))
                            .allMatch(level::isEmptyBlock), "other camp blocks removed");
                        helper.assertValueEqual(adults.stream().mapToInt(a -> a.getInventory().countItem(Items.DIRT)).sum(),
                            16, "neither replacement refunds the overwritten dirt");
                        helper.assertValueEqual(adults.stream().mapToInt(a -> a.getInventory().countItem(Items.OAK_PLANKS)).sum(),
                            12, "recovered boards returned only once");
                        data.clearForGameTest(key);
                        helper.succeed();
                    }
                }
                previous = size;
            }
        });
    }

    public static void familyCooperation(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        floor(level, helper.absolutePos(CENTER), 10);
        final var goblin = helper.spawn(ModEntities.GOBLIN.get(), CENTER.west(5), EntitySpawnReason.EVENT);
        final var smith = helper.spawn(ModEntities.GOBLIN.get(), CENTER.west(4), EntitySpawnReason.EVENT);
        family(helper, goblin, smith);

        final var player = helper.makeMockServerPlayer(GameType.SURVIVAL);
        final var bread = new ItemStack(Items.BREAD, 4);
        for (int i = 1; i <= 3; i++) {
            helper.assertTrue(GoblinFamily.offerBread(goblin, player, bread), "one household ration accepted");
            helper.assertValueEqual(goblin.goblinEnclaveState().foodPoints(), 4 * i, "four food points per loaf");
        }
        helper.assertFalse(GoblinFamily.offerBread(goblin, player, bread), "a full household refuses another loaf");
        helper.assertValueEqual(bread.getCount(), 1, "surplus bread stays with the player");

        family(helper, helper.spawn(ModEntities.HOBGOBLIN.get(), CENTER.west(5).south(4), EntitySpawnReason.EVENT),
            helper.spawn(ModEntities.HOBGOBLIN.get(), CENTER.west(4).south(4), EntitySpawnReason.EVENT));
        helper.succeed();
    }

    private static void family(final GameTestHelper helper, final AbstractGoblinMerchantEntity donor,
                               final AbstractGoblinMerchantEntity builder) {
        final ServerLevel level = helper.getLevel();
        final String label = donor.getType().toString();
        donor.setAge(0);
        builder.setAge(0);
        donor.setGoblinProfession(GoblinProfession.PROSPECTOR);
        builder.setGoblinProfession(GoblinProfession.SMITH);
        donor.getInventory().addItem(new ItemStack(Items.OAK_LOG, 3));
        builder.getInventory().addItem(new ItemStack(Items.DIRT, 18));
        donor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        builder.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SHOVEL));
        group(donor, 101L, level);
        group(builder, 102L, level);
        helper.assertFalse(GoblinFamily.shareMaterials(donor, level), label + " no gifts across groups");
        checkSupplies(helper, donor, 0, 3);
        checkSupplies(helper, builder, 18, 0);
        group(builder, 101L, level);
        helper.assertTrue(GoblinFamily.shareMaterials(donor, level), label + " completes a nearby smith's kit");
        helper.assertValueEqual(donor.workGesture(), WorkGesture.PASS, label + " passes the logs");
        helper.assertValueEqual(builder.workGesture(), WorkGesture.GREET, label + " acknowledges the gift");
        helper.assertTrue(builder.blockPosition().equals(donor.workTarget())
            && donor.blockPosition().equals(builder.workTarget()), label + " partners face one another");
        checkSupplies(helper, donor, 0, 0);
        checkSupplies(helper, builder, 18, 3);
        helper.assertTrue(donor.getMainHandItem().is(Items.IRON_AXE) && builder.getMainHandItem().is(Items.IRON_SHOVEL),
            label + " equipment is not shared");
        helper.assertFalse(GoblinFamily.shareMaterials(builder, level), label + " a complete kit stays together");

        final BlockPos away = donor.blockPosition().east(9);
        final var child = (AbstractGoblinMerchantEntity) donor.getBreedOffspring(level, builder);
        helper.assertTrue(child != null, label + " offspring created");
        child.setBaby(true);
        child.snapTo(away.getX() + 0.5, away.getY(), away.getZ() + 0.5);
        helper.assertTrue(level.addFreshEntity(child), label + " child joins level");
        helper.assertTrue(GoblinFamily.followGuardian(child, level), label + " separated child follows a parent");
        final var outsider = (AbstractGoblinMerchantEntity) donor.getBreedOffspring(level, builder);
        helper.assertTrue(outsider != null, label + " second child created");
        outsider.setBaby(true);
        group(outsider, 102L, level);
        outsider.snapTo(away.getX() + 0.5, away.getY(), away.getZ() - 0.5);
        helper.assertTrue(level.addFreshEntity(outsider), label + " other child joins level");
        helper.assertFalse(GoblinFamily.followGuardian(outsider, level), label + " no following outside the group");
    }

    private static void group(final AbstractGoblinMerchantEntity actor, final long key, final ServerLevel level) {
        if (actor instanceof GoblinEntity goblin) {
            goblin.setGoblinEnclaveState(goblin.goblinEnclaveState().withAnchor(
                GoblinEnclaveState.Anchor.at(key, actor.blockPosition(), GoblinEnclaveRuntime.dimensionOf(level))));
        } else {
            final var traveler = (HobgoblinEntity) actor;
            traveler.setJourneyState(traveler.journeyState().withCaravan(traveler.journeyState().caravan().withKey(key)));
        }
    }

    private static void floor(final ServerLevel level, final BlockPos center, final int radius) {
        for (final BlockPos ground : BlockPos.betweenClosed(center.offset(-radius, -1, -radius),
            center.offset(radius, -1, radius))) {
            level.setBlockAndUpdate(ground, Blocks.STONE_BRICKS.defaultBlockState());
        }
    }

    private static void supply(final AbstractGoblinMerchantEntity smith) {
        smith.setAge(0);
        smith.setGoblinProfession(GoblinProfession.SMITH);
        smith.getInventory().addItem(new ItemStack(Items.DIRT, 18));
        smith.getInventory().addItem(new ItemStack(Items.OAK_LOG, 3));
    }

    private static void checkSupplies(final GameTestHelper helper, final AbstractGoblinMerchantEntity builder,
                                      final int dirt, final int logs) {
        helper.assertValueEqual(builder.getInventory().countItem(Items.DIRT), dirt, "remaining dirt");
        helper.assertValueEqual(builder.getInventory().countItem(Items.OAK_LOG), logs, "remaining oak logs");
    }
}
