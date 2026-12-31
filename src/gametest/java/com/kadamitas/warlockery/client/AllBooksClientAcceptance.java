package com.kadamitas.warlockery.client;

import com.google.gson.GsonBuilder;
import com.kadamitas.warlockery.item.manual.ManualProfile;
import com.kadamitas.warlockery.registry.ModItems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public final class AllBooksClientAcceptance implements FabricClientGameTest {
    private final List<Map<String, Object>> sections = new ArrayList<>();
    private final List<String> screenshots = new ArrayList<>();
    private Path evidence;
    private final boolean introductionsOnly = "introductions".equals(System.getProperty("warlockery.bookIds"));

    @Override public void runTest(ClientGameTestContext context) {
        evidence = ClientEvidence.root()
            .resolve("all-books").resolve(UUID.randomUUID().toString());
        try {
            Files.createDirectories(evidence);
            context.getInput().resizeWindow(1280, 800);
            context.runOnClient(client -> { client.options.guiScale().set(2); client.resizeGui(); });
            try (var world = context.worldBuilder().create()) {
                world.getConnection().waitForChunksRender();
                var requestedBooks = java.util.Arrays.stream(System.getProperty("warlockery.bookIds", "").split(","))
                    .filter(value -> !value.isBlank()).collect(java.util.stream.Collectors.toSet());
                for (var book : ManualProfile.profiles().stream().filter(book -> !book.id().equals("ingredient_vbook_page"))
                    .filter(book -> introductionsOnly || requestedBooks.isEmpty() || requestedBooks.contains(book.id())).sorted(java.util.Comparator.comparingInt(
                    book -> book.id().equals("ingredient_book_circle_magic") ? 0 : 1)).toList()) {
                    world.getServer().runOnServer(server -> {
                        var player = world.getConnection().getServerPlayer();
                        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                        player.getInventory().clearContent();
                        player.getInventory().setItem(0, new ItemStack(ModItems.ALL.get(book.id()).get()));
                        player.getInventory().setSelectedSlot(0);
                        player.inventoryMenu.broadcastChanges();
                    });
                    world.getConnection().waitForClientboundPackets();
                    context.runOnClient(client -> client.player.setXRot(-80));
                    if (!introductionsOnly && book.id().equals("vampirebook")) {
                        for (int unlocked = 4; unlocked < book.sections().size(); unlocked++) {
                            world.getServer().runOnServer(server -> {
                                var player = world.getConnection().getServerPlayer();
                                player.getInventory().setItem(1, new ItemStack(ModItems.ALL.get("ingredient_vbook_page").get()));
                                player.inventoryMenu.broadcastChanges();
                            });
                            world.getConnection().waitForClientboundPackets();
                            context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_2);
                            context.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);
                            int expectedUnlocked = unlocked + 1;
                            world.getServer().waitFor(server -> com.kadamitas.warlockery.item.manual.ManualProgress.unlockedSectionCount(
                                book, world.getConnection().getServerPlayer().getInventory().getItem(0)) == expectedUnlocked);
                            ManualClientAcceptance.check(world.getServer().computeOnServer(server ->
                                world.getConnection().getServerPlayer().getInventory().getItem(1).isEmpty()), "Using a torn page must consume it and unlock one section");
                        }
                        context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_1);
                    }
                    context.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);
                    context.waitForScreen(ManualScreen.class);
                    for (var section : introductionsOnly ? List.of("preamble") : book.sections()) {
                        var row = new LinkedHashMap<String, Object>();
                        row.put("book", book.id()); row.put("section", section); row.put("status", "RUNNING");
                        sections.add(row); write(false, "");
                        if ("preamble".equals(section)) {
                            if (!introductionsOnly) ManualClientAcceptance.selectSection(context, section);
                            ManualClientAcceptance.check(book.chapters().getFirst().sections().equals(List.of("preamble"))
                                && context.computeOnClient(client -> section.equals(field(client.gui.screen(), "selectedSection"))),
                                book.id() + " must open with a separate Introduction");
                        } else {
                            ManualClientAcceptance.clickButton(context, Component.translatable("screen.warlockery.manual.next").getString());
                        }
                        context.waitFor(client -> section.equals(field(client.gui.screen(), "selectedSection")));
                        String body = context.computeOnClient(client -> ManualArticleCatalog.article(book, section).body().getString());
                        ManualClientAcceptance.check(!body.isBlank(), "Book article must not be empty: " + section);
                        row.put("text", body);
                        int pages = context.computeOnClient(client -> {
                            try {
                                var method = ManualScreen.class.getDeclaredMethod("bodyPages", ManualLayout.class, String.class);
                                method.setAccessible(true);
                                return ((List<?>) method.invoke(client.gui.screen(), ManualLayout.calculate(client.gui.screen().width, client.gui.screen().height), section)).size();
                            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
                        });
                        if ("preamble".equals(section)) ManualClientAcceptance.check(pages == 1,
                            book.id() + " Introduction takes " + pages + " pages at GUI scale 2");
                        for (int page = 0; page < pages; page++) {
                            if (page > 0) ManualClientAcceptance.clickButton(context, Component.translatable("screen.warlockery.manual.next").getString());
                            int expected = page;
                            ManualClientAcceptance.check(context.computeOnClient(client -> section.equals(field(client.gui.screen(), "selectedSection"))
                                && (int) field(client.gui.screen(), "bodyPage") == expected), "Next must expose the requested page");
                            ManualClientAcceptance.check(context.computeOnClient(client -> client.gui.screen().children().stream()
                                .filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast).filter(widget -> widget.visible)
                                .allMatch(widget -> widget.getX() >= 0 && widget.getY() >= 0 && widget.getX() + widget.getWidth() <= client.gui.screen().width
                                    && widget.getY() + widget.getHeight() <= client.gui.screen().height)), "Visible book controls must fit");
                            ManualClientAcceptance.saveScreenshot(context, evidence, book.id() + "-" + section + "-" + page, screenshots);
                        }
                        if (introductionsOnly) {
                            String project = book.sections().get(1);
                            String link = context.computeOnClient(client -> new ManualBookLinks.Reference(book, project).label().getString());
                            ManualClientAcceptance.clickButton(context, link);
                            checkProject(context, book, project);
                            ManualClientAcceptance.saveScreenshot(context, evidence, book.id() + "-" + project + "-0", screenshots);
                            ManualClientAcceptance.clickButton(context, Component.translatable("screen.warlockery.manual.back").getString());
                            ManualClientAcceptance.check(context.computeOnClient(client -> section.equals(field(client.gui.screen(), "selectedSection"))),
                                book.id() + " Back must return to the Introduction");
                            ManualClientAcceptance.clickButton(context, Component.translatable("screen.warlockery.manual.next").getString());
                            checkProject(context, book, project);
                            if ("ingredient_book_villages".equals(book.id())) {
                                final var hobs = new ManualBookLinks.Reference(book, "hobgoblins");
                                ManualClientAcceptance.clickButton(context, context.computeOnClient(client -> hobs.label().getString()));
                                checkProject(context, book, "hobgoblins");
                                ManualClientAcceptance.saveScreenshot(context, evidence, book.id() + "-hobgoblins-0", screenshots);
                                ManualClientAcceptance.clickButton(context, Component.translatable("screen.warlockery.manual.back").getString());
                                checkProject(context, book, project);
                                row.put("tribes", List.of("goblins", "hobgoblins"));
                            }
                            if ("ingredient_book_satchel".equals(book.id())) {
                                checkFootwear(context, book);
                                row.put("footwear_and_recipes", book.sectionsInChapter("footwear", book.sections()));
                            }
                            row.put("linked_project", project);
                        }
                        row.put("pages", pages); row.put("status", "PAGES_REACHED"); write(false, "");
                    }
                    String last = context.computeOnClient(client -> (String) field(client.gui.screen(), "selectedSection"));
                    int page = context.computeOnClient(client -> (int) field(client.gui.screen(), "bodyPage"));
                    context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
                    context.waitFor(client -> client.gui.screen() == null);
                    context.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);
                    context.waitForScreen(ManualScreen.class);
                    ManualClientAcceptance.check(context.computeOnClient(client -> last.equals(field(client.gui.screen(), "selectedSection"))
                        && page == (int) field(client.gui.screen(), "bodyPage")), "Each book must reopen at its saved reading position");
                    context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
                    context.waitFor(client -> client.gui.screen() == null);
                }
            }
            write(true, "");
        } catch (Throwable failure) {
            try { ManualClientAcceptance.saveScreenshot(context, evidence, "failure", screenshots); write(false, failure.toString()); }
            catch (Throwable capture) { failure.addSuppressed(capture); }
            throw new AssertionError("All-book navigation failed: " + evidence, failure);
        }
    }

    private void checkFootwear(ClientGameTestContext context, ManualProfile book) throws Exception {
        final String back = Component.translatable("screen.warlockery.manual.back").getString();
        for (String item : book.sectionsInChapter("footwear", book.sections())) {
            final var lesson = new ManualBookLinks.Reference(book, item);
            ManualClientAcceptance.clickButton(context, context.computeOnClient(client -> lesson.label().getString()));
            checkProject(context, book, item);
            ManualClientAcceptance.saveScreenshot(context, evidence, book.id() + "-" + item + "-0", screenshots);
            ManualClientAcceptance.clickButton(context, back);
            checkProject(context, book, "first_project");
            final var recipe = context.computeOnClient(client -> ManualIngredientGuide.source("warlockery:" + item).orElseThrow());
            ManualClientAcceptance.clickButton(context, context.computeOnClient(client -> recipe.label().getString()));
            checkProject(context, recipe.profile(), "crafting_" + item);
            ManualClientAcceptance.clickButton(context, back);
            checkProject(context, book, "first_project");
        }
    }

    private static void checkProject(ClientGameTestContext context, ManualProfile book, String project) {
        ManualClientAcceptance.check(context.computeOnClient(client -> book.equals(field(client.gui.screen(), "manual"))
            && project.equals(field(client.gui.screen(), "selectedSection")) && (int) field(client.gui.screen(), "bodyPage") == 0),
            book.id() + " must reach the first page of " + project);
    }

    private void write(boolean completed, String failure) throws Exception {
        Files.writeString(evidence.resolve("coverage.json"), new GsonBuilder().setPrettyPrinting().create().toJson(Map.of(
            "navigation_completed", completed, "failure", failure, "sections", sections, "screenshots", screenshots,
            "scope", introductionsOnly ? "Introduction fit, first lesson link, Back, Next and reopen in each book."
                : "Actual book item use, native chapter/search/page input and reopen checks. Captured text and images require editorial review; this is not proof that described gameplay works.")));
    }

    private static Object field(Object object, String name) {
        try { var field = object.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(object); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
}
