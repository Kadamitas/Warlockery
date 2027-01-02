package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.registry.ModBlocks;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;

public final class SilverVatGameTests {
    private SilverVatGameTests() {}

    /** A hopper can remove the completed ingot before the next vat tick. */
    public static void sameTickOutput(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var relative = new BlockPos(6, 4, 6);
        final var pos = helper.absolutePos(relative);
        helper.setBlock(relative, ModBlocks.ALL.get("silvervat").get());
        helper.setBlock(relative.east(), Blocks.FURNACE);
        final var vat = helper.getBlockEntity(relative, MagicMachineBlockEntity.class);
        final var furnace = helper.getBlockEntity(relative.east(), FurnaceBlockEntity.class);
        MagicMachineBlockEntity.serverTick(level, pos, level.getBlockState(pos), vat);
        furnace.setItem(2, new ItemStack(Items.GOLD_INGOT, 3));
        furnace.setChanged();
        final var paid = vat.saveWithoutMetadata(level.registryAccess());
        helper.assertTrue(Arrays.stream(paid.getIntArray("ObservedGold").orElseThrow()).sum() == 3,
            "observe the increase before the next tick");
        for (int i = 0; i < 40; i++) furnace.setChanged();
        helper.assertTrue(paid.getIntOr("PendingSilverDeposits", 0)
            == vat.saveWithoutMetadata(level.registryAccess()).getIntOr("PendingSilverDeposits", 0),
            "unchanged comparator notifications must not roll for silver again");
        furnace.setItem(2, ItemStack.EMPTY);
        furnace.setChanged();
        final var empty = vat.saveWithoutMetadata(level.registryAccess());
        helper.assertTrue(Arrays.stream(empty.getIntArray("ObservedGold").orElseThrow()).sum() == 0,
            "observe extraction in the same tick");
        furnace.setItem(0, new ItemStack(Items.GOLD_INGOT));
        furnace.setChanged();
        helper.assertTrue(Arrays.stream(vat.saveWithoutMetadata(level.registryAccess())
            .getIntArray("ObservedGold").orElseThrow()).sum() == 0, "input slots are not output");
        helper.succeed();
    }
}
