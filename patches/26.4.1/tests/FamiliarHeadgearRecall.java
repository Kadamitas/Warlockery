package com.kadamitas.warlockery.entity;

import com.kadamitas.warlockery.entity.familiar.AnimalFamiliarMob;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public final class FamiliarHeadgearRecall {
    private FamiliarHeadgearRecall() {}

    public static void run(final GameTestHelper helper) {
        var level = helper.getLevel();
        var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(7, 2, 6))));
        var owner = player.getUUID();
        var bonds = ActiveFamiliarData.get(level);
        var center = new BlockPos(7, 2, 7);
        var cat = (AnimalFamiliarMob) helper.spawn(ModEntities.ALL.get("familiar_cat").get(), center);
        helper.assertTrue(AnimalFamiliarMob.bind(level, cat, player, 2400), "bind the original cat");
        var hat = new ItemStack(Items.DIAMOND_HELMET);
        hat.setDamageValue(31);
        hat.set(DataComponents.CUSTOM_NAME, Component.literal("Home again"));
        player.setItemInHand(InteractionHand.MAIN_HAND, hat.copy());
        player.setShiftKeyDown(true);
        player.interactOn(cat, InteractionHand.MAIN_HAND, Vec3.ZERO);
        helper.assertTrue(ItemStack.matches(hat, cat.getItemBySlot(EquipmentSlot.HEAD)), "cat wears the helmet");
        bonds.dismiss(level, owner);
        helper.assertTrue(cat.isRemoved() && bonds.stored(owner), "dismissal stores the equipped cat");
        helper.assertTrue(EntityPresence.recallDismissed(level, owner, helper.absolutePos(center)), "recall the cat");
        var recalled = EntityPresence.familiarBody(level, owner).orElseThrow();
        helper.assertValueEqual(recalled.getUUID(), cat.getUUID(), "recall restores the same animal");
        helper.assertTrue(ItemStack.matches(hat, recalled.getItemBySlot(EquipmentSlot.HEAD)),
            "recall restores the helmet and its components");
        helper.assertTrue(player.getInventory().isEmpty(), "recall does not also return a second helmet");

        bonds.dismiss(level, owner);
        var toad = (AnimalFamiliarMob) helper.spawn(ModEntities.ALL.get("toad").get(), center);
        helper.assertTrue(AnimalFamiliarMob.bind(level, toad, player, 2400), "bind another familiar");
        helper.assertTrue(EntityPresence.isBoundFamiliar(toad), "the toad holds the new bond");
        helper.assertTrue(toad.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "the toad did not inherit the helmet");
        helper.assertFalse(EntityPresence.recallDismissed(level, owner, helper.absolutePos(center)),
            "the replaced snapshot cannot be recalled again");
        helper.assertValueEqual(player.getInventory().getNonEquipmentItems().stream()
            .filter(stack -> ItemStack.matches(stack, hat)).count(), 1L, "replacement returns one intact helmet");
        helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(3)).isEmpty(),
            "no second helmet drops beside the new familiar");
        toad.discard();
        helper.succeed();
    }
}
