package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.compat.viewer.RecipeViewerNavigation;
import com.kadamitas.warlockery.crafting.MachineProfiles;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/** Exercise the actual machine book with no recipe viewer installed. */
public final class MachineRecipeGuide implements FabricClientGameTest {
    private static final Map<String,Integer> SIZES = Map.of("alchemical_oven",14,"distillery",9,"kettle",156,
        "cauldron",5,"silvervat",1,"spinningwheel",4,"brazier",8);

    private static Object field(Object object, String name) {
        try {
            var f = object.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(object);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }

    private static void click(ClientGameTestContext context, double x, double y) {
        double[] point = context.computeOnClient(client -> new double[]{
            x * client.getWindow().getScreenWidth() / client.getWindow().getGuiScaledWidth(),
            y * client.getWindow().getScreenHeight() / client.getWindow().getGuiScaledHeight()
        });
        context.getInput().setCursorPos(point[0],point[1]);
        context.waitTicks(2);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(3);
    }

    private static void require(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    private static RecipeDisplayEntry recipe(net.minecraft.client.Minecraft client, String item) {
        var context=SlotDisplayContext.fromLevel(client.level);
        var result=ModItems.ALL.get(item).get();
        return client.player.getRecipeBook().getCollections().stream()
            .flatMap(collection -> collection.getRecipes().stream())
            .filter(recipe -> recipe.resultItems(context).stream().anyMatch(stack -> stack.is(result)))
            .findFirst().orElse(null);
    }

    private static long ovenHints(net.minecraft.client.Minecraft client) {
        String tip=Component.translatable("discovery.warlockery.alchemical_oven").getString();
        String book=Component.translatable("discovery.warlockery.book").getString();
        require(tip.contains("charcoal") && tip.contains("Clay Jar"),"untranslated oven hint");
        var chat=(List<?>)field(client.gui.hud.getChat(),"allMessages");
        return chat.stream().map(line -> ((GuiMessage)line).content().getString())
            .filter(text -> text.contains(tip) && text.contains(book)).count();
    }

    private static int check(MachineGuideScreen guide, String kind) {
        List<?> pages = (List<?>) field(guide,"pages");
        require(pages.size()==SIZES.get(kind),kind + " pages " + pages.size());
        int fumes = 0;
        for (Object page : pages) {
            boolean coal = false, jar = false;
            int outputs = 0;
            List<?> icons = (List<?>) field(page,"icons");
            require(!icons.isEmpty(),kind+" icons");
            for (Object icon : icons) {
                int x = (int)field(icon,"x"), y = (int)field(icon,"y");
                require(x>=0 && y>=0 && x<=160 && y<=46,"icon out of bounds");
                List<?> choices = (List<?>) field(icon,"choices");
                require(!choices.isEmpty(),kind+" empty example "+field(page,"name")+" at "+x+","+y);
                ItemStack first = (ItemStack)choices.getFirst();
                if (first.is(Items.COAL)) coal = true;
                if ((boolean)field(icon,"output")) outputs++;
                Object hint = field(icon,"hint");
                if (hint!=null && hint.toString().contains("optional_jar")) jar = true;
            }
            if (kind.equals("alchemical_oven")) {
                require(coal && jar==(outputs>1),"only fume recipes should show an optional jar");
                if (jar) fumes++;
            }
            require(!((Component)field(page,"cost")).getString().isBlank(),"no requirements");
        }
        if (kind.equals("alchemical_oven")) require(fumes==12,"12 fume recipes and 2 ash-only recipes");
        EditBox search = guide.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast)
            .findFirst().orElseThrow();
        int grouped = 0, nested = 0;
        for (var entry : com.kadamitas.warlockery.compat.viewer.RecipeViewerCatalog.machines()) {
            if (!entry.recipe().machine().equals(kind)) continue;
            String recipe = entry.id().getPath().replace('_',' ');
            Object page = pages.stream().filter(card -> ((String)field(card,"ingredients")).endsWith(" "+recipe))
                    .findFirst().orElseThrow(() -> new AssertionError(recipe));
            List<?> icons = (List<?>)field(page,"icons");
            for (int i=0; i<entry.recipe().inputs().size(); i++) {
                String raw = entry.recipe().inputs().get(i).ingredient();
                if (!raw.startsWith("#warlockery:")) continue;
                String key = "tag.item." + raw.substring(1).replace(':','.').replace('/','.');
                String text = Component.translatable(key).getString();
                require(!text.isBlank() && !text.equals(key) && field(icons.get(i),"hint") instanceof Component hint
                        && hint.getString().equals(text), "missing tooltip " + raw + " in " + recipe);
                search.setValue(text);
                require(((List<?>)field(guide,"matches")).contains(page), "group search " + raw + " in " + recipe);
                grouped++;
                if (raw.contains("/")) nested++;
            }
        }
        System.out.println("GUIDE GROUPS "+kind+" tagged="+grouped+" nested="+nested);
        search.setValue("no-such-recipe-203");
        require(((List<?>)field(guide,"matches")).isEmpty(),"empty search");
        if (kind.equals("alchemical_oven")) {
            require(((Component)field(pages.getFirst(),"name")).getString().contains("Wood Ash"),
                "the actual oak sapling in the machine should come first");
            search.setValue("CHARCOAL");
            require(!((List<?>)field(guide,"matches")).isEmpty(),"search output by name");
            search.setValue("Saplings for Foul Fumes");
            var result = (List<?>)field(guide,"matches");
            require(result.size()==1,"one group of saplings for foul fumes");
            var input = ((List<?>)field(result.getFirst(),"icons")).getFirst();
            require(field(input,"hint") instanceof Component group &&
                    group.getString().equals("Saplings for Foul Fumes"),"localized ingredient group on hover");
            var samples = (List<?>)field(input,"choices");
            var expected = net.minecraft.core.registries.BuiltInRegistries.ITEM.getTags()
                .filter(tag -> tag.key().location().toString().equals("warlockery:foul_fume_saplings"))
                .findFirst().orElseThrow();
            require(expected.size()==7 && samples.size()==expected.size() && expected.stream()
                    .allMatch(item -> samples.stream().anyMatch(value -> ((ItemStack)value).is(item.value()))),
                    "show every actual Foul Fume sapling");
            System.out.println("GROUP PASS Saplings for Foul Fumes, "+samples.size()+" examples, searchable tooltip");
            search.setValue("Clay Jar");
            require(((List<?>)field(guide,"matches")).size()==12,"optional jars only on fume recipes");
            search.setValue("minecraft:coal");
            require(((List<?>)field(guide,"matches")).size()==14,"search by example fuel");
        }
        if (kind.equals("kettle")) {
            search.setValue("pufferfish");
            require(!((List<?>)field(guide,"matches")).isEmpty(),"search ingredients");
            for (String query : List.of(" Infused Brew Base ", "warlockery:ingredient_infusion_base")) {
                search.setValue(query);
                List<?> matches = (List<?>)field(guide,"matches");
                require(matches.size()==137,"1 recipe and 136 uses for "+query+": "+matches.size());
                require(((Component)field(matches.getFirst(),"name")).getString().equals("Infused Brew Base"),
                    "show how to make Infused Brew Base first");
            }
            search.setValue("Water Bucket");
            require(((List<?>)field(guide,"matches")).size()==156,"search by required fluid");
        }
        search.setValue("");
        require(((List<?>)field(guide,"matches")).size()==pages.size(),"clear search");
        return pages.size();
    }

    @Override public void runTest(final ClientGameTestContext context) {
        context.getInput().resizeWindow(1280,800);
        try (var world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            world.getConnection().waitForClientboundPackets();
            require(!context.computeOnClient(client -> RecipeViewerNavigation.available()),"an external viewer is present");
            // Use a real multiplayer crafting menu. The client requests placement and takes the crafted stack.
            world.getServer().runOnServer(server -> {
                var player=server.getPlayerList().getPlayers().getFirst();
                player.setGameMode(GameType.SURVIVAL);
                var table=player.blockPosition().west(2);
                var bench=Blocks.CRAFTING_TABLE.defaultBlockState();
                player.level().setBlockAndUpdate(table,bench);
                player.getInventory().setItem(0,new ItemStack(Items.IRON_INGOT,7));
                player.getInventory().setItem(1,new ItemStack(Items.FURNACE));
                player.getInventory().setItem(2,new ItemStack(Items.IRON_BARS));
                player.inventoryMenu.broadcastChanges();
                require(player.openMenu(bench.getMenuProvider(player.level(),table)).isPresent(),"opening table");
            });
            context.waitForScreen(CraftingScreen.class);
            world.getConnection().waitForClientboundPackets();
            context.runOnClient(client -> {
                var oven=recipe(client,"alchemical_oven");
                require(oven!=null && recipe(client,"ingredient_clay_jar_soft")==null,"starting recipe book");
                require(ovenHints(client)==0,"hint before crafting");
                client.gameMode.handlePlaceRecipe(client.player.containerMenu.containerId,oven.id(),false);
            });
            context.waitTicks(8);
            world.getConnection().waitForClientboundPackets();
            context.runOnClient(client -> {
                var menu=(CraftingMenu)client.player.containerMenu;
                require(menu.getResultSlot().getItem().is(ModItems.ALL.get("alchemical_oven").get()),"placing oven recipe");
                require(ovenHints(client)==0,"preview triggered tip");
                client.gameMode.handleContainerInput(menu.containerId,CraftingMenu.RESULT_SLOT,0,
                    ContainerInput.QUICK_MOVE,client.player);
            });
            context.waitTicks(8);
            world.getConnection().waitForClientboundPackets();
            context.runOnClient(client -> {
                var menu=(CraftingMenu)client.player.containerMenu;
                require(menu.getInputGridSlots().stream().noneMatch(slot -> slot.hasItem()),"leftover materials");
                require(client.player.getInventory().contains(stack -> stack.is(ModItems.ALL.get("alchemical_oven").get())),
                    "oven missing after crafting");
                for (String item : List.of("ingredient_clay_jar_soft","ingredient_clay_jar","fumefunnel","ingredient_book_oven"))
                    require(recipe(client,item)!=null,"unsynced companion recipe "+item);
                require(ovenHints(client)==1,"missing or duplicate translated hint after taking oven");
                var reference=ManualIngredientGuide.source("warlockery:stewraw").orElseThrow();
                var sections=reference.profile().sections();
                require(reference.profile().id().equals("ingredient_book_oven")
                    && reference.section().equals("crafting_stewraw")
                    && sections.indexOf(reference.section())+1==sections.indexOf("crafting_stew_from_smelting"),
                    "missing preparation page before the cooking step");
                var article=ManualArticleCatalog.article(reference.profile(),reference.section());
                require(article.pictograms().size()==7 && article.body().getString().contains("cod or salmon"),
                    "incomplete stew ingredients in the oven manual");
                require(recipe(client,"stewraw")==null && recipe(client,"stew")==null, "stew revealed too early");
            });
            world.getServer().runOnServer(server -> {
                var player=server.getPlayerList().getPlayers().getFirst();
                int slot=9;
                for (var item : List.of(Items.SALMON,Items.BOWL,Items.BROWN_MUSHROOM,Items.CARROT,Items.POTATO,
                        ModItems.ALL.get("garlic").get())) {
                    player.getInventory().setItem(slot++,new ItemStack(item));
                }
                player.containerMenu.broadcastChanges();
            });
            context.waitTicks(8);
            world.getConnection().waitForClientboundPackets();
            context.runOnClient(client -> {
                var stew=recipe(client,"stewraw");
                require(stew!=null && recipe(client,"stew")==null,"shapeless recipe discovery");
                client.gameMode.handlePlaceRecipe(client.player.containerMenu.containerId,stew.id(),false);
            });
            context.waitTicks(8);
            world.getConnection().waitForClientboundPackets();
            context.runOnClient(client -> {
                var menu=(CraftingMenu)client.player.containerMenu;
                require(menu.getResultSlot().getItem().is(ModItems.ALL.get("stewraw").get()),"autofill with salmon");
                require(recipe(client,"stew")==null,"smelting unlocked from preview");
                client.gameMode.handleContainerInput(menu.containerId,CraftingMenu.RESULT_SLOT,0,
                    ContainerInput.QUICK_MOVE,client.player);
            });
            context.waitTicks(8);
            world.getConnection().waitForClientboundPackets();
            context.runOnClient(client -> {
                var menu=(CraftingMenu)client.player.containerMenu;
                require(menu.getInputGridSlots().stream().noneMatch(slot -> slot.hasItem()),"stew leftovers");
                require(client.player.getInventory().contains(stack -> stack.is(ModItems.ALL.get("stewraw").get())),
                    "missing raw stew");
                require(recipe(client,"stew")!=null,"unsynced cooking recipe");
                require(ovenHints(client)==1,"repeated oven tip");
                System.out.println("STEW CLIENT PASS manual source, 6 inputs, salmon autofill, unlock only after pickup");
            });
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
            context.waitTicks(3);
            System.out.println("WORKBENCH PASS survival oven, 4 companion recipes, one translated tip");
            for (int scale : new int[]{2,3}) {
                context.runOnClient(client -> { client.options.guiScale().set(scale); client.resizeGui(); });
                context.waitTicks(3);
                int inspected=0, clicks=0;
                for (String kind : List.of("alchemical_oven","kettle","distillery","cauldron","brazier","spinningwheel","silvervat")) {
                    world.getServer().runOnServer(server -> {
                        final var player=server.getPlayerList().getPlayers().getFirst();
                        final var pos=player.blockPosition().east(2);
                        final var profile=MachineProfiles.forRecipeType(kind).orElseThrow();
                        player.level().setBlockAndUpdate(pos, ModBlocks.ALL.get(profile.displayBlock()).get().defaultBlockState());
                        final var machine=(MagicMachineBlockEntity)player.level().getBlockEntity(pos);
                        if (kind.equals("alchemical_oven")) machine.setItem(0,new ItemStack(Items.OAK_SAPLING));
                        require(player.openMenu(machine).isPresent(),"cannot open "+kind);
                    });
                    context.waitForScreen(MachineScreen.class);
                    context.waitTicks(3);
                    int[] pos=context.computeOnClient(client -> {
                        final var screen=(MachineScreen)client.gui.screen();
                        final var menu=screen.getMenu();
                        return new int[]{(client.getWindow().getGuiScaledWidth()-menu.layout().width())/2+menu.layout().width()-22,
                            (client.getWindow().getGuiScaledHeight()-menu.layout().height())/2+11,
                            (int)field(screen,"labelWidth"), menu.containerId};
                    });
                    for (int dx : new int[]{-pos[2],-pos[2]/2,0,9,17}) {
                        click(context,pos[0]+dx+.5,pos[1]+.5);
                        require(context.computeOnClient(client->client.gui.screen() instanceof MachineGuideScreen),
                            "guide click "+kind+" at scale "+scale+" offset "+dx);
                        clicks++;
                        if (dx==0) {
                            inspected+=context.computeOnClient(client -> check((MachineGuideScreen)client.gui.screen(),kind));
                            final int[] controls=context.computeOnClient(client -> {
                                final var screen=client.gui.screen();
                                return new int[]{(int)field(screen,"left"),(int)field(screen,"top"),(int)field(screen,"panelWidth")};
                            });
                            click(context,controls[0]+controls[2]-24,controls[1]+206);
                            require(context.computeOnClient(client->(int)field(client.gui.screen(),"index"))==(SIZES.get(kind)>1?1:0),
                                "recipe paging "+kind);
                            click(context,controls[0]+controls[2]/2.0,controls[1]+206);
                        } else context.getInput().pressKey(InputConstants.KEY_ESCAPE);
                        context.waitForScreen(MachineScreen.class);
                        require(context.computeOnClient(client -> client.player.containerMenu.containerId==pos[3]),
                            "menu changed behind book");
                    }
                    if (kind.equals("alchemical_oven")) require(context.computeOnClient(client->
                        client.player.containerMenu.getSlot(0).getItem().is(Items.OAK_SAPLING)),"guide altered inventory");
                    context.getInput().pressKey(InputConstants.KEY_ESCAPE);
                    context.waitTicks(3);
                }
                require(inspected==197 && clicks==35,"incomplete guide pass");
                System.out.println("GUIDE PASS scale="+scale+" pages="+inspected+" clicks="+clicks+" search, next, back, inventory");
            }
        }
    }
}
