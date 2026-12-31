package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;

public final class DollProtectionGameTests {
    private DollProtectionGameTests() {}

    public static void dollsCoverHazardsAndEmergencyRepairs(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var recipes = level.getServer().getRecipeManager();
        final var moss = new ItemStack(ModItems.ALL.get("embermoss").get());
        final var wool = new ItemStack(ModItems.ALL.get("ingredient_bat_wool").get());
        final var blank = new ItemStack(ModItems.ALL.get("doll").get());
        final var input = CraftingInput.of(3, 3, List.of(
            ItemStack.EMPTY, moss, ItemStack.EMPTY,
            wool, blank, wool,
            ItemStack.EMPTY, moss, ItemStack.EMPTY
        ));
        final var fire = recipes.getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow().value().assemble(input);
        helper.assertTrue(fire.is(ModItems.ALL.get("fire_guard_doll").get()), "moss and bat wool upgrade a blank doll");
        fire.setDamageValue(3);
        final var vial = new ItemStack(ModItems.ALL.get("sympathetic_vial").get());
        final var empty = CraftingInput.of(2, 1, List.of(vial, fire));
        helper.assertTrue(recipes.getRecipeFor(RecipeType.CRAFTING, empty, level).isEmpty(), "an empty vial cannot bind a doll");
        vial.getItem().interactLivingEntity(vial, player, player, InteractionHand.MAIN_HAND);
        final var binding = CraftingInput.of(2, 1, List.of(vial, fire));
        final var bound = recipes.getRecipeFor(RecipeType.CRAFTING, binding, level).orElseThrow().value().assemble(binding);
        helper.assertTrue(DollItem.isBoundTo(bound, player) && bound.getDamageValue() == 3 && !DollItem.isBound(fire),
            "a filled vial binds a copy with the original wear");
        final var death = equip(player, DollKind.DEATH_GUARD, 1);
        player.getInventory().setItem(2, bound);
        player.setHealth(3);
        helper.assertTrue(DollItem.tryLethalGuard(player, player.damageSources().explosion(null, null), 3)
            && bound.getDamageValue() == 4 && death.getDamageValue() == 0 && player.hasEffect(MobEffects.FIRE_RESISTANCE),
            "Fire Guard handles explosions before the general Death Guard");
        player.setHealth(3);
        helper.assertFalse(DollItem.tryLethalGuard(player, player.damageSources().starve(), 1),
            "nonlethal starvation must not spend a general Death Guard");
        final var hunger = equip(player, DollKind.HUNGER_GUARD, 3);
        helper.assertTrue(DollItem.tryLethalGuard(player, player.damageSources().starve(), 1)
            && hunger.getDamageValue() == 1 && player.getEffect(MobEffects.SATURATION).getDuration() == 60,
            "a Hunger Guard saves the player at one heart and grants three seconds of saturation");
        player.setHealth(3);
        helper.assertTrue(DollItem.tryLethalGuard(player, player.damageSources().drown(), 3)
            && death.getDamageValue() == 1 && player.getEffect(MobEffects.WATER_BREATHING).getDuration() == 120,
            "a fallback Death Guard grants six seconds of water breathing");

        final var tool = equip(player, DollKind.TOOL_MENDING, 4);
        final var pick = new ItemStack(Items.IRON_PICKAXE);
        player.setItemInHand(InteractionHand.MAIN_HAND, pick);
        pick.setDamageValue((int) (pick.getMaxDamage() * 0.9F) - 1);
        DollItem.protectHeldTool(player);
        helper.assertTrue(pick.getDamageValue() > 0 && !tool.isEmpty(), "below the threshold the passive schedule still applies");
        pick.setDamageValue(pick.getDamageValue() + 1);
        DollItem.protectHeldTool(player);
        helper.assertTrue(pick.getDamageValue() == 0 && tool.isEmpty(), "an emergency repair spends the tool doll");
        final var first = equip(player, DollKind.ARMOR_MENDING, 5);
        final var second = equip(player, DollKind.ARMOR_MENDING, 6);
        final var boots = new ItemStack(Items.IRON_BOOTS);
        final var helm = new ItemStack(Items.IRON_HELMET);
        boots.setDamageValue(boots.getMaxDamage() - 1);
        helm.setDamageValue(helm.getMaxDamage() - 1);
        player.setItemSlot(EquipmentSlot.FEET, boots);
        player.setItemSlot(EquipmentSlot.HEAD, helm);
        player.damageCooldownTime = 0;
        helper.assertTrue(player.hurtServer(level, player.damageSources().magic(), 2), "a hit reaches the armor check");
        helper.assertTrue(boots.getDamageValue() == 0 && helm.getDamageValue() == 0 && first.isEmpty() && second.isEmpty(),
            "each critically worn armor piece spends its own doll on a hit");
        final var last = equip(player, DollKind.ARMOR_MENDING, 7);
        boots.setDamageValue(boots.getMaxDamage() - 1);
        player.damageCooldownTime = 0;
        final var attacker = helper.spawn(EntityTypes.ZOMBIE, new BlockPos(12, 4, 12));
        helper.assertTrue(player.hurtServer(level, player.damageSources().mobAttack(attacker), 4), "a physical hit lands");
        helper.assertTrue(!boots.isEmpty() && boots.getDamageValue() < 3 && last.isEmpty(),
            "the doll repairs the boots before a physical hit can break them");
        helper.succeed();
    }

    private static ItemStack equip(final ServerPlayer player, final DollKind kind, final int slot) {
        final var stack = new ItemStack(ModItems.ALL.get(kind.id()).get());
        stack.getItem().interactLivingEntity(stack, player, player, InteractionHand.MAIN_HAND);
        player.getInventory().setItem(slot, stack);
        return stack;
    }
}
