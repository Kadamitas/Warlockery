package com.kadamitas.warlockery.dream;

import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.ritual.RitualManager;
import com.kadamitas.warlockery.util.GameTestCleanup;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

public final class SpiritWorldGameTests {
    private SpiritWorldGameTests() {
    }

    public static void carryInAndExportsRestoreWithoutDuplication(final GameTestHelper helper) {
        final ServerPlayer player = connectedSurvivalPlayer(helper);
        final ItemStack needle = new ItemStack(ModItems.ALL.get("ingredient_icy_needle").get(), 2);
        final ItemStack cotton = new ItemStack(ModItems.ALL.get("somniancotton").get());
        player.getInventory().setItem(0, needle);
        player.getInventory().setItem(1, new ItemStack(Items.IRON_INGOT, 3));
        player.getInventory().setItem(2, cotton);
        helper.assertTrue(SpiritWorldRuntime.enter(player, false).entered(), "dream entry must succeed");
        helper.assertValueEqual(count(player, ModItems.ALL.get("ingredient_icy_needle").get()), 2,
            "Icy Needles carried into the dream");
        helper.assertValueEqual(count(player, Items.IRON_INGOT), 0, "ordinary inventory hidden in dream");
        helper.assertValueEqual(count(player, ModItems.ALL.get("somniancotton").get()), 0,
            "Waking cotton stays with the sleeping body");
        player.getInventory().getItem(0).shrink(1);
        player.getInventory().add(new ItemStack(ModItems.ALL.get("ingredient_disturbed_cotton").get()));
        player.getInventory().add(new ItemStack(Items.DIAMOND));
        player.getInventory().add(new ItemStack(ModItems.ALL.get("brew_flowing_spirit").get()));
        player.getInventory().add(new ItemStack(ModItems.ALL.get("bucketspirit").get()));
        player.getInventory().add(new ItemStack(ModItems.ALL.get("ingredient_subdued_spirit").get()));
        helper.assertTrue(SpiritWorldRuntime.wake(player, SpiritWorldRules.WakeCause.RETURN_PORTAL),
            "wake must restore inventory");
        helper.assertValueEqual(count(player, Items.IRON_INGOT), 3, "original items restored");
        helper.assertValueEqual(count(player, ModItems.ALL.get("somniancotton").get()), 1,
            "original cotton restored once");
        helper.assertValueEqual(count(player, ModItems.ALL.get("ingredient_icy_needle").get()), 1,
            "only the unspent carried needle returned");
        helper.assertValueEqual(count(player, ModItems.ALL.get("ingredient_disturbed_cotton").get()), 1,
            "documented dream export returned");
        helper.assertValueEqual(count(player, Items.DIAMOND), 0, "unapproved dream loot filtered out");
        helper.assertValueEqual(count(player, ModItems.ALL.get("ingredient_subdued_spirit").get()), 1,
            "the native Spirit creature drop is exportable");
        helper.assertValueEqual(count(player, ModItems.ALL.get("brew_flowing_spirit").get()), 1,
            "one sealed brew returns for the Hollow Tears recipe");
        helper.assertValueEqual(count(player, ModItems.ALL.get("bucketspirit").get()), 0,
            "loose spirit fluid stays in the dream");
        helper.succeed();
    }

