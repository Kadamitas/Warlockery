package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.entity.lycan.HunterBoltItem;
import com.kadamitas.warlockery.magic.MagicPath;
import com.kadamitas.warlockery.magic.MagicPathState;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public final class HunterEquipmentGameTests {
    private HunterEquipmentGameTests() {}

    private static ItemStack item(final String key) {
        return new ItemStack(ModItems.ALL.get(key).get());
    }

    private static void equip(final Player player) {
        player.setItemSlot(EquipmentSlot.HEAD, item("werewolf_hunter_hat"));
        player.setItemSlot(EquipmentSlot.CHEST, item("werewolf_hunter_coat_dawn"));
        player.setItemSlot(EquipmentSlot.LEGS, item("werewolf_hunter_leggings_silvered"));
        player.setItemSlot(EquipmentSlot.FEET, item("werewolf_hunter_boots"));
    }

    private static boolean draw(final Player player, final int ticks) {
        final var bow = player.getMainHandItem();
        bow.use(player.level(), player, InteractionHand.MAIN_HAND);
        if (!player.isUsingItem()) return false;
        final boolean result = bow.getItem().releaseUsing(bow, player.level(), player, 72_000 - ticks);
        player.stopUsingItem();
        return result;
    }

    public static void handbowCyclesBoltsAndCapturesItsShot(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 3))));
        final var bow = item("handbow");
        player.setItemInHand(InteractionHand.MAIN_HAND, bow);
        final var stake = item("ingredient_bolt_stake");
        final var nullifier = item("ingredient_bolt_anti_magic");
        player.getInventory().setItem(1, stake.copy());
        player.getInventory().setItem(2, nullifier.copy());
        player.setShiftKeyDown(true);
        helper.assertTrue(!draw(player, 9) && HandbowItem.loaded(bow).isEmpty(), "a short draw cannot load");
        helper.assertTrue(draw(player, 10) && HandbowItem.loaded(bow).is(stake.getItem())
            && player.getInventory().countItem(stake.getItem()) == 0, "ten ticks load one wooden bolt");
        helper.assertTrue(draw(player, 10) && HandbowItem.loaded(bow).is(nullifier.getItem())
            && player.getInventory().countItem(stake.getItem()) == 1, "cycling gives back the unfired bolt");
        equip(player);
        MagicPathState.infuse(player, MagicPath.GRAVE);
        player.setShiftKeyDown(false);
        helper.assertTrue(draw(player, 20) && HandbowItem.loaded(bow).isEmpty() && bow.getDamageValue() == 2,
            "a single shot empties the chamber and costs two durability");
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        final var shots = level.getEntitiesOfClass(AbstractArrow.class, player.getBoundingBox().inflate(3),
            arrow -> arrow.getOwner() == player);
        helper.assertTrue(shots.size() == 1 && shots.getFirst().entityTags().contains(HunterBoltItem.POWERED)
            && MagicPathState.reserve(player, MagicPath.GRAVE) == 0, "mixed armor powers the shot at launch");
        shots.getFirst().discard();
        helper.succeed();
    }

    public static void hunterSuitAndDoseCrafts(final GameTestHelper helper) {
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        equip(player);
        helper.assertTrue(EquipmentSetEffects.wearsCompleteHunterSet(player), "mixed tiers count as a suit");
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        helper.assertTrue(!EquipmentSetEffects.wearsCompleteHunterSet(player), "a missing piece breaks the suit");
        final var recipe = new LoadBitingBeltRecipe();
        final var belt = item("bitingbelt");
        final var dose = PotionContents.createItemStack(Items.POTION, Potions.POISON);
        final var result = recipe.assemble(CraftingInput.of(2, 1, List.of(belt, dose)));
        helper.assertTrue(!result.isEmpty() && BitingBeltState.read(result).helpful().isPresent()
            && BitingBeltState.read(belt).equals(BitingBeltState.EMPTY), "crafting doses a copy of the belt");
        helper.assertTrue(recipe.assemble(CraftingInput.of(3, 1, List.of(belt, dose, dose))).isEmpty(),
            "only one potion can be added at a time");
        final var hood = item("deathscowl");
        player.setItemInHand(InteractionHand.MAIN_HAND, hood);
        helper.assertTrue(DeathHoodItem.gazeEnabled(hood), "the death gaze defaults to enabled");
        player.setShiftKeyDown(true);
        hood.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(!DeathHoodItem.gazeEnabled(hood.copy()), "the hood retains a disabled gaze");
        helper.succeed();
    }
}
