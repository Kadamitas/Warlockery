package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.goblin.GoblinEnclaveRules;
import com.kadamitas.warlockery.entity.goblin.GoblinEntity;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.world.VillageAssaultData.AssaultState;
import com.kadamitas.warlockery.world.VillageAssaultRules.AssaultKind;
import com.kadamitas.warlockery.world.VillageAssaultRules.SettlementKind;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

public final class GoblinVillageCaptureGameTests {
    // Keep neighboring ground-level fixtures outside the raid's vertical resident search.
    private static final BlockPos PLAZA = new BlockPos(15, 28, 15);

    private GoblinVillageCaptureGameTests() {}

    public static void goblinRaidClaimsVacatedHomes(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final BlockPos center = helper.absolutePos(PLAZA);
        final long key = GoblinEnclaveRules.enclaveKey(center.getX(), center.getZ(), CreatureKind.GOBLIN);
        final GoblinEnclaveData homes = GoblinEnclaveData.get(level);
        final VillageAssaultData raids = VillageAssaultData.get(level);
        final long now = level.getGameTime();
        BlockPos.betweenClosedStream(PLAZA.offset(-5, -1, -5), PLAZA.offset(5, -1, 5))
            .forEach(pos -> helper.setBlock(pos, Blocks.STONE_BRICKS));
        helper.setBlock(PLAZA.south(3), Blocks.BARREL);
        homes.clearForGameTest(key);
        helper.assertTrue(raids.active().isEmpty(), "the capture fixture needs a free assault slot");
        try {
            final GoblinEntity outsider = helper.spawn(ModEntities.GOBLIN.get(), PLAZA.south(), EntitySpawnReason.EVENT);
            final GoblinEntity late = raider(helper, center, true);
            raids.update(new AssaultState(center, AssaultKind.GOBLIN, SettlementKind.HUMAN, 1,
                now, now, true, List.of()).addRaiders(Set.of(late.getStringUUID())));
            kill(helper, late, helper.spawn(EntityTypes.VILLAGER, PLAZA));
            helper.assertFalse(late.goblinEnclaveState().anchor().present(), "an expired wave cannot take a home");
            raids.finish(now, 0L, 1.0D);
            late.discard();

            final BlockState bed = Blocks.BED.brown().defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
            // A bed in the caves beneath a village cannot serve as a captured house.
            final BlockPos cave = PLAZA.below(16);
            helper.setBlock(cave.below(), Blocks.STONE);
            helper.setBlock(cave.north().below(), Blocks.STONE);
            helper.setBlock(cave, bed.setValue(BedBlock.PART, BedPart.FOOT));
            helper.setBlock(cave.north(), bed.setValue(BedBlock.PART, BedPart.HEAD));
            capture(helper, center, key, outsider, center.east());
            helper.setBlock(PLAZA.north(2), bed.setValue(BedBlock.PART, BedPart.FOOT));
            helper.setBlock(PLAZA.north(3), bed.setValue(BedBlock.PART, BedPart.HEAD));
            capture(helper, center, key, outsider, center.north(3));
        } finally {
            if (raids.active().isPresent()) raids.finish(now, 0L, 1.0D);
            homes.clearForGameTest(key);
        }
        helper.succeed();
    }

    private static void capture(final GameTestHelper helper, final BlockPos center, final long key,
                                final GoblinEntity outsider, final BlockPos home) {
        final ServerLevel level = helper.getLevel();
        final VillageAssaultData raids = VillageAssaultData.get(level);
        final GoblinEnclaveData homes = GoblinEnclaveData.get(level);
        final long now = level.getGameTime();
        helper.assertTrue(raids.begin(center, AssaultKind.GOBLIN, SettlementKind.HUMAN, now), "human raid starts");
        final GoblinEntity leader = raider(helper, center, true);
        final GoblinEntity member = raider(helper, center, false);
        raids.update(raids.active().orElseThrow().waveSpawned(1)
            .addRaiders(Set.of(leader.getStringUUID(), member.getStringUUID())));
        final List<BlockState> before = buildings(level, center);

        // All three attacks happen before any AI tick can form an ordinary enclave or change the roster.
        kill(helper, outsider, helper.spawn(EntityTypes.VILLAGER, PLAZA));
        helper.assertTrue(raids.active().isPresent() && homes.population(key) == 0,
            "an unrelated Goblin killing a villager cannot win the raid");
        final Villager first = helper.spawn(EntityTypes.VILLAGER, PLAZA.west());
        final Villager last = helper.spawn(EntityTypes.VILLAGER, PLAZA.east());
        kill(helper, leader, first);
        helper.assertTrue(raids.active().isPresent() && homes.population(key) == 0,
            "the surviving villager prevents a takeover");
        kill(helper, member, last);
        helper.assertTrue(raids.active().isEmpty() && raids.nextAttempt() > now,
            "the final villager's death ends the assault and schedules the next attempt");
        helper.assertValueEqual(homes.population(key), 2, "only the two surviving raiders settle");
        helper.assertFalse(outsider.goblinEnclaveState().anchor().present(), "bystander has no claim");
        helper.assertTrue(before.equals(buildings(level, center)), "taking a home preserves the existing buildings");
        for (final GoblinEntity survivor : List.of(leader, member)) {
            final var anchor = survivor.goblinEnclaveState().anchor();
            helper.assertTrue(anchor.capturedVillage() && anchor.enclaveKey().orElseThrow() == key
                && homes.record(key).hasMember(survivor.getUUID()), "survivor joins the village enclave");
            helper.assertValueEqual(anchor.position().orElseThrow(), home, "existing bed or last resident's position");
            helper.assertFalse(survivor.isAssaultMember() || VillageAssaultRuntime.isAssaultRaider(survivor),
                "settled Goblin leaves the raid");
            final var save = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            survivor.saveWithoutId(save);
            final var loaded = ModEntities.GOBLIN.get().create(level, EntitySpawnReason.LOAD);
            helper.assertTrue(loaded != null, "captured village resident can reload");
            loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), save.buildResult()));
            helper.assertValueEqual(loaded.goblinEnclaveState().anchor(), anchor, "home and capture survive reload");
            helper.assertFalse(loaded.isAssaultMember(), "reload cannot restart the raid");
            survivor.discard();
        }
        helper.assertValueEqual(homes.population(key), 0, "departure releases the occupied seats");
    }

    private static GoblinEntity raider(final GameTestHelper helper, final BlockPos center, final boolean leader) {
        final var goblin = helper.spawn(ModEntities.GOBLIN.get(), leader ? PLAZA.west(2) : PLAZA.east(2),
            EntitySpawnReason.PATROL);
        VillageAssaultRuntime.markRaider(goblin, center, 1, AssaultKind.GOBLIN, SettlementKind.HUMAN, false, leader);
        return goblin;
    }

    private static void kill(final GameTestHelper helper, final GoblinEntity attacker, final Villager victim) {
        final ServerLevel level = helper.getLevel();
        helper.assertTrue(victim.hurtServer(level, level.damageSources().mobAttack(attacker), 100.0F)
            && !victim.isAlive(), "a real Goblin attack kills the villager");
    }

    private static List<BlockState> buildings(final ServerLevel level, final BlockPos center) {
        return BlockPos.betweenClosedStream(center.offset(-5, -1, -5), center.offset(5, 2, 5))
            .map(level::getBlockState).toList();
    }
}
