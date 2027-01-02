package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

public final class SpiritLocatorGameTests {
    private SpiritLocatorGameTests() {}

    public static void summonsTemporaryGuide(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var relative = new BlockPos(4, 2, 4);
        final var center = helper.absolutePos(relative);
        final var destination = center.east(20);
        final var chalk = ModBlocks.ALL.get("circleglyphritual").get();
        helper.setBlock(relative.below(), Blocks.STONE);
        for (final var offset : VeilWaystoneRules.bindingRing()) {
            helper.setBlock(relative.offset(offset).below(), Blocks.STONE);
            helper.setBlock(relative.offset(offset), chalk);
        }

        // Supply a known destination so the test never searches for real structures.
        final var charged = VeilWaystoneGameTests.drop(helper, relative,
            new ItemStack(ModItems.ALL.get("ingredient_attuned_stone_charged").get()));
        helper.assertTrue(SpiritLocatorRuntime.summonGuide(level, charged, center, destination).isEmpty()
            && SpiritLocatorRuntime.isHollowRitualRing(level, center) && AttunedStoneItem.storedPower(charged.getItem()) == 2_000,
            "a charged reading preserves the 2,000 power, stone and chalk");
        charged.discard();

        final var offering = VeilWaystoneGameTests.drop(helper, relative,
            new ItemStack(ModItems.ALL.get("ingredient_attuned_stone").get(), 3));
        helper.setBlock(relative.north(), Blocks.AIR);
        helper.assertTrue(SpiritLocatorRuntime.summonGuide(level, offering, center, destination).isEmpty()
            && offering.isAlive(), "a broken ring leaves the stone untouched");
        helper.setBlock(relative.north(), chalk);
        final var guide = SpiritLocatorRuntime.summonGuide(level, offering, center, destination).orElseThrow();
        helper.assertTrue(offering.isAlive() && offering.getItem().getCount() == 2 && VeilWaystoneRules.bindingRing().stream()
            .allMatch(offset -> level.isEmptyBlock(center.offset(offset))), "a guide costs one plain stone and eight marks");
        offering.discard();
        helper.assertTrue(SpiritLocatorRuntime.temporaryGuide(guide) && SpiritLocatorRuntime.tickGuide(level, guide, false)
            && guide.isAlive(), "the spirit begins guiding rather than wandering");
        final var data = WarlockeryEntityData.get(guide);
        helper.assertValueEqual(data.getLongOr("WarlockeryGuideUntil", 0L), level.getGameTime() + 200,
            "a listening ring summons its guide for ten seconds");
        data.putLong("WarlockeryGuideUntil", level.getGameTime());
        SpiritLocatorRuntime.tickGuide(level, guide, false);
        helper.assertTrue(guide.isRemoved(), "a temporary guide vanishes at expiry");

        for (final var offset : VeilWaystoneRules.bindingRing()) helper.setBlock(relative.offset(offset), chalk);
        final var vessel = VeilWaystoneGameTests.drop(helper, relative,
            new ItemStack(ModItems.ALL.get("ingredient_subdued_spirit").get()));
        final var second = SpiritLocatorRuntime.summonGuide(level, vessel, center, destination).orElseThrow();
        helper.assertTrue(vessel.isAlive() && !SpiritLocatorRuntime.isHollowRitualRing(level, center),
            "a Subdued Spirit also calls a guide but the vessel can be reused");
        second.discard();

        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var village = new ItemStack(ModItems.ALL.get("ingredient_subdued_spirit_village").get());
        VillageSpiritItem.writeVillage(village, level, center.east(7));
        final var expected = village.copy();
        final var direct = (Mob) ModEntities.ALL.get("spirit").get().spawn(level, center.above(), EntitySpawnReason.EVENT);
        SpiritLocatorRuntime.releaseVillageGuide(level, direct, Optional.of(destination), village, player);
        helper.assertTrue(village.isEmpty(), "the guide carries the paid village vessel while travelling");
        final var guideData = WarlockeryEntityData.get(direct);
        helper.assertValueEqual(guideData.getLongOr("WarlockeryGuideUntil", 0L), level.getGameTime() + 3_600,
            "a direct village guide retains the longer journey");
        guideData.putLong("WarlockeryGuideUntil", level.getGameTime());
        SpiritLocatorRuntime.tickGuide(level, direct, false);
        SpiritLocatorRuntime.returnVillageVessel(level, direct);
        final var returned = level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(center).inflate(4),
            item -> ItemStack.isSameItemSameComponents(item.getItem(), expected));
        helper.assertTrue(direct.isRemoved() && returned.size() == 1 && returned.getFirst().getItem().getCount() == 1,
            "the village guide returns the original bell binding exactly once");
        returned.getFirst().discard();

        player.setGameMode(GameType.CREATIVE);
        final var free = (Mob) ModEntities.ALL.get("spirit").get().spawn(level, center.above(), EntitySpawnReason.EVENT);
        SpiritLocatorRuntime.releaseVillageGuide(level, free, Optional.empty(), expected, player);
        SpiritLocatorRuntime.returnVillageVessel(level, free);
        helper.assertTrue(expected.getCount() == 1 && level.getEntitiesOfClass(ItemEntity.class,
            new net.minecraft.world.phys.AABB(center).inflate(4), item -> item.getItem().is(expected.getItem())).isEmpty(),
            "creative release cannot duplicate a village vessel");
        free.discard();
        helper.succeed();
    }
}
