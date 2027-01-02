package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

public final class GoblinProfessionGiftGameTests {
    private GoblinProfessionGiftGameTests() {}

    public static void changeProfession(final GameTestHelper helper) {
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final BlockPos center = new BlockPos(7, 4, 7);
        helper.setBlock(center.below(), Blocks.STONE);
        player.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(center)));
        exercise(helper, player, ModEntities.GOBLIN.get(), center.west());
        exercise(helper, player, ModEntities.HOBGOBLIN.get(), center.east());
        helper.succeed();
    }

    private static void exercise(final GameTestHelper helper, final ServerPlayer player,
                                 final EntityType<? extends AbstractGoblinMerchantEntity> type, final BlockPos feet) {
        helper.setBlock(feet.below(), Blocks.STONE);
        final var merchant = helper.spawn(type, feet, EntitySpawnReason.EVENT);
        final boolean hob = merchant instanceof HobgoblinEntity;
        final Item tool = item(hob ? "delvealloyaxe" : "delvealloypickaxe");
        final Item otherTool = item(hob ? "delvealloypickaxe" : "delvealloyaxe");
        final Item ingot = item("ingredient_delvealloyingot");
        merchant.setGoblinProfession(GoblinProfession.PROSPECTOR);
        merchant.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        merchant.setAge(-24000);
        offer(player, merchant, ingot);
        helper.assertTrue(player.getMainHandItem().is(ingot) && merchant.goblinProfession() == GoblinProfession.PROSPECTOR,
            type + " children cannot change trades");
        merchant.setAge(0);
        offer(player, merchant, otherTool);
        helper.assertTrue(player.getMainHandItem().is(otherTool) && merchant.goblinProfession() == GoblinProfession.PROSPECTOR,
            type + " leaves the other tribe's tool in the player's hand");
        if (merchant.isTrading()) player.closeContainer();

        change(helper, player, merchant, tool, GoblinProfession.MINER);
        helper.assertTrue(merchant.getMainHandItem().is(tool), type + " equips the donated tool");
        helper.assertTrue(merchant.getOffers().getFirst().getBaseCostA().is(hob ? Items.OAK_LOG : Items.COAL),
            type + " opens the tribe's woodcutting or mining shop");
        final var registries = helper.getLevel().registryAccess();
        final var save = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        merchant.saveWithoutId(save);
        final var restored = type.create(helper.getLevel(), EntitySpawnReason.EVENT);
        helper.assertTrue(restored != null, type + " can be restored");
        restored.load(TagValueInput.create(ProblemReporter.DISCARDING, registries, save.buildResult()));
        helper.assertTrue(restored.goblinProfession() == GoblinProfession.MINER
            && restored.presentationProfession() == GoblinProfession.MINER
            && restored.getMainHandItem().is(tool) && restored.getName().equals(merchant.getName()),
            type + " keeps the tool, profession and label on reload");

        change(helper, player, merchant, item("mysticbranch"), GoblinProfession.SHAMAN);
        helper.assertTrue(merchant.getMainHandItem().isEmpty() && helper.getLevel().getEntitiesOfClass(
            ItemEntity.class, merchant.getBoundingBox().inflate(2), drop -> drop.getItem().is(tool)).size() == 1,
            type + " returns the donated tool once when changing to Shaman");
        helper.assertTrue(merchant.getOffers().getFirst().getBaseCostA().is(Items.REDSTONE),
            type + " opens the Shaman shop");
        change(helper, player, merchant, ingot, GoblinProfession.SMITH);
        final var stock = merchant.getOffers().getFirst();
        helper.assertTrue(stock.getBaseCostA().is(item("raw_delvealloy")), type + " opens the Smith shop");
        stock.setToOutOfStock();
        offer(player, merchant, ingot);
        helper.assertTrue(player.getMainHandItem().is(ingot) && merchant.getTradingPlayer() == player
            && merchant.getOffers().getFirst().isOutOfStock(), type + " a repeat gift trades without free restocking");
        player.closeContainer();

        final Component name = Component.literal("Reed");
        merchant.setCustomName(name);
        change(helper, player, merchant, Items.COMPASS, GoblinProfession.PROSPECTOR);
        helper.assertTrue(name.equals(merchant.getCustomName()) && merchant.getOffers().getFirst().getBaseCostA().is(item("raw_silver")),
            type + " keeps a personal name while changing to Prospector");
    }

    private static void change(final GameTestHelper helper, final ServerPlayer player,
                               final AbstractGoblinMerchantEntity merchant, final Item gift, final GoblinProfession job) {
        final var previous = merchant.getOffers();
        offer(player, merchant, gift);
        final String label = merchant.getType() + " accepting " + gift;
        helper.assertTrue(player.getMainHandItem().isEmpty() && !merchant.isTrading() && !merchant.colony().assigned(),
            label + " takes one gift and remains free");
        helper.assertTrue(merchant.goblinProfession() == job && merchant.presentationProfession() == job,
            label + " updates the profession and synced appearance");
        helper.assertTrue(!merchant.getOffers().isEmpty() && merchant.getOffers() != previous, label + " refreshes offers");
        if (job != GoblinProfession.PROSPECTOR) {
            final String tribe = merchant instanceof HobgoblinEntity ? "hobgoblin" : "goblin";
            helper.assertValueEqual(merchant.getName(), Component.translatable("entity.warlockery." + tribe + ".profession." + job.id()),
                label + " updates the profession label");
        }
    }

    private static void offer(final ServerPlayer player, final AbstractGoblinMerchantEntity merchant, final Item item) {
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
        player.interactOn(merchant, InteractionHand.MAIN_HAND, Vec3.ZERO);
    }

    private static Item item(final String id) {
        return ModItems.ALL.get(id).get();
    }
}
