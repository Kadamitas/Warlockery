package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.compat.jei.WarlockeryJeiRecipeTypes;
import com.kadamitas.warlockery.crafting.MachineProfiles;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashSet;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.runtime.IJeiRuntime;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;

/** Runs in the 26.4.1 Fabric client companion with JEI's live plugin and an isolated integrated server. */
public final class MachineRecipeButton implements FabricClientGameTest {
    public static final class Viewer implements IModPlugin {
        static volatile IJeiRuntime runtime;
        @Override public Identifier getPluginUid() {
            return Identifier.fromNamespaceAndPath("warlockery_client_tests", "machine_screen");
        }
        @Override public void onRuntimeAvailable(final IJeiRuntime value) { runtime = value; }
        @Override public void onRuntimeUnavailable() { runtime = null; }
    }

    private static void cursor(ClientGameTestContext context, double x, double y) {
        double[] point = context.computeOnClient(client -> new double[]{
            x * client.getWindow().getScreenWidth() / client.getWindow().getGuiScaledWidth(),
            y * client.getWindow().getScreenHeight() / client.getWindow().getGuiScaledHeight()
        });
        context.getInput().setCursorPos(point[0], point[1]);
    }

    @Override public void runTest(final ClientGameTestContext context) {
        context.getInput().resizeWindow(1280, 800);
        final var failures = new ArrayList<String>();
        int clicks = 0;
        try (var world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            world.getConnection().waitForClientboundPackets();
            context.waitFor(client -> Viewer.runtime != null);
            context.runOnClient(client -> groups(Viewer.runtime));
            for (int scale : new int[]{2, 3}) {
                context.runOnClient(client -> { client.options.guiScale().set(scale); client.resizeGui(); });
                context.waitTicks(3);
                for (String kind : WarlockeryJeiRecipeTypes.MACHINE_IDS) {
                    world.getServer().runOnServer(server -> {
                        final var player = server.getPlayerList().getPlayers().getFirst();
                        final var level = player.level();
                        final var pos = player.blockPosition().east(2);
                        final var profile = MachineProfiles.forRecipeType(kind).orElseThrow();
                        level.setBlockAndUpdate(pos, ModBlocks.ALL.get(profile.displayBlock()).get().defaultBlockState());
                        final var vat = (MagicMachineBlockEntity) level.getBlockEntity(pos);
                        if (player.openMenu(vat).isEmpty()) throw new AssertionError("Cannot open " + kind);
                    });
                    context.waitForScreen(MachineScreen.class);
                    context.waitTicks(3);
                    final int[] position = context.computeOnClient(client -> {
                        final MachineScreen screen = (MachineScreen) client.gui.screen();
                        final var menu = screen.getMenu();
                        if (!kind.equals(menu.kind()) || menu.slots.size() != 45) throw new AssertionError(kind);
                        if (client.getWindow().getGuiScale() != scale) throw new AssertionError("Incorrect GUI scale");
                        for (int index = 0; index < 9; index++) {
                            final var slot = menu.getSlot(index);
                            if (slot.index != index || slot.getContainerSlot() != index) throw new AssertionError("Slot ID changed");
                            if (!menu.layout().slots().get(index).visible() && (slot.isActive() || slot.mayPickup(client.player)
                                    || slot.mayPlace(new ItemStack(Items.STONE)))) failures.add(kind + " active hidden slot " + index);
                        }
                        final var props = Viewer.runtime.getScreenHelper().getGuiProperties(screen).orElseThrow();
                        final int textWidth = Math.min(54,client.font.width(
                            net.minecraft.network.chat.Component.translatable("screen.warlockery.machine.recipes")))+4;
                        return new int[]{props.guiLeft(), props.guiTop(), menu.layout().width(),
                                menu.getSlot(0).x, menu.getSlot(0).y,textWidth};
                    });
                    cursor(context, position[0]+position[3]+8, position[1]+position[4]+8);
                    context.waitTicks(2);
                    if (!context.computeOnClient(client -> {
                        SlotWidget widget = hovered((MachineScreen)client.gui.screen());
                        return widget != null && widget.slot().index == 0;
                    })) throw new AssertionError("No live hover on " + kind + " slot 0 at " + scale);
                    for (int dx : new int[]{-position[5],-position[5]/2,0,9,17}) {
                        final double x = position[0]+position[2]-22+dx+0.5, y = position[1]+11.5;
                        cursor(context,x,y);
                        context.waitTicks(2);
                        if (context.computeOnClient(client -> hovered((MachineScreen)client.gui.screen()) != null))
                            failures.add(kind + " slot intercepted hover " + scale + "/" + dx);
                        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
                        context.waitTicks(4);
                        boolean opened = context.computeOnClient(client -> selected(client.gui.screen(),kind));
                        System.out.println("Recipe click " + kind + " scale=" + scale + " pixel=" + dx + " JEI=" + opened);
                        clicks++;
                        if (!opened) failures.add(kind + " missed " + scale + "/" + dx);
                        if (!context.computeOnClient(client -> client.gui.screen() instanceof MachineScreen)) {
                            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
                            context.waitForScreen(MachineScreen.class);
                            context.waitTicks(2);
                        }
                    }
                    context.getInput().pressKey(InputConstants.KEY_ESCAPE);
                    context.waitTicks(4);
                }
            }
        }
        if (!failures.isEmpty() || clicks != 70) throw new AssertionError("Machine checks: " + clicks + " " + failures);
        System.out.println("Passed all 70 JEI clicks at two scales across seven machine screens");
    }

