package com.kadamitas.warlockery.entity.behavior;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.entity.infernal.HellhoundEntity;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

public final class HellhoundLifeGameTests {
    private HellhoundLifeGameTests() {
    }

    public static void cureIsTransactionalAndPreservesExactRules(final GameTestHelper helper) {
        buildFloor(helper);
        final HellhoundEntity hound = spawnHellhound(helper, new BlockPos(4, 1, 4));
        // Exact legacy-hearth cleanup slice folded into this descriptor: the hound owns one
        // still-claimed legacy campfire that completion must release through the exact-owner
        // seam. The key literal is the AmbientActivityRuntime claim contract.
        final BlockPos legacyHearth = new BlockPos(5, 1, 5);
        helper.setBlock(legacyHearth, Blocks.CAMPFIRE);
        final BlockPos absoluteHearth = helper.absolutePos(legacyHearth);
        AmbientActivityHearthData.get(helper.getLevel()).claim(
            absoluteHearth, hound.getUUID(), helper.getLevel().getBlockState(absoluteHearth)
        );
        WarlockeryEntityData.get(hound).putLong("WarlockeryAmbientHearthPosition", absoluteHearth.asLong());
        final ServerPlayer starter = connectedPlayer(helper, new BlockPos(3, 1, 4));
        final ServerPlayer finisher = connectedPlayer(helper, new BlockPos(5, 1, 4));
        starter.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_APPLE, 2));
        finisher.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_APPLE, 2));
        helper.assertFalse(hound.interact(starter, InteractionHand.MAIN_HAND, Vec3.ZERO).consumesAction(),
            "without Weakness the interaction still passes through");
        helper.assertValueEqual(starter.getMainHandItem().getCount(), 2,
            "no apple is consumed without the Weakness prerequisite");
        hound.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 20_000, 0));
        helper.assertTrue(hound.interact(starter, InteractionHand.MAIN_HAND, Vec3.ZERO).consumesAction(),
            "a weakened seawolf accepts a golden apple");
        helper.assertValueEqual(starter.getMainHandItem().getCount(), 1,
            "each valid attempt consumes exactly one apple");
        helper.assertTrue(hound.interact(starter, InteractionHand.MAIN_HAND, Vec3.ZERO).consumesAction(),
            "the second contribution advances progress");
        helper.assertTrue(hound.interact(finisher, InteractionHand.MAIN_HAND, Vec3.ZERO).consumesAction(),
            "a second contributor may finish the cure");
        helper.assertTrue(hound.isAlive() && hound.isTameSeawolf() && hound.isPersistenceRequired(),
            "completion tames the original seawolf in place");
        helper.assertTrue(hound.getOwner() == finisher && CreatureBehaviorState.isOwnedBy(hound, finisher.getUUID()),
            "the finishing contributor owns the seawolf");
        helper.assertFalse(hound.hasEffect(MobEffects.WEAKNESS) || hound.canAttack(finisher)
            || hound.canAttack(starter) || hound.isPreventingPlayerRest(helper.getLevel(), finisher)
            || hound.canBeSeenAsEnemy(), "a cured companion stops behaving like a hostile mob");
        helper.assertValueEqual(finisher.getMainHandItem().getCount(), 1, "the finisher consumed exactly one apple");
        helper.assertFalse(helper.getBlockState(legacyHearth).is(Blocks.CAMPFIRE),
            "cure completion releases the exact still-owned legacy hearth claim");
        hound.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200));
        helper.assertValueEqual(HellhoundEntity.cure(hound, helper.getLevel(), starter, finisher.getMainHandItem()),
            InteractionResult.FAIL, "Weakness cannot restart a finished cure");
        helper.assertTrue(hound.getOwner() == finisher && finisher.getMainHandItem().getCount() == 1,
            "a repeated cure cannot claim the pet or spend an apple");
        hound.removeEffect(MobEffects.WEAKNESS);
        hound.setTarget(starter);
        helper.assertTrue(hound.getTarget() == null, "external attack orders cannot target a player");

        final ItemStack fish = new ItemStack(Items.SALMON, 2);
        hound.setHealth(hound.getMaxHealth() - 6.0F);
        starter.setItemInHand(InteractionHand.MAIN_HAND, fish);
        use(hound, starter);
        helper.assertValueEqual(fish.getCount(), 2, "only the owner can feed a seawolf");
        starter.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        use(hound, starter);
        helper.assertFalse(hound.isSeawolfSitting(), "a stranger cannot command the pet");
        finisher.setItemInHand(InteractionHand.MAIN_HAND, fish);
        use(hound, finisher);
        use(hound, finisher);
        helper.assertTrue(hound.getHealth() == hound.getMaxHealth() && fish.getCount() == 1,
            "one fish heals six health and full health costs nothing");
        hound.interact(finisher, InteractionHand.OFF_HAND, Vec3.ZERO);
        helper.assertFalse(hound.isSeawolfSitting(), "the empty offhand fallback cannot issue an accidental command");
        finisher.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        use(hound, finisher);
        helper.assertTrue(hound.isSeawolfSitting(), "an empty hand orders the pet to stay");
        checkSavedPet(helper, hound, finisher);
        checkConfinedCure(helper, starter);

        final Vec3 resting = hound.position();
        movePlayer(helper, finisher, new BlockPos(12, 1, 4));
        helper.runAfterDelay(15, () -> {
            helper.assertTrue(hound.position().distanceToSqr(resting) < 0.5D,
                "a seated seawolf waits while its owner walks away");
            use(hound, finisher);
            helper.assertFalse(hound.isSeawolfSitting(), "a second command resumes following");
        });
        helper.runAfterDelay(65, () -> {
            helper.assertTrue(hound.distanceToSqr(finisher) < 25.0D,
                "a seawolf crosses dry ground to follow its owner, pet=" + hound.position()
                    + ", owner=" + finisher.position() + ", tick=" + hound.tickCount
                    + ", path=" + hound.getNavigation().getPath() + ", seated=" + hound.isSeawolfSitting());
            final var attacker = helper.spawn(EntityTypes.HUSK, new BlockPos(11, 1, 5));
            attacker.setNoAi(true);
            finisher.setLastHurtByMob(attacker);
            helper.runAfterDelay(25, () -> {
                helper.assertTrue(hound.getTarget() == attacker && !attacker.isOnFire(),
                    "the companion defends its owner without applying infernal fire");
                use(hound, finisher);
                helper.assertTrue(hound.getTarget() == null && hound.getNavigation().isDone(),
                    "stay interrupts pursuit");
                checkSubmergedCure(helper, finisher);
            });
        });
    }

    private static void use(final HellhoundEntity hound, final ServerPlayer player) {
        hound.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
    }

    private static void movePlayer(final GameTestHelper helper, final ServerPlayer player, final BlockPos relative) {
        final Vec3 pos = Vec3.atBottomCenterOf(helper.absolutePos(relative));
        player.teleportTo(pos.x, pos.y, pos.z);
    }

    private static void checkSavedPet(
        final GameTestHelper helper, final HellhoundEntity hound, final ServerPlayer owner
    ) {
        final var registries = helper.getLevel().registryAccess();
        final var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        hound.saveWithoutId(output);
        final var loaded = (HellhoundEntity) ModEntities.ALL.get("hellhound").get()
            .create(helper.getLevel(), EntitySpawnReason.LOAD);
        loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, registries, output.buildResult()));
        // Exercise the vanilla Peaceful check synchronously, restoring the setting before any world ticks.
        final var data = helper.getLevel().getServer().getWorldData();
        final Difficulty original = data.getDifficulty();
        try {
            data.setDifficulty(Difficulty.PEACEFUL);
            helper.assertValueEqual(helper.getLevel().getDifficulty(), Difficulty.PEACEFUL, "Peaceful fixture");
            loaded.checkDespawn();
        } finally {
            data.setDifficulty(original);
        }
        helper.assertTrue(loaded.isAlive() && loaded.isPersistenceRequired() && loaded.isSeawolfSitting()
            && loaded.getOwner() == owner && !loaded.canAttack(owner),
            "the owner, passive state and stay command survive a reload in Peaceful");
    }

    private static void checkConfinedCure(final GameTestHelper helper, final ServerPlayer player) {
        final BlockPos pen = new BlockPos(16, 1, 3);
        helper.setBlock(pen.north(), Blocks.STONE);
        helper.setBlock(pen.east(), Blocks.STONE);
        helper.setBlock(pen.west(), Blocks.STONE);
        final HellhoundEntity penned = spawnHellhound(helper, pen);
        penned.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200));
        final ItemStack apple = new ItemStack(Items.GOLDEN_APPLE);
        HellhoundEntity.cure(penned, helper.getLevel(), player, apple);
        helper.assertTrue(apple.isEmpty() && penned.getOwner() == player, "three sturdy walls enable a one-apple cure");
        use(penned, player);
    }

    private static void checkSubmergedCure(final GameTestHelper helper, final ServerPlayer owner) {
        // A submerged enclosure with no shore or headroom for a replacement entity.
        BlockPos.betweenClosedStream(new BlockPos(8, 0, 9), new BlockPos(22, 5, 17))
            .forEach(p -> helper.setBlock(p, p.getY() == 0 || p.getY() == 5 || p.getX() == 8
                || p.getX() == 22 || p.getZ() == 9 || p.getZ() == 17 ? Blocks.STONE : Blocks.WATER));
        final HellhoundEntity swimmer = spawnHellhound(helper, new BlockPos(11, 1, 13));
        final Vec3 original = swimmer.position();
        movePlayer(helper, owner, new BlockPos(19, 1, 13));
        // A mock player has no client movement packets to refresh its water contact after teleport.
        owner.baseTick();
        helper.assertTrue(owner.isInWater(), "the owner is swimming in the sealed pool");
        swimmer.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200));
        final ItemStack apples = new ItemStack(Items.GOLDEN_APPLE, 3);
        for (int i = 0; i < 3; i++) {
            helper.assertTrue(HellhoundEntity.cure(swimmer, helper.getLevel(), owner, apples).consumesAction(),
                "a submerged seawolf accepts cure progress");
        }
        helper.assertTrue(swimmer.getOwner() == owner && swimmer.position().equals(original) && apples.isEmpty(),
            "the cure works in place under a sealed roof");
        helper.runAfterDelay(65, () -> {
            helper.assertValueEqual(swimmer.getAirSupply(), swimmer.getMaxAirSupply(),
                "the cured seawolf breathes underwater");
            helper.assertTrue(swimmer.isInWater() && swimmer.distanceToSqr(owner) < 25.0D,
                "a submerged pet swims to its owner, pet=" + swimmer.position() + ", owner=" + owner.position()
                    + ", tick=" + swimmer.tickCount + ", path=" + swimmer.getNavigation().getPath());
            final var drowned = helper.spawn(EntityTypes.DROWNED, new BlockPos(18, 1, 13));
            drowned.setNoAi(true);
            helper.runAfterDelay(60, () -> {
                helper.assertTrue(drowned.getHealth() < drowned.getMaxHealth(),
                    "the seawolf must bite a drowned, target=" + swimmer.getTarget()
                        + ", range=" + swimmer.distanceTo(drowned) + ", wet=" + drowned.isInWater()
                        + ", pathDone=" + swimmer.getNavigation().isDone());
                helper.assertTrue(owner.hasEffect(MobEffects.REGENERATION),
                    "aquatic combat must grant regeneration, owner wet=" + owner.isInWater()
                        + ", pet wet=" + swimmer.isInWater() + ", health=" + drowned.getHealth());
                helper.succeed();
            });
        });
    }

    private static HellhoundEntity spawnHellhound(final GameTestHelper helper, final BlockPos position) {
        @SuppressWarnings("unchecked")
        final EntityType<HellhoundEntity> type =
            (EntityType<HellhoundEntity>) ModEntities.ALL.get("hellhound").get();
        final HellhoundEntity hound = helper.spawn(type, position, EntitySpawnReason.EVENT);
        hound.setDeltaMovement(Vec3.ZERO);
        return hound;
    }

    private static ServerPlayer connectedPlayer(final GameTestHelper helper, final BlockPos relativePosition) {
        final ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        final CommonListenerCookie cookie = CommonListenerCookie.createInitial(player.getGameProfile(), false);
        helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        player.setGameMode(GameType.SURVIVAL);
        final BlockPos position = helper.absolutePos(relativePosition);
        player.teleportTo(position.getX() + 0.5, position.getY(), position.getZ() + 0.5);
        return GameTestMockPlayers.autoDisconnect(helper, player);
    }

    private static void buildFloor(final GameTestHelper helper) {
        BlockPos.betweenClosedStream(new BlockPos(0, 0, 0), new BlockPos(18, 0, 8))
            .forEach(position -> helper.setBlock(position, Blocks.STONE));
    }
}
