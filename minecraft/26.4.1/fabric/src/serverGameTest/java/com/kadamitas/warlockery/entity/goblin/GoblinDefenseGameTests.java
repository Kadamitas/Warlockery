package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;

public final class GoblinDefenseGameTests {
    private GoblinDefenseGameTests() {}

    public static void goblinDefendsCrew(final GameTestHelper helper) {
        // A covered floor with a deep gap between the Goblin and the skeleton. The route
        // around either end stays at the same elevation. A straight pursuit would fall in.
        for (int x = 0; x < 15; x++) {
            for (int z = 0; z < 15; z++) {
                if (x < 6 || x > 8 || z < 5 || z > 9) {
                    helper.setBlock(new BlockPos(x, 5, z), Blocks.GLASS);
                }
                helper.setBlock(new BlockPos(x, 9, z), Blocks.STONE);
            }
        }

        final BlockPos feet = new BlockPos(3, 6, 7);
        final var goblin = helper.spawn(ModEntities.GOBLIN.get(), feet);
        final var zombie = helper.spawn(EntityTypes.ZOMBIE, feet.east());
        final var skeleton = helper.spawn(EntityTypes.SKELETON, feet.east(8));
        zombie.setNoAi(true);
        skeleton.setNoAi(true);
        zombie.setPersistenceRequired();
        skeleton.setPersistenceRequired();
        zombie.setHealth(1);
        skeleton.setHealth(1);
        goblin.setAge(-24000);
        helper.assertFalse(goblin.canAttack(zombie), "young Goblins do not join a defense");
        goblin.setAge(0);
        helper.assertTrue(goblin.canAttack(zombie) && goblin.canAttack(skeleton),
            "adults defend against both threats before taking a hit");
        goblin.goblinTransient().perceptionCooldownTicks = 0;
        helper.assertTrue(GoblinEnclaveRuntime.defendQuarry(goblin, helper.getLevel())
            && goblin.getTarget() == zombie, "the nearest visible threat interrupts quarry work");

        // The real goal and controller must kill the zombie and acquire the skeleton unaided.
        final int floor = helper.absolutePos(feet).getY();
        helper.onEachTick(() -> {
            helper.assertTrue(goblin.isAlive() && goblin.getY() >= floor - 0.1,
                "the defender must stay on the ledge");
            if (!zombie.isAlive() && !skeleton.isAlive() && goblin.getTarget() == null) {
                helper.assertTrue(goblin.blockPosition().getX() >= helper.absolutePos(feet.east(6)).getX(),
                    "the defender must walk around the hole to reach the archer");
                helper.assertFalse(GoblinEnclaveRuntime.defendQuarry(goblin, helper.getLevel()),
                    "work is no longer blocked when the crew is safe");
                helper.succeed();
            }
        });
    }
}
