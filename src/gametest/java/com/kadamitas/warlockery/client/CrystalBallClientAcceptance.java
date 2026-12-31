package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.crafting.AltarPowerNetwork;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.item.WaystoneState;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Hold the real Use binding through each forced exit so a second activation cannot hide a stuck camera. */
public final class CrystalBallClientAcceptance implements FabricClientGameTest {
    private static final BlockPos BALL = new BlockPos(0, 100, 0);
    private static final BlockPos TARGET = BALL.east(9);
    private static final Vec3 START = Vec3.atBottomCenterOf(BALL.north(3));
    private static final int USE = InputConstants.MOUSE_BUTTON_RIGHT;

    @Override
    public void runTest(final ClientGameTestContext context) {
        final var input = context.getInput();
        final var original = context.computeOnClient(client -> client.options.getCameraType());
        try {
            try (var world = context.worldBuilder().create()) {
                prepare(context, world);

                beginView(context, world);
                input.releaseMouse(USE);
                awaitReturn(context, world, "release");

                beginView(context, world);
                input.pressKey(InputConstants.KEY_ESCAPE);
                context.waitFor(client -> client.gui.screen() != null, 40);
                context.waitFor(client -> client.getCameraEntity() == client.player && !client.player.isUsingItem()
                    && client.options.getCameraType() == CameraType.THIRD_PERSON_BACK, 20);
                input.releaseMouse(USE);
                input.pressKey(InputConstants.KEY_ESCAPE);
                context.waitFor(client -> client.gui.screen() == null, 40);
                awaitReturn(context, world, "pause menu");

                beginView(context, world);
                // Opening chat would end the view before the command reached the server.
                context.runOnClient(client -> client.player.connection.sendCommand("warlockery camerafix"));
                awaitReturn(context, world, "camera recovery command");
                input.releaseMouse(USE);

                beginView(context, world);
                final var external = context.computeOnClient(client -> {
                    final var camera = new ArmorStand(client.level, START.x, START.y + 1.0, START.z);
                    client.setCameraEntity(camera);
                    return camera;
                });
                context.waitTicks(6);
                check(context.computeOnClient(client -> client.getCameraEntity() == external
                    && !client.player.isUsingItem()), "scrying must yield to another camera");
                input.releaseMouse(USE);
                context.runOnClient(client -> client.setCameraEntity(client.player));
                awaitReturn(context, world, "camera takeover");

                viewLivingTarget(context, world);

                // Closing the singleplayer world with Use still held exercises the real disconnect path.
                beginView(context, world);
            }
            check(context.computeOnClient(client -> client.level == null && client.player == null
                && client.options.getCameraType() == CameraType.THIRD_PERSON_BACK),
                "disconnect must restore the previous perspective");
            System.out.println("WARLOCKERY_CRYSTAL_BALL_PASSED");
        } finally {
            input.releaseMouse(USE);
            context.runOnClient(client -> client.options.setCameraType(original));
        }
    }

    private static void prepare(final ClientGameTestContext context, final TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> {
            final var player = world.getConnection().getServerPlayer();
            final var level = player.level();
            player.setGameMode(GameType.SURVIVAL);
            player.getInventory().clearContent();
            for (final var pos : BlockPos.betweenClosed(BALL.offset(-3, -1, -5), BALL.offset(10, 6, 4))) {
                level.setBlockAndUpdate(pos, pos.getY() < BALL.getY()
                    ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
            }
            final var altar = BALL.offset(4, 0, 2);
            for (final var pos : BlockPos.betweenClosed(altar, altar.offset(2, 0, 1))) {
                level.setBlockAndUpdate(pos, ModBlocks.ALTAR.get().defaultBlockState());
            }
            level.setBlockAndUpdate(altar.above(), ModBlocks.ALL.get("paradox_egg").get().defaultBlockState());
            level.setBlockAndUpdate(BALL, ModBlocks.ALL.get("crystalball").get().defaultBlockState());
            final var stone = new ItemStack(ModItems.ALL.get("ingredient_waystone_bound").get());
            WaystoneState.write(stone, level.dimension().identifier(), TARGET);
            player.setItemInHand(InteractionHand.MAIN_HAND, stone);
            player.inventoryMenu.broadcastChanges();
            player.teleportTo(START.x, START.y, START.z);
            player.setDeltaMovement(Vec3.ZERO);
        });
        world.getConnection().waitForChunksRender();
        world.getConnection().waitForClientboundPackets();
        context.waitTicks(25);
        context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
    }

