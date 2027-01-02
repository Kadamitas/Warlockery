package com.kadamitas.warlockery.entity.plant;

import com.kadamitas.warlockery.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;

public final class MandrakeGameTests {
    private MandrakeGameTests() {}

    public static void wailRespectsSightRangeAndCooldown(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos origin = new BlockPos(14, 2, 15);
        helper.setBlock(origin.below(), Blocks.DIRT);
        helper.setBlock(origin.east(3).below(), Blocks.DIRT);
        helper.setBlock(origin.west(5).below(), Blocks.DIRT);
        helper.setBlock(origin.north(12).below(), Blocks.DIRT);
        helper.setBlock(origin.west(2), Blocks.STONE);
        helper.setBlock(origin.west(2).above(), Blocks.STONE);
        @SuppressWarnings("unchecked")
        final EntityType<MandrakeEntity> type = (EntityType<MandrakeEntity>) ModEntities.ALL.get("mandrake").get();
        final var root = helper.spawn(type, origin, EntitySpawnReason.EVENT);
        final var near = helper.spawn(EntityTypes.COW, origin.east(3), EntitySpawnReason.EVENT);
        final var hidden = helper.spawn(EntityTypes.COW, origin.west(5), EntitySpawnReason.EVENT);
        final var far = helper.spawn(EntityTypes.COW, origin.north(12), EntitySpawnReason.EVENT);
        root.setNoAi(true);
        near.setNoAi(true);
        hidden.setNoAi(true);
        far.setNoAi(true);

        // Step the same controller as an uprooted crop, holding the sight lines fixed.
        root.markExtractionBorn();
        for (int tick = 1; tick < 20; tick++) {
            MandrakeRuntime.tick(root, level);
            helper.assertTrue(root.windup(0) > 0 && !near.hasEffect(MobEffects.NAUSEA),
                "the warning must precede the wail");
        }
        MandrakeRuntime.tick(root, level);
        final var effect = near.getEffect(MobEffects.NAUSEA);
        helper.assertTrue(effect != null && effect.getDuration() == 120 && effect.getAmplifier() == 0,
            "the visible nearby listener must receive six seconds of nausea I on tick 20");
        helper.assertTrue(!hidden.hasEffect(MobEffects.NAUSEA) && !far.hasEffect(MobEffects.NAUSEA),
            "the wail must not reach through a wall or beyond the room");
        helper.assertTrue(root.windup(0) == 0 && root.wailCooldown == 600,
            "a successful wail stops the warning and arms the cooldown");

        near.removeEffect(MobEffects.NAUSEA);
        for (int i = 0; i < 101; i++) MandrakeRuntime.tick(root, level);
        helper.assertTrue(root.mandrakeTransient().rooted(), "the Mandrake must settle before being disturbed again");
        MandrakeRuntime.disturb(root, near);
        for (int i = 0; i < 20; i++) {
            MandrakeRuntime.tick(root, level);
            helper.assertTrue(root.windup(0) == 0 && !near.hasEffect(MobEffects.NAUSEA),
                "disturbance during cooldown must not repeat the warning or wail");
        }
        helper.assertValueEqual(root.wailCooldown, 479, "a suppressed wail cannot restart its cooldown");
        helper.succeed();
    }
}
