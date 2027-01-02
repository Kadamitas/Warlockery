package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.block.entity.CircleHeartBlockEntity;
import com.kadamitas.warlockery.block.glyph.ConnectedGlyphBlock;
import com.kadamitas.warlockery.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.jspecify.annotations.Nullable;

/** One vertical move in a rising column. The caller traverses the column from top to bottom. */
final class MagicBlockLift {
    private static final int MOVE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    // Calling preRemoveSideEffects on a transferred container would eject a second copy of its contents.
    private static final int TRANSFER = Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_ALL_SIDEEFFECTS;

    private MagicBlockLift() {}

    private static boolean anchored(final BlockState state) {
        return state.is(ModBlocks.ALL.get("altar").get()) || state.getBlock() instanceof VoidBrambleBlock;
    }

    static boolean move(final ServerLevel level, final BlockPos from, final @Nullable Entity actor) {
        final BlockPos to = from.above();
        if (!MagicBlockProtection.accessible(level, from, actor) || !level.isInWorldBounds(to)
            || !level.isEmptyBlock(to)) return false;
        final BlockState state = level.getBlockState(from);
        if (state.isAir() || anchored(state) || anchored(level.getBlockState(from.below()))
            || state.getDestroySpeed(level, from) < 0) return false;

        final BlockEntity original = level.getBlockEntity(from);
        if (state.hasBlockEntity() != (original != null) || original != null && !supported(state, original)) return false;
        final boolean use = original != null || state.getBlock() instanceof ConnectedGlyphBlock;
        if (!(use ? MagicBlockProtection.mayUse(level, from, actor)
            : MagicBlockProtection.mayReplace(level, from, actor))
            || !MagicBlockProtection.mayReplace(level, to, actor)
            || !level.isEmptyBlock(to) || level.getBlockState(from) != state
            || level.getBlockEntity(from) != original) return false;

        if (original != null) return transfer(level, from, to, state, original);
        if (!level.setBlock(to, state, MOVE)) return false;
        if (level.setBlock(from, Blocks.AIR.defaultBlockState(), MOVE)) return true;
        if (level.getBlockState(to) == state) level.setBlock(to, Blocks.AIR.defaultBlockState(), MOVE);
        return false;
    }

    private static boolean supported(final BlockState state, final BlockEntity tile) {
        if (tile instanceof CircleHeartBlockEntity || tile instanceof SignBlockEntity
            || tile instanceof BannerBlockEntity || tile instanceof SkullBlockEntity) return true;
        // Do not split double chests or move machines with external inventories or positional links.
        if (state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST)) {
            return state.getValue(ChestBlock.TYPE) == ChestType.SINGLE;
        }
        return state.is(Blocks.BARREL) && !state.getValue(BarrelBlock.OPEN);
    }

    private static boolean open(final ServerLevel level, final BlockPos pos, final BlockEntity tile) {
        if (!(tile instanceof Container container)) return false;
        if (tile instanceof ChestBlockEntity && ChestBlockEntity.getOpenCount(level, pos) > 0) return true;
        return level.players().stream().anyMatch(player -> player.containerMenu.slots.stream()
            .anyMatch(slot -> slot.container == container
                || slot.container instanceof CompoundContainer pair && pair.contains(container)));
    }

    private static boolean transfer(final ServerLevel level, final BlockPos from, final BlockPos to,
        final BlockState state, final BlockEntity original) {
        if (original.isRemoved() || open(level, from, original)) return false;
        final var registries = level.registryAccess();
        final CompoundTag before = original.saveWithFullMetadata(registries);
        final CompoundTag after = before.copy();
        after.putInt("y", to.getY());
        final BlockEntity copy = BlockEntity.loadStatic(to, state, after.copy(), registries);
        if (copy == null || !after.equals(copy.saveWithFullMetadata(registries))) return false;

        // Leave the source intact until the destination has accepted the complete payload.
        if (!level.setBlock(to, state, TRANSFER)) return false;
        boolean complete = false;
        try {
            level.setBlockEntity(copy);
            if (level.getBlockEntity(to) != copy || !after.equals(copy.saveWithFullMetadata(registries))
                || level.getBlockState(from) != state || level.getBlockEntity(from) != original
                || !before.equals(original.saveWithFullMetadata(registries)) || open(level, from, original)) {
                return false;
            }
            complete = level.setBlock(from, Blocks.AIR.defaultBlockState(), TRANSFER);
            if (complete) {
                copy.setChanged();
                level.sendBlockUpdated(to, state, state, Block.UPDATE_CLIENTS);
            }
            return complete;
        } finally {
            if (!complete && level.getBlockState(to) == state) {
                level.setBlock(to, Blocks.AIR.defaultBlockState(), TRANSFER);
            }
        }
    }
}
