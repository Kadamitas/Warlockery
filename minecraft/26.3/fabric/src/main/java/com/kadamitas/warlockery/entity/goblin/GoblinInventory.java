package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.jspecify.annotations.Nullable;

/** One sided, short-lived view of an automation port. Never retain across ticks. */
final class GoblinInventory {
    private static final int MAX_SLOTS = 256;
    private final Storage<ItemVariant> storage;
    private @Nullable List<StorageView<ItemVariant>> views;

    private GoblinInventory(final Storage<ItemVariant> storage) {
        this.storage = storage;
    }

    static Optional<GoblinInventory> at(final ServerLevel level, final BlockPos pos, final Direction face) {
        if (!MagicBlockProtection.accessible(level, pos, null)) return Optional.empty();
        return onFace(level, pos, level.getBlockState(pos), level.getBlockEntity(pos), face);
    }

    static Optional<GoblinInventory> onFace(final ServerLevel level, final BlockPos pos, final BlockState state,
                                            final @Nullable BlockEntity entity, final Direction face) {
        if (face == null || (state.hasBlockEntity() && !available(entity))) return Optional.empty();
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            final var other = ChestBlock.getConnectedBlockPos(pos, state);
            if (!MagicBlockProtection.accessible(level, other, null) || !available(level.getBlockEntity(other))) {
                return Optional.empty();
            }
        }
        // A sided port may intentionally disallow automation, even if an unsided port is present.
        return Optional.ofNullable(ItemStorage.SIDED.find(level, pos, state, entity, face)).map(GoblinInventory::new);
    }

    private static boolean available(final @Nullable BlockEntity entity) {
        return entity != null && !entity.isRemoved()
            && !(entity instanceof BaseContainerBlockEntity box && box.isLocked())
            && !(entity instanceof RandomizableContainer loot && loot.getLootTable() != null);
    }

    // Some transfer providers expose a resource list instead of fixed slots.
    private List<StorageView<ItemVariant>> views() {
        if (views == null) {
            views = new ArrayList<>();
            for (final var view : storage) {
                views.add(view);
                if (views.size() == MAX_SLOTS) break;
            }
        }
        return views;
    }

    int slots() {
        return storage instanceof SlottedStorage<ItemVariant> slots
            ? Math.min(MAX_SLOTS, slots.getSlotCount()) : views().size();
    }

    private StorageView<ItemVariant> slot(final int index) {
        return storage instanceof SlottedStorage<ItemVariant> slots ? slots.getSlot(index) : views().get(index);
    }

    ItemStack peek(final int index) {
        if (index < 0 || index >= slots()) return ItemStack.EMPTY;
        final var view = slot(index);
        if (view.isResourceBlank() || view.getAmount() <= 0) return ItemStack.EMPTY;
        final ItemStack stack = view.getResource().toStack();
        stack.setCount((int) Math.min(stack.getMaxStackSize(), view.getAmount()));
        return stack;
    }

    /** A bulk slot can hold far more than a normal stack. Never commit a space probe. */
    boolean hasRoom() {
        // An empty resource list need not expose a fixed number of slots.
        if (!storage.supportsInsertion()) return false;
        if (slots() == 0) return !(storage instanceof SlottedStorage<?>);
        for (int i = 0; i < slots(); i++) {
            final var view = slot(i);
            if (view.isResourceBlank() || view.getAmount() < view.getCapacity()) return true;
        }
        return false;
    }

    int insert(final ItemStack offered, final boolean simulate) {
        if (offered.isEmpty()) return 0;
        final ItemVariant resource = ItemVariant.of(offered);
        try (Transaction transaction = Transaction.openOuter()) {
            long moved = 0;
            if (storage instanceof SlottedStorage<ItemVariant> slots && slots.getSlotCount() > MAX_SLOTS) {
                for (int i = 0; i < MAX_SLOTS && moved < offered.getCount(); i++) {
                    moved += slots.getSlot(i).insert(resource, offered.getCount() - moved, transaction);
                }
            } else {
                moved = storage.insert(resource, offered.getCount(), transaction);
            }
            if (!simulate && moved > 0) transaction.commit();
            return (int) moved;
        } finally {
            views = null;
        }
    }

    ItemStack extract(final int index, final int amount, final boolean simulate) {
        if (index < 0 || index >= slots() || amount <= 0) return ItemStack.EMPTY;
        final var view = slot(index);
        if (view.isResourceBlank() || view.getAmount() <= 0) return ItemStack.EMPTY;
        final ItemVariant resource = view.getResource();
        final int limit = Math.min(amount, resource.toStack().getMaxStackSize());
        try (Transaction transaction = Transaction.openOuter()) {
            final long moved = view.extract(resource, limit, transaction);
            if (moved <= 0) return ItemStack.EMPTY;
            if (!simulate) transaction.commit();
            return resource.toStack((int) moved);
        } finally {
            views = null;
        }
    }
}
