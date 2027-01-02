package com.kadamitas.warlockery.entity.goblin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import org.jspecify.annotations.Nullable;

public final class GoblinInventoryGameTests {
    private GoblinInventoryGameTests() {}

    /** A machine with no Container interface, two small slots and only one enabled face. */
    private static final class Machine extends BlockEntity {
        private final LazyOptional<IItemHandler> supply = LazyOptional.of(() -> new ItemStackHandler(2) {
            @Override
            public int getSlotLimit(final int slot) {
                return 3;
            }
        });

        Machine() {
            super(BlockEntityTypes.BARREL, BlockPos.ZERO, Blocks.BARREL.defaultBlockState());
        }

        @Override
        public <T> LazyOptional<T> getCapability(final Capability<T> capability, final @Nullable Direction side) {
            return capability == ForgeCapabilities.ITEM_HANDLER && side == Direction.EAST
                ? supply.cast() : LazyOptional.empty();
        }
    }

    public static void sidedAutomation(final GameTestHelper helper) {
        final var machine = new Machine();
        helper.assertTrue(GoblinInventory.onFace(machine, Direction.WEST).isEmpty(), "disabled face stays closed");
        final var storage = GoblinInventory.onFace(machine, Direction.EAST).orElseThrow();
        final ItemStack ore = new ItemStack(Items.RAW_IRON, 10);
        helper.assertTrue(storage.hasRoom(), "empty machine has space");
        helper.assertValueEqual(storage.insert(ore, true), 6, "preview detects partial capacity");
        helper.assertTrue(storage.peek(0).isEmpty() && storage.peek(1).isEmpty(), "preview stores nothing");
        helper.assertValueEqual(storage.insert(ore, false), 6, "only six items accepted");
        helper.assertValueEqual(ore.getCount(), 10, "the handler cannot debit the original load");
        helper.assertValueEqual(storage.insert(ore, false), 0, "full handler rejects the rest");
        helper.assertFalse(storage.hasRoom(), "the machine is full even though each slot holds only three");
        storage.peek(0).shrink(1);
        helper.assertValueEqual(storage.extract(0, 2, true).getCount(), 2, "preview extraction");
        helper.assertValueEqual(storage.peek(0).getCount(), 3, "inspection leaves the slot unchanged");
        helper.assertValueEqual(storage.extract(0, 2, false).getCount(), 2, "extract one partial load");
        helper.assertTrue(storage.hasRoom(), "space is available after extraction");
        helper.assertValueEqual(storage.peek(0).getCount(), 1, "the handler was debited just once");

        final var level = helper.getLevel();
        final BlockPos box = helper.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(box, Blocks.BARREL.defaultBlockState());
        final var barrel = (BarrelBlockEntity) level.getBlockEntity(box);
        barrel.setLootTable(BuiltInLootTables.SIMPLE_DUNGEON);
        helper.assertTrue(GoblinInventory.at(level, box, Direction.UP).isEmpty() && barrel.getLootTable() != null,
            "a worker cannot roll unopened loot");
        barrel.setLootTable(null);
        final var output = GoblinInventory.at(level, box, Direction.UP).orElseThrow();
        helper.assertValueEqual(output.insert(ore, false), 10, "ordinary barrel accepts cargo");
        helper.assertValueEqual(barrel.getItem(0).getCount(), 10, "cargo reaches the real barrel");

        final BlockPos furnace = box.above();
        level.setBlockAndUpdate(furnace, Blocks.FURNACE.defaultBlockState());
        final var top = GoblinInventory.at(level, furnace, Direction.UP).orElseThrow();
        final var side = GoblinInventory.at(level, furnace, Direction.NORTH).orElseThrow();
        final var bottom = GoblinInventory.at(level, furnace, Direction.DOWN).orElseThrow();
        helper.assertValueEqual(side.insert(ore, false), 0, "ore cannot enter the fuel slot");
        helper.assertValueEqual(top.insert(ore, false), 10, "input enters from above");
        helper.assertValueEqual(side.insert(new ItemStack(Items.COAL), false), 1, "fuel enters from the side");
        helper.assertTrue(bottom.peek(0).isEmpty() && bottom.extract(1, 1, false).isEmpty(),
            "bottom access cannot take uncooked input or coal");
        helper.succeed();
    }
}
