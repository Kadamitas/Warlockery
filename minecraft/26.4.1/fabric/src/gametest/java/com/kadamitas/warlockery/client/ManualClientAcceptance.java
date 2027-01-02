package com.kadamitas.warlockery.client;

import com.google.gson.GsonBuilder;
import com.kadamitas.warlockery.brew.custom.CustomBrewDelivery;
import com.kadamitas.warlockery.brew.custom.CustomBrewFormula;
import com.kadamitas.warlockery.brew.custom.CustomBrewRuntime;
import com.kadamitas.warlockery.item.manual.ManualProfile;
import com.kadamitas.warlockery.item.manual.ManualView;
import com.kadamitas.warlockery.registry.ModItems;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class ManualClientAcceptance implements FabricClientGameTest {
    private final List<String> screenshots = new ArrayList<>();
    private final List<String> checks = new ArrayList<>();

    @Override
    public void runTest(final ClientGameTestContext context) {
        final long started = System.currentTimeMillis();
        final Path evidence = ClientEvidence.root()
            .resolve(UUID.randomUUID().toString());
        try {
            Files.createDirectories(evidence);
            context.getInput().resizeWindow(1280, 800);
            context.runOnClient(client -> { client.options.guiScale().set(2); client.resizeGui(); });
            try (var bookmarks = isolateReadingPositions(context, evidence);
                 var world = context.worldBuilder().create()) {
                world.getServer().runOnServer(server -> {
                    var player = world.getConnection().getServerPlayer();
                    player.setGameMode(GameType.SURVIVAL);
                    player.getInventory().clearContent();
                    player.getInventory().setItem(9, new ItemStack(ModItems.ALL.get("ruby_slippers").get()));
                    player.getInventory().setItem(10, new ItemStack(net.minecraft.world.item.Items.SPONGE));
                    player.inventoryMenu.broadcastChanges();
                });
                world.getConnection().waitForChunksRender();
                world.getConnection().waitForClientboundPackets();
                checkExplainItem(context, evidence);
                world.getServer().runOnServer(server -> {
                    var player = world.getConnection().getServerPlayer();
                    check(player.getInventory().getItem(9).is(ModItems.ALL.get("ruby_slippers").get())
                        && player.getInventory().getItem(10).is(net.minecraft.world.item.Items.SPONGE),
                        "Looking up an item leaves both inventory stacks intact");
                    player.getInventory().setItem(0, new ItemStack(ModItems.ALL.get("ingredient_book_circle_magic").get()));
                    player.getInventory().setItem(1, new ItemStack(ModItems.ALL.get("chalkheart").get()));
                    player.getInventory().setItem(2, new ItemStack(ModItems.ALL.get("ritual_knife").get()));
                    player.getInventory().setItem(3, new ItemStack(ModItems.ALL.get("ingredient_book_distilling").get()));
                    player.getInventory().setItem(9, new ItemStack(ModItems.ALL.get("ingredient_gypsum").get()));
                    player.getInventory().setItem(10, new ItemStack(net.minecraft.world.item.Items.DYE.yellow()));
                    player.getInventory().setItem(12, new ItemStack(net.minecraft.world.item.Items.DYE.red()));
                    check(server.getRecipeManager().byKey(net.minecraft.resources.ResourceKey.create(
                        net.minecraft.core.registries.Registries.RECIPE,
                        net.minecraft.resources.Identifier.fromNamespaceAndPath("warlockery", "chalkheart_from_gypsum")))
                        .isPresent(), "Actual server recipe manager loads Golden Chalk without rejecting output count");
                    player.getInventory().setSelectedSlot(0);
                    player.inventoryMenu.broadcastChanges();
                });
                world.getConnection().waitForClientboundPackets();
                context.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);
                context.waitForScreen(ManualScreen.class);
                checks.add("Actual survival item use opens the circle manual.");
                checkStartAndChalkChapters(context, evidence);
                checkSearchNavigation(context, evidence);
                checkAllBooks(context, evidence);
                for (int scale : new int[] {2, 3}) {
                    context.runOnClient(client -> { client.options.guiScale().set(scale); client.resizeGui(); });
                    if (scale == 3) checkFoundationScrolling(context, evidence);
                    selectSection(context, "golden_chalk");
                    context.waitFor(client -> selected(client.gui.screen()).equals("golden_chalk"));
                    assertArticle(context, "Gypsum", "Quicklime");
                    screenshot(context, evidence, "scale-" + scale + "-golden-chalk");
                    if (scale == 2) checkIllustration(context, evidence);
                    selectSection(context, "arthana");
                    context.waitFor(client -> selected(client.gui.screen()).equals("arthana"));
                    assertArticle(context, "Ritual Knife");
                    screenshot(context, evidence, "scale-" + scale + "-arthana");
                    selectSection(context, "crafting_chalkheart_from_gypsum");
                    context.waitFor(client -> selected(client.gui.screen()).equals("crafting_chalkheart_from_gypsum"));
                    assertArticle(context, "Gypsum", "Yellow Dye");
                    check(context.computeOnClient(client -> playback(client.gui.screen()) == null),
                        "The explicit Golden Chalk recipe is a static reference");
                    screenshot(context, evidence, "scale-" + scale + "-golden-crafting");
                    selectSection(context, "crafting_ritual_knife");
                    screenshot(context, evidence, "scale-" + scale + "-knife-crafting");
                    assertArticle(context, "Gold Ingot", "Emerald", "Gold Nugget", "Stick");
                    check(context.computeOnClient(client -> playback(client.gui.screen()) == null),
                        "The Ritual Knife recipe has no crafting grid animation");
                    selectSection(context, "rite_summon_familiar");
                    context.waitFor(client -> selected(client.gui.screen()).equals("rite_summon_familiar"));
                    check(context.computeOnClient(client -> !article(client.gui.screen()).glyphs().isEmpty()),
                        "Ritual page has an actual chalk-circle diagram");
                    screenshot(context, evidence, "scale-" + scale + "-circle-diagram");
                    assertWidgetsFit(context);
                    assertNavigationLabelsFit(context);
                    if (scale == 3) {
                        assertFamiliarNavigationWraps(context);
                        screenshot(context, evidence, "scale-3-full-familiar-navigation");
                    }
                    checks.add("GUI scale " + scale + ": native search reaches Golden Chalk, Arthana, crafting and a ritual diagram.");
                }
                selectSection(context, "golden_chalk");
                clickButton(context, Component.translatable("screen.warlockery.manual.next").getString());
                final String remembered = context.computeOnClient(client -> selected(client.gui.screen()));
                final int page = context.computeOnClient(client -> (int) field(client.gui.screen(), "bodyPage"));
                check(remembered.equals("golden_chalk") && page > 0, "Next reaches a later page of the long Golden Chalk guide");
                context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
                context.waitFor(client -> client.gui.screen() == null);
                context.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);
                context.waitForScreen(ManualScreen.class);
                check(context.computeOnClient(client -> selected(client.gui.screen()).equals(remembered)
                    && (int) field(client.gui.screen(), "bodyPage") == page), "Reopening preserves section and body page");
                screenshot(context, evidence, "reopened-reading-position");
                checkCompactIllustration(context, evidence, remembered, page);
                checks.add("Closing and reopening through actual item use preserves section and page.");
                context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
                context.waitFor(client -> client.gui.screen() == null);
                context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_4);
                context.waitFor(client -> client.player.getMainHandItem().is(ModItems.ALL.get("ingredient_book_distilling").get()));
                context.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);
                context.waitForScreen(ManualScreen.class);
                checkStructure(context, evidence);
                selectSection(context, "machine_recipe_distill_vitriol");
                assertArticle(context, "Gypsum", "480");
                screenshot(context, evidence, "distilling-gypsum-power");
                clickButton(context, Component.translatable("screen.warlockery.manual.next").getString());
                check(context.computeOnClient(client -> selected(client.gui.screen()).equals("machine_recipe_distill_vitriol")
                    && (int) field(client.gui.screen(), "bodyPage") > 0), "Distilling results and power continue on the next page");
                screenshot(context, evidence, "distilling-gypsum-results-and-power");
                checks.add("Distilling book displays the real Gypsum recipe and altar power cost.");
                checkStructureViews(context, evidence);
                context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
                context.waitFor(client -> client.gui.screen() == null);
                ManualJeiAcceptance.run(context, evidence, screenshots, checks);
                world.getServer().runOnServer(server -> {
                    var player = world.getConnection().getServerPlayer();
                    check(player.getInventory().getItem(9).isEmpty() && player.getInventory().getItem(10).isEmpty(),
                        "Survival crafting consumed Gypsum and Yellow Dye on the server");
                    final var chalk = player.getInventory().getItem(11);
                    check(chalk.is(ModItems.ALL.get("chalkheart").get()) && chalk.getCount() == 1
                        && chalk.getMaxStackSize() == 64 && chalk.getDamageValue() == 0,
                        "Survival crafting delivered one fresh, stackable stick of Golden Chalk");
                    // Durability is assigned when the first mark is drawn, so test the lesson with the crafted stick.
                    final var level = player.level();
                    final var ground = player.blockPosition().east().below();
                    level.setBlockAndUpdate(ground, Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(ground.above(), Blocks.AIR.defaultBlockState());
                    player.getInventory().setItem(11, ItemStack.EMPTY);
                    player.getInventory().setSelectedSlot(4);
                    player.setItemInHand(InteractionHand.MAIN_HAND, chalk);
                    final var hit = new BlockHitResult(Vec3.atBottomCenterOf(ground.above()), Direction.UP, ground, false);
                    player.gameMode.useItemOn(player, level, chalk, InteractionHand.MAIN_HAND, hit);
                    check(level.getBlockState(ground.above()).is(com.kadamitas.warlockery.registry.ModBlocks.ALL.get("circle").get())
                        && chalk.getMaxDamage() == 64 && chalk.getDamageValue() == 1,
                        "The first golden heart spends exactly one of 64 uses");
                    check(player.getInventory().getItem(12).is(net.minecraft.world.item.Items.DYE.red())
                        && player.getInventory().getItem(12).getCount() == 1,
                        "The rejected red dye was returned without being consumed");
                });
            }
            Files.writeString(evidence.resolve("pass.json"), new GsonBuilder().setPrettyPrinting().create().toJson(Map.of(
                "passed", true, "pid", ProcessHandle.current().pid(), "started_at", started,
                "finished_at", System.currentTimeMillis(), "checks", checks, "screenshots", screenshots
            )));
            System.out.println("WARLOCKERY_CLIENT_ACCEPTANCE_PASS " + evidence);
        } catch (Throwable failure) {
            try {
                saveScreenshot(context, evidence, "failure", screenshots);
                Files.writeString(evidence.resolve("failure.txt"), failure.toString());
            } catch (Exception captureFailure) { failure.addSuppressed(captureFailure); }
            throw new AssertionError("Warlockery client acceptance failed; evidence " + evidence, failure);
        }
    }

    // A previous game test can leave Circle Magic open halfway through the book.
    private static AutoCloseable isolateReadingPositions(final ClientGameTestContext context, final Path evidence)
        throws IOException {
        final Path file = context.computeOnClient(client -> client.gameDirectory.toPath()
            .resolve("config/warlockery-manual-reading.properties"));
        final Path backup = file.resolveSibling(file.getFileName() + "." + UUID.randomUUID() + ".bak");
        final boolean hadBookmarks = Files.isRegularFile(file);
        if (hadBookmarks) Files.move(file, backup);
        return () -> {
            if (hadBookmarks) Files.move(backup, file, StandardCopyOption.REPLACE_EXISTING);
            else if (Files.isRegularFile(file)) Files.move(file, evidence.resolve(file.getFileName()));
        };
    }

    private static boolean hasExplainHint(final ClientGameTestContext context, final int slot) {
        return context.computeOnClient(client -> {
            final var stack = client.player.containerMenu.getSlot(slot).getItem();
            final String hint = Component.translatable("tooltip.warlockery.explain_item",
                ManualExplainControls.EXPLAIN.getTranslatedKeyMessage()).getString();
            return Screen.getTooltipFromItem(client, stack).stream().anyMatch(line -> line.getString().equals(hint));
        });
    }

    private void checkExplainItem(final ClientGameTestContext context, final Path evidence) throws Exception {
        context.runOnClient(client -> {
            final var potion = new ItemStack(net.minecraft.world.item.Items.POTION);
            check(ManualItemLookup.find(potion).isEmpty(), "An ordinary potion has no Warlockery lesson");
            CustomBrewRuntime.write(potion, new CustomBrewFormula(List.of("capacity", "container"), List.of(),
                CustomBrewDelivery.DRINKABLE, List.of(), List.of(), 8, 2, 1, 1, 1, 1, 0, 0x7FC8B8, 3.0F, 1.0F,
                false, false, false, false, 0));
            check(ManualItemLookup.find(potion).filter(ManualBookLinks.reference("brews", "custom_brews")::equals).isPresent(),
                "A potion carrying a custom brew formula opens the custom brewing lesson");
        });
        checks.add("Potion lookup follows its custom brew formula and ignores ordinary potions.");
        context.getInput().pressKey(InputConstants.KEY_E);
        context.waitForScreen(InventoryScreen.class);
        context.waitFor(client -> ManualJeiAcceptance.runtime() != null
            && ManualJeiAcceptance.runtime().getScreenHelper().getGuiProperties(client.gui.screen()).isPresent()
            && client.player.containerMenu.getSlot(9).getItem().is(ModItems.ALL.get("ruby_slippers").get())
            && client.player.containerMenu.getSlot(10).getItem().is(net.minecraft.world.item.Items.SPONGE));
        final var inventory = context.computeOnClient(client -> client.gui.screen());
        final int[] sponge = ManualJeiAcceptance.menuSlotCenter(context, 10);
        cursor(context, sponge[0], sponge[1]);
        context.waitTicks(3);
        check(!hasExplainHint(context, 10), "A sponge does not advertise a missing page");
        context.getInput().pressKey(InputConstants.KEY_H);
        context.waitTicks(3);
        check(context.computeOnClient(client -> client.gui.screen() == inventory),
            "An unsupported item leaves the inventory open");

        final int[] slippers = ManualJeiAcceptance.menuSlotCenter(context, 9);
        cursor(context, slippers[0], slippers[1]);
        screenshot(context, evidence, "explain-hover-ruby-slippers");
        check(hasExplainHint(context, 9), "Ruby Slippers show the bound key in the item tooltip");
        context.getInput().pressKey(InputConstants.KEY_H);
        context.waitForScreen(ManualScreen.class);
        check(context.computeOnClient(client -> "ruby_slippers".equals(selected(client.gui.screen()))
            && "ingredient_book_satchel".equals(((ManualProfile) field(client.gui.screen(), "manual")).id())),
            "H opens the Satchel lesson for Ruby Slippers without owning any books");
        assertArticle(context, "Bound Waystone");
        check(buttonVisible(context, motionLabel("expand")) && context.computeOnClient(client ->
            playback(client.gui.screen()).inline() && playback(client.gui.screen()).playing()),
            "Opening the Ruby Slippers lesson from inventory starts its inline illustration");
        screenshot(context, evidence, "explain-ruby-slippers");
        clickButton(context, Component.translatable("screen.warlockery.manual.back").getString());
        context.waitFor(client -> client.gui.screen() == inventory && client.player.containerMenu.getCarried().isEmpty(), 30);
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitFor(client -> client.gui.screen() == null);
        checks.add("H ignores a sponge, explains Ruby Slippers without a book and returns to the same inventory.");
    }

    private void checkAllBooks(final ClientGameTestContext context, final Path evidence) throws Exception {
        final var source = context.computeOnClient(client -> client.gui.screen());
        final String original = context.computeOnClient(client -> selected(client.gui.screen()));
        final String query = Component.translatable("item.warlockery.ruby_slippers").getString();
        final String allBooks = Component.translatable("screen.warlockery.manual.all_books").getString();
        final String thisBook = Component.translatable("screen.warlockery.manual.this_book").getString();
        clickButton(context, allBooks);
        search(context, query);
        final String firstLabel = context.computeOnClient(client -> client.gui.screen().children().stream()
            .filter(ManualNavigationButton.class::isInstance).map(ManualNavigationButton.class::cast)
            .filter(button -> button.isVisible() && button.active).findFirst().orElseThrow()
            .getMessage().getString());
        check(firstLabel.contains(query) && (firstLabel.contains(Component.translatable("manual.warlockery.satchel.title").getString())
            || firstLabel.contains(Component.translatable("manual.warlockery.symbology.title").getString())),
            "An exact cross-book match shows the item and its book: " + firstLabel);
        assertWidgetsFit(context);
        assertNavigationLabelsFit(context);
        screenshot(context, evidence, "all-books-ruby-slippers");
        clickButton(context, firstLabel);
        context.waitFor(client -> client.gui.screen() instanceof ManualScreen && client.gui.screen() != source
            && "ruby_slippers".equals(selected(client.gui.screen())), 30);
        assertArticle(context, "Bound Waystone");
        clickButton(context, Component.translatable("screen.warlockery.manual.back").getString());
        context.waitFor(client -> client.gui.screen() == source && query.equals(field(source, "query"))
            && (boolean) field(source, "allBooks"), 30);
        check(buttonVisible(context, firstLabel), "Back restores the cross-book result list");
        clickButton(context, thisBook);
        check(context.computeOnClient(client -> query.equals(field(source, "query")) && !(boolean) field(source, "allBooks"))
            && !buttonVisible(context, firstLabel), "This book keeps the query and hides results from other books");
        clickButton(context, allBooks);
        check(buttonVisible(context, firstLabel), "All books finds the other book again");
        context.getInput().pressKey(InputConstants.KEY_RETURN);
        context.waitFor(client -> client.gui.screen() instanceof ManualScreen && client.gui.screen() != source
            && "ruby_slippers".equals(selected(client.gui.screen())), 30);
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitFor(client -> client.gui.screen() == source && (boolean) field(source, "allBooks")
            && query.equals(((EditBox) field(source, "searchBox")).getValue()), 30);
        // This sentence is only in the body. The first book and the Satchel share section IDs.
        search(context, "bed or respawn anchor");
        context.waitFor(client -> client.gui.screen().children().stream()
            .filter(ManualNavigationButton.class::isInstance).map(ManualNavigationButton.class::cast)
            .anyMatch(button -> button.getMessage().getString().equals(firstLabel)), 100);
        screenshot(context, evidence, "all-books-passage");
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitFor(client -> client.gui.screen() == source && original.equals(selected(source))
            && "".equals(field(source, "query")), 30);
        check(buttonVisible(context, allBooks), "Escape resets the scope to this book");
        checks.add("Click and Enter open another volume. Back retains results, switching scope keeps the query, and Escape restores the lesson.");
    }

    private static ManualPlayback playback(final Screen screen) {
        return (ManualPlayback) field(screen, "playback");
    }

    private static String motionLabel(final String control) {
        return Component.translatable("manual.warlockery.motion." + control).getString();
    }

    private void checkIllustration(final ClientGameTestContext context, final Path evidence) throws Exception {
        final var source = context.computeOnClient(client -> client.gui.screen());
        final var chalk = context.computeOnClient(client -> playback(source));
        final String back = Component.translatable("screen.warlockery.manual.back").getString();
        check(context.computeOnClient(client -> "".equals(field(source, "query")) && chalk.inline() && chalk.playing() && chalk.count() == 2),
            "The Golden Chalk page plays inline when search is closed");
        clickButton(context, motionLabel("pause"));
        final int paused = context.computeOnClient(client -> (int) field(chalk, "ticks"));
        context.waitTicks(3);
        check(context.computeOnClient(client -> !chalk.playing() && (int) field(chalk, "ticks") == paused),
            "Pausing holds the inline frame");
        clickButton(context, motionLabel("play"));
        context.waitFor(client -> chalk.playing() && (int) field(chalk, "ticks") != paused, 20);
        clickButton(context, motionLabel("pause"));
        final int start = context.computeOnClient(client -> chalk.step());
        clickButton(context, motionLabel("expand"));
        context.waitForScreen(ManualTheatreScreen.class);
        assertWidgetsFit(context);
        check(context.computeOnClient(client -> playback(client.gui.screen()) == chalk && !chalk.playing()
            && chalk.step() == start), "Enlarging keeps the paused step");
        clickButton(context, motionLabel("next"));
        check(context.computeOnClient(client -> !chalk.playing() && chalk.step() == (start + 1) % chalk.count()),
            "Next advances exactly one step and stays paused");
        screenshot(context, evidence, "motion-golden-chalk-expanded");
        clickButton(context, motionLabel("replay"));
        check(context.computeOnClient(client -> chalk.playing() && chalk.step() == 0), "Replay starts at the first step");

        // Follow the actual Gypsum link, so a fresh illustration must inherit the reader's setting.
        final String enabled = context.computeOnClient(client -> chalk.autoplayLabel().getString());
        try {
            clickButton(context, enabled);
            check(context.computeOnClient(client -> !chalk.playing()), "Turning off autoplay pauses the current lesson");
            clickButton(context, back);
            context.waitFor(client -> client.gui.screen() == source && playback(source) == chalk
                && "golden_chalk".equals(selected(source)) && (int) field(source, "bodyPage") == 0, 30);
            clickButton(context, ManualIngredientGuide.source("warlockery:ingredient_gypsum").orElseThrow().label().getString());
            context.waitFor(client -> client.gui.screen() instanceof ManualScreen && client.gui.screen() != source
                && "machine_recipe_distill_vitriol".equals(selected(client.gui.screen())), 30);
            final var linked = context.computeOnClient(client -> client.gui.screen());
            final var recipe = context.computeOnClient(client -> playback(linked));
            check(context.computeOnClient(client -> recipe.inline() && !recipe.playing() && recipe.step() == 0),
                "The linked distillation illustration starts paused");
            clickButton(context, motionLabel("expand"));
            context.waitForScreen(ManualTheatreScreen.class);
            clickButton(context, motionLabel("next"));
            screenshot(context, evidence, "motion-gypsum-recipe");
            clickButton(context, context.computeOnClient(client -> recipe.autoplayLabel().getString()));
            check(buttonVisible(context, enabled) && context.computeOnClient(client -> recipe.playing()),
                "The linked lesson can turn autoplay back on");
            clickButton(context, back);
            context.waitFor(client -> client.gui.screen() == linked, 30);
            clickButton(context, back);
            context.waitFor(client -> client.gui.screen() == source && playback(source) == chalk
                && "golden_chalk".equals(selected(source)) && (int) field(source, "bodyPage") == 0, 30);
        } finally {
            context.runOnClient(client -> {
                if (!enabled.equals(chalk.autoplayLabel().getString())) chalk.toggleAutoplay();
            });
        }
        checks.add("Inline pause and play, enlarged stepping and replay, the Gypsum link and autoplay across lessons.");
    }

    private void checkCompactIllustration(final ClientGameTestContext context, final Path evidence,
                                          final String section, final int page) throws Exception {
        final var source = context.computeOnClient(client -> client.gui.screen());
        final var scene = context.computeOnClient(client -> playback(source));
        check(context.computeOnClient(client -> !scene.inline() && scene.playing()) && !buttonVisible(context, motionLabel("expand")),
            "At GUI scale 3 the reopened lesson uses Watch and remembers autoplay");
        clickButton(context, motionLabel("watch"));
        context.waitForScreen(ManualTheatreScreen.class);
        assertWidgetsFit(context);
        context.getInput().pressKey(InputConstants.KEY_RIGHT);
        final int step = context.computeOnClient(client -> scene.step());
        check(context.computeOnClient(client -> playback(client.gui.screen()) == scene && !scene.playing()),
            "The right arrow pauses the enlarged illustration for inspection");
        screenshot(context, evidence, "motion-compact-watch");
        clickButton(context, Component.translatable("screen.warlockery.manual.back").getString());
        context.waitFor(client -> client.gui.screen() == source && section.equals(selected(source))
            && (int) field(source, "bodyPage") == page && playback(source) == scene && scene.step() == step, 30);
        checks.add("Watch on the compact layout returns to the same later page and illustration step.");
    }

    private void checkStructure(final ClientGameTestContext context, final Path evidence) throws Exception {
        selectSection(context, "first_project");
        final var source = context.computeOnClient(client -> client.gui.screen());
        clickButton(context, Component.translatable("screen.warlockery.manual.structure.open").getString());
        context.waitForScreen(ManualStructureScreen.class);
        final var viewer = context.computeOnClient(client -> client.gui.screen());
        assertWidgetsFit(context);
        screenshot(context, evidence, "distilling-altar-guide");
        clickButton(context, Component.translatable("screen.warlockery.manual.structure.rotate_right").getString());
        context.waitFor(client -> (int) field(viewer, "rotation") == 1, 30);
        clickButton(context, Component.translatable("screen.warlockery.manual.previous").getString());
        context.waitFor(client -> (int) field(viewer, "step") == 1, 30);
        screenshot(context, evidence, "distilling-altar-rotated-first-step");
        clickButton(context, Component.translatable("screen.warlockery.manual.back").getString());
        context.waitFor(client -> client.gui.screen() == source && "first_project".equals(selected(source)), 30);
        checks.add("The Distilling altar guide rotates, steps back a layer and returns to the same lesson.");
    }

    private void checkStructureViews(final ClientGameTestContext context, final Path evidence) throws Exception {
        record Lesson(String book, String section) {}
        final var original = context.computeOnClient(client -> client.gui.screen());
        final int scale = context.computeOnClient(client -> client.options.guiScale().get());
        final String villages = "ingredient_book_villages";
        try {
            context.runOnClient(client -> { client.options.guiScale().set(2); client.resizeGui(); });
            for (var guide : ManualStructure.values()) {
                Lesson lesson = switch (guide) {
                    case ALTAR -> new Lesson("ingredient_book_distilling", "first_project");
                    case CAULDRON -> new Lesson("cauldronbook", "first_project");
                    case QUARRY -> new Lesson(villages, "quarry");
                    case SMELTER -> new Lesson(villages, "smelter");
                    case CORNERS -> new Lesson(villages, "pit_corners");
                    case CROWN -> new Lesson(villages, "rings");
                    case FUNNELS -> new Lesson("ingredient_book_oven", "funnels");
                    case BREWING -> new Lesson("cauldronbook", "circle_brewing");
                    case BINDING -> new Lesson(villages, "binding");
                    case BROILING -> new Lesson("ingredient_book_circle_magic", "first_project");
                };
                var book = ManualProfile.find(lesson.book()).orElseThrow();
                context.runOnClient(client -> ManualScreen.open(new ManualView(book, List.of(lesson.section()))));
                context.waitForScreen(ManualScreen.class);
                final var page = context.computeOnClient(client -> client.gui.screen());
                clickButton(context, Component.translatable("screen.warlockery.manual.structure.open").getString());
                context.waitForScreen(ManualStructureScreen.class);
                final var viewer = context.computeOnClient(client -> client.gui.screen());
                check(context.computeOnClient(client -> field(viewer, "structure") == guide
                    && !(boolean) field(viewer, "topDown") && (int) field(viewer, "step") == guide.steps.size()),
                    "The build guide opens the complete isometric diagram for " + guide);
                assertWidgetsFit(context);
                final String name = "guide-" + guide.name().toLowerCase(java.util.Locale.ROOT);
                cursor(context, 1, 1);
                screenshot(context, evidence, name + "-isometric");
                clickButton(context, Component.translatable("screen.warlockery.manual.structure.top").getString());
                context.waitFor(client -> client.gui.screen() == viewer && (boolean) field(viewer, "topDown"), 30);
                cursor(context, 1, 1);
                screenshot(context, evidence, name + "-top");
                clickButton(context, Component.translatable("screen.warlockery.manual.structure.first").getString());
                context.waitFor(client -> (int) field(viewer, "step") == 1, 30);
                clickButton(context, Component.translatable("screen.warlockery.manual.structure.overview").getString());
                context.waitFor(client -> (int) field(viewer, "step") == guide.steps.size(), 30);
                clickButton(context, Component.translatable("screen.warlockery.manual.back").getString());
                context.waitFor(client -> client.gui.screen() == page && lesson.section().equals(selected(page)), 30);
            }
        } finally {
            context.runOnClient(client -> {
                client.options.guiScale().set(scale);
                client.resizeGui();
                client.gui.setScreen(original);
            });
        }
        checks.add("Every build guide opens from its lesson, switches to top view at GUI scale 2 and returns to that page.");
    }

    private void checkStartAndChalkChapters(final ClientGameTestContext context, final Path evidence) throws Exception {
        final List<String> recipes = List.of("crafting_chalkritual", "crafting_chalkheart_from_gypsum",
            "crafting_chalkinfernal", "crafting_chalk_veil");
        String chalkTitle = context.computeOnClient(client -> {
            var manual = (ManualProfile) field(client.gui.screen(), "manual");
            check(manual.chapters().getFirst().sections().equals(List.of("preamble")) && selected(client.gui.screen()).equals("preamble"),
                "Circle Magic starts on a separate Introduction");
            var chalk = manual.chapterFor("chalk");
            check(chalk.sections().containsAll(recipes), "The Chalk chapter contains all four chalk recipes");
            return Component.translatable(chalk.titleKey()).getString();
        });
        check(context.computeOnClient(client -> (boolean) field(client.gui.screen(), "chapterIndex")),
            "A newly opened Circle Magic manual starts at its contents");
        screenshot(context, evidence, "circle-contents-introduction");
        clickNavigationButton(context, chalkTitle);
        assertNavigationLabelsFit(context);
        check(context.computeOnClient(client -> {
            var screen = client.gui.screen();
            var order = results(screen);
            int chalk = order.indexOf("chalk");
            return selected(screen).equals("chalk") && chalk >= 0 && chalk + 1 < order.size()
                && order.get(chalk + 1).equals("golden_chalk") && recipes.stream().noneMatch(order::contains);
        }), "The Chalk chapter leads straight to using Golden Chalk without intervening recipes");
        screenshot(context, evidence, "chalk-chapter-lessons");
        final String next = Component.translatable("screen.warlockery.manual.next").getString();
        for (int turn = 0; turn < 20 && context.computeOnClient(client -> selected(client.gui.screen()).equals("chalk")); turn++) {
            clickButton(context, next);
        }
        check(context.computeOnClient(client -> selected(client.gui.screen()).equals("golden_chalk")),
            "Turning past the Chalk lesson opens the Golden Chalk guide");
        search(context, "chalk");
        for (String section : recipes) {
            clickResult(context, section);
            assertArticle(context, "Produces");
            check(context.computeOnClient(client -> playback(client.gui.screen()) == null),
                "Looking up " + section + " only opens its recipe reference");
            assertNavigationLabelsFit(context);
            screenshot(context, evidence, "chalk-search-" + section);
        }
        context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
        context.waitFor(client -> "golden_chalk".equals(selected(client.gui.screen()))
            && "".equals(field(client.gui.screen(), "query")), 30);
        checks.add("Chalk leads to using Golden Chalk. Search opens all four recipe references and Escape restores the guide.");
    }

    private static void assertNavigationLabelsFit(final ClientGameTestContext context) {
        List<String> failures = context.computeOnClient(client -> client.gui.screen().children().stream()
            .filter(Button.class::isInstance).map(Button.class::cast)
            .filter(button -> button.isVisible() && button.getClass().getSimpleName().equals("ManualNavigationButton"))
            .filter(button -> button.getHeight() < Math.max(18, client.font.split(
                ManualTypography.readable(button.getMessage()), Math.max(1, button.getWidth() - 8)).size() * 11 + 8))
            .map(button -> button.getMessage().getString() + " within " + button.getWidth() + "x" + button.getHeight())
            .toList());
        check(failures.isEmpty(), "Every navigation button has room for its complete wrapped label: " + failures);
    }

    private void checkFoundationScrolling(final ClientGameTestContext context, final Path evidence) throws Exception {
        search(context, "");
        if (!context.computeOnClient(client -> (boolean) field(client.gui.screen(), "chapterIndex"))) {
            clickButton(context, Component.translatable("screen.warlockery.manual.table_of_contents").getString());
        }
        final var book = ManualProfile.find("ingredient_book_circle_magic").orElseThrow();
        final var chapter = book.chapterFor("arthana");
        clickNavigationButton(context, Component.translatable(chapter.titleKey()).getString());
        final String selectedBefore = context.computeOnClient(client -> selected(client.gui.screen()));
        final String firstTitle = book.sectionTitle("arthana").getString();
        final String lastTitle = book.sectionTitle(chapter.sections().getLast()).getString();
        int advances = 0;
        while (!buttonVisible(context, lastTitle) && advances < 30) {
            int before = navigationOffset(context);
            scrollNavigation(context, -1);
            check(navigationOffset(context) > before, "Native downward scrolling advances the navigation list");
            check(context.computeOnClient(client -> selected(client.gui.screen()).equals(selectedBefore)),
                "Scrolling leaves the selected article unchanged even when its button is offscreen");
            assertNavigationLabelsFit(context);
            advances++;
        }
        check(advances > 0 && buttonVisible(context, lastTitle), "Native scrolling reaches the last Foundations chapter entry at GUI scale 3");
        screenshot(context, evidence, "scale-3-foundations-navigation-bottom");
        while (navigationOffset(context) > 0) {
            int before = navigationOffset(context);
            scrollNavigation(context, 1);
            check(navigationOffset(context) < before, "Native upward scrolling returns toward the first entry");
        }
        check(buttonVisible(context, firstTitle), "Scrolling back restores the first Foundations article button");
        check(context.computeOnClient(client -> selected(client.gui.screen()).equals(selectedBefore)),
            "Manual scrolling never changes the selected article");
        screenshot(context, evidence, "scale-3-foundations-navigation-top");
        checks.add("At GUI scale 3, scrolling reaches the end of Circle Foundations and returns without changing the selection.");
    }

    private static int navigationOffset(final ClientGameTestContext context) {
        return context.computeOnClient(client -> (int) field(client.gui.screen(), "sectionOffset"));
    }

    private static void scrollNavigation(final ClientGameTestContext context, final int direction) {
        int[] point = context.computeOnClient(client -> {
            ManualLayout layout = ManualLayout.calculate(client.gui.screen().width, client.gui.screen().height);
            return new int[] {layout.navigationLeft() + 12, layout.sectionListTop() + 12};
        });
        cursor(context, point[0], point[1]);
        context.getInput().scroll(direction);
        context.waitTicks(3);
    }

    private static boolean buttonVisible(final ClientGameTestContext context, final String label) {
        return context.computeOnClient(client -> client.gui.screen().children().stream()
            .filter(Button.class::isInstance).map(Button.class::cast)
            .anyMatch(button -> button.isVisible() && button.active && button.getMessage().getString().replace("â–¶ ", "").equals(label)));
    }

    private static void clickNavigationButton(final ClientGameTestContext context, final String label) {
        for (int attempt = 0; !buttonVisible(context, label) && attempt < 30; attempt++) {
            int before = navigationOffset(context);
            scrollNavigation(context, -1);
            if (navigationOffset(context) == before) break;
        }
        for (int attempt = 0; !buttonVisible(context, label) && navigationOffset(context) > 0 && attempt < 30; attempt++) {
            scrollNavigation(context, 1);
        }
        clickButton(context, label);
    }

    private static void assertFamiliarNavigationWraps(final ClientGameTestContext context) {
        check(context.computeOnClient(client -> client.gui.screen().children().stream()
            .filter(Button.class::isInstance).map(Button.class::cast)
            .filter(button -> button.isVisible() && button.getMessage().getString().replace("â–¶ ", "")
                .equals(Component.translatable("ritual.warlockery.summon_familiar.title").getString()))
            .anyMatch(button -> button.getClass().getSimpleName().equals("ManualNavigationButton")
                && client.font.split(ManualTypography.readable(button.getMessage()), button.getWidth() - 8).size() >= 2)),
            "The full Rite of Summoning: Familiar navigation label wraps across multiple lines at GUI scale 3");
    }

    @SuppressWarnings("unchecked")
    private static List<String> results(final Object screen) {
        return (List<String>) field(screen, "filteredSections");
    }

    /** Duplicate translated labels must still address the right visible row. Only use the screen's actual buttons. */
    private static void clickResult(final ClientGameTestContext context, final String section) {
        final int target = context.computeOnClient(client -> results(client.gui.screen()).indexOf(section));
        check(target >= 0, "Missing search result for " + section);
        for (int attempt = 0; attempt < 200; attempt++) {
            final int offset = navigationOffset(context);
            final int[] point = context.computeOnClient(client -> {
                final var screen = client.gui.screen();
                final var entries = screen.children().stream()
                    .filter(ManualNavigationButton.class::isInstance).map(ManualNavigationButton.class::cast)
                    .filter(button -> button.isVisible() && button.active).toList();
                final int row = target - offset;
                if (row < 0 || row >= entries.size()) return new int[0];
                final var entry = entries.get(row);
                final var profile = (ManualProfile) field(screen, "manual");
                check(entry.getMessage().getString().replace("▶ ", "").equals(profile.sectionTitle(section).getString()),
                    "Visible search result matches " + section);
                return new int[] {entry.getX() + entry.getWidth() / 2, entry.getY() + entry.getHeight() / 2};
            });
            if (point.length == 2) {
                click(context, point[0], point[1]);
                context.waitFor(client -> selected(client.gui.screen()).equals(section)
                    && (int) field(client.gui.screen(), "bodyPage") == 0, 30);
                return;
            }
            scrollNavigation(context, target < offset ? 1 : -1);
            if (navigationOffset(context) == offset) break;
        }
        throw new AssertionError("Cannot scroll to result " + section);
    }

    static void selectSection(final ClientGameTestContext context, final String section) {
        final String title = context.computeOnClient(client ->
            ((ManualProfile) field(client.gui.screen(), "manual")).sectionTitle(section).getString());
        search(context, title.substring(0, Math.min(80, title.length())));
        clickResult(context, section);
        clickButton(context, Component.translatable("screen.warlockery.manual.clear_search").getString());
        context.waitFor(client -> selected(client.gui.screen()).equals(section)
            && "".equals(field(client.gui.screen(), "query")));
    }

    private void checkSearchNavigation(final ClientGameTestContext context, final Path evidence) throws Exception {
        final String original = context.computeOnClient(client -> selected(client.gui.screen()));
        final String next = Component.translatable("screen.warlockery.manual.next").getString();
        final String clear = Component.translatable("screen.warlockery.manual.clear_search").getString();
        search(context, "chalk");
        final var matches = context.computeOnClient(client -> List.copyOf(results(client.gui.screen())));
        check(matches.getFirst().equals("chalk"), "An exact title ranks above incidental mentions");
        final var book = ManualProfile.find("ingredient_book_circle_magic").orElseThrow();
        final var other = matches.stream().filter(section -> !book.chapterFor(section).equals(book.chapterFor("chalk")))
            .findFirst().orElseThrow(() -> new AssertionError("The result list must span chapters"));
        clickResult(context, "chalk");
        clickButton(context, next);
        check(context.computeOnClient(client -> selected(client.gui.screen()).equals("chalk")
            && (int) field(client.gui.screen(), "bodyPage") == 1
            && "chalk".equals(field(client.gui.screen(), "query"))), "Turning a page keeps the search");
        clickResult(context, other);
        check(context.computeOnClient(client -> field(client.gui.screen(), "selectedChapter").equals(book.chapterFor(other).id())
            && "chalk".equals(field(client.gui.screen(), "query"))), "Results switch chapters without dropping the query");
        assertNavigationLabelsFit(context);
        assertWidgetsFit(context);
        screenshot(context, evidence, "book-wide-search");
        context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
        context.waitFor(client -> client.gui.screen() instanceof ManualScreen
            && original.equals(selected(client.gui.screen())) && "".equals(field(client.gui.screen(), "query")), 30);

        selectSection(context, "rite_summon_familiar");
        final String ritual = Component.translatable("screen.warlockery.manual.perform_ritual").getString();
        check(buttonVisible(context, ritual), "A ritual entry has a casting checklist");
        search(context, "zzzzzzzz");
        check(context.computeOnClient(client -> results(client.gui.screen()).isEmpty()
            && client.gui.screen().children().stream().noneMatch(widget -> widget instanceof ManualReferenceButton
                || widget instanceof ManualNavigationButton)), "A miss removes results and all article links");
        check(!buttonVisible(context, ritual) && !buttonVisible(context, next) && buttonVisible(context, clear),
            "No stale ritual or page action is available after a miss");
        screenshot(context, evidence, "book-search-no-matches");
        clickButton(context, clear);
        check(context.computeOnClient(client -> "rite_summon_familiar".equals(selected(client.gui.screen())))
            && buttonVisible(context, ritual), "Clear after a miss restores the prior ritual entry");
        checks.add("Book-wide search, exact names, results across chapters, paging, Escape and empty-state controls.");
    }

    static void search(final ClientGameTestContext context, final String query) {
        final double[] point = context.computeOnClient(client -> client.gui.screen().children().stream()
            .filter(EditBox.class::isInstance).map(EditBox.class::cast)
            .map(box -> new double[] {box.getX() + box.getWidth() / 2.0, box.getY() + 10})
            .findFirst().orElseThrow());
        click(context, point[0], point[1]);
        int length = context.computeOnClient(client -> ((String) field(client.gui.screen(), "query")).length());
        context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_END);
        for (int index = 0; index < length; index++) {
            context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE);
            context.waitTicks(1);
        }
        context.getInput().typeChars(query);
        context.waitTicks(4);
        String actual = context.computeOnClient(client -> (String) field(client.gui.screen(), "query"));
        if (!actual.equals(query)) {
            context.takeScreenshot("search-input-mismatch");
            throw new AssertionError("Native manual search expected '" + query + "', got '" + actual + "'");
        }
    }

    static void clickButton(final ClientGameTestContext context, final String label) {
        final double[] point = context.computeOnClient(client -> client.gui.screen().children().stream()
            .filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
            .filter(button -> button.isVisible() && button.active && button.getMessage().getString().replace("â–¶ ", "").equals(label))
            .map(button -> new double[] {button.getX() + button.getWidth() / 2.0, button.getY() + button.getHeight() / 2.0})
            .findFirst().orElseGet(() -> new double[] {-1, -1}));
        if (point[0] < 0) {
            Path capture = context.takeScreenshot("missing-button-" + label.replaceAll("[^a-zA-Z0-9]", "_"));
            String visible = context.computeOnClient(client -> client.gui.screen().children().stream()
                .filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
                .map(button -> button.getMessage().getString() + " active=" + button.active).toList().toString());
            throw new AssertionError("Missing active button: " + label + "; actual " + visible + "; screenshot " + capture);
        }
        click(context, point[0], point[1]);
    }

    static void click(final ClientGameTestContext context, final double x, final double y) {
        cursor(context, x, y);
        context.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(3);
    }

    static void cursor(final ClientGameTestContext context, final double x, final double y) {
        final double[] point = context.computeOnClient(client -> new double[] {
            x * client.getWindow().getScreenWidth() / client.getWindow().getGuiScaledWidth(),
            y * client.getWindow().getScreenHeight() / client.getWindow().getGuiScaledHeight()
        });
        context.getInput().setCursorPos(point[0], point[1]);
    }

    private void screenshot(final ClientGameTestContext context, final Path evidence, final String name) throws Exception {
        saveScreenshot(context, evidence, name, screenshots);
    }

    static void saveScreenshot(final ClientGameTestContext context, final Path evidence, final String name,
        final List<String> screenshots) throws Exception {
        context.waitTicks(3);
        Path captured = context.takeScreenshot(name);
        Path destination = evidence.resolve(name + ".png");
        Files.copy(captured, destination);
        screenshots.add(destination.toString());
    }

    private static void assertWidgetsFit(final ClientGameTestContext context) {
        check(context.computeOnClient(client -> client.gui.screen().children().stream()
            .filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
            .filter(widget -> widget.isVisible()).allMatch(widget -> widget.getX() >= 0 && widget.getY() >= 0
                && widget.getX() + widget.getWidth() <= client.gui.screen().width
                && widget.getY() + widget.getHeight() <= client.gui.screen().height)), "Every visible manual control fits the viewport");
    }

    private static void assertArticle(final ClientGameTestContext context, final String... expected) {
        String text = context.computeOnClient(client -> article(client.gui.screen()).body().getString());
        for (String term : expected) check(text.contains(term), "Selected article contains " + term + ": " + text);
    }

    private static ManualArticleCatalog.Article article(final Object screen) {
        return ManualArticleCatalog.article((ManualProfile) field(screen, "manual"), selected(screen));
    }

    private static String selected(final Object screen) { return (String) field(screen, "selectedSection"); }

    private static Object field(final Object object, final String name) {
        try {
            Field field = object.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(object);
        } catch (ReflectiveOperationException failure) { throw new AssertionError("Cannot observe manual " + name, failure); }
    }

    static void check(final boolean value, final String message) { if (!value) throw new AssertionError(message); }
}
