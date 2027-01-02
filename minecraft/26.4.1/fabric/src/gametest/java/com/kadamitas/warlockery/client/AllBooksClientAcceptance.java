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
                    final var order = new ManualReadingOrder(book.sections()).including("preamble");
                    final boolean villages = book.id().equals("ingredient_book_villages");
                    final var introduction = villages
                        ? List.of("preamble", "first_project", "goblin_huts", "hobgoblins", "caravans") : List.of("preamble");
                    final var opening = book.chapters().getFirst();
                    ManualClientAcceptance.check(opening.id().equals("introduction") && opening.sections().equals(introduction),
                        book.id() + " must start with one Introduction in reading order");
                    for (var section : introductionsOnly ? introduction : order) {
                        var row = new LinkedHashMap<String, Object>();
                        row.put("book", book.id()); row.put("section", section); row.put("status", "RUNNING");
                        sections.add(row); write(false, "");
                        if ("preamble".equals(section)) {
                            if (!introductionsOnly) ManualClientAcceptance.selectSection(context, section);
                            checkProject(context, book, section);
                        } else {
                            ManualClientAcceptance.clickButton(context, Component.translatable("screen.warlockery.manual.next").getString());
                        }
                        context.waitFor(client -> section.equals(field(client.gui.screen(), "selectedSection")));
                        String body = context.computeOnClient(client -> ManualArticleCatalog.article(book, section).body().getString());
                        ManualClientAcceptance.check(!body.isBlank(), "Book article must not be empty: " + section);
                        row.put("text", body);
                        int pages = pageCount(context, section);
                        if ("preamble".equals(section)) {
                            int limit = villages || book.titleKey().equals("worlds") ? 2 : 1;
                            ManualClientAcceptance.check(pages > 0 && pages <= limit,
                                book.id() + " Introduction takes " + pages + " pages at GUI scale 2");
                            if (introductionsOnly) {
                                String project = order.get(1);
                                checkLink(context, book, section, new ManualBookLinks.Reference(book, project));
                                row.put("linked_project", project);
                            }
                        }
                        for (int page = 0; page < pages; page++) {
                            if (page > 0) ManualClientAcceptance.clickButton(context, Component.translatable("screen.warlockery.manual.next").getString());
                            int expected = page;
                            ManualClientAcceptance.check(context.computeOnClient(client -> section.equals(field(client.gui.screen(), "selectedSection"))
                                && (int) field(client.gui.screen(), "bodyPage") == expected), "Next must expose the requested page");
                            ManualClientAcceptance.check(context.computeOnClient(client -> client.gui.screen().children().stream()
                                .filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast).filter(widget -> widget.isVisible())
                                .allMatch(widget -> widget.getX() >= 0 && widget.getY() >= 0 && widget.getX() + widget.getWidth() <= client.gui.screen().width
                                    && widget.getY() + widget.getHeight() <= client.gui.screen().height)), "Visible book controls must fit");
                            ManualClientAcceptance.saveScreenshot(context, evidence, book.id() + "-" + section + "-" + page, screenshots);
                        }
                        if (introductionsOnly && !villages) {
                            String project = order.get(1);
                            ManualClientAcceptance.clickButton(context, Component.translatable("screen.warlockery.manual.next").getString());
                            checkProject(context, book, project);
                            if ("ingredient_book_satchel".equals(book.id())) {
                                checkFootwear(context, book);
                                row.put("footwear_and_recipes", book.sectionsInChapter("footwear", order));
                            }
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

    private static int pageCount(ClientGameTestContext context, String section) {
        return context.computeOnClient(client -> {
            try {
                var screen = client.gui.screen();
                var method = ManualScreen.class.getDeclaredMethod("bodyPages", ManualLayout.class, String.class);
                method.setAccessible(true);
                return ((List<?>) method.invoke(screen, ManualLayout.calculate(screen.width, screen.height), section)).size();
            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
        });
    }

    // Look for the actual link on each page. Back must return to the exact page where we found it.
    private void checkLink(ClientGameTestContext context, ManualProfile book, String section,
                           ManualBookLinks.Reference target) throws Exception {
        String label = context.computeOnClient(client -> target.label().getString());
        int pages = pageCount(context, section);
        for (int page = 0; page < pages; page++) {
            if (page > 0) ManualClientAcceptance.clickButton(context, Component.translatable("screen.warlockery.manual.next").getString());
            if (!context.computeOnClient(client -> client.gui.screen().children().stream()
                .filter(ManualReferenceButton.class::isInstance).map(ManualReferenceButton.class::cast)
                .anyMatch(link -> link.isVisible() && link.active && label.equals(link.getMessage().getString())))) continue;
            ManualClientAcceptance.clickButton(context, label);
            checkProject(context, target.profile(), target.section());
            if (!target.ingredient()) {
                ManualClientAcceptance.saveScreenshot(context, evidence, book.id() + "-" + target.section() + "-linked", screenshots);
            }
            ManualClientAcceptance.clickButton(context, Component.translatable("screen.warlockery.manual.back").getString());
            int expected = page;
            ManualClientAcceptance.check(context.computeOnClient(client -> book.equals(field(client.gui.screen(), "manual"))
                && section.equals(field(client.gui.screen(), "selectedSection")) && (int) field(client.gui.screen(), "bodyPage") == expected),
                book.id() + " Back must restore " + section + " page " + page);
            for (int i = 0; i < page; i++) ManualClientAcceptance.clickButton(context,
                Component.translatable("screen.warlockery.manual.previous").getString());
            checkProject(context, book, section);
            return;
        }
        throw new AssertionError("Missing link to " + label + " in " + book.id() + " / " + section);
    }

    private void checkFootwear(ClientGameTestContext context, ManualProfile book) throws Exception {
        String text = context.computeOnClient(client -> ManualArticleCatalog.article(book, "first_project").body().getString());
        ManualClientAcceptance.check(!text.matches("(?s).*%(?:[0-9]+\\$)?s.*"), "Footwear links must replace every placeholder");
        for (String item : book.sectionsInChapter("footwear", book.sections())) {
            checkLink(context, book, "first_project", new ManualBookLinks.Reference(book, item));
            final var recipe = context.computeOnClient(client -> ManualIngredientGuide.source("warlockery:" + item).orElseThrow());
            ManualClientAcceptance.check(recipe.section().equals("crafting_" + item), "Expected the crafting reference for " + item);
            checkLink(context, book, "first_project", recipe);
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
            "scope", introductionsOnly ? "Introduction pages, tribe stories, lesson links, Back, Next and reopen in each book."
                : "Actual book item use, native chapter/search/page input and reopen checks. Captured text and images require editorial review; this is not proof that described gameplay works.")));
    }

    private static Object field(Object object, String name) {
        try { var field = object.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(object); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
}
