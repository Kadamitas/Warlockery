package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.registry.ModItems;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

public final class GrassDropsGameTests {
    private static final int ROLLS = 4096;

    private GrassDropsGameTests() {}

    public static void grassDropsHerbsAndKeepsVanillaSeeds(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final Player player = helper.makeMockServerPlayer(GameType.SURVIVAL);
        final Set<Item> herbs = Set.of(
            ModItems.ALL.get("seedsbelladonna").get(), ModItems.ALL.get("seedsmandrake").get(),
            ModItems.ALL.get("seedsartichoke").get(), ModItems.ALL.get("seedssnowbell").get(),
            ModItems.ALL.get("garlic").get(), ModItems.ALL.get("seedswolfsbane").get());
        final BlockPos pos = helper.absolutePos(new BlockPos(5, 2, 8));
        level.setBlockAndUpdate(pos.below(), Blocks.GRASS_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.SHORT_GRASS.defaultBlockState());
        checkGrass(helper, player, pos, herbs, 1);

        DoublePlantBlock.placeAt(level, Blocks.TALL_GRASS.defaultBlockState(), pos, Block.UPDATE_ALL);
        checkGrass(helper, player, pos, herbs, 2);
        checkGrass(helper, player, pos.above(), herbs, 2);

        // Keep the surviving half in place while checking the second drop after its partner is gone.
        final var upper = level.getBlockState(pos.above());
        final int keepOtherHalf = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), keepOtherHalf);
        checkExcluded(helper, player, pos, herbs, true);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), keepOtherHalf);
        level.setBlock(pos.above(), upper, keepOtherHalf);
        checkExcluded(helper, player, pos.above(), herbs, true);

        level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.FERN.defaultBlockState());
        checkExcluded(helper, player, pos, herbs, false);
        checkExcluded(helper, player, pos.below(), herbs, false);
        helper.succeed();
    }

    private static void checkGrass(final GameTestHelper helper, final Player player, final BlockPos pos,
                                   final Set<Item> herbs, final int shearedCount) {
        final var state = helper.getLevel().getBlockState(pos);
        final var table = helper.getLevel().getServer().reloadableRegistries()
            .getLootTable(state.getBlock().getLootTable().orElseThrow());
        final var bareHands = params(helper, player, pos, ItemStack.EMPTY);
        final var shears = params(helper, player, pos, new ItemStack(Items.SHEARS));
        final RandomSource random = RandomSource.create(74123L);
        final Set<Item> seen = new HashSet<>();
        int herbRolls = 0;
        for (int i = 0; i < ROLLS; i++) {
            int count = 0;
            for (final ItemStack stack : table.getRandomItems(bareHands, random)) {
                seen.add(stack.getItem());
                if (herbs.contains(stack.getItem())) count += stack.getCount();
            }
            helper.assertTrue(count <= 1, "One break may yield at most one herb");
            herbRolls += count;
        }
        helper.assertTrue(seen.containsAll(herbs) && seen.contains(Items.WHEAT_SEEDS),
            state + " must yield all six herbs and vanilla wheat seeds, saw " + seen);
        // One in eight grass drops rolls the old seed pool. Herbs have 16 of its 26 tickets.
        // Leave the wheat share empty so the native wheat and other mods' loot stay independent.
        final double expected = ROLLS / 13.0;
        final double tolerance = 5.0 * Math.sqrt(expected * 12.0 / 13.0);
        helper.assertTrue(Math.abs(herbRolls - expected) <= tolerance,
            state + " should yield an herb about once in thirteen breaks, got " + herbRolls + " of " + ROLLS);
        for (int i = 0; i < 256; i++) {
            final var drops = table.getRandomItems(shears, random);
            helper.assertTrue(drops.size() == 1 && drops.getFirst().is(Items.SHORT_GRASS)
                && drops.getFirst().getCount() == shearedCount, "Shears must return only the grass");
        }
    }

    private static void checkExcluded(final GameTestHelper helper, final Player player, final BlockPos pos,
                                      final Set<Item> herbs, final boolean loneHalf) {
        final var state = helper.getLevel().getBlockState(pos);
        if (loneHalf) helper.assertTrue(state.is(Blocks.TALL_GRASS), "The unpaired half must still be present");
        final var table = helper.getLevel().getServer().reloadableRegistries()
            .getLootTable(state.getBlock().getLootTable().orElseThrow());
        final var bareHands = params(helper, player, pos, ItemStack.EMPTY);
        final RandomSource random = RandomSource.create(74123L);
        for (int i = 0; i < 256; i++) {
            final var drops = table.getRandomItems(bareHands, random);
            if (loneHalf) helper.assertTrue(drops.isEmpty(), "A lone half of tall grass cannot drop loot");
            for (final ItemStack stack : drops) {
                helper.assertTrue(!herbs.contains(stack.getItem()), "Unrelated blocks cannot drop grass herbs");
            }
        }
    }

    private static LootParams params(final GameTestHelper helper, final Player player, final BlockPos pos,
                                     final ItemStack tool) {
        return new LootParams.Builder(helper.getLevel())
            .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
            .withParameter(LootContextParams.BLOCK_STATE, helper.getLevel().getBlockState(pos))
            .withParameter(LootContextParams.THIS_ENTITY, player)
            .withParameter(LootContextParams.TOOL, tool)
            .create(LootContextParamSets.BLOCK);
    }
}