    private static void groups(final IJeiRuntime runtime) {
        int total = 0, nested = 0, checked = 0;
        for (var tag : BuiltInRegistries.ITEM.getTags().toList()) {
            var id = tag.key().location();
            if (!id.getNamespace().equals("warlockery")) continue;
            var key = net.minecraft.util.Util.makeDescriptionId("tag.item", id);
            var name = Component.translatable(key).getString();
            if (name.isBlank() || name.equals(key)) throw new AssertionError(key);
            total++;
            if (id.getPath().contains("/")) nested++;
        }
        var recipes = runtime.getRecipeManager();
        var empty = runtime.getJeiHelpers().getFocusFactory().getEmptyFocusGroup();
        var seen = new HashSet<Identifier>();
        boolean foul = false;
        for (var type : WarlockeryJeiRecipeTypes.MACHINES.values()) {
            var category = recipes.getRecipeCategory(type);
            for (var match : recipes.createRecipeLookup(type).get().toList()) {
                if (!seen.add(match.id())) throw new AssertionError("Duplicate entry " + match.id());
                var layout = recipes.createRecipeLayoutDrawable(category, match, empty).orElseThrow();
                var slots = layout.getRecipeSlotsView().getSlotViews(RecipeIngredientRole.INPUT);
                for (int i = 0; i < match.recipe().inputs().size(); i++) {
                    var input = match.recipe().inputs().get(i).ingredient();
                    if (!input.startsWith("#warlockery:")) continue;
                    var tag = TagKey.create(Registries.ITEM, Identifier.parse(input.substring(1)));
                    var members = BuiltInRegistries.ITEM.get(tag).orElseThrow();
                    var slot = slots.get(i);
                    var stacks = slot.getItemStacks().toList();
                    if (stacks.isEmpty() || stacks.size()!=members.size() || members.stream()
                            .anyMatch(member -> stacks.stream().noneMatch(stack -> stack.is(member.value())))) {
                        throw new AssertionError("Incorrect JEI input " + tag + " on " + match.id());
                    }
                    checked++;
                    if (!input.equals("#warlockery:foul_fume_saplings")) continue;
                    var tip = ((IRecipeSlotDrawable)slot).getTooltip().stream().map(Component::getString).toList();
                    System.out.println("JEI FUME " + match.id() + " examples=" + stacks.size() +
                            " tag=" + slot.getTagKey() + " tooltip=" + tip);
                    if (stacks.size()!=7 || slot.getTagKey().filter(tag::equals).isEmpty() ||
                            !tip.contains("Saplings for Foul Fumes") ||
                            !Component.translatable(net.minecraft.util.Util.makeDescriptionId("tag.item", tag.location())).getString()
                                    .equals("Saplings for Foul Fumes")) throw new AssertionError(tip);
                    foul = true;
                }
            }
        }
        System.out.println("JEI GROUPS tags=" + total + " nested=" + nested + " layouts=" + seen.size() +
                " group inputs=" + checked);
        if (!foul || seen.size()!=197 || total!=237 || nested==0) throw new AssertionError("Missing JEI coverage");
    }

    private static SlotWidget hovered(final MachineScreen screen) {
        try {
            final var method = AbstractContainerScreen.class.getDeclaredMethod("getHoveredSlot");
            method.setAccessible(true);
            return (SlotWidget) method.invoke(screen);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static boolean selected(final Object screen, final String kind) {
        if (screen == null || !"RecipesGui".equals(screen.getClass().getSimpleName())) return false;
        try {
            final var field = screen.getClass().getDeclaredField("logic");
            field.setAccessible(true);
            final Object logic = field.get(screen);
            final var getter = logic.getClass().getMethod("getSelectedRecipeCategory");
            getter.setAccessible(true);
            final var category = (IRecipeCategory<?>) getter.invoke(logic);
            return category.getRecipeType().equals(WarlockeryJeiRecipeTypes.MACHINES.get(kind));
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
}
