package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.block.StatueBlock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Keep harvested timber separate from the caravan kit and from the owner's stored supplies. */
final class HobgoblinTimber {
    private static final String CARGO = "WarlockeryTimber";
    private static final int SLOTS = 12;
    private static final int LOGS_PER_CHEST = 2; // Four planks per log, eight planks per chest.
    private final List<ItemStack> cargo = new ArrayList<>();

    void save(final ValueOutput out) {
        if (!cargo.isEmpty()) out.store(CARGO, ItemStack.CODEC.listOf(), cargo);
    }

    void load(final ValueInput input) {
        cargo.clear();
        input.read(CARGO, ItemStack.CODEC.listOf()).ifPresent(cargo::addAll);
    }

    static void release(final HobgoblinEntity worker) {
        if (!(worker.level() instanceof ServerLevel level)) return;
        final var cargo = worker.colony().timber.cargo;
        for (final var stack : cargo) worker.spawnAtLocation(level, stack);
        cargo.clear();
    }

    static int count(final HobgoblinEntity worker, final Item item) {
        return worker.colony().timber.cargo.stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    static int store(final HobgoblinEntity worker, final ServerLevel level, final BlockPos heart, final ItemStack stack) {
        if (stack.isEmpty()) return 0;
        final var cargo = worker.colony().timber.cargo;
        int remaining = stack.getCount();
        for (final var held : cargo) {
            if (!ItemStack.isSameItemSameComponents(held, stack)) continue;
            final int amount = Math.min(remaining, held.getMaxStackSize() - held.getCount());
            held.grow(amount);
            remaining -= amount;
            if (remaining == 0) break;
        }
        if (remaining > 0 && cargo.size() < SLOTS) {
            final int amount = Math.min(remaining, stack.getMaxStackSize());
            cargo.add(stack.copyWithCount(amount));
            remaining -= amount;
        }
        return stack.getCount() - remaining;
    }

    private record Store(BlockPos pos, GoblinInventory inventory) {}

    private static List<BlockPos> sides(final ServerLevel level, final BlockPos heart) {
        final var statue = level.getBlockState(heart);
        final var side = statue.getValue(StatueBlock.FACING).getClockWise();
        final int width = statue.getValue(StatueBlock.PART) == StatueBlock.Part.SINGLE ? 1 : 2;
        return List.of(heart.relative(side, width), heart.relative(side.getOpposite(), width));
    }

    private static List<Store> stores(final ServerLevel level, final BlockPos heart, final Player owner) {
        final var positions = new ArrayList<>(sides(level, heart));
        final Direction front = level.getBlockState(heart).getValue(StatueBlock.FACING);
        positions.add(heart.relative(front));
        positions.add(heart.relative(front.getOpposite()));
        final var result = new ArrayList<Store>();
        for (final var pos : positions) {
            if (!MagicBlockProtection.accessible(level, pos, owner)) continue;
            final var state = level.getBlockState(pos);
            if (!state.is(Blocks.CHEST) && !state.is(Blocks.BARREL)) continue;
            GoblinInventory.at(level, pos, Direction.UP).ifPresent(inventory -> result.add(new Store(pos, inventory)));
        }
        return result;
    }

    static boolean hasSaplings(final HobgoblinEntity worker, final ServerLevel level, final BlockPos heart,
                               final Item sapling, final int amount) {
        int remaining = amount - count(worker, sapling);
        if (remaining <= 0) return true;
        final Player owner = worker.colony().owner().map(level::getPlayerByUUID).orElse(null);
        if (owner == null) return false;
        for (final var store : stores(level, heart, owner)) {
            final var inventory = store.inventory();
            for (int slot = 0; slot < inventory.slots(); slot++) {
                if (!inventory.peek(slot).is(sapling)) continue;
                final var available = inventory.extract(slot, remaining, true);
                if (available.is(sapling)) remaining -= available.getCount();
                if (remaining <= 0) return true;
            }
        }
        return false;
    }

    static boolean takeSapling(final HobgoblinEntity worker, final ServerLevel level, final BlockPos heart,
                               final Item sapling) {
        final var cargo = worker.colony().timber.cargo;
        for (final var stack : cargo) {
            if (!stack.is(sapling)) continue;
            stack.shrink(1);
            cargo.removeIf(ItemStack::isEmpty);
            return true;
        }
        final Player owner = worker.colony().owner().map(level::getPlayerByUUID).orElse(null);
        if (owner == null) return false;
        for (final var store : stores(level, heart, owner)) {
            final var inventory = store.inventory();
            for (int slot = 0; slot < inventory.slots(); slot++) {
                if (inventory.peek(slot).is(sapling) && inventory.extract(slot, 1, false).is(sapling)) return true;
            }
        }
        return false;
    }

    static String issue(final HobgoblinEntity worker, final ServerLevel level, final BlockPos heart) {
        final var status = delivery(worker, level, heart, false);
        return status.isEmpty() ? HobgoblinForestry.issue(worker, level, heart) : status;
    }

    static boolean deliver(final HobgoblinEntity worker, final ServerLevel level, final BlockPos heart) {
        return !delivery(worker, level, heart, true).isEmpty();
    }

    /** Empty status leaves the next action to the forester. Inspecting a statue never moves goods. */
    private static String delivery(final HobgoblinEntity worker, final ServerLevel level, final BlockPos heart,
                                   final boolean work) {
        final Player owner = worker.colony().owner().map(level::getPlayerByUUID).orElse(null);
        if (owner == null || !MagicBlockProtection.accessible(level, heart, owner)
            || !(level.getBlockState(heart).getBlock() instanceof StatueBlock)) return "path";
        final var cargo = worker.colony().timber.cargo;
        final var stores = stores(level, heart, owner);
        for (final var store : stores) {
            final var inventory = store.inventory();
            if (cargo.isEmpty() && inventory.hasRoom()) return "";
            if (cargo.stream().noneMatch(stack -> inventory.insert(stack, true) > 0)) continue;
            if (work && HobgoblinProcessing.reach(worker, level, store.pos())) {
                for (final var stack : cargo) stack.shrink(inventory.insert(stack, false));
                cargo.removeIf(ItemStack::isEmpty);
                worker.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
            }
            return "ok";
        }
        final var data = BoundStatueData.get(level);
        if (data.timberChests(heart) >= BoundStatueData.MAX_TIMBER_CHESTS || stores.size() >= 2) {
            return stores.isEmpty() ? "wood_store" : "full";
        }
        final int logs = cargo.stream().filter(stack -> stack.is(ItemTags.LOGS))
            .mapToInt(ItemStack::getCount).sum();
        final var chest = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING,
            level.getBlockState(heart).getValue(StatueBlock.FACING));
        for (final var pos : sides(level, heart)) {
            if (!MagicBlockProtection.accessible(level, pos, owner) || !level.isEmptyBlock(pos)
                || !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                || !level.isEmptyBlock(pos.above())
                || !level.isUnobstructed(chest, pos, CollisionContext.empty())) continue;
            if (logs < LOGS_PER_CHEST) return "";
            if (!work || !HobgoblinProcessing.reach(worker, level, pos)) return "ok";
            if (!MagicBlockProtection.mayReplace(level, pos, owner) || !level.isEmptyBlock(pos)
                || !level.setBlockAndUpdate(pos, chest)) continue;
            int cost = LOGS_PER_CHEST;
            for (final var stack : cargo) {
                if (!stack.is(ItemTags.LOGS)) continue;
                final int used = Math.min(cost, stack.getCount());
                stack.shrink(used);
                cost -= used;
                if (cost == 0) break;
            }
            cargo.removeIf(ItemStack::isEmpty);
            data.recordTimberChest(heart);
            worker.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
            return "ok";
        }
        return "wood_store";
    }
}
