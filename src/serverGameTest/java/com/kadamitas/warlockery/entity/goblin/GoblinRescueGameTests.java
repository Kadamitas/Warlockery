package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.util.GameTestCleanup;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class GoblinRescueGameTests {
    private GoblinRescueGameTests() {}

    public static void freeTheirKin(final GameTestHelper helper) {
        // Two separate lanes, each with a solid gate between the rescuer and captive.
        for (int x = 0; x < 15; x++) {
            for (int z = 0; z < 15; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.GLASS);
                if (x % 7 == 0 || z == 0 || z == 6 || z == 14) {
                    for (int y = 2; y <= 4; y++) helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                }
            }
        }

        final var owner = GameTestMockPlayers.connect(helper, GameType.CREATIVE);
        final var goblin = helper.spawn(ModEntities.GOBLIN.get(), new BlockPos(3, 2, 3));
        final var traveler = helper.spawn(ModEntities.HOBGOBLIN.get(), new BlockPos(11, 2, 3));
        goblin.setAge(0);
        traveler.setAge(0);
        final var left = helper.spawn(ModEntities.HOBGOBLIN.get(), new BlockPos(3, 2, 9));
        final var right = helper.spawn(ModEntities.GOBLIN.get(), new BlockPos(11, 2, 9));
        bind(helper, owner, left, 3);
        bind(helper, owner, right, 11);

        helper.runAfterDelay(110, () -> {
            helper.assertTrue(left.colony().assigned() && right.colony().assigned(),
                "neither rescuer can open a collar through a wall");
            for (int x = 1; x <= 13; x++) {
                if (x == 7) continue;
                for (int y = 2; y <= 4; y++) helper.setBlock(new BlockPos(x, y, 6), Blocks.AIR);
            }
        });
        helper.onEachTick(() -> {
            if (helper.getTick() < 165) {
                helper.assertTrue(left.colony().assigned() && right.colony().assigned(),
                    "the rescuer must spend time working at the collar");
            }
            if (!left.colony().assigned() && !right.colony().assigned()) {
                helper.assertTrue(left.isAlive() && right.isAlive(), "both captives survive release");
                helper.assertTrue(left.getItemBySlot(EquipmentSlot.CHEST).isEmpty()
                    && right.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), "both physical collars came off");
                helper.succeed();
            }
        });
    }

    private static void bind(final GameTestHelper helper, final ServerPlayer owner,
                             final AbstractGoblinMerchantEntity worker, final int x) {
        final var level = helper.getLevel();
        final BlockPos heart = helper.absolutePos(new BlockPos(x, 2, 11));
        level.setBlockAndUpdate(heart, ModBlocks.ALL.get("statueofworship").get().defaultBlockState());
        final var statues = BoundStatueData.get(level);
        statues.bind(heart, SympatheticBinding.from(owner));
        GameTestCleanup.add(helper, passed -> statues.remove(heart));
        owner.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, 12))));
        worker.setAge(0);
        helper.assertTrue(worker.colony().bind(worker, level, heart, owner.getUUID(), GoblinColony.Role.PRAY),
            "the captive wears a collar linked to a nearby statue");
        worker.setNoAi(true);
    }
}
