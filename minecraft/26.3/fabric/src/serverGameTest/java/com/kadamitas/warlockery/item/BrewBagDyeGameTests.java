package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class BrewBagDyeGameTests {
    private BrewBagDyeGameTests() {}

    public static void dyesPreservePockets(final GameTestHelper helper) {
        final var bag = new ItemStack(ModItems.ALL.get("brewbag").get());
        helper.assertTrue(!bag.is(ItemTags.BUNDLES), "Vanilla bundle dye recipes must never accept a Brew Bag");
        final var pockets = new ArrayList<ItemStack>();
        for (int index = 0; index < 9; index++) {
            final var dose = new ItemStack(ModItems.ALL.get("brew_bats").get());
            dose.set(DataComponents.CUSTOM_NAME, Component.literal("Dose " + index));
            pockets.add(index == 4 ? ItemStack.EMPTY : dose);
        }
        bag.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(pockets));
        bag.set(DataComponents.CUSTOM_NAME, Component.literal("Night shift"));
        final int[] palette = {16777215, 15113780, 14383829, 12179199, 15197994, 8639516, 15574987, 7763574,
            11513789, 3968688, 8532146, 2247599, 5057301, 5732898, 12464176, 1118481};
        ItemStack current = bag;
        for (final DyeColor color : DyeColor.values()) {
            final var dye = new ItemStack(Items.DYE.pick(color));
            final var previous = current.get(DataComponents.DYED_COLOR);
            final var result = recolor(helper, current, dye, false, palette[color.ordinal()]);
            recolor(helper, current, dye, true, palette[color.ordinal()]);
            helper.assertTrue(java.util.Objects.equals(previous, current.get(DataComponents.DYED_COLOR)),
                "Previewing a craft must leave the old bag alone");
            current = result;
        }
        recolor(helper, bag, new ItemStack(Items.INK_SAC), true, 1118481);
        recolor(helper, bag, new ItemStack(Items.COCOA_BEANS), false, 5057301);
        recolor(helper, bag, new ItemStack(Items.BONE_MEAL), true, 16777215);
        recolor(helper, bag, new ItemStack(Items.LAPIS_LAZULI), false, 2247599);
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var pos = helper.absolutePos(new BlockPos(3, 4, 3));
        final var level = helper.getLevel();
        level.setBlockAndUpdate(pos, Blocks.WATER_CAULDRON.defaultBlockState());
        player.setItemInHand(InteractionHand.MAIN_HAND, current);
        level.getBlockState(pos).useItemOn(current, level, player, InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        final var clean = player.getMainHandItem();
        helper.assertTrue(!clean.has(DataComponents.DYED_COLOR) && ItemStack.isSameItemSameComponents(bag, clean),
            "Washing a bag restores the original name and all eight brews");
        helper.succeed();
    }

    private static ItemStack recolor(final GameTestHelper helper, final ItemStack bag, final ItemStack dye,
                                    final boolean reversed, final int rgb) {
        final var level = helper.getLevel();
        final var input = CraftingInput.of(2, 1, reversed ? List.of(dye, bag) : List.of(bag, dye));
        final var holder = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level);
        helper.assertTrue(holder.isPresent(), "No Brew Bag recipe for " + dye);
        final var result = holder.orElseThrow().value().assemble(input);
        final var expected = bag.copy();
        expected.set(DataComponents.DYED_COLOR, new DyedItemColor(rgb));
        helper.assertTrue(result.getCount() == 1 && ItemStack.isSameItemSameComponents(expected, result),
            holder.orElseThrow().id().identifier() + " should change only the color from "
                + bag.get(DataComponents.DYED_COLOR) + " to " + rgb + " with " + dye + " (reversed=" + reversed
                + "), got " + result + " " + result.get(DataComponents.DYED_COLOR));
        return result;
    }
}
