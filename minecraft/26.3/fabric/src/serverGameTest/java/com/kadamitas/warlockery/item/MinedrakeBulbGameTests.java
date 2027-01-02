package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.plant.DreamrootEntity;
import com.kadamitas.warlockery.entity.plant.LivingRootsRules;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class MinedrakeBulbGameTests {
    private MinedrakeBulbGameTests() {}

    public static void tossAndExpiry(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var bulb = ModItems.ALL.get("seedsdreamroot").get();
        final var thrownPos = helper.absolutePos(new BlockPos(4, 4, 7));
        final var loosePos = helper.absolutePos(new BlockPos(10, 4, 7));
        player.setPos(Vec3.atBottomCenterOf(thrownPos.west(2)));
        final ItemEntity tossed = player.drop(new ItemStack(bulb, 2), true, Prediction.SERVER_ONLY);
        helper.assertTrue(tossed != null, "a player can toss a stack of bulbs");
        tossed.setPos(Vec3.atCenterOf(thrownPos));
        tossed.setNoGravity(true);
        tossed.setDeltaMovement(Vec3.ZERO);
        final var loose = new ItemEntity(level, loosePos.getX() + 0.5, loosePos.getY(), loosePos.getZ() + 0.5,
            new ItemStack(bulb));
        loose.setNoGravity(true);
        loose.setDeltaMovement(Vec3.ZERO);
        helper.assertTrue(level.addFreshEntity(loose), "place an ordinary ownerless harvest drop");

        for (int tick = 0; tick < 59; tick++) {
            tossed.tick();
            loose.tick();
        }
        helper.assertTrue(tossed.isAlive() && tossed.getItem().getCount() == 2 && loose.isAlive(),
            "both stacks are recoverable before the three-second mark");
        tossed.tick();
        loose.tick();
        final var helpers = level.getEntitiesOfClass(DreamrootEntity.class, new AABB(thrownPos).inflate(1));
        helper.assertTrue(tossed.isRemoved() && helpers.size() == 2 && helpers.stream().allMatch(root ->
            root.isPersistenceRequired() && CreatureBehaviorState.owner(root).filter(player.getUUID()::equals).isPresent()),
            "two thrown bulbs wake as two persistent helpers for the thrower on tick sixty");
        helper.assertTrue(loose.isAlive() && loose.getAge() == 60 && loose.getItem().getCount() == 1,
            "a harvest or dispenser drop does not use the player toss timer");

        // Vanilla can advance an item to its final tick without a five-minute test.
        loose.makeFakeItem();
        loose.setNoPickUpDelay();
        final var quota = LivingRootsRules.quota(level);
        for (int i = 0; i < 64; i++) quota.bulb();
        loose.tick();
        helper.assertTrue(loose.isAlive() && loose.getItem().getCount() == 1,
            "the last tick cannot despawn a bulb waiting for the server quota");
        helper.runAfterDelay(1, () -> {
            if (loose.isAlive()) loose.tick();
            final var wild = level.getEntitiesOfClass(DreamrootEntity.class, new AABB(loosePos).inflate(1));
            helper.assertTrue(loose.isRemoved() && wild.size() == 1 && CreatureBehaviorState.owner(wild.getFirst()).isEmpty(),
                "natural expiry creates exactly one wild Dreamroot once quota is available");
            helper.succeed();
        });
    }
}
