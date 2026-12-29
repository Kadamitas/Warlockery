package com.kadamitas.warlockery.crafting;

import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.GameType;

/** Follow actual menu inventory changes and advancement rewards, without /recipe or manual grants. */
public final class RecipeDiscovery {
    private final GameTestHelper test;
    private final ServerPlayer player;
    private final List<String> tips = new ArrayList<>();
    private final List<String> specials = new ArrayList<>();
    private final Connection connection = new Connection(PacketFlow.SERVERBOUND);
    private final EmbeddedChannel channel = new EmbeddedChannel(connection);

    private RecipeDiscovery(final GameTestHelper test) {
        this.test = test;
        final var server = test.getLevel().getServer();
        final var uuid = UUID.randomUUID();
        player = new ServerPlayer(server, test.getLevel(),
            new com.mojang.authlib.GameProfile(uuid, "craft_"+uuid.toString().substring(0,8)),
            ClientInformation.createDefault()) {
            @Override public void sendSystemMessage(final Component message, final boolean overlay) {
                if (message.toString().contains("discovery.warlockery.book")) tips.add(message.toString());
                else if (message.toString().contains("discovery.warlockery.")) specials.add(message.toString());
                super.sendSystemMessage(message, overlay);
            }
        };
        server.getPlayerList().placeNewPlayer(connection, player, CommonListenerCookie.createInitial(player.getGameProfile(), false));
        server.getConnection().getConnections().add(connection);
        player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        player.setGameMode(GameType.SURVIVAL);
    }

    private static Identifier id(final String path) {
        return Identifier.fromNamespaceAndPath("warlockery",path);
    }

    private void acquire(final Item item) {
        player.getInventory().setItem(1,ItemStack.EMPTY);
        player.inventoryMenu.broadcastChanges();
        player.getInventory().setItem(1,new ItemStack(item));
        player.inventoryMenu.broadcastChanges();
    }

    private boolean known(final String name) {
        return player.getRecipeBook().contains(ResourceKey.create(Registries.RECIPE, id(name)));
    }

    private boolean discovered(final String name) {
        final var definition = test.getLevel().getServer().getAdvancements().get(id("discovery/"+name));
        test.assertTrue(definition != null, "missing discovery " + name);
        return player.getAdvancements().getOrStartProgress(definition).isDone();
    }

    private void guide(final String name, final String item, final String... rewards) {
        test.assertTrue(!discovered(name), "premature guide " + name);
        final int before = tips.size();
        acquire(ModItems.ALL.get(item).get());
        test.assertTrue(discovered("start") && discovered(name), "first acquisition " + name);
        for (String reward : rewards) test.assertTrue(known(reward), name + " did not teach " + reward);
        test.assertTrue(tips.size()==before+1 && tips.getLast().contains("discovery.warlockery."+name),
            "private first-use hint " + name + " count " + tips.size());
        acquire(ModItems.ALL.get(item).get());
        test.assertValueEqual(tips.size(), before+1, "no duplicate " + name + " hint");
    }

