package com.kadamitas.warlockery.brew.custom;

import com.kadamitas.warlockery.brew.BrewBehavior;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.List;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class SilverDustGameTests {
    private SilverDustGameTests() {}

    public static void silverDustBrewsAgainstWerewolves(final GameTestHelper helper) {
        final var manager = CustomBrewDefinitionManager.INSTANCE;
        final var capacity = manager.ingredient(new ItemStack(Items.NETHER_STAR)).orElseThrow();
        final var bottle = manager.ingredient(new ItemStack(Items.GLASS_BOTTLE)).orElseThrow();
        final var dust = manager.ingredient(new ItemStack(ModItems.ALL.get("ingredient_silverdust").get())).orElseThrow();
        final var brew = manager.ingredient(new ItemStack(ModItems.ALL.get("brew_harm_werewolves").get())).orElseThrow();
        final var inputs = List.of(capacity, dust, bottle);
        final int power = capacity.definition().altarPower() + 1_000;
        final var ready = CustomBrewComposer.Conditions.ready(power);
        final var result = CustomBrewComposer.compose(inputs, ready);
        helper.assertTrue(result.ready() && result.capacityCost() == 4 && result.requiredPower() == power
            && result.formula().orElseThrow().behaviors().equals(List.of(BrewBehavior.HARM_WEREWOLVES)),
            "silver dust adds Harm Werewolves at four capacity and 1000 altar power");
        helper.assertValueEqual(CustomBrewComposer.compose(List.of(capacity, brew, bottle), ready).formula(),
            result.formula(), "the existing finished brew still makes the same formula");
        helper.assertValueEqual(CustomBrewComposer.compose(inputs, CustomBrewComposer.Conditions.ready(power - 1)).failure(),
            CustomBrewFailure.MISSING_POWER, "dust requires the full altar cost");
        helper.assertValueEqual(CustomBrewComposer.compose(List.of(capacity, dust, brew, bottle), ready).failure(),
            CustomBrewFailure.WRONG_ORDER, "alternating ingredients cannot bypass the duplicate effect check");
        helper.succeed();
    }
}
