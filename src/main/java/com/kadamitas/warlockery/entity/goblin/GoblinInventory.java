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
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.Nullable;

/** A short-lived view of one automation face. Never retain a capability between worker ticks. */
final class GoblinInventory {
    private static final int MAX_SLOTS = 256;
    private final ResourceHandler<ItemResource> handler;

    GoblinInventory(final ResourceHandler<ItemResource> handler) {
        this.handler = handler;
    }

    static Optional<GoblinInventory> at(final ServerLevel level, final BlockPos pos, final Direction face) {
        if (!MagicBlockProtection.accessible(level, pos, null)) return Optional.empty();
        final var state = level.getBlockState(pos);
        final BlockEntity entity = level.getBlockEntity(pos);
        if (restricted(entity)) return Optional.empty();
        // NeoForge exposes both halves through either chest's automation capability.
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            final BlockPos other = ChestBlock.getConnectedBlockPos(pos, state);
            if (!MagicBlockProtection.accessible(level, other, null)
                || restricted(level.getBlockEntity(other))) return Optional.empty();
        }
        return Optional.ofNullable(level.getCapability(Capabilities.Item.BLOCK, pos, state, entity, face))
            .filter(handler -> handler.size() > 0).map(GoblinInventory::new);
    }

    private static boolean restricted(final @Nullable BlockEntity entity) {
        return entity != null && entity.isRemoved()
            || entity instanceof BaseContainerBlockEntity container && container.isLocked()
            || entity instanceof RandomizableContainer loot && loot.getLootTable() != null;
    }

    int slots() {
        return Math.min(handler.size(), MAX_SLOTS);
    }

    ItemStack peek(final int slot) {
        if (slot < 0 || slot >= slots()) return ItemStack.EMPTY;
        final ItemResource resource = handler.getResource(slot);
        if (resource.isEmpty()) return ItemStack.EMPTY;
        final int amount = (int) Math.min(handler.getAmountAsLong(slot), resource.getMaxStackSize());
        return amount > 0 ? resource.toStack(amount) : ItemStack.EMPTY;
    }

    /** Probe the automation face before a load exists. Closing without a commit rolls back the probe. */
    boolean hasRoom() {
        final int limit = slots();
        try (Transaction transaction = Transaction.openRoot()) {
            for (int slot = 0; slot < limit; slot++) {
                final ItemResource resource = handler.getResource(slot);
                if (resource.isEmpty() || handler.insert(slot, resource, 1, transaction) > 0) return true;
            }
            return false;
        }
    }

    int insert(final ItemStack offered, final boolean simulate) {
        if (offered.isEmpty()) return 0;
        final ItemResource resource = ItemResource.of(offered);
        final int count = offered.getCount();
        final int limit = slots();
        try (Transaction transaction = Transaction.openRoot()) {
            int inserted = 0;
            for (int slot = 0; slot < limit && inserted < count; slot++) {
                inserted += handler.insert(slot, resource, count - inserted, transaction);
            }
            if (!simulate && inserted > 0) transaction.commit();
            return inserted;
        }
    }

    ItemStack extract(final int slot, final int amount, final boolean simulate) {
        if (amount < 1 || slot < 0 || slot >= slots()) return ItemStack.EMPTY;
        final ItemResource resource = handler.getResource(slot);
        if (resource.isEmpty()) return ItemStack.EMPTY;
        try (Transaction transaction = Transaction.openRoot()) {
            final int count = handler.extract(slot, resource, Math.min(amount, resource.getMaxStackSize()), transaction);
            if (count == 0) return ItemStack.EMPTY;
            if (!simulate) transaction.commit();
            return resource.toStack(count);
        }
    }
}
