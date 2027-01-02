package com.kadamitas.warlockery.client;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kadamitas.warlockery.util.ItemIngredient;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class CraftingCatalogAcceptance implements FabricClientGameTest {
    private final List<Map<String, Object>> results = new ArrayList<>();
    private final List<String> screenshots = new ArrayList<>();
    private Path evidence;

    @Override public void runTest(ClientGameTestContext context) {
        evidence = ClientEvidence.root().resolve("crafting").resolve(UUID.randomUUID().toString());
        try {
            Files.createDirectories(evidence);
            context.getInput().resizeWindow(1280, 800);
            context.runOnClient(client -> { client.options.guiScale().set(2); client.resizeGui(); });
            try (var world = context.worldBuilder().create()) {
                world.getConnection().waitForChunksRender();
                var recipes = world.getServer().computeOnServer(server -> server.getRecipeManager().getRecipes().stream()
                    .filter(holder -> (holder.id().identifier().getNamespace().equals("warlockery")
                        || holder.id().identifier().toString().equals("minecraft:cauldron")) && !holder.value().isSpecial())
                    .map(holder -> holder.id().identifier().toString()).sorted().toList());
                for (String id : recipes) {
                    String selectedIds = System.getProperty("warlockery.craftingIds", "");
                    if (!selectedIds.isBlank() && java.util.Arrays.stream(selectedIds.split(",")).noneMatch(value ->
                        value.equals(id) || value.equals(Identifier.parse(id).getPath())
                            || value.equals("kettle") && id.equals("minecraft:cauldron"))) continue;
                    JsonObject recipe;
                    try (var input = CraftingCatalogAcceptance.class.getResourceAsStream("/data/" + Identifier.parse(id).getNamespace() + "/recipe/" + Identifier.parse(id).getPath() + ".json")) {
                        if (input == null) throw new AssertionError("Missing packaged recipe " + id);
                        recipe = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
                    }
                    String type = recipe.get("type").getAsString();
                    boolean cooking = type.equals("minecraft:smelting") || type.equals("minecraft:blasting");
                    if (!cooking && !type.equals("minecraft:crafting_shaped") && !type.equals("minecraft:crafting_shapeless")
                        && !type.equals("warlockery:hunter_upgrade") && !type.equals("minecraft:crafting_dye")
                        && !type.equals("warlockery:mirror_conversion") && !type.equals("warlockery:potion_shaped")
                        && !type.equals("warlockery:potion_shapeless") && !type.equals("warlockery:clothing_repair")
                        && !type.equals("minecraft:crafting_transmute"))
                        throw new AssertionError("Missing native recipe scenario for " + type + ": " + id);
                    String scope = System.getProperty("warlockery.craftingKinds", "all");
                    if (scope.equals("smelting") && !cooking || scope.equals("crafting") && cooking) continue;
                    var row = new LinkedHashMap<String, Object>();
                    row.put("id", id); row.put("status", "NOT_RUN"); results.add(row);
                }
                write(false);
                for (var row : results) {
                    String id = (String) row.get("id");
                    row.put("status", "RUNNING"); write(false);
                    try {
                        JsonObject recipe;
                        try (var input = CraftingCatalogAcceptance.class.getResourceAsStream("/data/" + Identifier.parse(id).getNamespace() + "/recipe/" + Identifier.parse(id).getPath() + ".json")) {
                            recipe = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
                        }
                        String[] grid = new String[9];
                        String recipeType = recipe.get("type").getAsString();
                        boolean cooking = recipeType.equals("minecraft:smelting") || recipeType.equals("minecraft:blasting");
                        boolean dye = recipeType.equals("minecraft:crafting_dye");
                        boolean transmute = recipeType.equals("minecraft:crafting_transmute")
                            || recipeType.equals("warlockery:clothing_repair");
                        if (transmute) {
                            grid[0] = recipe.get("input").getAsString();
                            int count = recipe.has("material_count") ? recipe.get("material_count").getAsInt() : 1;
                            java.util.Arrays.fill(grid, 1, count + 1, recipe.get("material").getAsString());
                        } else if (dye) {
                            grid[0] = recipe.get("target").getAsString();
                            grid[1] = recipe.get("dye").getAsString();
                        } else if (recipeType.equals("minecraft:crafting_shaped") || recipeType.equals("warlockery:potion_shaped")
                            || recipeType.equals("warlockery:hunter_upgrade")) {
                            var pattern = recipe.getAsJsonArray("pattern");
                            for (int y = 0; y < pattern.size(); y++) {
                                String line = pattern.get(y).getAsString();
                                for (int x = 0; x < line.length(); x++) if (line.charAt(x) != ' ')
                                    grid[y * 3 + x] = recipe.getAsJsonObject("key").get(String.valueOf(line.charAt(x))).getAsString();
                            }
                        } else if (cooking) {
                            grid[0] = recipe.get("ingredient").getAsString();
                        } else {
                            var ingredients = recipe.getAsJsonArray("ingredients");
                            for (int i = 0; i < ingredients.size(); i++) grid[i] = ingredients.get(i).getAsString();
                        }
                        boolean repair = transmute && recipe.getAsJsonObject("result").has("components")
                            && recipe.getAsJsonObject("result").getAsJsonObject("components").has("minecraft:damage");
                        List<ItemStack> inputs = world.getServer().computeOnServer(server -> {
                            var stacks = new ArrayList<ItemStack>();
                            for (String value : grid) stacks.add(value == null ? ItemStack.EMPTY : BuiltInRegistries.ITEM.stream()
                                .map(ItemStack::new).filter(ItemIngredient.parse(value).orElseThrow()::matches).findFirst().orElseThrow());
                            if (recipe.has("potion")) {
                                var potion = BuiltInRegistries.POTION.get(Identifier.parse(recipe.get("potion").getAsString())).orElseThrow();
                                for (var stack : stacks) if (stack.is(net.minecraft.world.item.Items.POTION)) {
                                    stack.set(DataComponents.POTION_CONTENTS, new net.minecraft.world.item.alchemy.PotionContents(potion));
                                }
                            }
                            if (repair) stacks.getFirst().setDamageValue(stacks.getFirst().getMaxDamage() - 1);
                            return stacks;
                        });
                        final var table = new BlockPos(0, 80, 0);
                        final var workstation = recipeType.equals("minecraft:blasting")
                            ? Blocks.BLAST_FURNACE : cooking ? Blocks.FURNACE : Blocks.CRAFTING_TABLE;
                        world.getServer().runOnServer(server -> {
                            var player = world.getConnection().getServerPlayer();
                            player.closeContainer();
                            player.setGameMode(GameType.SURVIVAL);
                            player.getInventory().clearContent();
                            player.teleportTo(0.5, 80, -2.5);
                            for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
                                player.level().setBlockAndUpdate(new BlockPos(x, 79, z), Blocks.STONE.defaultBlockState());
                                for (int y = 80; y < 84; y++) player.level().setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                            }
                            player.level().setBlockAndUpdate(table, workstation.defaultBlockState());
                            for (int slot = 0; slot < inputs.size(); slot++) player.getInventory().setItem(9 + slot, inputs.get(slot).copy());
                            if (cooking) player.getInventory().setItem(10, new ItemStack(net.minecraft.world.item.Items.COAL));
                            player.getInventory().setSelectedSlot(0); player.inventoryMenu.broadcastChanges();
                        });
                        world.getConnection().waitForClientboundPackets();
                        world.getConnection().waitForChunksRender();
                        // Let the first spawn position settle before aiming at the center of the table.
                        context.waitFor(client -> client.gui.screen() == null && client.gui.overlay() == null
                            && client.level.getBlockState(table).is(workstation)
                            && client.player.distanceToSqr(0.5, 80, -2.5) < 0.1 && client.player.onGround());
                        if (row == results.getFirst()) context.waitTicks(5);
                        aimAtWorkstation(context, table);
                        context.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);
                        if (cooking) context.waitFor(client -> client.player.containerMenu instanceof net.minecraft.world.inventory.AbstractFurnaceMenu);
                        else context.waitForScreen(CraftingScreen.class);
                        if (id.equals("warlockery:twisting_band")) {
                            // This historical entry shares the helmet grid. Request it by its learned book display.
                            final var display = world.getServer().computeOnServer(server -> {
                                final var key = net.minecraft.resources.ResourceKey.create(
                                    net.minecraft.core.registries.Registries.RECIPE, Identifier.parse(id));
                                final var known = world.getConnection().getServerPlayer().getRecipeBook();
                                ManualClientAcceptance.check(known.contains(key), "The original band recipe unlocks from its ingredients");
                                final var entries = new ArrayList<net.minecraft.world.item.crafting.display.RecipeDisplayEntry>();
                                server.getRecipeManager().listDisplaysForRecipe(key, entries::add);
                                return entries.getFirst().id();
                            });
                            context.runOnClient(client -> client.gameMode.handlePlaceRecipe(
                                client.player.containerMenu.containerId, display, false));
                            row.put("placement", "Selected the original Twisting Band recipe through the native recipe book.");
                        } else for (int i = 0; i < inputs.size(); i++) if (!inputs.get(i).isEmpty()) {
                            int inventorySlot = 9 + i;
                            int menuSlot = context.computeOnClient(client -> java.util.stream.IntStream.range(0, client.player.containerMenu.slots.size())
                                .filter(slot -> client.player.containerMenu.getSlot(slot).container == client.player.getInventory()
                                    && client.player.containerMenu.getSlot(slot).getContainerSlot() == inventorySlot).findFirst().orElseThrow());
                            clickSlot(context, menuSlot); clickSlot(context, cooking ? 0 : i + 1);
                        }
                        if (cooking) {
                            int fuelSlot = context.computeOnClient(client -> java.util.stream.IntStream.range(0, client.player.containerMenu.slots.size())
                                .filter(slot -> client.player.containerMenu.getSlot(slot).container == client.player.getInventory()
                                    && client.player.containerMenu.getSlot(slot).getContainerSlot() == 10).findFirst().orElseThrow());
                            clickSlot(context, fuelSlot); clickSlot(context, 1);
                        }
                        var output = recipe.getAsJsonObject("result");
                        var expectedItem = BuiltInRegistries.ITEM.getValue(Identifier.parse(output.get("id").getAsString()));
                        int expectedCount = output.has("count") ? output.get("count").getAsInt() : 1;
                        int resultSlot = cooking ? 2 : 0;
                        context.waitFor(client -> client.player.containerMenu.getSlot(resultSlot).getItem().is(expectedItem)
                            && client.player.containerMenu.getSlot(resultSlot).getItem().getCount() == expectedCount, cooking ? 1000 : 60);
                        if (id.equals("warlockery:twisting_band")) {
                            ManualClientAcceptance.check(context.computeOnClient(client ->
                                java.util.stream.IntStream.range(0, 9).allMatch(slot ->
                                    ItemStack.matches(client.player.containerMenu.getSlot(slot + 1).getItem(), inputs.get(slot)))),
                                "The original charged-stone grid is still available for the band");
                        }
                        ManualClientAcceptance.saveScreenshot(context, evidence, Identifier.parse(id).getPath() + "-result", screenshots);
                        clickSlot(context, resultSlot);
                        ManualClientAcceptance.check(world.getServer().computeOnServer(server -> {
                            var menu = world.getConnection().getServerPlayer().containerMenu;
                            return menu.getCarried().is(expectedItem) && menu.getCarried().getCount() == expectedCount
                                && (!dye || menu.getCarried().has(DataComponents.DYED_COLOR))
                                && (!repair || inputs.getFirst().isDamaged() && !menu.getCarried().isDamaged())
                                && (!transmute || !output.has("components") || !output.getAsJsonObject("components").has("minecraft:dyed_color")
                                    || menu.getCarried().has(DataComponents.DYED_COLOR)
                                    && menu.getCarried().get(DataComponents.DYED_COLOR).rgb()
                                        == output.getAsJsonObject("components").get("minecraft:dyed_color").getAsInt())
                                && (cooking ? menu.getSlot(0).getItem().isEmpty() && menu.getSlot(1).getItem().isEmpty()
                                    : java.util.stream.IntStream.range(0, 9).allMatch(slot -> inputs.get(slot).isEmpty()
                                        || !menu.getSlot(slot + 1).getItem().is(inputs.get(slot).getItem())));
                        }), "Native result click must produce output and consume each input for " + id);
                        int targetSlot = context.computeOnClient(client -> java.util.stream.IntStream.range(0, client.player.containerMenu.slots.size())
                            .filter(slot -> client.player.containerMenu.getSlot(slot).container == client.player.getInventory()
                                && client.player.containerMenu.getSlot(slot).getContainerSlot() == 0).findFirst().orElseThrow());
                        clickSlot(context, targetSlot);
                        world.getServer().waitFor(server -> world.getConnection().getServerPlayer().getInventory().getItem(0).is(expectedItem));
                        row.put("output", output.toString()); row.put("status", "CRAFTED_AND_COLLECTED");
                    } catch (Throwable failure) {
                        row.put("status", "FAIL"); row.put("failure", failure.toString());
                        java.util.Arrays.stream(failure.getStackTrace())
                            .filter(frame -> frame.getClassName().equals(getClass().getName())).findFirst()
                            .ifPresent(frame -> row.put("location", frame.toString()));
                        ManualClientAcceptance.saveScreenshot(context, evidence, Identifier.parse(id).getPath() + "-failure", screenshots);
                    }
                    if (context.computeOnClient(client -> client.gui.screen() != null)) {
                        context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE); context.waitFor(client -> client.gui.screen() == null);
                    }
                    write(false);
                }
            }
            write(true);
            ManualClientAcceptance.check(!results.isEmpty() && results.stream().allMatch(row -> row.get("status").equals("CRAFTED_AND_COLLECTED")),
                "Every crafting recipe must succeed; see " + evidence);
        } catch (Throwable failure) { throw new AssertionError("Crafting acceptance: " + evidence, failure); }
    }

    private static void aimAtWorkstation(final ClientGameTestContext context, final BlockPos table) {
        for (int attempt = 0; attempt < 3; attempt++) {
            context.runOnClient(client -> {
                final var delta = Vec3.atCenterOf(table).subtract(client.player.getEyePosition());
                client.player.setYRot((float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90));
                client.player.setXRot((float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z))));
            });
            context.waitTicks(2);
            if (context.computeOnClient(client -> client.hitResult instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(table))) return;
        }
        throw new AssertionError("Pointer did not reach workstation " + table);
    }

    private static void clickSlot(ClientGameTestContext context, int index) {
        int[] point = context.computeOnClient(client -> {
            var slot = client.player.containerMenu.getSlot(index);
            return new int[] {(int) field(client.gui.screen(), "leftPos") + slot.x + 8, (int) field(client.gui.screen(), "topPos") + slot.y + 8};
        });
        ManualClientAcceptance.click(context, point[0], point[1]);
    }

    private void write(boolean completed) throws Exception {
        Files.writeString(evidence.resolve("coverage.json"), new GsonBuilder().setPrettyPrinting().create().toJson(Map.of(
            "completed", completed, "recipes", results, "screenshots", screenshots,
            "fixture", "Fresh world, staged table/furnace and declared input alternatives. Actual workstation use, native slot placement, result click and inventory collection. Furnace recipes also consume coal through normal ticking. Special recipes are outside this suite.",
            "selected_scope", System.getProperty("warlockery.craftingKinds", "all"))));
    }

    private static Object field(Object object, String name) {
        for (Class<?> type = object.getClass(); type != null; type = type.getSuperclass()) {
            try { var field = type.getDeclaredField(name); field.setAccessible(true); return field.get(object); }
            catch (NoSuchFieldException ignored) { }
            catch (ReflectiveOperationException error) { throw new AssertionError(error); }
        }
        throw new AssertionError("Missing field " + name);
    }
}