    public static void manifestationKeepsOneBodyAndSeparatesBoundaryInventories(final GameTestHelper helper) {
        final ServerPlayer player = connectedSurvivalPlayer(helper);
        final ServerLevel source = player.level();
        player.getInventory().setItem(4, new ItemStack(Items.IRON_INGOT, 3));
        helper.assertTrue(SpiritWorldRuntime.enter(player, false).entered(), "dream entry must succeed");
        final var session = SpiritWorldState.read(player).orElseThrow();
        final Entity body = source.getEntity(session.body());
        player.getInventory().add(new ItemStack(Items.DIAMOND, 2));
        player.getInventory().add(new ItemStack(ModItems.ALL.get("somniancotton").get(), 3));
        player.getInventory().add(new ItemStack(ModItems.ALL.get("ingredient_subdued_spirit").get()));
        final BlockPos portal = player.blockPosition().offset(5, 0, 0);
        for (BlockPos pos : BlockPos.betweenClosed(portal.offset(-2, -1, -2), portal.offset(2, 2, 2))) {
            source.setBlockAndUpdate(pos, pos.getY() == portal.getY() - 1
                ? net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()
                : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        }
        SpiritManifestationState.grant(player, source.getServer().getTickCount() + 1000);
        helper.assertTrue(com.kadamitas.warlockery.ritual.ManifestationRuntime.enterPortal(player, portal),
            "granted dreamer may manifest");
        helper.assertTrue(source.getEntity(session.body()) == body && body.isAlive(),
            "manifestation must retain the same original sleeping body");
        helper.assertValueEqual(count(player, Items.DIAMOND), 0, "dream mining loot stays in dream escrow");
        helper.assertValueEqual(count(player, ModItems.ALL.get("somniancotton").get()), 0, "cotton stays with the dream inventory");
        helper.assertValueEqual(count(player, ModItems.ALL.get("ingredient_subdued_spirit").get()), 0,
            "manifestation leaves subdued spirits in the dream");
        player.getInventory().add(new ItemStack(Items.COBBLESTONE, 4));
        helper.assertTrue(com.kadamitas.warlockery.ritual.ManifestationRuntime.returnToSpiritWorld(player,
            com.kadamitas.warlockery.ritual.ManifestationRuntime.ReturnCause.PORTAL), "manifestation returns");
        helper.assertTrue(source.getEntity(session.body()) == body && body.isAlive(),
            "return to dreaming keeps the original body");
        helper.assertValueEqual(count(player, Items.COBBLESTONE), 0, "waking building materials do not enter the dream");
        helper.assertValueEqual(count(player, Items.DIAMOND), 2, "dream inventory restores once");
        helper.assertValueEqual(count(player, ModItems.ALL.get("somniancotton").get()), 3, "cotton is not duplicated");
        helper.assertValueEqual(count(player, ModItems.ALL.get("ingredient_subdued_spirit").get()), 1,
            "returning to the dream restores the withheld subdued spirit");
        helper.assertTrue(SpiritWorldRuntime.wake(player, SpiritWorldRules.WakeCause.RETURN_PORTAL), "final wake succeeds");
        helper.assertValueEqual(count(player, Items.IRON_INGOT), 3, "original waking inventory restores once");
        helper.assertTrue(source.getEntity(session.body()) == null, "final wake cleans up the body");
        helper.succeed();
    }

    public static void canceledExternalTransferRestoresBodyPortalAndInventory(final GameTestHelper helper) {
        final ServerPlayer player = connectedSurvivalPlayer(helper);
        final ServerLevel source = player.level();
        player.getInventory().clearContent();
        player.getInventory().setItem(0, new ItemStack(ModItems.ALL.get("ingredient_icy_needle").get(), 2));
        player.getInventory().setItem(4, new ItemStack(Items.IRON_INGOT, 3));
        player.getInventory().setSelectedSlot(4);
        final var original = player.position();
        final java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> blocks = new java.util.HashMap<>();
        BlockPos.betweenClosedStream(player.blockPosition().offset(-8, -8, -8),
            player.blockPosition().offset(8, 8, 8)).forEach(pos -> blocks.put(pos.immutable(), source.getBlockState(pos)));
        helper.assertTrue(SpiritWorldRuntime.beginExternalTransfer(player).entered(),
            "transaction preparation runs before the native transfer");
        final var session = SpiritWorldState.read(player).orElseThrow();
        helper.assertTrue(source.getEntity(session.body()) != null, "preparation created a linked body");
        SpiritWorldRuntime.finishExternalTransfer(player, false);
        helper.assertFalse(SpiritWorldRuntime.isDreaming(player), "canceled transfer clears the prepared session");
        helper.assertTrue(source.getEntity(session.body()) == null, "canceled transfer removes its body");
        helper.assertValueEqual(player.position(), original, "preparation did not move the source player");
        helper.assertValueEqual(player.getInventory().getSelectedSlot(), 4, "selected slot restored");
        helper.assertValueEqual(count(player, Items.IRON_INGOT), 3, "escrow restored exactly once");
        helper.assertValueEqual(count(player, ModItems.ALL.get("ingredient_icy_needle").get()), 2,
            "carried items restored exactly once");
        helper.assertTrue(blocks.entrySet().stream().allMatch(entry ->
            source.getBlockState(entry.getKey()).equals(entry.getValue())), "canceled transfer restores replaced portal terrain");
        SpiritWorldRuntime.recoverPendingTransfer(player);
        helper.assertValueEqual(count(player, Items.IRON_INGOT), 3, "later recovery cannot replay inventory restoration");
        helper.succeed();
    }

    public static void canceledExternalExitRestoresTheDreamInventory(final GameTestHelper helper) {
        final ServerPlayer player = connectedSurvivalPlayer(helper);
        helper.assertTrue(SpiritWorldRuntime.enter(player, false).entered(), "dream entry must succeed");
        final var bodyId = SpiritWorldState.read(player).orElseThrow().body();
        player.getInventory().clearContent();
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 32));
        player.getInventory().setItem(1, new ItemStack(ModItems.ALL.get("somniancotton").get(), 3));
        SpiritWorldRuntime.beginExternalExit(player);
        helper.assertValueEqual(count(player, Items.DIAMOND), 0, "PRE removes mining resources before native departure");
        helper.assertValueEqual(count(player, ModItems.ALL.get("somniancotton").get()), 3, "PRE retains allowed exports");
        SpiritWorldRuntime.finishExternalTransfer(player, false);
        helper.assertValueEqual(count(player, Items.DIAMOND), 32, "failed departure restores all dream possessions");
        helper.assertValueEqual(count(player, ModItems.ALL.get("somniancotton").get()), 3, "failed departure does not copy exports");
        helper.assertValueEqual(SpiritWorldState.read(player).orElseThrow().body(), bodyId, "canceled departure retains the same body");
        SpiritWorldRuntime.wake(player, SpiritWorldRules.WakeCause.RETURN_PORTAL);
        helper.succeed();
    }

    public static void canceledBoundaryDoesNotReplayDroppedOrConsumedItems(final GameTestHelper helper) {
        final ServerPlayer player = connectedSurvivalPlayer(helper);
        helper.assertTrue(SpiritWorldRuntime.enter(player, false).entered(), "dream entry");
        final var cotton = ModItems.ALL.get("somniancotton").get();
        player.getInventory().clearContent();
        player.getInventory().setItem(0, new ItemStack(cotton, 3));
        player.getInventory().setItem(1, new ItemStack(Items.DIAMOND, 4));
        SpiritWorldRuntime.beginExternalExit(player);
        final var dropped = player.drop(player.getInventory().getItem(0).split(1), false, net.minecraft.util.Prediction.SERVER_ONLY);
        player.getInventory().getItem(0).shrink(1);
        player.getInventory().setItem(2, new ItemStack(Items.STICK, 2));
        SpiritWorldRuntime.finishExternalTransfer(player, false);
        helper.assertValueEqual(count(player, cotton), 1, "rollback retains current cotton without replaying dropped or consumed units");
        helper.assertTrue(dropped != null && dropped.getItem().is(cotton) && dropped.getItem().getCount() == 1,
            "one legitimately dropped cotton remains on source ground");
        helper.assertValueEqual(count(player, Items.DIAMOND), 4, "withheld dream items restore exactly once");
        helper.assertValueEqual(count(player, Items.STICK), 2, "new items acquired during pending cancellation are retained");
        SpiritWorldRuntime.recoverPendingTransfer(player);
        helper.assertValueEqual(count(player, cotton), 1, "later recovery does not replay completed rollback");
        SpiritWorldRuntime.wake(player, SpiritWorldRules.WakeCause.RETURN_PORTAL);
        helper.succeed();
    }

    public static void fatalDreamDamageWakesBeforeDeath(final GameTestHelper helper) {
        final ServerPlayer player = connectedSurvivalPlayer(helper);
        helper.assertTrue(SpiritWorldRuntime.enter(player, false).entered(), "dream entry must succeed");
        player.setHealth(4.0F);
        player.damageCooldownTime = 0;
        player.hurtServer(player.level(), player.damageSources().magic(), 20.0F);
        helper.runAfterDelay(3, () -> {
            helper.assertFalse(SpiritWorldRuntime.isDreaming(player), "fatal dream damage must wake the player");
            helper.assertTrue(player.isAlive() && player.getHealth() >= 1.0F,
                "fatal dream damage must not kill the waking body");
            helper.succeed();
        });
    }

    public static void spiritWorldInhibitsEveryCircleRitual(final GameTestHelper helper) {
        final ServerPlayer player = connectedSurvivalPlayer(helper);
        helper.assertTrue(SpiritWorldRuntime.enter(player, false).entered(), "dream entry must succeed");
        final var options = RitualManager.INSTANCE.options(player.level(), player.blockPosition(), player);
        helper.assertFalse(options.isEmpty(), "ritual catalog must remain inspectable in the Spirit World");
        helper.assertTrue(options.stream().allMatch(option -> !option.ready()),
            "no Circle Magic option may be ready in the Spirit World");
        helper.assertTrue(options.stream().allMatch(option -> option.requirements().stream().anyMatch(requirement ->
            requirement.label().equals("spirit_world_circle_magic") && !requirement.met()
        )), "every ritual diagnostic must report the Spirit World boundary");
        SpiritWorldRuntime.wake(player, SpiritWorldRules.WakeCause.RETURN_PORTAL);
        helper.succeed();
    }

    private static int count(final ServerPlayer player, final net.minecraft.world.item.Item item) {
        return java.util.stream.IntStream.range(0, player.getInventory().getContainerSize())
            .map(slot -> player.getInventory().getItem(slot).is(item)
                ? player.getInventory().getItem(slot).getCount()
                : 0)
            .sum();
    }

    private static ServerPlayer connectedSurvivalPlayer(final GameTestHelper helper) {
        return connectedSurvivalPlayer(helper, true);
    }

    private static ServerPlayer connectedSurvivalPlayer(final GameTestHelper helper, final boolean alias) {
        final var server = helper.getLevel().getServer();
        final java.util.UUID id = java.util.UUID.randomUUID();
        final ServerPlayer player = new ServerPlayer(server, helper.getLevel(),
            new com.mojang.authlib.GameProfile(id, "spirit_" + id.toString().substring(0, 8)),
            net.minecraft.server.level.ClientInformation.createDefault());
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        final EmbeddedChannel channel = new EmbeddedChannel(connection);
        final CommonListenerCookie cookie = CommonListenerCookie.createInitial(player.getGameProfile(), false);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        server.getConnection().getConnections().add(connection);
        GameTestCleanup.add(helper, passed -> {
            server.getConnection().getConnections().remove(connection);
            channel.finishAndReleaseAll();
        });
        player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        player.setGameMode(GameType.SURVIVAL);
        final BlockPos position = helper.absolutePos(new BlockPos(1, 2, 1));
        player.teleportTo(position.getX() + 0.5, position.getY(), position.getZ() + 0.5);
        if (alias) SpiritWorldRuntime.useGameTestDestination(player);
        return GameTestMockPlayers.autoDisconnect(helper, player);
    }
}