    private void verify() {
        acquire(Items.DIRT);
        test.assertTrue(!known("alchemical_oven") && !known("stewraw") && !discovered("start"), "nothing learned from dirt");
        acquire(Items.IRON_INGOT);
        for (String path : List.of("alchemical_oven","distilleryidle","silvervat","kettle","fume_funnel"))
            test.assertTrue(known(path), "iron should reveal "+path);
        test.assertTrue(!discovered("alchemical_oven") && !known("ingredient_clay_jar_soft"), "no early oven tips");
        guide("alchemical_oven","alchemical_oven","ingredient_clay_jar_soft","ingredient_clay_jar_from_smelting",
            "ingredient_book_oven","fume_funnel");
        acquire(ModItems.ALL.get("alchemical_oven_lit").get());
        test.assertValueEqual(tips.size(),1,"lit variant shares discovery");
        stew();
        guide("distillery","distilleryidle","ingredient_book_distilling","altar");
        guide("kettle","kettle","cauldronbook","brewbag");
        acquire(Items.OAK_PLANKS);
        test.assertTrue(known("spinningwheel"), "planks unlock spinning wheel");
        guide("spinningwheel","spinningwheel","ingredient_book_distilling");
        acquire(Items.COAL);
        test.assertTrue(known("brazier"), "coal unlocks brazier");
        guide("brazier","brazier","ingredient_book_burning");
        guide("silvervat","silvervat","wolftrap");
        acquire(ModItems.ALL.get("seedsmandrake").get());
        test.assertTrue(known("ingredient_annointing_paste"), "seeds reveal paste");
        guide("cauldron","ingredient_annointing_paste","cauldronbook","ingredient_book_herbology");
        acquire(ModItems.ALL.get("cauldron").get());
        test.assertValueEqual(tips.size(),7,"transformed pot shares paste hint");
        acquire(ModItems.ALL.get("ingredient_contract_torment").get());
        test.assertTrue(!discovered("sign_contract") && specials.isEmpty(),"Torment cannot be signed");
        special("bind_compass","playercompass","sympathetic_vial");
        special("sign_contract","ingredient_contract_fiery_touch","sympathetic_vial");
        special("archfiends_urn_upgrade","archfiends_urn","ingredient_book_burning");
        acquire(ModItems.ALL.get("ingredient_contract").get());
        test.assertValueEqual(specials.size(),3,"signable contracts share one hint");

        final var recipes = test.getLevel().getServer().getRecipeManager().getRecipes().stream()
            .filter(r -> r.id().identifier().getNamespace().equals("warlockery") && !r.value().isSpecial()).toList();
        final List<String> missing = new ArrayList<>();
        final var byItem = new LinkedHashMap<Item,LinkedHashSet<RecipeHolder<?>>>();
        for (final var recipe : recipes) {
            final var placement = recipe.value().placementInfo();
            if (placement.isImpossibleToPlace() || placement.ingredients().isEmpty()) {
                missing.add("no ingredients " + recipe.id().identifier());
                continue;
            }
            for (final var ingredient : placement.ingredients()) {
                final var choices = ingredient.items().toList();
                if (choices.isEmpty()) missing.add("empty ingredient " + recipe.id().identifier());
                for (var choice : choices) {
                    byItem.computeIfAbsent(choice.value(), _ -> new LinkedHashSet<>()).add(recipe);
                }
            }
        }
        // A recipe learnt through a different ingredient or a companion reward must not hide a broken trigger.
        int combinations = 0;
        for (final var entry : byItem.entrySet()) {
            player.getInventory().setItem(1,ItemStack.EMPTY);
            player.inventoryMenu.broadcastChanges();
            player.resetRecipes(entry.getValue());
            for (final var recipe : entry.getValue()) {
                var key = id("recipes/misc/" + recipe.id().identifier().getPath());
                var advancement = test.getLevel().getServer().getAdvancements().get(key);
                test.assertTrue(advancement != null, "missing unlock " + key);
                var progress = player.getAdvancements().getOrStartProgress(advancement);
                List<String> learned = new ArrayList<>();
                progress.getCompletedCriteria().forEach(learned::add);
                learned.forEach(name -> player.getAdvancements().revoke(advancement,name));
                test.assertTrue(!progress.isDone() && !player.getRecipeBook().contains(recipe.id()), "reset " + key);
            }
            acquire(entry.getKey());
            for (final var recipe : entry.getValue()) {
                combinations++;
                if (!player.getRecipeBook().contains(recipe.id())) missing.add(entry.getKey()+" -> "+recipe.id().identifier());
            }
        }
        System.out.println("DISCOVERY PAIRS "+combinations+" item/recipe pairs, "+byItem.size()
            +" distinct pickups, "+missing.size()+" missed");
        test.assertTrue(missing.isEmpty(), "unreachable recipe book entries " + missing);
        test.assertValueEqual(recipes.size(),212,"ordinary crafting and furnace recipe count");
        test.assertValueEqual(tips.size()+specials.size(),10,"no duplicate messages after all recipes");
        System.out.println("DISCOVERY PASS "+recipes.size()+" recipes, 7 machine and 3 custom crafting hints, no duplicate rewards");
    }

