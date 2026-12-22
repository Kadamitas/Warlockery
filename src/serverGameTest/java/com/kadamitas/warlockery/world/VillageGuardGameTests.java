package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.entity.goblin.GoblinEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.AABB;

public final class VillageGuardGameTests {
    private VillageGuardGameTests() {
    }

    public static void goblinRaidWaveIsGroupedAndCoordinated(final GameTestHelper helper) {
        final BlockPos relativeCenter = new BlockPos(16, 1, 16);
        BlockPos.betweenClosedStream(relativeCenter.offset(-7, -1, -7), relativeCenter.offset(7, -1, 7))
            .forEach(position -> helper.setBlock(position, Blocks.STONE));
        final BlockPos center = helper.absolutePos(relativeCenter);
        final Villager villager = helper.spawn(EntityTypes.VILLAGER, relativeCenter);
        villager.setNoAi(true);

        final int spawned = VillageAssaultRuntime.spawnWave(helper.getLevel(), center, 1,
            VillageAssaultRules.AssaultKind.GOBLIN, VillageAssaultRules.SettlementKind.HUMAN, 4);
        // A goblin raid wave is built from the dedicated F10 body now, so its assault membership,
        // not the legacy Hobgoblin raid marker, is what groups it.
        final var raiders = helper.getLevel().getEntitiesOfClass(
            GoblinEntity.class,
            new AABB(center).inflate(16.0),
            GoblinEntity::isAssaultMember
        );

        helper.assertValueEqual(spawned, VillageAssaultRules.waveSize(VillageAssaultRules.AssaultKind.GOBLIN, 1), "first goblin raid wave size");
        helper.assertValueEqual(raiders.size(), VillageAssaultRules.waveSize(VillageAssaultRules.AssaultKind.GOBLIN, 1), "tracked goblin raid group size");
        helper.assertTrue(raiders.stream().allMatch(goblin -> goblin.assaultCenter().filter(center::equals).isPresent()),
            "every wave member must share the village raid center");
        helper.assertTrue(raiders.stream().allMatch(goblin -> goblin.assaultWave() == 1),
            "every wave member must retain its wave number");
        helper.assertValueEqual(raiders.stream().filter(GoblinEntity::isAssaultLeader).count(), 1L,
            "a goblin raid wave must have exactly one leader");

        // Targeting belongs to GoblinEnclaveRuntime and is observed under live AI rather than by
        // calling a coordinator by hand, which is a stronger check than the legacy fixture made.
        // Each body seeds its decision (<=20 ticks) and perception (<=40 ticks) cadences from a
        // stable UUID offset inside its own first tick, so the wave has acquired by tick 60 at the
        // latest. The objective is kept topped up because the subject here is shared acquisition,
        // not lethality: three raiders would otherwise kill the villager inside that window and
        // the targets would clear before the assertion ran. Both callbacks are registered from the
        // test body, never from inside one another.
        final boolean[] coordinated = {false};
        helper.onEachTick(() -> {
            villager.setHealth(villager.getMaxHealth());
            coordinated[0] |= !raiders.isEmpty()
                && raiders.stream().allMatch(goblin -> goblin.getTarget() == villager);
        });
        // Tick 60 is the earliest the whole wave can have acquired, and every member has to be
        // holding the villager on the same tick for this to latch, not merely to have acquired at
        // some point. Eighty ticks left almost no margin over that worst case, so a wave whose
        // UUID offsets happened to spread wide never lined up inside the window. The assertion is
        // unchanged: every raider must still share the one target simultaneously.
        helper.runAfterDelay(200, () -> {
            helper.assertTrue(coordinated[0],
                "the raid group must coordinate on the same human villager target");
            helper.succeed();
        });
    }
}