    private static void viewLivingTarget(final ClientGameTestContext context, final TestSingleplayerContext world) {
        final var sample = world.getServer().computeOnServer(server -> {
            final var player = world.getConnection().getServerPlayer();
            final var mob = EntityTypes.COW.spawn(player.level(), TARGET, EntitySpawnReason.EVENT);
            if (mob == null) throw new AssertionError("a cow must spawn in the test area");
            mob.setNoAi(true);
            final var binding = SympatheticBinding.from(mob);
            final var vial = new ItemStack(ModItems.ALL.get("sympathetic_vial").get());
            binding.write(vial);
            player.setItemInHand(InteractionHand.MAIN_HAND, vial);
            player.inventoryMenu.broadcastChanges();
            return binding;
        });
        context.waitFor(client -> client.level.getEntity(sample.targetId()) != null
            && SympatheticBinding.read(client.player.getMainHandItem()).filter(sample::equals).isPresent(), 60);
        holdUseOnBall(context, world);
        context.waitFor(client -> client.player.isUsingItem() && client.getCameraEntity() != null
            && client.getCameraEntity() == client.level.getEntity(sample.targetId())
            && client.options.getCameraType() == CameraType.FIRST_PERSON, 60);
        world.getServer().runOnServer(server -> {
            final var player = world.getConnection().getServerPlayer();
            check(player.isUsingItem() && player.getCamera() == player && player.position().distanceToSqr(START) < 0.01,
                "a vial must not move the server body");
            player.level().getEntity(sample.targetId()).snapTo(TARGET.south(3), 90.0F, 0.0F);
        });
        context.waitFor(client -> client.getCameraEntity() != null
            && client.getCameraEntity() == client.level.getEntity(sample.targetId())
            && client.getCameraEntity().blockPosition().equals(TARGET.south(3)), 60);
        world.getServer().runOnServer(server -> world.getConnection().getServerPlayer().level()
            .getEntity(sample.targetId()).discard());
        context.waitFor(client -> client.getCameraEntity() == client.player && !client.player.isUsingItem()
            && client.options.getCameraType() == CameraType.THIRD_PERSON_BACK, 60);
        context.waitTicks(8);
        check(context.computeOnClient(client -> !client.options.keyUse.isDown() && !client.player.isUsingItem()
                && client.getCameraEntity() == client.player), "losing a vial target must clear a held Use");
        context.getInput().releaseMouse(USE);
        world.getConnection().waitForServerboundPackets();
        world.getServer().runOnServer(server -> {
            final var player = world.getConnection().getServerPlayer();
            check(!player.isUsingItem() && player.getCamera() == player && player.position().distanceToSqr(START) < 0.01
                && SympatheticBinding.read(player.getMainHandItem()).filter(sample::equals).isPresent(),
                "the reader must stay by the ball and keep the vial after removal");
            final var stone = new ItemStack(ModItems.ALL.get("ingredient_waystone_bound").get());
            WaystoneState.write(stone, player.level().dimension().identifier(), TARGET);
            player.setItemInHand(InteractionHand.MAIN_HAND, stone);
            player.inventoryMenu.broadcastChanges();
        });
        world.getConnection().waitForClientboundPackets();
        System.out.println("WARLOCKERY_VIAL_SMOKE_PASSED");
    }

    private static void holdUseOnBall(final ClientGameTestContext context, final TestSingleplayerContext world) {
        world.getServer().runOnServer(server -> {
            final var level = world.getConnection().getServerPlayer().level();
            final var altar = AltarPowerNetwork.best(level, BALL).orElseThrow();
            altar.receivePower(500);
            check(altar.availablePower() >= 500, "the six-block altar must have power for another view");
        });
        context.runOnClient(client -> {
            final Vec3 delta = Vec3.atCenterOf(BALL).subtract(client.player.getEyePosition());
            client.player.setYRot((float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0));
            client.player.setXRot((float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance())));
        });
        context.waitTicks(5);
        check(context.computeOnClient(client -> client.getCameraEntity() == client.player
            && client.options.getCameraType() == CameraType.THIRD_PERSON_BACK
            && client.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(BALL)),
            "the player must start in third person looking at the Crystal Ball");
        context.getInput().holdMouse(USE);
    }

    private static void beginView(final ClientGameTestContext context, final TestSingleplayerContext world) {
        holdUseOnBall(context, world);
        context.waitFor(client -> client.player.isUsingItem() && client.getCameraEntity() instanceof ArmorStand
            && client.options.getCameraType() == CameraType.FIRST_PERSON, 60);
        final Vec3 expectedLens = Vec3.atBottomCenterOf(TARGET.above(8));
        for (int frame = 0; frame < 8; frame++) {
            context.waitTicks(1);
            check(context.computeOnClient(client -> client.getCameraEntity() instanceof ArmorStand eye
                && eye.getEyePosition().distanceToSqr(expectedLens) < 1.0E-8
                && client.gameRenderer.mainCamera().position().distanceToSqr(expectedLens) < 1.0E-8),
                "the rendered lens must stay eight blocks above the mark, sample " + frame);
        }
        world.getServer().runOnServer(server -> {
            final var player = world.getConnection().getServerPlayer();
            check(player.isUsingItem() && player.getCamera() == player
                && player.position().distanceToSqr(START) < 0.01, "the server body must stay beside the ball");
        });
    }

    private static void awaitReturn(final ClientGameTestContext context, final TestSingleplayerContext world,
                                    final String cause) {
        context.waitFor(client -> client.getCameraEntity() == client.player && !client.player.isUsingItem()
            && client.options.getCameraType() == CameraType.THIRD_PERSON_BACK, 60);
        context.waitTicks(6);
        world.getConnection().waitForServerboundPackets();
        world.getServer().runOnServer(server -> {
            final var player = world.getConnection().getServerPlayer();
            check(!player.isUsingItem() && player.getCamera() == player && player.position().distanceToSqr(START) < 0.01,
                cause + " must end scrying without teleporting or starting another use");
            check(WaystoneState.read(player.getMainHandItem()).orElseThrow().position().equals(TARGET),
                cause + " must preserve the Bound Waystone");
        });
    }

    private static void check(final boolean passed, final String message) {
        if (!passed) throw new AssertionError(message);
    }
}
