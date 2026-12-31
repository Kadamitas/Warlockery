package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.transformation.SupernaturalAdvancement;
import com.kadamitas.warlockery.transformation.SupernaturalForm;
import com.kadamitas.warlockery.transformation.SupernaturalProgression;
import com.kadamitas.warlockery.transformation.SupernaturalState;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

public final class ConsumableGameTests {
    private ConsumableGameTests() {
    }

    public static void graveFeedsOnlyDirectKills(final GameTestHelper helper) {
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var level = helper.getLevel();
        player.getFoodData().setFoodLevel(2);
        player.setHealth(10.0F);
        consume(helper, player, "ingredient_brew_grave");
        helper.assertTrue(InfusedBrewItem.grave(player), "Grave is active after drinking");

        final var ranged = helper.spawn(EntityTypes.COW, new BlockPos(1, 2, 1), EntitySpawnReason.EVENT);
        final var arrow = new Arrow(level, player, Items.ARROW.getDefaultInstance(), null);
        ranged.hurtServer(level, player.damageSources().arrow(arrow, player), 100.0F);
        helper.assertFalse(ranged.isAlive(), "the arrow kills its target");
        helper.assertValueEqual(player.getFoodData().getFoodLevel(), 2, "ranged kills give no food");
        helper.assertValueEqual(player.getHealth(), 10.0F, "ranged kills give no healing");

        final var cow = helper.spawn(EntityTypes.COW, new BlockPos(2, 2, 2), EntitySpawnReason.EVENT);
        cow.hurtServer(level, player.damageSources().playerAttack(player), 100.0F);
        helper.assertFalse(cow.isAlive(), "the direct attack kills its target");
        helper.assertValueEqual(player.getFoodData().getFoodLevel(), 10, "animal kills restore eight food");
        helper.assertValueEqual(player.getHealth(), 12.0F, "animal kills restore ten percent health");
        consume(helper, player, "ingredient_brew_soaring");
        helper.assertTrue(InfusedBrewItem.soaring(player) && !InfusedBrewItem.grave(player),
            "Soaring replaces the previous infusion");
        helper.succeed();
    }

    public static void bloodInitiatesAdvancesAndReplenishes(final GameTestHelper helper) {
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var vampire = SupernaturalProgression.Path.VAMPIRE;
        final String blood = "ingredient_matriarchs_blood";
        helper.assertTrue(consume(helper, player, "ingredient_warm_blood").is(Items.GLASS_BOTTLE),
            "Warm Blood returns its bottle");
        assertEffect(helper, player, MobEffects.HUNGER, 120, 0);
        consume(helper, player, blood);
        helper.assertValueEqual(SupernaturalState.getForm(player), SupernaturalForm.VAMPIRE, "human initiation");
        helper.assertValueEqual(SupernaturalProgression.level(player, vampire), 1, "initial vampire level");
        SupernaturalProgression.setResource(player, vampire, 0);
        consume(helper, player, "ingredient_warm_blood");
        helper.assertValueEqual(SupernaturalState.getReserve(player), 500, "Warm Blood restores 500 reserve");
        consume(helper, player, blood);
        helper.assertValueEqual(SupernaturalProgression.level(player, vampire), 2, "one drink advances one level");
        SupernaturalProgression.setLevel(player, vampire, 10);
        SupernaturalProgression.setResource(player, vampire, 0);
        consume(helper, player, blood);
        helper.assertValueEqual(SupernaturalState.getReserve(player), 2000, "max-level drink restores reserve");
        consume(helper, player, blood);
        helper.assertValueEqual(SupernaturalState.getReserve(player), SupernaturalState.getMaximumReserve(player),
            "repeated drinks respect the reserve cap");
        SupernaturalProgression.cure(player);
        helper.assertTrue(SupernaturalAdvancement.beginWerewolf(player), "begin werewolf path");
        helper.assertValueEqual(consume(helper, player, blood).getCount(), 1, "blocked use preserves the dose");
        helper.assertValueEqual(SupernaturalState.getForm(player), SupernaturalForm.WEREWOLF, "preserve werewolf path");
        helper.succeed();
    }

