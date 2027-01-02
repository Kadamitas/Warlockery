package com.kadamitas.warlockery.item.divination;

import com.kadamitas.warlockery.block.WickerBundleBlock;
import com.kadamitas.warlockery.item.BloodGobletState;
import com.kadamitas.warlockery.item.SignContractRecipe;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class BeastSpeechGameTests {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;
    private static final BlockPos SHOP = new BlockPos(4, 3, 4);

    private BeastSpeechGameTests() {}

    private static ServerPlayer buyer(final GameTestHelper helper) {
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var at = helper.absolutePos(SHOP.south(2));
        player.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        return player;
    }

    private static MerchantMenu speak(final GameTestHelper helper, final ServerPlayer player, final Mob mob) {
        helper.assertValueEqual(BeastSpeechCharmItem.dispatch(player, mob, HAND), InteractionResult.SUCCESS,
            "using a charm opens a shop without an offering");
        helper.assertTrue(player.containerMenu instanceof MerchantMenu, "the player receives a merchant menu");
        return (MerchantMenu) player.containerMenu;
    }

    private static void purchase(final GameTestHelper helper, final ServerPlayer player, final MerchantMenu menu,
                                 final int index) {
        final var offer = menu.getOffers().get(index);
        menu.setSelectionHint(index);
        menu.getSlot(0).set(offer.getCostA().copy());
        helper.assertTrue(menu.getSlot(2).hasItem(), "the quoted price makes the result available");
        final var bought = menu.quickMoveStack(player, 2);
        helper.assertTrue(ItemStack.isSameItemSameComponents(bought, offer.getResult()), "shift-trading returns the selected goods");
        helper.assertTrue(menu.getSlot(0).getItem().isEmpty(), "the payment is consumed");
        helper.assertValueEqual(offer.getUses(), 1, "one completed purchase spends one use");
    }

    public static void contractAndWickerBlood(final GameTestHelper helper) {
        final var player = buyer(helper);
        final var level = helper.getLevel();
        final var sheep = helper.spawn(EntityTypes.SHEEP, SHOP.east(3), EntitySpawnReason.EVENT);
        final var spell = new ItemStack(ModItems.ALL.get("ingredient_contract_blaze").get());
        final var vial = new ItemStack(ModItems.ALL.get("sympathetic_vial").get());
        SympatheticBinding.from(sheep).write(spell);
        SympatheticBinding.from(player).write(vial);
        final var signed = new SignContractRecipe().assemble(CraftingInput.of(2, 1, List.of(spell, vial)));
        helper.assertTrue(SympatheticBinding.read(signed).filter(binding -> binding.targets(player)).isPresent(),
            "a second vial replaces the signature");
        helper.assertTrue(SympatheticBinding.read(spell).filter(binding -> binding.targets(sheep)).isPresent(),
            "crafting preview preserves the original paper");
        sheep.discard();

        final var center = helper.absolutePos(SHOP);
        final var clean = ModBlocks.ALL.get("wickerbundle").get().defaultBlockState();
        for (var pos : BlockPos.betweenClosed(center.offset(-1, 0, -1), center.offset(1, 0, 1))) {
            level.setBlockAndUpdate(pos, clean);
        }
        final var blood = new ItemStack(ModItems.ALL.get("ingredient_infernal_blood").get(), 2);
        player.setItemInHand(HAND, blood);
        level.getBlockState(center).useItemOn(blood, level, player, HAND,
            new BlockHitResult(Vec3.atCenterOf(center), Direction.UP, center, false));
        final long stained = BlockPos.betweenClosedStream(center.offset(-1, 0, -1), center.offset(1, 0, 1))
            .filter(pos -> level.getBlockState(pos).getValue(WickerBundleBlock.BLOODIED)).count();
        helper.assertValueEqual(stained, 5L, "Demonic Blood stains up to five nearby bundles");
        helper.assertValueEqual(blood.getCount(), 1, "one dose stains the batch");

        final var last = center.offset(1, 0, 1);
        final var hit = new BlockHitResult(Vec3.atCenterOf(last), Direction.UP, last, false);
        final var goblet = new ItemStack(ModItems.ALL.get("glassgoblet").get());
        player.setItemInHand(HAND, goblet);
        level.getBlockState(last).useItemOn(goblet, level, player, HAND, hit);
        helper.assertTrue(!level.getBlockState(last).getValue(WickerBundleBlock.BLOODIED) && !goblet.isEmpty(),
            "an empty goblet cannot stain wicker");
        BloodGobletState.setFull(goblet, true);
        level.getBlockState(last).useItemOn(goblet, level, player, HAND, hit);
        helper.assertTrue(level.getBlockState(last).getValue(WickerBundleBlock.BLOODIED)
            && !goblet.isEmpty() && !BloodGobletState.isFull(goblet), "only the goblet's contents are spent");
        helper.succeed();
    }

    public static void beastSpeechSavesAnimalStock(final GameTestHelper helper) {
        final var player = buyer(helper);
        final var sheep = helper.spawn(EntityTypes.SHEEP, SHOP, EntitySpawnReason.EVENT);
        sheep.setNoAi(true);
        final var charm = new ItemStack(ModItems.ALL.get("beast_speech_charm").get());
        player.setItemInHand(HAND, charm);
        sheep.setBaby(true);
        helper.assertValueEqual(BeastSpeechCharmItem.dispatch(player, sheep, HAND), InteractionResult.FAIL,
            "a lamb cannot open a shop");
        helper.assertValueEqual(charm.getDamageValue(), 0, "a refusal leaves the charm intact");
        sheep.setBaby(false);
        final MerchantMenu menu = speak(helper, player, sheep);
        final var offer = menu.getOffers().getFirst();
        helper.assertTrue(offer.getCostA().is(Items.WHEAT), "a sheep accepts wheat");
        helper.assertValueEqual(charm.getDamageValue(), 1, "animal shops charge on opening");
        purchase(helper, player, menu, 0);
        helper.assertValueEqual(charm.getDamageValue(), 1, "the purchase takes no additional durability");
        player.closeContainer();
        final var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
        sheep.saveWithoutId(out);
        final var saved = out.buildResult();
        sheep.discard();
        final var restored = EntityTypes.SHEEP.create(helper.getLevel(), EntitySpawnReason.LOAD);
        helper.assertTrue(restored != null, "recreate sheep");
        restored.load(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), saved));
        helper.assertTrue(helper.getLevel().addFreshEntity(restored), "reloaded sheep joins the world");
        final var reopened = speak(helper, player, restored).getOffers().getFirst();
        helper.assertTrue(ItemStack.matches(reopened.getResult(), offer.getResult()), "the sheep keeps its original goods");
        helper.assertValueEqual(reopened.getUses(), 1, "remaining stock survives a save and reload");
        helper.assertValueEqual(charm.getDamageValue(), 2, "reopening costs another use");
        player.closeContainer();
        restored.discard();
        helper.succeed();
    }

    public static void silverTonguePricesAndWear(final GameTestHelper helper) {
        final var player = buyer(helper);
        final var demon = (com.kadamitas.warlockery.entity.infernal.InfernalHierarchyEntity)
            helper.spawn(ModEntities.ALL.get("demon").get(), SHOP, EntitySpawnReason.EVENT);
        demon.setBaby(false);
        demon.setNoAi(true);
        player.setItemInHand(HAND, ItemStack.EMPTY);
        helper.assertTrue(demon.interact(player, HAND, Vec3.ZERO).consumesAction(), "a Reef Demon opens regular offers for an empty hand");
        helper.assertTrue(player.containerMenu instanceof MerchantMenu, "base offers are visible before equipping the charm");
        final var stock = ((MerchantMenu) player.containerMenu).getOffers().copy();
        helper.assertTrue(stock.size() >= 6 && stock.size() <= 9, "demon shop size");
        int heart = -1;
        for (int i = 0; i < 3; ++i) {
            if (stock.get(i).getResult().is(ModItems.ALL.get("demonheart").get())) heart = i;
        }
        helper.assertTrue(heart >= 0, "a Demon Heart is one of the first three offers");
        player.closeContainer();
        final var charm = new ItemStack(ModItems.ALL.get("silver_tongue_charm").get());
        player.setItemInHand(HAND, charm);
        final var menu = speak(helper, player, demon);
        helper.assertFalse(demon.canAttack(player), "a held Silver-Tongue Charm blocks a Reef Demon's melee and rush");
        helper.assertValueEqual(charm.getDamageValue(), 0, "browsing the demon's stock is free");
        helper.assertValueEqual(charm.getMaxDamage(), 50, "a silver tongue can pay for ten demon trades");
        for (int i = 0; i < stock.size(); ++i) {
            final var price = stock.get(i).getCostA();
            final int discount = price.is(Items.GOLD_INGOT) ? 5 : price.is(Items.EMERALD) ? 2 : price.is(Items.DIAMOND) ? 0 : 1;
            final var offer = menu.getOffers().get(i);
            helper.assertTrue(ItemStack.matches(stock.get(i).getResult(), offer.getResult()), "the charm keeps the same offers");
            helper.assertValueEqual(offer.getCostA().getCount(), Math.max(1, price.getCount() - discount),
                "currency-specific demon discount");
        }
        purchase(helper, player, menu, heart);
        helper.assertValueEqual(charm.getDamageValue(), 5, "the discounted purchase takes five durability");
        player.closeContainer();
        player.setItemInHand(HAND, ItemStack.EMPTY);
        demon.interact(player, HAND, Vec3.ZERO);
        final var base = ((MerchantMenu) player.containerMenu).getOffers().get(heart);
        helper.assertTrue(ItemStack.matches(base.getCostA(), stock.get(heart).getCostA()), "a discount never leaks into saved prices");
        helper.assertValueEqual(base.getUses(), 1, "discounted sales draw on the same stock");
        player.closeContainer();
        demon.discard();
        helper.succeed();
    }
}
