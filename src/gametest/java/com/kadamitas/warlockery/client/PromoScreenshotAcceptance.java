package com.kadamitas.warlockery.client;

import com.google.gson.GsonBuilder;
import com.kadamitas.warlockery.magic.InfernalPower;
import com.kadamitas.warlockery.magic.MagicPath;
import com.kadamitas.warlockery.magic.MagicPathState;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.ritual.ChalkCircleLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.platform.InputConstants;

/**
 * Stages four promotional scenes with the live creature, block and spell rendering and captures them
 * at 1920x1080 with the HUD hidden: a Circle Mage rite at dusk, werewolves facing a vampire court,
 * a player casting an Infernal fireball, and Naamah with her imp in the Nether. Capture is the
 * deliverable; nothing here proves behavior.
 */
public final class PromoScreenshotAcceptance implements FabricClientGameTest {
    private static final Map<String, Object> report = new LinkedHashMap<>();
    private static final List<String> screenshots = new ArrayList<>();
    private static final List<String> failures = new ArrayList<>();
    private Path evidence;
    private TestSingleplayerContext world;
    private ResourceKey<Level> dimension = Level.OVERWORLD;

    @Override
    public void runTest(final ClientGameTestContext context) {
        evidence = ClientEvidence.root()
            .resolve("promo").resolve(UUID.randomUUID().toString());
        report.put("scope", "Promotional captures of live rendering; staged no-AI creatures, staged builds, spectator/third-person camera only.");
        report.put("screenshots", screenshots);
        report.put("failures", failures);
        final int originalFov = context.computeOnClient(client -> client.options.fov().get());
        try {
            Files.createDirectories(evidence);
            context.getInput().resizeWindow(1920, 1080);
            context.runOnClient(client -> { client.options.fov().set(70); client.options.guiScale().set(3); client.resizeGui(); });
            try (var created = context.worldBuilder().create()) {
                world = created;
                prepare(context);
                scene("circle", () -> circleRite(context));
                scene("arena", () -> arena(context));
                scene("casting", () -> casting(context));
                scene("nether", () -> nether(context));
            } finally {
                world = null;
            }
            write();
            check(failures.isEmpty(), String.join("; ", failures));
            System.out.println("WARLOCKERY_PROMO_CAPTURED " + evidence);
        } catch (Throwable failure) {
            throw new AssertionError("Promo evidence: " + evidence, failure);
        } finally {
            context.runOnClient(client -> { client.options.fov().set(originalFov); client.options.setCameraType(CameraType.FIRST_PERSON); });
            if (context.computeOnClient(client -> client.gui.hud.isHidden())) context.getInput().pressKey(InputConstants.KEY_F1);
        }
    }

    private interface Scene { void run() throws Exception; }

    private void scene(final String name, final Scene scene) throws Exception {
        try {
            scene.run();
            report.put(name, "CAPTURED");
        } catch (Throwable failure) {
            report.put(name, "FAILED: " + failure);
            failures.add(name + ": " + failure);
        }
        write();
    }

    private void prepare(final ClientGameTestContext context) {
        world.getServer().runOnServer(server -> {
            server.setDifficulty(Difficulty.NORMAL, true);
            for (String command : List.of("gamerule doMobSpawning false", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
                "gamerule doFireTick false", "gamerule mobGriefing false", "weather clear", "time set 12700")) {
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
            }
            final var player = world.getConnection().getServerPlayer();
            player.setGameMode(GameType.SPECTATOR);
            player.getInventory().clearContent();
            player.removeAllEffects();
        });
        world.getConnection().waitForClientboundPackets();
        if (!context.computeOnClient(client -> client.gui.hud.isHidden())) context.getInput().pressKey(InputConstants.KEY_F1);
    }

