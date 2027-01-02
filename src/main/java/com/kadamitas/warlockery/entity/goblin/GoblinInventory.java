package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import org.jspecify.annotations.Nullable;

/** One automation face, resolved for this visit only. Never retain a handler across ticks. */
final class GoblinInventory {
    private static final int MAX_SLOTS = 256;
    private final IItemHandler handler;

    private GoblinInventory(final IItemHandler handler) {
        this.handler = handler;
    }

    static Optional<GoblinInventory> at(final ServerLevel level, final BlockPos pos, final Direction face) {
        if (!MagicBlockProtection.accessible(level, pos, null)) return Optional.empty();
        final var state = level.getBlockState(pos);
        // A single Forge handler can combine both halves. Do not load or open the other half implicitly.
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            final BlockPos other = ChestBlock.getConnectedBlockPos(pos, state);
            if (!MagicBlockProtection.accessible(level, other, null) || !available(level.getBlockEntity(other))) {
                return Optional.empty();
            }
        }
        return onFace(level.getBlockEntity(pos), face);
    }

    private static boolean available(final @Nullable BlockEntity block) {
        return block != null && !block.isRemoved()
            && !(block instanceof BaseContainerBlockEntity container && container.isLocked())
            && !(block instanceof RandomizableContainer loot && loot.getLootTable() != null);
    }

    static Optional<GoblinInventory> onFace(final @Nullable BlockEntity block, final Direction face) {
        if (!available(block)) return Optional.empty();
        // No unsided fallback. A machine can intentionally disable access from this face.
        return block.getCapability(ForgeCapabilities.ITEM_HANDLER, face).resolve()
            .filter(handler -> handler.getSlots() > 0).map(GoblinInventory::new);
    }

    int slots() {
        return Math.min(MAX_SLOTS, handler.getSlots());
    }

    ItemStack peek(final int slot) {
        return slot < 0 || slot >= slots() ? ItemStack.EMPTY : handler.getStackInSlot(slot).copy();
    }

    /** Return the accepted count. The caller still owns the entire offered stack until it debits that count. */
    /** A bulk slot can hold far more than a normal stack. Never commit a space probe. */
    boolean hasRoom() {
        for (int slot = 0; slot < slots(); slot++) {
            final ItemStack stack = handler.getStackInSlot(slot);
            if (stack.isEmpty() || handler.insertItem(slot, stack.copyWithCount(1), true).isEmpty()) return true;
        }
        return false;
    }

    int insert(final ItemStack offered, final boolean simulate) {
        if (offered.isEmpty()) return 0;
        ItemStack remaining = offered.copy();
        final int count = slots();
        for (int slot = 0; slot < count && !remaining.isEmpty(); slot++) {
            remaining = handler.insertItem(slot, remaining, simulate);
        }
        return offered.getCount() - remaining.getCount();
    }

    ItemStack extract(final int slot, final int amount, final boolean simulate) {
        if (amount <= 0 || slot < 0 || slot >= slots()) return ItemStack.EMPTY;
        final ItemStack stored = handler.getStackInSlot(slot);
        if (stored.isEmpty()) return ItemStack.EMPTY;
        return handler.extractItem(slot, Math.min(amount, stored.getMaxStackSize()), simulate).copy();
    }
}
