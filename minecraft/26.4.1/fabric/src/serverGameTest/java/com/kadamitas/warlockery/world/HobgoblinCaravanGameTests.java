package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.entity.goblin.HobgoblinCaravanEncounter;
import com.kadamitas.warlockery.entity.goblin.HobgoblinEntity;
import com.kadamitas.warlockery.entity.goblin.HobgoblinJourneyRules;
import com.kadamitas.warlockery.entity.goblin.HobgoblinJourneyRules.CampPhase;
import com.kadamitas.warlockery.util.GameTestCleanup;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.util.GameTestWorldClock;
import com.kadamitas.warlockery.world.VillageAssaultRules.SettlementKind;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

public final class HobgoblinCaravanGameTests {
    private HobgoblinCaravanGameTests() {}

    public static void wildernessCaravanPacksAtDawn(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos origin = helper.absolutePos(new BlockPos(15, 27, 15));
        final AABB area = new AABB(origin).inflate(14, 4, 14);
        final long region = LegacySiteIndex.regionKey(origin.getX(), origin.getZ());
        final long key = HobgoblinJourneyRules.caravanKey(origin.getX(), origin.getZ());
        final long camp = HobgoblinJourneyRules.campKey(key);
        final var data = HobgoblinJourneyData.get(level);
        final var sites = LegacySiteIndex.get(level);
        data.clearForGameTest(key);
        GameTestWorldClock.startAtNight(helper);
        for (final BlockPos pos : BlockPos.betweenClosed(origin.offset(-14, -1, -14), origin.offset(14, -1, 14))) {
            level.setBlockAndUpdate(pos, Blocks.GRASS_BLOCK.defaultBlockState());
        }

        level.setBlockAndUpdate(origin, Blocks.EMERALD_BLOCK.defaultBlockState());
        helper.assertFalse(HobgoblinCaravanEncounter.start(level, origin), "blocked arrival must be refused");
        helper.assertTrue(level.getBlockState(origin).is(Blocks.EMERALD_BLOCK)
            && level.getEntitiesOfClass(HobgoblinEntity.class, area).isEmpty() && data.population(key) == 0,
            "rejected encounter preserves the player block and spawns nobody");
        level.setBlockAndUpdate(origin, Blocks.AIR.defaultBlockState());

        // A nearby goblin must still veto an otherwise clear campsite.
        final var neighbor = helper.spawn(ModEntities.GOBLIN.get(), helper.relativePos(origin.east(10)), EntitySpawnReason.EVENT);
        try {
            helper.assertTrue(neighbor.isAlive(), "the nearby goblin is present");
            helper.assertFalse(HobgoblinCaravanEncounter.start(level, origin), "nearby goblin prevents arrival");
            helper.assertValueEqual(data.population(key), 0, "refusal leaves no partial caravan");
        } finally {
            neighbor.discard();
        }

        helper.assertTrue(HobgoblinCaravanEncounter.start(level, origin), "travelers arrive on open grass");
        final var crew = level.getEntitiesOfClass(HobgoblinEntity.class, area);
        GameTestCleanup.add(helper, passed -> {
            crew.forEach(HobgoblinEntity::discard);
            data.clearForGameTest(key);
        });
        helper.assertTrue(crew.size() >= 2 && crew.size() <= 4, "two to four travelers arrive");
        helper.assertTrue(crew.stream().allMatch(member -> !member.isBaby() && !member.isNoAi()
            && member.journeyState().caravan().key().orElseThrow() == key
            && data.caravan(key).hasMember(member.getUUID())), "one living caravan with normal AI");
        helper.assertValueEqual(crew.stream().mapToInt(member -> member.getInventory().countItem(Items.DIRT)).sum(),
            18, "one shared supply of earth");
        helper.assertValueEqual(crew.stream().mapToInt(member -> member.getInventory().countItem(Items.OAK_LOG)).sum(),
            3, "one shared supply of timber");
        helper.assertFalse(HobgoblinCaravanEncounter.start(level, origin), "an existing caravan blocks a second arrival");
        helper.assertValueEqual(data.population(key), crew.size(), "no extra residents");
        helper.assertTrue(BlockPos.betweenClosedStream(origin.offset(-2, 0, -2), origin.offset(2, 3, 2))
            .allMatch(level::isEmptyBlock), "arrival itself places no blocks");

        // Let the regular night survey select a campsite. Dawn triggers packing.
        helper.onEachTick(new Runnable() {
            private List<BlockPos> shelter = List.of();
            private BlockPos anchor;

            @Override
            public void run() {
                final var record = data.camp(camp);
                helper.assertFalse(sites.containsCamp(region), "no permanent region claim");
                if (shelter.isEmpty() && record.phase() == CampPhase.ACTIVE) {
                    anchor = record.anchor().orElseThrow();
                    shelter = record.journal().stream().map(HobgoblinJourneyData.CampEdit::position).toList();
                    helper.assertValueEqual(shelter.size(), 30, "the group built a traveling shelter");
                    helper.assertTrue(shelter.stream().allMatch(pos -> !level.isEmptyBlock(pos)),
                        "the shelter exists in the world");
                    // The bench touches a grass field and must keep its identity through random ticks.
                    final BlockPos bench = anchor.west(2);
                    helper.assertTrue(shelter.contains(bench) && level.isEmptyBlock(bench.above())
                        && level.getBlockState(bench).is(Blocks.COARSE_DIRT), "exposed bench uses compacted earth");
                    checkWilderness(helper, origin, area);
                    level.clockManager().setTotalTicks(level.dimensionType().defaultClock().orElseThrow(), 23_000L);
                } else if (!shelter.isEmpty() && !record.present() && !data.siteClaimed(anchor)
                    && crew.stream().noneMatch(member -> member.journeyState().camp().present())) {
                    // The traveler closing the camp can run after the one holding the final work claim.
                    helper.assertFalse(data.caravanHasCamp(key), "worksite released");
                    final var remaining = shelter.stream().filter(pos -> !level.isEmptyBlock(pos))
                        .map(pos -> pos + " " + level.getBlockState(pos)).toList();
                    helper.assertTrue(remaining.isEmpty(), "the caravan took down every block, remaining " + remaining);
                    helper.assertValueEqual(crew.stream().mapToInt(t -> t.getInventory().countItem(Items.DIRT)).sum(),
                        18, "compacted earth packs back into dirt");
                    helper.assertValueEqual(crew.stream().mapToInt(t -> t.getInventory().countItem(Items.OAK_PLANKS)).sum(),
                        12, "only the twelve roof boards return as planks");
                    helper.assertTrue(crew.stream().allMatch(HobgoblinEntity::isAlive), "travelers leave the shelter alive");
                    checkWilderness(helper, origin, area);
                    helper.succeed();
                } else if (helper.getTick() >= 1_100) {
                    helper.fail("travelers stalled in " + record.phase() + " with " + record.journal().size()
                        + " camp blocks, crew " + crew.stream().map(t -> t.position() + " " + t.journeyState().mode()).toList());
                }
            }
        });
    }

    private static void checkWilderness(final GameTestHelper helper, final BlockPos origin, final AABB area) {
        final var level = helper.getLevel();
        helper.assertTrue(SettlementFortificationRuntime.findRegisteredCenter(
            level, origin, SettlementKind.HOBGOBLIN, 14.0D).isEmpty(), "no registered stronghold");
        helper.assertTrue(level.getEntitiesOfClass(Mob.class, area, VillageGuardRuntime::isSettlementGuard).isEmpty(),
            "a caravan has no permanent guards");
        helper.assertTrue(BlockPos.betweenClosedStream(origin.offset(-2, -1, -2), origin.offset(2, -1, 2))
            .noneMatch(pos -> level.getBlockState(pos).is(Blocks.COBBLESTONE)), "no stone foundation");
    }
}