    public static void foodAndReagentsRestoreOriginalEffects(final GameTestHelper helper) {
        assertFood(helper, "stew", 12, 24.0F);
        assertFood(helper, "stewraw", 1, 0.2F);
        assertFood(helper, "ingredient_berries_rowan", 1, 12.0F);
        assertFood(helper, "ingredient_sleeping_apple", 3, 18.0F);
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var food = player.getFoodData();
        food.setFoodLevel(19);
        player.setHealth(10.0F);
        helper.assertTrue(consume(helper, player, "ingredient_redstone_soup").is(Items.BOWL), "return soup bowl");
        assertEffect(helper, player, MobEffects.HEALTH_BOOST, 2400, 1);
        helper.assertValueEqual(food.getFoodLevel(), 20, "soup restores food");
        helper.assertValueEqual(player.getHealth(), 10.0F, "check hunger before the meal");
        consume(helper, player, "ingredient_redstone_soup");
        assertEffect(helper, player, MobEffects.HEALTH_BOOST, 3600, 1);
        helper.assertValueEqual(player.getHealth(), 18.0F, "retain full-food healing bonus");

        final var data = WarlockeryEntityData.get(player);
        final var keys = List.of("WarlockeryImpFireTicks", "WarlockeryImpMeltingTicks", "WarlockeryImpDryTicks");
        keys.forEach(key -> data.putInt(key, 100));
        data.putLong("WarlockeryImpMeltingExpiration", helper.getLevel().getGameTime() + 100L);
        consume(helper, player, "ingredient_frozen_heart");
        helper.assertTrue(keys.stream().noneMatch(data::contains) && !data.contains("WarlockeryImpMeltingExpiration"),
            "Frozen Heart clears only the temporary imp touches and their old timer");
        assertEffect(helper, player, MobEffects.FIRE_RESISTANCE, 20, 0);
        assertEffect(helper, player, MobEffects.HEALTH_BOOST, 3600, 1);
        for (final String id : List.of("ingredient_apple_wormy", "ingredient_sleeping_apple", "ingredient_frozen_heart")) {
            final var meal = new ItemStack(ModItems.ALL.get(id).get()).get(DataComponents.FOOD);
            helper.assertTrue(meal != null && meal.canAlwaysEat(), id + " works even at full hunger");
        }
        consume(helper, player, "ingredient_apple_wormy");
        assertEffect(helper, player, MobEffects.POISON, 60, 0);
        for (final String id : List.of("ingredient_ghost_of_the_light", "ingredient_soul_of_the_world",
            "ingredient_spirit_of_the_veil", "ingredient_infernal_animus")) {
            player.removeEffect(MobEffects.POISON);
            consume(helper, player, id);
            assertEffect(helper, player, MobEffects.POISON, 1200, 1);
        }
        assertEffect(helper, player, MobEffects.WITHER, 3600, 2);
        consume(helper, player, "ingredient_flying_ointment");
        assertEffect(helper, player, MobEffects.POISON, 1200, 2);
        consume(helper, player, "ingredient_mysticunguent");
        assertEffect(helper, player, MobEffects.WEAKNESS, 1200, 1);
        consume(helper, player, "ingredient_happenstance_oil");
        assertEffect(helper, player, MobEffects.NIGHT_VISION, 1200, 0);
        consume(helper, player, "ingredient_infusion_base");
        assertEffect(helper, player, MobEffects.WITHER, 200, 3);
        helper.succeed();
    }

    private static void assertFood(final GameTestHelper helper, final String id, final int nutrition, final float saturation) {
        final var food = new ItemStack(ModItems.ALL.get(id).get()).get(DataComponents.FOOD);
        helper.assertTrue(food != null && food.nutrition() == nutrition && Math.abs(food.saturation() - saturation) < 0.001F,
            id + " should restore " + nutrition + " food with " + saturation + " saturation");
    }

    private static ItemStack consume(final GameTestHelper helper, final ServerPlayer player, final String id) {
        final var stack = new ItemStack(ModItems.ALL.get(id).get());
        helper.assertValueEqual(stack.getUseDuration(player), 32, id + " use time");
        return stack.finishUsingItem(helper.getLevel(), player);
    }

    private static void assertEffect(final GameTestHelper helper, final ServerPlayer player,
                                     final Holder<MobEffect> effect, final int duration, final int amplifier) {
        final var active = player.getEffect(effect);
        helper.assertTrue(active != null && active.getDuration() == duration && active.getAmplifier() == amplifier,
            "Expected " + effect + " for " + duration + " ticks at amplifier " + amplifier + ", got " + active);
    }
}
