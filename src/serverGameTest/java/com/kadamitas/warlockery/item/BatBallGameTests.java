package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.trap.CritterSnareBlock;
import com.kadamitas.warlockery.block.trap.CritterSnarePayload;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class BatBallGameTests {
    private BatBallGameTests() {}

    public static void batBallCraftCaptureThrowAndScatter(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var snare = ModItems.ALL.get("crittersnare").get();
        final var bat = CritterSnareBlock.snareStack(snare, CritterSnarePayload.BAT);
        final var slime = new ItemStack(Items.SLIME_BALL);
        final var grid = new ArrayList<>(List.of(
            slime, bat, slime,
            bat, ItemStack.EMPTY, bat,
            slime, bat, slime
        ));
        final var input = CraftingInput.of(3, 3, List.copyOf(grid));
        final var recipe = level.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
        final var ball = recipe.value().assemble(input);
        helper.assertTrue(ball.getItem() instanceof BatBallItem && ball.getCount() == 1, "four filled snares make one ball");

        for (final int index : new int[] {1, 3, 5, 7}) {
            for (final var payload : CritterSnarePayload.values()) {
                if (payload == CritterSnarePayload.BAT) continue;
                grid.set(index, CritterSnareBlock.snareStack(snare, payload));
                helper.assertFalse(recipe.value().matches(CraftingInput.of(3, 3, grid), level),
                    "reject snare with " + payload + " in slot " + index);
            }
            grid.set(index, CritterSnareBlock.snareStack(Items.STICK, CritterSnarePayload.BAT));
            helper.assertFalse(recipe.value().matches(CraftingInput.of(3, 3, grid), level), "the item must be a snare");
            grid.set(index, bat);
        }
        grid.set(4, slime);
        helper.assertFalse(recipe.value().matches(CraftingInput.of(3, 3, grid), level), "the center must be empty");
        grid.set(4, ItemStack.EMPTY);
        grid.set(8, bat);
        helper.assertFalse(recipe.value().matches(CraftingInput.of(3, 3, grid), level), "each corner needs a slime ball");

        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var hand = InteractionHand.MAIN_HAND;
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(12, 5, 12))));
        player.setYRot(0);
        player.setXRot(0);
        player.setItemInHand(hand, ball);
        final var area = player.getBoundingBox().inflate(5);
        final var target = helper.spawn(EntityTypes.BAT, new BlockPos(13, 5, 12));
        final var item = (BatBallItem) ball.getItem();
        item.interactLivingEntity(ball, player, target, hand);
        item.interactLivingEntity(ball, player, target, hand);
        helper.assertTrue(target.isRemoved() && BatBallItem.captured(ball) == 1, "a bat can only be captured once");
        final var spawn = player.blockPosition().relative(player.getDirection(), 2).above().west();
        level.setBlockAndUpdate(spawn, Blocks.STONE.defaultBlockState());
        item.use(level, player, hand);
        helper.assertValueEqual(BatBallItem.captured(ball), 1, "a blocked release keeps the bat");
        level.setBlockAndUpdate(spawn, Blocks.AIR.defaultBlockState());
        item.use(level, player, hand);
        final var released = level.getEntitiesOfClass(Bat.class, area, Bat::isAlive);
        helper.assertTrue(BatBallItem.captured(ball) == 0 && released.size() == 1, "open air releases exactly one bat");
        final var spare = ball.copy();
        final var filled = ball.copy();
        item.interactLivingEntity(filled, player, released.getFirst(), hand);

        item.use(level, player, hand);
        final var thrown = level.getEntitiesOfClass(ItemEntity.class, area, e -> e.getItem().is(item));
        helper.assertTrue(player.getItemInHand(hand).isEmpty() && thrown.size() == 1, "the throw transfers one ball");
        helper.assertTrue(thrown.getFirst().getDeltaMovement().dot(player.getLookAngle()) > 0.9,
            "the throw follows the player's aim");
        thrown.getFirst().discard();

        player.setItemInHand(hand, spare);
        player.getInventory().setItem(20, filled);
        player.getInventory().setItem(21, new ItemStack(Items.STICK));
        player.damageCooldownTime = 0;
        helper.assertTrue(player.hurtServer(level, player.damageSources().generic(), 2), "the player takes a hit");
        final var scattered = level.getEntitiesOfClass(ItemEntity.class, area, e -> e.isAlive() && e.getItem().is(item));
        helper.assertTrue(scattered.size() == 2 && scattered.stream().mapToInt(e -> BatBallItem.captured(e.getItem())).sum() == 1,
            "a hit drops both balls with their captured contents");
        helper.assertTrue(player.getItemInHand(hand).isEmpty() && player.getInventory().getItem(20).isEmpty()
            && player.getInventory().getItem(21).is(Items.STICK), "other inventory slots are untouched");
        helper.succeed();
    }
}
