package com.kadamitas.warlockery.entity.lycan;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.block.entity.WolfTrapBlockEntity;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.transformation.SupernaturalAdvancement;
import com.kadamitas.warlockery.transformation.SupernaturalForm;
import com.kadamitas.warlockery.transformation.SupernaturalProgression;
import com.kadamitas.warlockery.transformation.SupernaturalState;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import com.kadamitas.warlockery.world.VillageAssaultData;
import com.kadamitas.warlockery.world.VillageAssaultRules.AssaultKind;
import com.kadamitas.warlockery.world.VillageAssaultRules.SettlementKind;
import com.kadamitas.warlockery.world.VillageAssaultRuntime;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.wolf.WolfVariants;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class LycanPackGameTests {
    private static final long NIGHT = 15_000L;

    private LycanPackGameTests() {
    }

    public static void wolfTrapBiteRequiresALiveCaptive(final GameTestHelper helper) {
        try (final FixtureScope fixture = new FixtureScope(helper)) {
            final var level = helper.getLevel();
            final BlockPos pos = new BlockPos(4, 1, 4);
            final BlockPos site = helper.absolutePos(pos);
            helper.setBlock(pos.below(), Blocks.STONE);
            helper.setBlock(pos.south().below(), Blocks.STONE);
            helper.setBlock(pos, ModBlocks.ALL.get("wolftrap").get());
            final WolfTrapBlockEntity trap = (WolfTrapBlockEntity) level.getBlockEntity(site);
            helper.assertTrue(trap != null, "the silver trap must have a block entity");
            final BlockHitResult hit = new BlockHitResult(
                Vec3.atBottomCenterOf(site).add(0, 0.125, 0), Direction.UP, site, false
            );
            final ServerPlayer player = fixture.connectedPlayer(pos.south());
            player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            final WerewolfEntity wolf = spawnLycan(fixture, "werewolf", pos);
            wolf.setWolfVariant(level.registryAccess().getOrThrow(WolfVariants.ASHEN));

            primeLure(trap, wolf);
            player.setShiftKeyDown(true);
            player.interactOn(wolf, InteractionHand.MAIN_HAND, Vec3.ZERO);
            helper.assertValueEqual(SupernaturalState.getForm(player), SupernaturalForm.NONE,
                "a lured but uncaptured werewolf cannot grant the curse");
            trap.tryCapture(wolf);
            helper.assertTrue(wolf.isNoAi() && !trap.getDisplay().capturedName().isBlank(),
                "the armed trap must restrain its own lure");
            player.setShiftKeyDown(false);
            level.getBlockState(site).useWithoutItem(level, player, hit);
            helper.assertValueEqual(SupernaturalState.getForm(player), SupernaturalForm.NONE,
                "ordinary release is harmless");
            assertReleased(helper, trap, wolf);

            primeLure(trap, wolf);
            trap.tryCapture(wolf);
            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
            player.interactOn(wolf, InteractionHand.MAIN_HAND, Vec3.ZERO);
            helper.assertTrue(SupernaturalState.getForm(player) == SupernaturalForm.NONE && wolf.isNoAi(),
                "a held item is not consent to a bite");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.ALL.get("werewolf_hunter_hat").get()));
            player.interactOn(wolf, InteractionHand.MAIN_HAND, Vec3.ZERO);
            helper.assertTrue(SupernaturalState.getForm(player) == SupernaturalForm.NONE && wolf.isNoAi(),
                "hunter armor prevents a bite without releasing the captive");
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            player.interactOn(wolf, InteractionHand.MAIN_HAND, Vec3.ZERO);
            helper.assertValueEqual(SupernaturalProgression.level(player, SupernaturalProgression.Path.WEREWOLF),
                1, "accepting the bite starts the werewolf path at level one");
            helper.assertValueEqual(SupernaturalProgression.wolfVariant(player), WolfVariants.ASHEN,
                "using the captive grants its actual coat");
            assertReleased(helper, trap, wolf);

            SupernaturalProgression.cure(player);
            SupernaturalAdvancement.beginVampire(player);
            wolf.setWolfVariant(level.registryAccess().getOrThrow(WolfVariants.RUSTY));
            primeLure(trap, wolf);
            trap.tryCapture(wolf);
            level.getBlockState(site).useWithoutItem(level, player, hit);
            helper.assertTrue(SupernaturalState.getForm(player) == SupernaturalForm.VAMPIRE && wolf.isNoAi(),
                "an incompatible curse cannot be replaced or release the captive");
            SupernaturalProgression.cure(player);
            level.getBlockState(site).useWithoutItem(level, player, hit);
            helper.assertValueEqual(SupernaturalProgression.wolfVariant(player), WolfVariants.RUSTY,
                "using the occupied trap also grants the captive's coat");
            assertReleased(helper, trap, wolf);

            SupernaturalProgression.cure(player);
            primeLure(trap, wolf);
            trap.tryCapture(wolf);
            wolf.discard();
            level.getBlockState(site).useWithoutItem(level, player, hit);
            helper.assertValueEqual(SupernaturalState.getForm(player), SupernaturalForm.NONE,
                "a stale capture record cannot transmit a curse");
            helper.succeed();
        }
    }

    // Skip only the moon and bait timer. Capture, interaction and release use the live trap.
    private static void primeLure(final WolfTrapBlockEntity trap, final WerewolfEntity wolf) {
        final var registry = wolf.registryAccess();
        final TagValueOutput lure = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registry);
        lure.putBoolean("Armed", true);
        lure.store("LuredTarget", UUIDUtil.CODEC, wolf.getUUID());
        trap.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, registry, lure.buildResult()));
        WarlockeryEntityData.get(wolf).putLong("WarlockeryWolfTrap", trap.getBlockPos().asLong());
    }

    private static void assertReleased(
        final GameTestHelper helper, final WolfTrapBlockEntity trap, final WerewolfEntity wolf
    ) {
        helper.assertTrue(wolf.isAlive() && !wolf.isNoAi() && !WarlockeryEntityData.get(wolf).contains("WarlockeryWolfTrap"),
            "the released werewolf must regain autonomous behavior");
        helper.assertTrue(!trap.getDisplay().lured() && trap.getDisplay().capturedName().isBlank(),
            "release clears both trap targets");
    }

    public static void werewolfTrapHuntAssaultAndInfectionContractsRemainExact(final GameTestHelper helper) {
        final FixtureScope fixture = new FixtureScope(helper);
        try {
            final long now = helper.getLevel().getGameTime();
            final WerewolfEntity werewolf = spawnLycan(fixture, "werewolf", new BlockPos(1, 1, 1));
            werewolf.setNoAi(true);
            WarlockeryEntityData.get(werewolf).putLong("WarlockeryWolfTrap", werewolf.blockPosition().asLong());
            werewolf.setPackState(makeDue(werewolf.packState()));
            LycanPackRuntime.tickForObservation(werewolf, helper.getLevel(), NIGHT, false);
            helper.assertValueEqual(werewolf.packCounters().decisions(), 0L,
                "a Wolf Trap marker suppresses every autonomous decision");
            WarlockeryEntityData.get(werewolf).remove("WarlockeryWolfTrap");

            final BlockPos center = helper.absolutePos(new BlockPos(1, 1, 1));
            final VillageAssaultData data = VillageAssaultData.get(helper.getLevel());
            helper.assertTrue(data.begin(center, AssaultKind.WEREWOLF, SettlementKind.HUMAN, now),
                "the isolated fixture must begin one Werewolf assault");
            fixture.onClose(() -> data.active().filter(state -> state.center().equals(center)).ifPresent(
                ignored -> data.finish(helper.getLevel().getGameTime(), 0L, 1.0D)
            ));
            VillageAssaultRuntime.markRaider(
                werewolf, center, 1, AssaultKind.WEREWOLF, SettlementKind.HUMAN, false, false
            );
            werewolf.setPackState(makeDue(werewolf.packState()));
            LycanPackRuntime.tickForObservation(werewolf, helper.getLevel(), NIGHT, false);
            helper.assertValueEqual(werewolf.packCounters().decisions(), 0L,
                "an assault raider defers autonomy to the event owner");

            final Villager victim = fixture.spawn(EntityTypes.VILLAGER, new BlockPos(2, 1, 2), EntitySpawnReason.EVENT);
            victim.setNoAi(true);
            helper.assertTrue(LycanPackRuntime.isAssaultDesignatedVictim(werewolf, victim),
                "the exact marked Werewolf recognizes the active assault designation");
            LycanPackRuntime.coordinateAssaultPressure(helper.getLevel(), werewolf, victim, center);
            helper.assertTrue(werewolf.getTarget() == victim,
                "the Lycan delegate sets the admitted resident target in the same pass");
            final long navigationAfterFirst = werewolf.packCounters().navigationRequests();
            helper.assertTrue(navigationAfterFirst >= 1L,
                "the delegate issues the one bounded pressure route");
            LycanPackRuntime.coordinateAssaultPressure(helper.getLevel(), werewolf, victim, center);
            helper.assertValueEqual(werewolf.packCounters().navigationRequests(), navigationAfterFirst,
                "repeat pressure passes inside twenty ticks issue no extra navigation");
            LycanPackRuntime.coordinateAssaultPressure(helper.getLevel(), werewolf, null, center);
            helper.assertTrue(werewolf.getTarget() == null,
                "losing the designated resident clears the delegated target in the same pass");

            final WerewolfEntity feral = spawnLycan(fixture, "feral_lycan", new BlockPos(0, 1, 0));
            feral.setNoAi(true);
            VillageAssaultRuntime.markRaider(
                feral, center, 1, AssaultKind.WEREWOLF, SettlementKind.HUMAN, false, false
            );
            helper.assertFalse(LycanPackRuntime.exactWerewolf(feral),
                "the Feral variant is excluded from exact-Werewolf membership by explicit variant");
            helper.assertFalse(LycanPackRuntime.isAssaultDesignatedVictim(feral, victim),
                "a marked Feral never receives the Werewolf assault designation");

            werewolf.setPackState(werewolf.packState().withNeeds(LycanPackRules.HUNT_HUNGER, 0, now));
            final var assaultCow = fixture.spawn(EntityTypes.COW, new BlockPos(0, 1, 2), EntitySpawnReason.EVENT);
            LycanPackRuntime.afterKill(werewolf, helper.getLevel(), assaultCow);
            helper.assertValueEqual(werewolf.packState().needs().hunger(), LycanPackRules.HUNT_HUNGER,
                "an assault raider kill never feeds ordinary hunger");
            helper.assertTrue(werewolf.killedEntity(helper.getLevel(), victim,
                    helper.getLevel().damageSources().mobAttack(werewolf)),
                "a Werewolf villager kill must skip the inherited Zombie Villager conversion");
            WarlockeryEntityData.get(werewolf).remove(VillageAssaultRuntime.RAIDER_MARKER);
            LycanPackRuntime.afterKill(werewolf, helper.getLevel(), assaultCow);
            helper.assertValueEqual(werewolf.packState().needs().hunger(),
                LycanPackRules.HUNT_HUNGER - LycanPackRules.WEREWOLF_KILL_REDUCTION,
                "an ordinary qualifying kill reduces hunger by exactly 450");
            verifyFeralRetreat(fixture, werewolf, now);
            helper.succeed();
        } finally {
            fixture.close();
        }
    }

    private static void verifyFeralRetreat(final FixtureScope fixture, final WerewolfEntity aggressor, final long now) {
        final GameTestHelper helper = fixture.helper;
        final BlockPos start = new BlockPos(7, 1, 7);
        final BlockPos refuge = start.east(6);
        BlockPos.betweenClosed(start.offset(-1, -1, -1), refuge.offset(1, -1, 1))
            .forEach(pos -> helper.setBlock(pos, Blocks.STONE));
        final WerewolfEntity feral = spawnLycan(fixture, "feral_lycan", start);
        feral.setNoAi(true);
        feral.setWolfVariant(helper.getLevel().registryAccess().getOrThrow(WolfVariants.RUSTY));
        final BlockPos feet = helper.absolutePos(start);
        final double x = feet.getX() + 0.5D;
        final double z = feet.getZ() + 0.5D;
        feral.snapTo(x, feet.getY(), z);
        feral.setOnGround(true);
        feral.setPackState(makeDue(feral.packState().withNeeds(0, 0, now)
            .withRefuge(helper.absolutePos(refuge), now + 200L, now + 200L)));
        feral.rememberTransientAttacker(aggressor.getUUID(), now + 100L);
        helper.assertFalse(feral.presentationFleeing(), "a stationary feral starts upright");
        helper.assertValueEqual(feral.getBbHeight(), 1.8F, "standing feral height");
        helper.assertValueEqual(feral.getBbHeight(), aggressor.getBbHeight(), "standing feral and werewolf height");
        final float standingEye = feral.getEyeHeight();
        LycanPackRuntime.tickForObservation(feral, helper.getLevel(), NIGHT, false);
        helper.assertTrue(feral.getNavigation().isInProgress() && feral.presentationFleeing(),
            "retreat from a distant aggressor signals flight even at zero fear");
        helper.assertValueEqual(feral.getBbHeight(), 1.25F, "running feral height");
        helper.assertTrue(feral.getEyeHeight() < standingEye, "the eyes drop with the running stance");
        LycanPackRuntime.tickForObservation(feral, helper.getLevel(), NIGHT, false);
        helper.assertTrue(feral.presentationFleeing(), "the cue lasts between route decisions");
        helper.assertTrue(feral.wolfVariant().is(WolfVariants.RUSTY), "flight keeps the same coat");

        final var registry = helper.getLevel().registryAccess();
        final TagValueOutput save = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registry);
        feral.saveWithoutId(save);
        final WerewolfEntity loaded = (WerewolfEntity) feral.getType().create(helper.getLevel(), EntitySpawnReason.LOAD);
        helper.assertTrue(loaded != null, "the feral lycan must reload");
        loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, registry, save.buildResult()));
        helper.assertTrue(loaded.wolfVariant().is(WolfVariants.RUSTY) && !loaded.presentationFleeing(),
            "reload must retain the coat and clear the transient flight cue");
        loaded.discard();

        feral.getNavigation().stop();
        LycanPackRuntime.tickForObservation(feral, helper.getLevel(), NIGHT, false);
        helper.assertFalse(feral.presentationFleeing(), "stopping the route ends flight before the next decision");
        helper.assertValueEqual(feral.getBbHeight(), 1.8F, "stopping restores standing height");
        helper.assertValueEqual(feral.getEyeHeight(), standingEye, "stopping restores eye height");
        helper.assertTrue(feral.getX() == x && feral.getZ() == z, "changing stance does not move the lycan sideways");

        feral.setPresentationFleeing(true);
        helper.setBlock(start.above(), Blocks.STONE_SLAB.defaultBlockState().setValue(
            net.minecraft.world.level.block.SlabBlock.TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP
        ));
        LycanPackRuntime.tickForObservation(feral, helper.getLevel(), NIGHT, false);
        helper.assertTrue(feral.presentationFleeing() && feral.getBbHeight() == 1.25F,
            "a stopped lycan stays low under a half-block ceiling");
        helper.assertTrue(feral.getX() == x && feral.getZ() == z, "the lycan must not slide out from under the slab");
        helper.setBlock(start.above(), Blocks.AIR);
        LycanPackRuntime.tickForObservation(feral, helper.getLevel(), NIGHT, false);
        helper.assertTrue(!feral.presentationFleeing() && feral.getBbHeight() == 1.8F,
            "the lycan stands on the next tick after the ceiling is cleared");
        helper.assertTrue(feral.getX() == x && feral.getZ() == z, "standing in place preserves horizontal position");
    }

    private static long farFuture(final LycanPackState state) {
        return LycanPackRules.saturatingAdd(
            state.needs().lastNeedUpdateAt(), LycanPackRules.MAX_ELAPSED_RECONCILE_TICKS - 4_000L
        );
    }

    private static LycanPackState makeDue(final LycanPackState state) {
        final long far = farFuture(state);
        return state.withCadence(new LycanPackState.Cadence(
            0L, 0L, far, far, -1_000_000L, far, 0, 0L
        ));
    }

    private static WerewolfEntity spawnLycan(
        final FixtureScope fixture,
        final String id,
        final BlockPos position
    ) {
        final WerewolfEntity lycan = (WerewolfEntity) fixture.spawn(
            ModEntities.ALL.get(id).get(), position, EntitySpawnReason.EVENT
        );
        fixture.helper.assertValueEqual(lycan.creatureKind(), CreatureKind.WEREWOLF,
            "the registered lycan kind must remain exact");
        return lycan;
    }

    private static final class FixtureScope implements AutoCloseable {
        private final GameTestHelper helper;
        private final List<Entity> entities = new ArrayList<>();
        private final List<Runnable> cleanupActions = new ArrayList<>();
        private boolean closed;

        private FixtureScope(final GameTestHelper helper) {
            this.helper = helper;
        }

        private <T extends Entity> T spawn(
            final EntityType<T> type,
            final BlockPos position,
            final EntitySpawnReason reason
        ) {
            return track(helper.spawn(type, position, reason));
        }

        private <T extends Entity> T track(final T entity) {
            entities.add(entity);
            return entity;
        }

        private ServerPlayer connectedPlayer(final BlockPos position) {
            final ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
            final net.minecraft.network.Connection connection =
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
            new io.netty.channel.embedded.EmbeddedChannel(connection);
            final net.minecraft.server.network.CommonListenerCookie cookie =
                net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false);
            helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
            player.setGameMode(GameType.SURVIVAL);
            final BlockPos absolute = helper.absolutePos(position);
            player.teleportTo(absolute.getX() + 0.5D, absolute.getY(), absolute.getZ() + 0.5D);
            return track(player);
        }

        private void onClose(final Runnable action) {
            cleanupActions.add(action);
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            entities.forEach(GameTestMockPlayers::release);
            entities.clear();
            cleanupActions.forEach(Runnable::run);
            cleanupActions.clear();
        }
    }
}
