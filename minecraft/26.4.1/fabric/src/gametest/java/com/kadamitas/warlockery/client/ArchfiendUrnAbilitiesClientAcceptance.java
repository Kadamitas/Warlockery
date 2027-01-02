package com.kadamitas.warlockery.client;

import com.google.gson.GsonBuilder;
import com.kadamitas.warlockery.brew.BrewEffectSpec;
import com.kadamitas.warlockery.brew.custom.CustomBrewDelivery;
import com.kadamitas.warlockery.brew.custom.CustomBrewFormula;
import com.kadamitas.warlockery.brew.custom.CustomBrewRuntime;
import com.kadamitas.warlockery.item.ArchfiendsUrnState;
import com.kadamitas.warlockery.magic.BranchDrawing;
import com.kadamitas.warlockery.magic.MagicPath;
import com.kadamitas.warlockery.magic.MagicPathState;
import com.kadamitas.warlockery.magic.SymbolSpell;
import com.kadamitas.warlockery.item.manual.ManualProfile;
import com.kadamitas.warlockery.registry.ModItems;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

/** Urn storage and First Urn Seal casting through the rendered client. */
public final class ArchfiendUrnAbilitiesClientAcceptance implements FabricClientGameTest {
    private static final Vec3 START = new Vec3(-.5, 100, .5);
    private static final Vec3 TARGET = new Vec3(5.5, 100, .5);
    private static final Vec3 CONTROL = new Vec3(18.5, 100, .5);
    private static final String URN = "archfiends_urn";
    private static final String SLOW = "slowness";
    private static final List<String> FULL = List.of(SLOW, SLOW, "night_vision", "fire_resistance");
    private static final List<String> CASES = List.of("guide", "empty_menu", "invalid_offhand_refusal", "store_brew",
        "duplicate_store", "aimed_cast", "recast", "capacity_refusal");
    private final Map<String, Map<String, Object>> results = new LinkedHashMap<>();
    private final List<String> screenshots = new ArrayList<>();
    private final List<String> failures = new ArrayList<>();
    private TestSingleplayerContext world;
    private Path evidence;
    private UUID target;
    private UUID control;

