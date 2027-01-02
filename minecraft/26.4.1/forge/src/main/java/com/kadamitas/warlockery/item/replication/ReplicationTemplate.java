package com.kadamitas.warlockery.item.replication;

import com.kadamitas.warlockery.block.AltarChaliceBlock;
import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.block.RunedDoorBlock;
import com.kadamitas.warlockery.block.SpiritPortalBlock;
import com.kadamitas.warlockery.block.VoidBrambleBlock;
import com.kadamitas.warlockery.block.WickerBundleBlock;
import com.kadamitas.warlockery.block.WarlockLadderBlock;
import com.kadamitas.warlockery.block.trap.CritterSnareBlock;
import com.kadamitas.warlockery.block.trap.PlantMineBlock;
import com.kadamitas.warlockery.block.trap.PlantMinePayload;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.mojang.serialization.Codec;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/** The stack carries the palette by registry name and properties. A skipped cell is distinct from air. */
record ReplicationTemplate(int width, int height, int depth, List<BlockState> palette, int[] cells) {
    static final String KEY = "WarlockeryReplicationTemplate";
    static final String TURN = "WarlockeryReplicationRotation";
    private static final int LIMIT = ReplicationSelection.MAX_VOLUME;
    private static final int LEGACY_LIMIT = 512;
    private static final int MAX_STATES = 1_024;
    private static final int MAX_TEMPLATE_BYTES = 192 * 1_024;
    // Older staffs could store 512 different property-rich states without a byte budget.
    private static final int MAX_LEGACY_BYTES = 1_024 * 1_024;
    private static final Codec<List<BlockState>> PALETTE = BlockState.CODEC.listOf(1, MAX_STATES);
    private static final int UPDATE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    static Optional<ReplicationTemplate> capture(final ServerLevel level, final ServerPlayer player,
                                                  final ReplicationSelection selection) {
        final int volume = selection.volume();
        if (volume < 1 || volume > LIMIT) return Optional.empty();
        final BlockPos a = selection.first();
        final BlockPos b = selection.second().orElseThrow();
        final int width = Math.abs(a.getX() - b.getX()) + 1;
        final int height = Math.abs(a.getY() - b.getY()) + 1;
        final int depth = Math.abs(a.getZ() - b.getZ()) + 1;
        final var palette = new LinkedHashMap<BlockState, Integer>();
        final int[] cells = new int[volume];
        int index = 0;
        // betweenClosed traverses X first, then Y, then Z, including reversed legacy corners.
        for (final BlockPos pos : BlockPos.betweenClosed(a, b)) {
            if (!MagicBlockProtection.accessible(level, pos, player)) return Optional.empty();
            final BlockState state = level.getBlockState(pos);
            final boolean copy = safeContents(state) && MagicBlockProtection.mutable(level, pos, state)
                && MagicBlockProtection.mayUse(level, pos, player);
            cells[index++] = copy ? palette.computeIfAbsent(state, _ -> palette.size()) : -1;
        }
        if (palette.isEmpty()) return Optional.empty();
        return Optional.of(new ReplicationTemplate(width, height, depth, List.copyOf(palette.keySet()), cells));
    }

    /** Some devices keep a consumable, captured animal, or owner's binding outside a block entity. */
    private static boolean safeContents(final BlockState state) {
        return switch (state.getBlock()) {
            case VoidBrambleBlock _, SpiritPortalBlock _, RunedDoorBlock _ -> false;
            case CritterSnareBlock _ -> !state.getValue(CritterSnareBlock.PAYLOAD).occupied();
            case PlantMineBlock _ -> state.getValue(PlantMineBlock.PAYLOAD) == PlantMinePayload.UNARMED;
            case WarlockLadderBlock _ -> !state.getValue(WarlockLadderBlock.BOUND);
            case WickerBundleBlock _ -> !state.getValue(WickerBundleBlock.BLOODIED);
            case AltarChaliceBlock _ -> !state.getValue(AltarChaliceBlock.FILLED);
            default -> !state.is(ModBlocks.ALL.get("leechchest").get());
        };
    }