    // ------------------------------------------------------------------ scene 1: circle mages at a rite
    private void circleRite(final ClientGameTestContext context) throws Exception {
        final int ox = 0, oz = 0;
        world.getServer().runOnServer(server -> {
            final ServerLevel level = server.overworld();
            hall(level, ox, oz);
            level.setBlockAndUpdate(new BlockPos(ox, 100, oz), state("circle"));
            final BlockPos center = new BlockPos(ox, 100, oz);
            for (BlockPos offset : ChalkCircleLayout.Size.LARGE.offsets()) level.setBlockAndUpdate(center.offset(offset), state("circleglyphritual"));
            for (BlockPos offset : ChalkCircleLayout.Size.MEDIUM.offsets()) level.setBlockAndUpdate(center.offset(offset), state("circleglyph_veil"));
            level.setBlockAndUpdate(new BlockPos(ox, 100, oz - 11), state("abyssal_stone"));
            level.setBlockAndUpdate(new BlockPos(ox, 101, oz - 11), state("abyssal_stone"));
            for (int i = 0; i < 8; i++) {
                final double angle = Math.PI * 2 * i / 8 + Math.PI / 8;
                final double x = ox + .5 + Math.cos(angle) * 8.5, z = oz + .5 + Math.sin(angle) * 8.5;
                place(level, "circle_mage", x, 100, z, ox + .5, oz + .5);
            }
        });
        capture(context, "01-circle-rite", new Vec3(ox - 6.5, 103.2, oz + 9.0), new Vec3(ox + 1.5, 100.6, oz - 2.5));
        capture(context, "01b-circle-rite-low", new Vec3(ox - 10.5, 102.2, oz + 6.5), new Vec3(ox + 2.5, 101.0, oz - 1.5));
        clearEntities(server -> server.overworld(), ox, oz);
    }