    @Override
    public void runTest(final ClientGameTestContext context) {
        evidence = ClientEvidence.root()
            .resolve("archfiend-urn-abilities").resolve(UUID.randomUUID().toString());
        try {
            Files.createDirectories(evidence);
            for (String id : CASES) { final Map<String, Object> row = new LinkedHashMap<>(); row.put("status", "NOT_RUN"); results.put(id, row); }
            context.getInput().resizeWindow(1280, 800);
            context.runOnClient(client -> { client.options.guiScale().set(2); client.resizeGui(); });
            write(false);
            try (var created = context.worldBuilder().create()) {
                world = created;
                try {
                    stage(context);
                    run(context, "guide", row -> readGuide(context, URN, row));
                    run(context, "empty_menu", row -> emptyMenu(context, row));
                    run(context, "invalid_offhand_refusal", row -> invalidOffhand(context, row));
                    run(context, "store_brew", row -> store(context, row));
                    run(context, "duplicate_store", row -> duplicate(context, row));
                    run(context, "aimed_cast", row -> cast(context, row));
                    run(context, "recast", row -> recast(context, row));
                    run(context, "capacity_refusal", row -> capacity(context, row));
                } finally {
                    context.getInput().releaseKey(com.mojang.blaze3d.platform.InputConstants.KEY_LSHIFT);
                    context.getInput().releaseMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);
                    world = null;
                }
            }
            write(true);
            check(failures.isEmpty(), String.join("\n", failures));
            System.out.println("WARLOCKERY_ARCHFIEND_URN_ABILITIES_PASSED " + evidence);
        } catch (Throwable failure) {
            try { write(false); Files.writeString(evidence.resolve("failure.txt"), stack(failure)); }
            catch (Exception capture) { failure.addSuppressed(capture); }
            throw new AssertionError("Archfiend's Urn evidence: " + evidence, failure);
        }
    }

    private interface Step { void run(Map<String, Object> row) throws Exception; }

    private void run(final ClientGameTestContext context, final String id, final Step step) throws Exception {
        final Map<String, Object> row = results.get(id);
        row.put("status", "RUNNING"); write(false);
        try {
            step.run(row); row.put("status", "PASSED");
        } catch (Throwable failure) {
            row.put("status", "FAILED"); row.put("failure", stack(failure)); failures.add(id + ": " + failure);
            try { screenshot(context, id + "-failure"); } catch (Throwable ignored) { }
            throw failure;
        } finally {
            row.put("urn_state_after", serverValue(player -> stored(player)));
            write(false);
        }
    }

    private void stage(final ClientGameTestContext context) {
        world.getServer().runOnServer(server -> {
            server.setDifficulty(Difficulty.NORMAL, true);
            server.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
            server.getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, false, server);
        });
        server(player -> {
            player.setGameMode(GameType.SURVIVAL); player.getInventory().clearContent(); player.removeAllEffects();
            player.setHealth(20); player.setAbsorptionAmount(0); player.getFoodData().setFoodLevel(20);
            for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(-8, 97, -8), new BlockPos(24, 108, 8)))
                player.level().setBlockAndUpdate(pos, pos.getY() <= 99 ? Blocks.BEDROCK.defaultBlockState() : Blocks.AIR.defaultBlockState());
            player.teleportTo(START.x, START.y, START.z); player.setDeltaMovement(Vec3.ZERO);
            target = mob(player, "minecraft:cow", TARGET).getUUID();
            control = mob(player, "minecraft:cow", CONTROL).getUUID();
        });
        world.getConnection().waitForChunksRender(); world.getConnection().waitForClientboundPackets(); context.waitTicks(3);
        final Map<String, Object> fixture = new LinkedHashMap<>();
        fixture.put("world", "Fresh disposable Survival world, NORMAL difficulty, bedrock platform three blocks thick, no natural spawns or regeneration.");
        fixture.put("staged", "Supplied basic and four-socket urns, custom splash brews, Mystic Branch, Light infusion and two stationary cows.");
        fixture.put("inputs", "Native crouch-use loads the urn. Drawing and releasing the First Urn Seal launches its brew.");
        results.get("guide").put("fixture", fixture);
    }

    private static ItemStack bottle(final String effect) {
        return CustomBrewRuntime.createOutput(new CustomBrewFormula(List.of(effect), List.of(effect),
            CustomBrewDelivery.THROWABLE, List.of(new BrewEffectSpec("minecraft:" + effect, 1800, 1)),
            List.of(), 8, 3, 1, 1, 1, 1, 0, 0x432154, 3.0F, 1.0F, false, false, false, false, 0));
    }

    private static List<String> stored(final ServerPlayer player) {
        return ArchfiendsUrnState.read(player.getInventory().getItem(0)).stream()
            .filter(stack -> !stack.isEmpty())
            .map(stack -> CustomBrewRuntime.read(stack).orElseThrow().selectedEffects().getFirst()).toList();
    }

    private void emptyMenu(final ClientGameTestContext context, final Map<String, Object> row) throws Exception {
        supplyHands(context, ArchfiendsUrnState.empty(1), ItemStack.EMPTY);
        lookSky(context);
        context.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);
        context.waitForScreen(net.minecraft.client.gui.screens.inventory.DispenserScreen.class);
        check(serverValue(player -> stored(player).isEmpty() && !player.containerMenu.getSlot(1).hasItem()
            && List.of(7, 5, 3).stream().noneMatch(i -> player.containerMenu.getSlot(i).mayPickup(player))),
            "Only the top socket is available on a basic urn");
        row.put("actual", "The basic urn opened with one empty socket.");
        screenshot(context, "urn-empty-menu");
        context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
        context.waitFor(client -> client.gui.screen() == null);
    }

    private void invalidOffhand(final ClientGameTestContext context, final Map<String, Object> row) throws Exception {
        supplyHands(context, ArchfiendsUrnState.empty(1), new ItemStack(Items.COBBLESTONE, 3));
        lookSky(context); clearOverlay(context); crouchUse(context);
        awaitOverlay(context, "✗ " + translated(context, "block.minecraft.cobblestone"));
        check(serverValue(player -> player.getOffhandItem().is(Items.COBBLESTONE)
            && player.getOffhandItem().getCount() == 3 && stored(player).isEmpty()), "Rejected stone remains in hand");
        row.put("overlay", overlay(context));
        screenshot(context, "urn-invalid-offhand-refusal");
    }

    private void store(final ClientGameTestContext context, final Map<String, Object> row) throws Exception {
        supplyHands(context, ArchfiendsUrnState.empty(4), bottle(SLOW).copyWithCount(2));
        lookSky(context); clearOverlay(context); crouchUse(context);
        awaitOverlay(context, "✓ " + translated(context, "item.warlockery.custom_brew"));
        check(serverValue(player -> stored(player).equals(List.of(SLOW)) && player.getOffhandItem().getCount() == 1
            && ItemStack.isSameItemSameComponents(player.getOffhandItem(),
                ArchfiendsUrnState.read(player.getMainHandItem()).getFirst())), "One complete bottle fills the first socket");
        row.put("overlay", overlay(context));
        screenshot(context, "urn-stored-brew");
    }

    private void duplicate(final ClientGameTestContext context, final Map<String, Object> row) throws Exception {
        clearOverlay(context); crouchUse(context);
        awaitOverlay(context, "✓ " + translated(context, "item.warlockery.custom_brew"));
        check(serverValue(player -> player.getOffhandItem().isEmpty() && stored(player).equals(FULL.subList(0, 2))),
            "The second matching bottle occupies its own socket");
        row.put("overlay", overlay(context));
        screenshot(context, "urn-duplicate-stored");
    }

    private void drawFirstSeal(final ClientGameTestContext context) {
        look(context, TARGET.add(0, 0.7, 0));
        context.getInput().holdMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);
        try {
            await(context, ServerPlayer::isUsingItem, 10, "The Branch starts drawing");
            for (char stroke : "RULLD".toCharArray()) {
                context.runOnClient(client -> {
                    final var actor = client.player;
                    switch (stroke) {
                        case 'R' -> actor.setYRot(actor.getYRot() + 9);
                        case 'L' -> actor.setYRot(actor.getYRot() - 9);
                        case 'U' -> actor.setXRot(actor.getXRot() - 9);
                        case 'D' -> actor.setXRot(actor.getXRot() + 9);
                    }
                });
                context.waitTicks(3);
            }
            await(context, player -> BranchDrawing.prepared(player).filter(sign -> sign.spell() == SymbolSpell.URN_FIRST)
                .isPresent(), 10, "The First Urn Seal is ready");
            look(context, TARGET.add(0, 0.7, 0));
        } finally {
            context.getInput().releaseMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);
        }
    }

    private void cast(final ClientGameTestContext context, final Map<String, Object> row) throws Exception {
        server(player -> {
            MagicPathState.grantPermanent(player, MagicPath.LIGHT);
            player.getInventory().setItem(1, new ItemStack(item("mysticbranch")));
            player.inventoryMenu.broadcastChanges();
        });
        world.getConnection().waitForClientboundPackets();
        context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_2); context.waitTicks(3);
        final float health = serverValue(player -> living(player, target).getHealth());
        drawFirstSeal(context);
        await(context, player -> living(player, target).hasEffect(MobEffects.SLOWNESS), 30, "First seal hits the target cow");
        check(serverValue(player -> living(player, target).getEffect(MobEffects.SLOWNESS).getAmplifier() == 1
            && living(player, target).getHealth() == health && !living(player, control).hasEffect(MobEffects.SLOWNESS)
            && stored(player).equals(FULL.subList(0, 2))), "Only the target is slowed and both stored bottles remain");
        row.put("actual", "The First Urn Seal slowed the target cow with Slowness II.");
        screenshot(context, "urn-aimed-cast-target-slowed-control-clear");
    }

    private void recast(final ClientGameTestContext context, final Map<String, Object> row) throws Exception {
        check(serverValue(player -> !player.getCooldowns().isOnCooldown(player.getInventory().getItem(0))),
            "The seal leaves the urn ready");
        drawFirstSeal(context);
        final int before = serverValue(player -> living(player, target).getEffect(MobEffects.SLOWNESS).getDuration());
        await(context, player -> living(player, target).getEffect(MobEffects.SLOWNESS).getDuration() > before,
            30, "A second seal refreshes the effect");
        row.put("actual", "The same seal cast again without a cooldown.");
        screenshot(context, "urn-recast");
    }

    private void capacity(final ClientGameTestContext context, final Map<String, Object> row) throws Exception {
        for (int i = 2; i < ArchfiendsUrnState.CAPACITY; i++) {
            supplyHands(context, null, bottle(FULL.get(i)));
            lookSky(context); clearOverlay(context); crouchUse(context);
            awaitOverlay(context, "✓ " + translated(context, "item.warlockery.custom_brew"));
            check(serverValue(player -> player.getOffhandItem().isEmpty()), "One bottle fills each socket");
        }
        supplyHands(context, null, bottle("jump_boost"));
        clearOverlay(context); crouchUse(context);
        awaitOverlay(context, "✗ " + translated(context, "item.warlockery.custom_brew"));
        check(serverValue(player -> stored(player).equals(FULL) && player.getOffhandItem().getCount() == 1),
            "A full urn leaves the fifth bottle in hand");
        row.put("overflow_overlay", overlay(context));
        screenshot(context, "urn-full-refusal");
    }

    private static Mob mob(final ServerPlayer player, final String id, final Vec3 point) {
        final Mob mob = (Mob) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(id)).create(player.level(), EntitySpawnReason.COMMAND);
        check(mob != null, "Fixture entity exists: " + id);
        mob.snapTo(point.x, point.y, point.z); mob.setNoAi(true); mob.setPersistenceRequired();
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(40); mob.setHealth(40);
        check(player.level().addFreshEntity(mob), "Fixture entity joins the world"); return mob;
    }
    private static LivingEntity living(final ServerPlayer player, final UUID id) {
        final var entity = player.level().getEntity(id); check(entity instanceof LivingEntity, "Observed creature is loaded: " + id); return (LivingEntity) entity;
    }
    private static Item item(final String id) { return ModItems.ALL.get(id).get(); }
    /** Supplies the main hand (slot 0; null keeps the current urn) and offhand, then selects slot 0 through a real key press. */
    private void supplyHands(final ClientGameTestContext context, final ItemStack main, final ItemStack offhand) {
        server(player -> {
            if (main != null) { player.getInventory().clearContent(); player.getInventory().setItem(0, main.copy()); }
            player.setItemSlot(EquipmentSlot.OFFHAND, offhand.copy());
            player.getInventory().setSelectedSlot(0); player.inventoryMenu.broadcastChanges();
        });
        world.getConnection().waitForClientboundPackets(); context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_1); context.waitTicks(2);
        check(serverValue(player -> player.getMainHandItem().is(item(URN))), "The urn is actually held in the main hand");
    }
    private void crouchUse(final ClientGameTestContext context) {
        context.getInput().holdKey(com.mojang.blaze3d.platform.InputConstants.KEY_LSHIFT); context.waitTicks(3);
        try {
            check(serverValue(ServerPlayer::isShiftKeyDown), "Server sees the real crouch before use");
            context.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT); context.waitTicks(3);
        } finally { context.getInput().releaseKey(com.mojang.blaze3d.platform.InputConstants.KEY_LSHIFT); context.waitTicks(2); }
    }
    private static void lookSky(final ClientGameTestContext context) { context.runOnClient(client -> { client.player.setYRot(0); client.player.setXRot(-80); }); context.waitTicks(2); }
    private static void look(final ClientGameTestContext context, final Vec3 point) {
        context.runOnClient(client -> { final Vec3 delta = point.subtract(client.player.getEyePosition());
            client.player.setYRot((float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90));
            client.player.setXRot((float) -Math.toDegrees(Math.atan2(delta.y, Math.sqrt(delta.x * delta.x + delta.z * delta.z)))); });
        context.waitTicks(2);
    }
    private void await(final ClientGameTestContext context, final Predicate<ServerPlayer> predicate, final int ticks, final String message) {
        for (int remaining = ticks; remaining > 0 && !serverValue(predicate::test); remaining--) context.waitTicks(1);
        check(serverValue(predicate::test), message);
    }
    private static String translated(final ClientGameTestContext context, final String key, final Object... arguments) {
        return context.computeOnClient(client -> Component.translatable(key, arguments).getString());
    }
    private static String overlay(final ClientGameTestContext context) {
        return context.computeOnClient(client -> { final Object value = field(client.gui.hud, "overlayMessageString"); return value instanceof Component text ? text.getString() : value == null ? "" : String.valueOf(value); });
    }
    private static void clearOverlay(final ClientGameTestContext context) { context.runOnClient(client -> client.gui.hud.setOverlayMessage(Component.empty(), false)); context.waitTicks(1); }
    private static void awaitOverlay(final ClientGameTestContext context, final String expected) {
        for (int tick = 0; tick < 30 && !overlay(context).equals(expected); tick++) context.waitTicks(1);
        check(overlay(context).equals(expected), "Rendered overlay reports urn result: " + expected + "; actual=" + overlay(context));
    }
    private void readGuide(final ClientGameTestContext context, final String section, final Map<String, Object> row) throws Exception {
        final ManualProfile profile = ManualProfile.profiles().stream().filter(book -> book.sections().contains(section)).findFirst().orElseThrow();
        server(player -> { player.getInventory().clearContent(); player.getInventory().setItem(0, new ItemStack(item(profile.id()))); player.getInventory().setSelectedSlot(0); player.inventoryMenu.broadcastChanges(); });
        world.getConnection().waitForClientboundPackets(); context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_1); context.waitTicks(2);
        lookSky(context);
        context.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT); context.waitForScreen(ManualScreen.class);
        ManualClientAcceptance.selectSection(context, section);
        final String body = context.computeOnClient(client -> ManualArticleCatalog.article(profile, section).body().getString());
        final int pages = context.computeOnClient(client -> {
            try {
                final var method = ManualScreen.class.getDeclaredMethod("bodyPages", ManualLayout.class, String.class); method.setAccessible(true);
                return ((List<?>) method.invoke(client.gui.screen(), ManualLayout.calculate(client.gui.screen().width, client.gui.screen().height), section)).size();
            } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
        });
        check(!body.isBlank() && pages > 0, "Urn guide contains actual instructions");
        final String guide = body.toLowerCase(java.util.Locale.ROOT);
        check(guide.contains("seal") && guide.contains("four"),
            "The guide explains the four sockets and their seals");
        for (int page = 0; page < pages; page++) {
            if (page > 0) ManualClientAcceptance.clickButton(context, Component.translatable("screen.warlockery.manual.next").getString());
            final int expected = page;
            check(context.computeOnClient(client -> section.equals(field(client.gui.screen(), "selectedSection")) && (int) field(client.gui.screen(), "bodyPage") == expected), "Native book buttons visit every urn guide page");
            screenshot(context, section + "-guide-" + page);
        }
        row.put("guide", Map.of("book", profile.id(), "section", section, "text", body, "pages_read", pages));
        context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE); context.waitFor(client -> client.gui.screen() == null);
    }
    private static Object field(final Object object, final String name) {
        for (Class<?> type = object.getClass(); type != null; type = type.getSuperclass()) try {
            final var f = type.getDeclaredField(name); f.setAccessible(true); return f.get(object);
        } catch (NoSuchFieldException ignored) { } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
        throw new AssertionError("Missing observed field " + name);
    }
    private void server(final Consumer<ServerPlayer> action) { world.getServer().runOnServer(server -> action.accept(world.getConnection().getServerPlayer())); }
    private <T> T serverValue(final Function<ServerPlayer, T> action) { return world.getServer().computeOnServer(server -> action.apply(world.getConnection().getServerPlayer())); }
    private void screenshot(final ClientGameTestContext context, final String name) throws Exception { ManualClientAcceptance.saveScreenshot(context, evidence, name, screenshots); }
    private static String stack(final Throwable failure) { final var text = new StringWriter(); failure.printStackTrace(new PrintWriter(text)); return text.toString(); }
    private void write(final boolean complete) throws Exception {
        final Map<String, Object> report = new LinkedHashMap<>();
        report.put("completed", complete);
        report.put("all_selected_scenarios_passed", complete && failures.isEmpty() && results.values().stream().allMatch(row -> "PASSED".equals(row.get("status"))));
        report.put("all_item_contracts_complete", false);
        report.put("item", "warlockery:" + URN);
        report.put("execution", "Native Fabric client input for urn storage and Mystic Branch casting.");
        report.put("scenarios", results); report.put("screenshots", screenshots); report.put("failures", failures);
        report.put("remaining", "Loot, rift summoning, terrain brews, persistence, creative storage and multiplayer are NOT_RUN.");
        final Path temp = evidence.resolve("archfiend-urn-abilities.json.tmp");
        Files.writeString(temp, new GsonBuilder().setPrettyPrinting().create().toJson(report));
        Files.move(temp, evidence.resolve("archfiend-urn-abilities.json"), StandardCopyOption.REPLACE_EXISTING);
    }
    private static void check(final boolean condition, final String message) { if (!condition) throw new AssertionError(message); }
}
