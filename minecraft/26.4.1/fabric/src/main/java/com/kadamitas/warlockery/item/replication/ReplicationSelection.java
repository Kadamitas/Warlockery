package com.kadamitas.warlockery.item.replication;

import com.kadamitas.warlockery.item.UtilityDecision;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

public record ReplicationSelection(Identifier dimension, BlockPos first, Optional<BlockPos> second) {
    private static final String DIMENSION = "WarlockeryReplicationDimension";
    private static final String FIRST = "WarlockeryReplicationFirst";
    private static final String SECOND = "WarlockeryReplicationSecond";
    // Match the default vanilla clone budget. Never trust dimensions supplied in item data.
    public static final int MAX_VOLUME = 32_768;

    public ReplicationSelection {
        second = second == null ? Optional.empty() : second;
    }

    public static Optional<ReplicationSelection> read(final ItemStack stack) {
        return read(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag());
    }

    static Optional<ReplicationSelection> read(final CompoundTag data) {
        final var dimension = Identifier.tryParse(data.getStringOr(DIMENSION, ""));
        if (dimension == null || dimension.getPath().isEmpty()) return Optional.empty();
        return data.getLong(FIRST).map(first -> new ReplicationSelection(
            dimension, BlockPos.of(first), data.getLong(SECOND).map(BlockPos::of)));
    }

    /** Only the enclosed cells are saved. Old two-point tags already describe inclusive bounds. */
    public Optional<ReplicationSelection> interior(final BlockPos other) {
        final BlockPos min = new BlockPos(Math.min(first.getX(), other.getX()) + 1,
            Math.min(first.getY(), other.getY()) + 1, Math.min(first.getZ(), other.getZ()) + 1);
        final BlockPos max = new BlockPos(Math.max(first.getX(), other.getX()) - 1,
            Math.max(first.getY(), other.getY()) - 1, Math.max(first.getZ(), other.getZ()) - 1);
        return min.getX() > max.getX() || min.getY() > max.getY() || min.getZ() > max.getZ()
            ? Optional.empty() : Optional.of(new ReplicationSelection(dimension, min, Optional.of(max)));
    }

    public int volume() {
        if (second.isEmpty()) return 0;
        final BlockPos other = second.orElseThrow();
        final long width = Math.abs((long) first.getX() - other.getX()) + 1;
        final long height = Math.abs((long) first.getY() - other.getY()) + 1;
        final long depth = Math.abs((long) first.getZ() - other.getZ()) + 1;
        return checkedVolume(width, height, depth);
    }

    static int checkedVolume(final long width, final long height, final long depth) {
        if (width < 1 || height < 1 || depth < 1
            || width > MAX_VOLUME || height > MAX_VOLUME || depth > MAX_VOLUME) return MAX_VOLUME + 1;
        return (int) Math.min(width * height * depth, MAX_VOLUME + 1L);
    }

    public UtilityDecision diagnose(final Identifier currentDimension) {
        if (!dimension.equals(currentDimension)) {
            return UtilityDecision.failure("wrong_dimension");
        }
        if (second.isEmpty()) {
            return UtilityDecision.failure("missing_second_corner");
        }
        return volume() <= MAX_VOLUME
            ? UtilityDecision.success("ready")
            : UtilityDecision.failure("selection_too_large");
    }

    public void write(final ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> {
            data.putString(DIMENSION, dimension.toString());
            data.putLong(FIRST, first.asLong());
            second.ifPresentOrElse(position -> data.putLong(SECOND, position.asLong()), () -> data.remove(SECOND));
        });
    }

    public static void clear(final ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> {
            data.remove(DIMENSION);
            data.remove(FIRST);
            data.remove(SECOND);
        });
    }
}
