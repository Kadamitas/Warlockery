package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.entity.AltarBlockEntity;
import com.kadamitas.warlockery.item.divination.ScryingEye;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestAltars;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class VialScryingGameTests {
    private VialScryingGameTests() {}

    public static void vialViewsFollowAndReleaseOnLogout(final GameTestHelper helper) {
        final var altarPos = new BlockPos(4, 1, 4);
        GameTestAltars.place(helper, altarPos);
        helper.setBlock(altarPos.above(), ModBlocks.ALL.get("paradox_egg").get());
        final var ballPos = new BlockPos(7, 1, 6);
        helper.setBlock(ballPos.below(), Blocks.STONE);
        helper.setBlock(ballPos, ModBlocks.ALL.get("crystalball").get());
        helper.runAfterDelay(165, () -> {
            final var level = helper.getLevel();
            final var altar = helper.getBlockEntity(altarPos, AltarBlockEntity.class);
            altar.consumePower(altar.availablePower());
            final var reader = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
            final var ball = helper.absolutePos(ballPos);
            final var start = Vec3.atBottomCenterOf(ball.north(2));
            reader.setPos(start);
            final var hit = new BlockHitResult(Vec3.atCenterOf(ball), Direction.NORTH, ball, false);
            final var vial = new ItemStack(ModItems.ALL.get("sympathetic_vial").get());
            reader.setItemInHand(InteractionHand.MAIN_HAND, vial);
            final Runnable use = () -> reader.gameMode.useItemOn(reader, level, vial, InteractionHand.MAIN_HAND, hit);
            final var view = new ScryingEye();
            altar.receivePower(500);
            use.run();
            helper.assertTrue(!reader.isUsingItem() && altar.getPower() == 500, "empty vial cannot spend power");
            SympatheticBinding.from(reader).write(vial);
            reader.setShiftKeyDown(true);
            use.run();
            final var eye = view.update(reader, reader);
            helper.assertTrue(eye != null && eye != reader && eye.getXRot() == 90.0F && eye.getEyeY() == start.y() + 8.0
                && reader.getUseItemRemainingTicks() == 1200 && altar.getPower() == 0, "crouch-use starts the fixed eight-block self view");
            reader.releaseUsingItem();
            reader.setShiftKeyDown(false);
            helper.assertTrue(view.update(reader, eye) == reader && !view.active(), "release returns to the reader");

            final var mob = helper.spawn(EntityTypes.COW, new BlockPos(8, 2, 8));
            track(reader, mob);
            SympatheticBinding.from(mob).write(vial);
            use.run();
            helper.assertFalse(reader.isUsingItem(), "unpowered ball cannot show a living target");
            altar.receivePower(500);
            use.run();
            helper.assertTrue(view.update(reader, reader) == mob && altar.getPower() == 0, "look through the sampled mob");
            final var moved = mob.position().add(0.25, 0, 0);
            mob.setPos(moved);
            helper.assertTrue(view.update(reader, mob) == mob && mob.position().equals(moved), "the view follows without moving the mob");
            mob.setInvisible(true);
            vial.onUseTick(level, reader, 1199);
            helper.assertTrue(!reader.isUsingItem() && view.update(reader, mob) == reader, "an invisible target cancels the view");
            mob.setInvisible(false);
            reader.startUsingItem(InteractionHand.MAIN_HAND);
            helper.assertTrue(view.update(reader, reader) == mob, "visible mob can be seen again");
            reader.setChunkTrackingView(ChunkTrackingView.EMPTY);
            vial.onUseTick(level, reader, 1198);
            helper.assertTrue(!reader.isUsingItem() && view.update(reader, mob) == reader, "loss of chunk tracking ends the view");
            mob.discard();
            altar.receivePower(500);
            use.run();
            helper.assertTrue(!reader.isUsingItem() && altar.getPower() == 500, "removed target never spends power");

            // Disconnect this second player here, instead of relying on the normal end-of-test teardown.
            final var subject = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
            final var connection = new Connection(PacketFlow.SERVERBOUND);
            final var channel = new EmbeddedChannel(connection);
            level.getServer().getPlayerList().placeNewPlayer(connection, subject,
                CommonListenerCookie.createInitial(subject.getGameProfile(), false));
            try {
                subject.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
                subject.setGameMode(GameType.SURVIVAL);
                subject.setPos(start.add(2, 0, 0));
                track(reader, subject);
                SympatheticBinding.from(subject).write(vial);
                use.run();
                helper.assertTrue(view.update(reader, reader) == subject && altar.getPower() == 0,
                    "look through a connected player");
            } finally {
                GameTestMockPlayers.disconnect(subject);
                channel.finishAndReleaseAll();
            }
            vial.onUseTick(level, reader, 1199);
            helper.assertTrue(!reader.isUsingItem() && view.update(reader, subject) == reader && !view.active(),
                "target logout ends both item use and camera ownership");
            helper.assertTrue(reader.getCamera() == reader && reader.position().equals(start) && vial.getCount() == 1
                && SympatheticBinding.read(vial).orElseThrow().targets(subject), "server body, vial and sample remain intact");
            helper.succeed();
        });
    }

    private static void track(final ServerPlayer reader, final LivingEntity target) {
        // Mock network clients do not acknowledge chunks. Mark this one as sent and refresh vanilla pairing.
        reader.setChunkTrackingView(ChunkTrackingView.of(reader.chunkPosition(), 2));
        reader.connection.chunkSender.dropChunk(reader, target.chunkPosition());
        reader.level().getChunkSource().chunkMap.move(reader);
    }
}
