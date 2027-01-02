package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.WarlockLightBlock;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.transformation.SupernaturalAdvancement;
import com.kadamitas.warlockery.transformation.SupernaturalProgression;
import com.kadamitas.warlockery.transformation.VampireProgressionRules;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class SunChargeGameTests {
    private SunChargeGameTests() {}

    public static void survivesReload(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var center = new BlockPos(7, 2, 7);
        final var point = helper.absolutePos(center);
        BlockPos.betweenClosedStream(center.offset(-5, -1, -5), center.offset(5, -1, 5)).forEach(pos -> {
            helper.setBlock(pos, Blocks.STONE);
            helper.setBlock(pos.above(6), Blocks.STONE);
        });
        final var cow = helper.spawn(EntityTypes.COW, center.east(2), EntitySpawnReason.EVENT);
        cow.setNoAi(true);
        final float health = cow.getHealth();
        final var item = (SunGrenadeItem) ModItems.ALL.get("sungrenade").get();
        final var projectile = item.asProjectile(level, Vec3.atCenterOf(point.above(2)), new ItemStack(item), Direction.DOWN);
        helper.assertTrue(projectile instanceof SunCharge && projectile.getType() == ModEntities.SUN_CHARGE.get(),
            "the dispenser path creates a registered sun charge");
        projectile.setDeltaMovement(0, -0.75, 0);
        helper.assertTrue(level.addFreshEntity(projectile), "launch the charge");
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(projectile.isNoGravity() && projectile.blockPosition().equals(point),
                "the sun charge lodges at its first collision");
            helper.assertTrue(cow.getHealth() < health && !cow.isOnFire() && !cow.hasEffect(MobEffects.BLINDNESS),
                "impact damages the cow without igniting or prematurely blinding it");
            final float afterImpact = cow.getHealth();
            final var light = level.getBlockState(point);
            helper.assertTrue(light.getBlock() instanceof WarlockLightBlock && light.getValue(WarlockLightBlock.TEMPORARY),
                "the lodged charge lights its cell");
            final var save = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            helper.assertTrue(projectile.save(save), "the grenade has a saveable entity type");
            projectile.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            final var loaded = EntityType.loadEntityRecursive(
                TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), save.buildResult()),
                level, EntitySpawnReason.LOAD, EntityProcessor.NOP);
            helper.assertTrue(loaded instanceof SunCharge restored && restored.getItem().is(item)
                && restored.isNoGravity() && restored.getDeltaMovement().lengthSqr() == 0.0,
                "the actual saved entity id restores a stationary sun charge with its item");
            helper.assertTrue(level.addFreshEntity(loaded), "the same charge can resume after unload");
            final var horse = helper.spawn(EntityTypes.SKELETON_HORSE, center.west(), EntitySpawnReason.EVENT);
            horse.setNoAi(true);
            helper.runAfterDelay(6, () -> {
                helper.assertTrue(horse.isOnFire(), "an undead creature entering the light after reload catches fire");
                helper.assertValueEqual(cow.getHealth(), afterImpact, "reloading does not deal impact damage twice");
                horse.discard();
            });
            helper.runAfterDelay(155, () -> {
                helper.assertTrue(loaded.isAlive() && !cow.hasEffect(MobEffects.BLINDNESS),
                    "the grenade burns for the full fuse before its blinding flash");
                final var vampire = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
                vampire.teleportTo(point.getX() + 0.5, point.getY(), point.getZ() + 2.5);
                helper.assertTrue(SupernaturalAdvancement.beginVampire(vampire), "prepare a nearby vampire");
                final var path = SupernaturalProgression.Path.VAMPIRE;
                SupernaturalProgression.setLevel(vampire, path, 4);
                SupernaturalProgression.setResource(vampire, path, 1_000);
                helper.runAfterDelay(22, () -> {
                    helper.assertTrue(loaded.isRemoved() && level.isEmptyBlock(point),
                        "the original fuse expires on schedule and removes the light");
                    helper.assertTrue(cow.hasEffect(MobEffects.BLINDNESS) && !cow.isOnFire(),
                        "the final flash blinds an ordinary nearby creature");
                    helper.assertValueEqual(SupernaturalProgression.counter(vampire, path,
                        VampireProgressionRules.Metric.NIGHTTIME_SUN_GRENADE_BURNS), 1,
                        "a level-four vampire gets one credit from another source's flash");
                    final var sphere = ModItems.ALL.get("ingredient_quartz_sphere").get();
                    final int dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(point).inflate(3.0))
                        .stream().map(ItemEntity::getItem).filter(stack -> stack.is(sphere)).mapToInt(ItemStack::getCount).sum();
                    helper.assertValueEqual(dropped, 1, "the spent grenade leaves one quartz sphere");
                    helper.succeed();
                });
            });
        });
    }
}