    private void stew() {
        acquire(ModItems.ALL.get("garlic").get());
        test.assertTrue(known("stewraw") && !known("stew_from_smelting"), "garlic before raw stew");
        final var level = test.getLevel();
        final var recipes = level.getServer().getRecipeManager();
        final var raw = ModItems.ALL.get("stewraw").get();
        final var cooked = ModItems.ALL.get("stew").get();
        final var point = new BlockPos(1,1,1);
        test.setBlock(point, ModBlocks.ALL.get("alchemical_oven").get());
        final var oven = test.getBlockEntity(point, MagicMachineBlockEntity.class);
        final int output = oven.machineProfile().outputStart();
        for (Item food : List.of(Items.BEEF, Items.PORKCHOP, Items.CHICKEN, Items.MUTTON, Items.RABBIT,
                Items.COD, Items.SALMON, ModItems.ALL.get("ingredient_odd_porkchop_raw").get(), Items.COOKED_COD)) {
            final var grid = CraftingInput.of(3, 2, List.of(new ItemStack(Items.CARROT),
                new ItemStack(Items.BROWN_MUSHROOM), new ItemStack(food), new ItemStack(Items.BOWL),
                new ItemStack(ModItems.ALL.get("garlic").get()), new ItemStack(Items.POTATO)));
            final var found = recipes.getRecipeFor(RecipeType.CRAFTING, grid, level);
            if (food == Items.COOKED_COD) {
                test.assertTrue(found.isEmpty(), "cooked fish must not craft raw stew");
                continue;
            }
            final var stack = found.orElseThrow().value().assemble(grid);
            test.assertTrue(stack.is(raw) && stack.getCount()==1, "raw stew from " + food);
            final var input = new SingleRecipeInput(stack);
            final var smelt = recipes.getRecipeFor(RecipeType.SMELTING, input, level).orElseThrow();
            test.assertTrue(smelt.value().assemble(input).is(cooked), "furnace stew");
            if (food == Items.SALMON) {
                acquire(stack.getItem());
                test.assertTrue(known("stew_from_smelting"), "raw stew teaches the furnace recipe");
                oven.setItem(0, stack.copy());
                oven.setItem(oven.machineProfile().fuelSlot(), new ItemStack(Items.COAL));
                for (int i=0; i<400 && oven.getItem(output).isEmpty(); i++)
                    MagicMachineBlockEntity.serverTick(level, oven.getBlockPos(), oven.getBlockState(), oven);
                test.assertTrue(oven.getItem(0).isEmpty() && oven.getItem(output).is(cooked)
                    && oven.getItem(output).getCount()==1, "one cooked stew from the Alchemical Oven");
            }
        }
        System.out.println("STEW PASS 8 raw proteins, garlic unlock, furnace unlock, cooked fish rejected, one oven output");
    }

    private void special(final String name, final String item, final String reward) {
        final int before = specials.size();
        acquire(ModItems.ALL.get(item).get());
        test.assertTrue(discovered(name) && known(reward), "special crafting discovery "+name);
        test.assertTrue(specials.size()==before+1 && specials.getLast().contains("discovery.warlockery."+name),
            "special tip "+name);
        acquire(ModItems.ALL.get(item).get());
        test.assertValueEqual(specials.size(),before+1,"one-time hint "+name);
    }

    public static void run(final GameTestHelper helper) {
        final var fixture = new RecipeDiscovery(helper);
        try {
            fixture.verify();
        } finally {
            GameTestMockPlayers.disconnect(fixture.player);
            helper.getLevel().getServer().getConnection().getConnections().remove(fixture.connection);
            fixture.channel.finishAndReleaseAll();
        }
        helper.succeed();
    }
}
