package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.coven.CircleMageEntity;
import com.kadamitas.warlockery.registry.ModEntities;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;

public final class GuardTargets {
    private GuardTargets() {
    }

    public static void run(final GameTestHelper helper) {
        final var guard = helper.spawn(ModEntities.VILLAGE_GUARD.get(), new BlockPos(14, 1, 16));
        final var mage = (CircleMageEntity) helper.spawn(ModEntities.ALL.get("circle_mage").get(), new BlockPos(16, 1, 16));
        final var zombie = helper.spawn(EntityTypes.ZOMBIE, new BlockPos(18, 1, 16));
        guard.setTarget(mage);
        helper.assertTrue(guard.getTarget() == null && !guard.canAttack(mage), "a peaceful Mage is not a guard target");
        helper.assertFalse(VillageGuardRuntime.isThreat(mage), "settlement golems must ignore peaceful Mages");
        helper.assertTrue(guard.canAttack(zombie) && VillageGuardRuntime.isThreat(zombie), "hostile mobs remain targets");

        helper.assertTrue(CreatureBehaviorState.bind(mage, UUID.randomUUID()), "bind the Mage to an owner");
        mage.setTarget(zombie);
        helper.assertTrue(mage.getTarget() == zombie, "the recruited Mage is fighting a zombie");
        helper.assertTrue(!guard.canAttack(mage) && !VillageGuardRuntime.isThreat(mage), "defending a player is safe");
        mage.setTarget(guard);
        helper.assertTrue(guard.canAttack(mage) && VillageGuardRuntime.isThreat(mage), "guards can defend the village");
        mage.setTarget(null);
        helper.assertTrue(!guard.canAttack(mage) && !VillageGuardRuntime.isThreat(mage), "protection returns after combat");
        helper.succeed();
    }
}
