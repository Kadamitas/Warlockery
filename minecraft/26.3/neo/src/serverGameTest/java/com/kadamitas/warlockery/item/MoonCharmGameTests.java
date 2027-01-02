package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.brew.BrewMarkerKind;
import com.kadamitas.warlockery.brew.BrewMarkerState;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.transformation.SupernaturalAdvancement;
import com.kadamitas.warlockery.transformation.SupernaturalProgression;
import com.kadamitas.warlockery.transformation.WerewolfShape;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

public final class MoonCharmGameTests {
    private MoonCharmGameTests() {}

    public static void moonCharmShiftsAndSpendsOnTrigger(final GameTestHelper helper) {
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var charm = new ItemStack(ModItems.ALL.get("mooncharm").get());
        player.setItemInHand(InteractionHand.MAIN_HAND, charm);
        helper.assertValueEqual(charm.getMaxDamage(), 49, "moon charm durability");
        draw(helper, player, 1, WerewolfShape.HUMAN);
        helper.assertTrue(SupernaturalAdvancement.beginWerewolf(player), "player can begin the wolf path");
        player.setShiftKeyDown(true);
        SupernaturalProgression.setLevel(player, SupernaturalProgression.Path.WEREWOLF, 2);
        BrewMarkerState.apply(player, BrewMarkerKind.WEREWOLF_LOCK, 100, 1);
        draw(helper, player, 4, WerewolfShape.HUMAN);
        BrewMarkerState.remove(player, BrewMarkerKind.WEREWOLF_LOCK);
        draw(helper, player, 4, WerewolfShape.WOLF);
        SupernaturalProgression.setLevel(player, SupernaturalProgression.Path.WEREWOLF, 5);
        draw(helper, player, 16, WerewolfShape.WOLFMAN);
        player.setShiftKeyDown(false);
        SupernaturalProgression.setLevel(player, SupernaturalProgression.Path.WEREWOLF, 10);
        draw(helper, player, 36, WerewolfShape.WOLF);
        helper.succeed();
    }

    private static void draw(final GameTestHelper helper, final ServerPlayer player, final int trigger,
                             final WerewolfShape expected) {
        final var stack = player.getMainHandItem();
        final var charm = stack.getItem();
        final var initial = SupernaturalProgression.werewolfShape(player);
        final int wear = stack.getDamageValue();
        charm.use(player.level(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.isUsingItem() && charm.getUseDuration(stack, player) == 60, "start the full draw");
        for (int remaining = 60; remaining > 0; remaining--) {
            charm.onUseTick(player.level(), player, stack, remaining);
            helper.assertValueEqual(SupernaturalProgression.werewolfShape(player), remaining > trigger ? initial : expected,
                "shape at " + remaining + " ticks remaining");
            helper.assertValueEqual(stack.getDamageValue(), remaining > trigger ? wear : wear + 1,
                "charge only on the trigger tick");
        }
        player.stopUsingItem();
    }
}