    // ------------------------------------------------------------------ scene 2: werewolves against the vampire court
    private void arena(final ClientGameTestContext context) throws Exception {
        final int ox = 120, oz = 0;
        world.getServer().runOnServer(server -> {
            final ServerLevel level = server.overworld();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set 5000");
            for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(ox - 16, 99, oz - 16), new BlockPos(ox + 16, 112, oz + 16))) {
                level.setBlockAndUpdate(pos, pos.getY() == 99 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.AIR.defaultBlockState());
            }
            for (int x = ox - 16; x <= ox + 16; x++) for (int y = 100; y <= 104; y++) {
                final boolean pillar = Math.abs(x - ox) == 5 || Math.abs(x - ox) == 12;
                level.setBlockAndUpdate(new BlockPos(x, y, oz - 8), (pillar ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS).defaultBlockState());
            }
            for (int[] pillar : new int[][] {{-1, -6}, {2, -5}, {-8, 2}, {8, -1}}) {
                level.setBlockAndUpdate(new BlockPos(ox + pillar[0], 100, oz + pillar[1]), Blocks.COBBLESTONE.defaultBlockState());
                level.setBlockAndUpdate(new BlockPos(ox + pillar[0], 101, oz + pillar[1]), Blocks.COBBLESTONE.defaultBlockState());
            }
            final double[][] wolves = {{-3.5, -3.5}, {-5.0, -1.0}, {-3.5, 1.5}, {-5.5, 3.5}};
            for (double[] w : wolves) place(level, "werewolf", ox + w[0], 100, oz + w[1], ox + 4.5, oz + w[1]);
            final double[][] court = {{3.5, -3.5}, {5.0, -1.0}, {3.5, 1.5}, {5.5, 3.5}};
            int index = 0;
            for (double[] v : court) place(level, index++ == 3 ? "blood_thrall" : "vampire", ox + v[0], 100, oz + v[1], ox - 4.5, oz + v[1]);
        });
        capture(context, "02-arena", new Vec3(ox + .5, 102.1, oz + 8.5), new Vec3(ox + .5, 100.9, oz - 1.0));
        capture(context, "02b-arena-wolves", new Vec3(ox + 1.5, 101.8, oz + 6.0), new Vec3(ox - 4.5, 101.0, oz - 0.5));
        capture(context, "02c-arena-court", new Vec3(ox - 0.5, 101.8, oz + 6.0), new Vec3(ox + 4.5, 101.0, oz - 0.5));
        clearEntities(server -> server.overworld(), ox, oz);
    }

    // ------------------------------------------------------------------ scene 3: a player casting an Infernal fireball
    private void casting(final ClientGameTestContext context) throws Exception {
        final int ox = 240, oz = 0;
        world.getServer().runOnServer(server -> {
            final ServerLevel level = server.overworld();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set 12700");
            hall(level, ox, oz);
            level.setBlockAndUpdate(new BlockPos(ox, 100, oz - 4), state("circle"));
            for (BlockPos offset : ChalkCircleLayout.Size.SMALL.offsets()) level.setBlockAndUpdate(new BlockPos(ox, 100, oz - 4).offset(offset), state("circleglyphinfernal"));
            place(level, "werewolf", ox + .5, 100, oz - 9.5, ox + .5, oz + 6.5);
            place(level, "hellhound", ox - 3.5, 100, oz - 8.5, ox + .5, oz + 6.5);
            final ServerPlayer player = world.getConnection().getServerPlayer();
            player.setGameMode(GameType.CREATIVE);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, new ItemStack(ModItems.ALL.get("arcane_focus").get()));
            player.getInventory().setSelectedSlot(0);
            player.containerMenu.broadcastChanges();
            MagicPathState.grantPermanent(player, MagicPath.INFERNAL);
            MagicPathState.recharge(player, MagicPath.INFERNAL, 1000);
            FocusFollowUpClientAcceptance.stagePower(player, InfernalPower.FIRE);
            player.teleportTo(level, ox + .5, 100, oz + 6.5, Set.of(), 180, 0, true);
            player.setDeltaMovement(Vec3.ZERO);
        });
        world.getConnection().waitForClientboundPackets();
        world.getConnection().waitForChunksRender();
        for (int i = 0; i < 100 && world.getServer().computeOnServer(server -> awaitingTeleport(world.getConnection().getServerPlayer())); i++) context.waitTicks(1);
        context.waitFor(client -> client.player != null && client.player.getMainHandItem().is(ModItems.ALL.get("arcane_focus").get()), 100);
        context.runOnClient(client -> { client.player.setYRot(180); client.player.setXRot(-3); });
        context.waitTicks(5);
        check(context.computeOnClient(client -> client.hitResult != null && client.hitResult.getType() == HitResult.Type.MISS), "Focus aims at open air above the werewolf");
        context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        context.waitTicks(10);
        // The third-person camera sits on the look axis, so a fireball straight ahead hides behind the
        // caster's head; turning the caster right after the cast swings the camera off that axis.
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        context.waitTicks(1);
        context.runOnClient(client -> { client.player.setYRot(215); client.player.setXRot(-8); });
        world.getServer().runOnServer(server -> world.getConnection().getServerPlayer().clearFire());
        context.waitTicks(1);
        shot(context, "03-casting");
        context.waitTicks(2);
        world.getServer().runOnServer(server -> world.getConnection().getServerPlayer().clearFire());
        shot(context, "03b-casting-later");
        context.waitTicks(30);
        context.runOnClient(client -> { client.player.setYRot(180); client.player.setXRot(-3); });
        context.waitTicks(5);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        context.waitTicks(1);
        context.runOnClient(client -> { client.player.setYRot(145); client.player.setXRot(-8); });
        world.getServer().runOnServer(server -> world.getConnection().getServerPlayer().clearFire());
        context.waitTicks(2);
        shot(context, "03c-casting-left");
        context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
        world.getServer().runOnServer(server -> {
            final ServerPlayer player = world.getConnection().getServerPlayer();
            player.setGameMode(GameType.SPECTATOR);
            player.getInventory().clearContent();
        });
        clearEntities(server -> server.overworld(), ox, oz);
    }

    // ------------------------------------------------------------------ scene 4: Naamah and her imp in the Nether
    private void nether(final ClientGameTestContext context) throws Exception {
        final int ox = 0, oz = 0;
        world.getServer().runOnServer(server -> {
            final ServerLevel level = server.getLevel(Level.NETHER);
            check(level != null, "Nether exists");
            for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(ox - 14, 99, oz - 14), new BlockPos(ox + 14, 112, oz + 14))) {
                final boolean checker = (Math.floorDiv(pos.getX() - ox, 2) + Math.floorDiv(pos.getZ() - oz, 2)) % 2 == 0;
                level.setBlockAndUpdate(pos, pos.getY() != 99 ? Blocks.AIR.defaultBlockState()
                    : (checker ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.NETHER_BRICKS).defaultBlockState());
            }
            for (int x = ox - 14; x <= ox + 14; x++) for (int y = 100; y <= 112; y++) {
                level.setBlockAndUpdate(new BlockPos(x, y, oz - 12), (y % 4 == 0 && x % 3 == 0 ? Blocks.RED_NETHER_BRICKS : Blocks.NETHER_BRICKS).defaultBlockState());
                if (y >= 108) level.setBlockAndUpdate(new BlockPos(x, y, oz + 14), Blocks.NETHERRACK.defaultBlockState());
            }
            for (int z = oz - 12; z <= oz + 14; z++) for (int y = 100; y <= 112; y++) {
                level.setBlockAndUpdate(new BlockPos(ox - 14, y, z), Blocks.NETHERRACK.defaultBlockState());
                level.setBlockAndUpdate(new BlockPos(ox + 14, y, z), Blocks.NETHERRACK.defaultBlockState());
            }
            // lava trench along the back wall, rimmed by nether bricks so the sources stay put
            for (int x = ox - 9; x <= ox + 9; x++) {
                level.setBlockAndUpdate(new BlockPos(x, 100, oz - 11), Blocks.NETHER_BRICKS.defaultBlockState());
                level.setBlockAndUpdate(new BlockPos(x, 100, oz - 9), Blocks.NETHER_BRICKS.defaultBlockState());
                level.setBlockAndUpdate(new BlockPos(x, 100, oz - 10), Blocks.LAVA.defaultBlockState());
            }
            level.setBlockAndUpdate(new BlockPos(ox - 10, 100, oz - 10), Blocks.NETHER_BRICKS.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(ox + 10, 100, oz - 10), Blocks.NETHER_BRICKS.defaultBlockState());
            for (int[] glow : new int[][] {{-6, 4}, {6, 4}, {-6, -6}, {6, -6}, {0, 3}, {-3, -2}, {3, -2}}) {
                level.setBlockAndUpdate(new BlockPos(ox + glow[0], 99, oz + glow[1]), Blocks.SHROOMLIGHT.defaultBlockState());
            }
            for (int x = ox - 12; x <= ox + 12; x += 4) {
                level.setBlockAndUpdate(new BlockPos(x, 104, oz - 11), Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
                level.setBlockAndUpdate(new BlockPos(x, 105, oz - 11), Blocks.NETHER_BRICKS.defaultBlockState());
                level.setBlockAndUpdate(new BlockPos(x, 102, oz - 12), Blocks.GLOWSTONE.defaultBlockState());
            }
            place(level, "naamah", ox + .5, 100, oz - 3.5, ox + .5, oz + 12);
            place(level, "imp", ox - 4.5, 100, oz - 1.5, ox + .5, oz + 12);
            place(level, "hellhound", ox + 4.5, 100, oz - 0.5, ox + .5, oz + 12);
            final ServerPlayer player = world.getConnection().getServerPlayer();
            check(player.teleportTo(level, ox + .5, 102, oz + 9.5, Set.of(), 180, 10, true), "Camera enters the Nether");
        });
        dimension = Level.NETHER;
        world.getConnection().waitForClientboundPackets();
        world.getConnection().waitForChunksRender();
        context.waitFor(client -> client.level != null && client.level.dimension().equals(Level.NETHER), 300);
        context.waitTicks(40);
        capture(context, "04-nether", new Vec3(ox + .5, 102.4, oz + 5.5), new Vec3(ox + .5, 101.6, oz - 3));
        capture(context, "04b-nether-oblique", new Vec3(ox + 5.5, 102.8, oz + 4.5), new Vec3(ox + .5, 101.6, oz - 3));
    }

    // ------------------------------------------------------------------ helpers
    private static void hall(final ServerLevel level, final int ox, final int oz) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(ox - 16, 99, oz - 16), new BlockPos(ox + 16, 112, oz + 16))) {
            level.setBlockAndUpdate(pos, pos.getY() == 99 ? Blocks.DEEPSLATE_TILES.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
        for (int x = ox - 16; x <= ox + 16; x++) for (int y = 100; y <= 108; y++) {
            level.setBlockAndUpdate(new BlockPos(x, y, oz - 14), Blocks.STONE_BRICKS.defaultBlockState());
        }
        for (int x = ox - 12; x <= ox + 12; x += 6) {
            level.setBlockAndUpdate(new BlockPos(x, 106, oz - 13), Blocks.STONE_BRICKS.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(x, 105, oz - 13), Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
    }

    private static BlockState state(final String id) {
        final Block block = ModBlocks.ALL.get(id).get();
        return block.defaultBlockState();
    }

    private static void place(final ServerLevel level, final String id, final double x, final double y, final double z, final double lookX, final double lookZ) {
        final Entity entity = ModEntities.ALL.get(id).get().create(level, EntitySpawnReason.COMMAND);
        check(entity != null, "Registry creates " + id);
        final float yaw = (float) Math.toDegrees(Math.atan2(-(lookX - x), lookZ - z));
        entity.snapTo(x, y, z, yaw, 0);
        if (entity instanceof Mob mob) {
            mob.setNoAi(true); mob.setPersistenceRequired(); mob.setTarget(null);
            mob.setYBodyRot(yaw); mob.setYHeadRot(yaw);
        }
        entity.setDeltaMovement(Vec3.ZERO);
        check(level.addFreshEntity(entity), id + " joins the scene");
    }

    private interface LevelPick { ServerLevel pick(net.minecraft.server.MinecraftServer server); }

    private void clearEntities(final LevelPick pick, final int ox, final int oz) {
        world.getServer().runOnServer(server -> {
            final ServerLevel level = pick.pick(server);
            final ServerPlayer player = world.getConnection().getServerPlayer();
            for (Entity entity : level.getEntities((Entity) null, new net.minecraft.world.phys.AABB(ox - 24, 90, oz - 24, ox + 24, 120, oz + 24), e -> e != player)) entity.discard();
        });
    }

    private void capture(final ClientGameTestContext context, final String name, final Vec3 eye, final Vec3 target) throws Exception {
        world.getServer().runOnServer(server -> {
            final ServerPlayer player = world.getConnection().getServerPlayer();
            final ServerLevel level = server.getLevel(dimension);
            check(player.teleportTo(level, eye.x, eye.y - player.getEyeHeight(), eye.z, Set.of(), player.getYRot(), player.getXRot(), true), "Camera teleport");
            player.setDeltaMovement(Vec3.ZERO);
        });
        world.getConnection().waitForClientboundPackets();
        world.getConnection().waitForChunksRender();
        for (int i = 0; i < 100 && world.getServer().computeOnServer(server -> awaitingTeleport(world.getConnection().getServerPlayer())); i++) context.waitTicks(1);
        context.waitFor(client -> client.player != null && client.player.getEyePosition().distanceTo(eye) < .05, 60);
        context.runOnClient(client -> {
            final Vec3 delta = target.subtract(client.player.getEyePosition());
            client.player.setYRot((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)));
            client.player.setXRot((float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z))));
        });
        context.waitTicks(20);
        shot(context, name);
    }

    private void shot(final ClientGameTestContext context, final String name) throws Exception {
        ManualClientAcceptance.saveScreenshot(context, evidence, name, screenshots);
        write();
    }

    private void write() throws Exception {
        Files.writeString(evidence.resolve("promo.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report));
    }

    private static boolean awaitingTeleport(final ServerPlayer player) {
        try {
            final var field = net.minecraft.server.network.ServerGamePacketListenerImpl.class.getDeclaredField("awaitingPositionFromClient");
            field.setAccessible(true);
            return field.get(player.connection) != null;
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static void check(final boolean valid, final String message) { if (!valid) throw new AssertionError(message); }
}