    /** Compact large builds before syncing the held stack. Never replace a valid selection on failure. */
    boolean save(final ItemStack stack) {
        final int volume = ReplicationSelection.checkedVolume(width, height, depth);
        if (volume > LIMIT || cells.length != volume || palette.isEmpty()
            || palette.size() > Math.min(volume, MAX_STATES)) return false;
        for (final int cell : cells) if (cell < -1 || cell >= palette.size()) return false;
        final var data = new CompoundTag();
        data.putInt("Width", width);
        data.putInt("Height", height);
        data.putInt("Depth", depth);
        data.store("Palette", PALETTE, palette);
        if (cells.length <= LEGACY_LIMIT) {
            data.putIntArray("Cells", cells);
        } else {
            // Zero represents a protected cell. Air has a real palette index and clears the destination.
            final var packed = new SimpleBitStorage(bits(palette.size()), cells.length);
            for (int i = 0; i < cells.length; i++) packed.set(i, cells[i] + 1);
            data.putLongArray("PackedCells", packed.getRaw());
        }
        if (data.sizeInBytes() > MAX_TEMPLATE_BYTES) return false;
        ReplicationSelection.clear(stack);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.put(KEY, data);
            tag.remove(TURN);
        });
        return true;
    }

    private static int bits(final int states) {
        return Integer.SIZE - Integer.numberOfLeadingZeros(states);
    }

    static Optional<ReplicationTemplate> read(final CompoundTag data) {
        final int width = data.getIntOr("Width", 0);
        final int height = data.getIntOr("Height", 0);
        final int depth = data.getIntOr("Depth", 0);
        final int volume = ReplicationSelection.checkedVolume(width, height, depth);
        if (volume > LIMIT) return Optional.empty();
        final int states = data.getListOrEmpty("Palette").size();
        if (states < 1 || states > Math.min(volume, MAX_STATES)) return Optional.empty();
        final int[] cells;
        if (data.contains("PackedCells")) {
            if (data.contains("Cells") || data.sizeInBytes() > MAX_TEMPLATE_BYTES) return Optional.empty();
            final long[] words = data.getLongArray("PackedCells").orElse(null);
            final int perWord = Long.SIZE / bits(states);
            if (words == null || words.length != Math.ceilDiv(volume, perWord)) return Optional.empty();
            final var packed = new SimpleBitStorage(bits(states), volume, words);
            cells = new int[volume];
            for (int i = 0; i < volume; i++) cells[i] = packed.get(i) - 1;
        } else {
            // Original templates used an int array with -1 for protected cells.
            if (volume > LEGACY_LIMIT || data.sizeInBytes() > MAX_LEGACY_BYTES) return Optional.empty();
            cells = data.getIntArray("Cells").orElse(null);
            if (cells == null || cells.length != volume) return Optional.empty();
        }
        for (final int cell : cells) if (cell < -1 || cell >= states) return Optional.empty();
        return data.read("Palette", PALETTE).filter(palette -> palette.size() == states)
            .map(palette -> new ReplicationTemplate(width, height, depth, palette, cells));
    }

    int place(final ServerLevel level, final ServerPlayer player, final BlockPos origin, final int turn) {
        final Rotation rotation = switch (turn) {
            case 1 -> Rotation.COUNTERCLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.CLOCKWISE_90;
            default -> Rotation.NONE;
        };
        int changed = 0;
        for (int index = 0; index < cells.length; index++) {
            final int cell = cells[index];
            if (cell < 0) continue;
            final int x = index % width;
            final int y = index / width % height;
            final int z = index / (width * height);
            final BlockPos target = switch (rotation) {
                case COUNTERCLOCKWISE_90 -> origin.offset(z, y, width - 1 - x);
                case CLOCKWISE_180 -> origin.offset(width - 1 - x, y, depth - 1 - z);
                case CLOCKWISE_90 -> origin.offset(depth - 1 - z, y, x);
                case NONE -> origin.offset(x, y, z);
            };
            if (!MagicBlockProtection.accessible(level, target, player)) continue;
            final BlockState state = palette.get(cell).rotate(rotation);
            final BlockState previous = level.getBlockState(target);
            if (previous == state || !safeContents(previous) || !safeContents(state)
                || !MagicBlockProtection.mutable(level, target, state)) continue;
            if (MagicBlockProtection.mayReplace(level, target, player) && level.setBlock(target, state, UPDATE)) {
                changed++;
            }
        }
        return changed;
    }
}
