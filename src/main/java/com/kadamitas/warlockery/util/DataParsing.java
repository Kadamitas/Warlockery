package com.kadamitas.warlockery.util;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;

public final class DataParsing {
    private DataParsing() {
    }

    /** Validate the whole saved list and reuse immutable lists already within the cap. */
    public static <T> List<T> boundedCopy(final Collection<T> values, final int limit) {
        final List<T> copy = List.copyOf(values);
        return copy.size() <= limit ? copy : List.copyOf(copy.subList(0, limit));
    }

    public static Optional<UUID> uuid(final String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(value));
        } catch (IllegalArgumentException ignored) {
            return Optional.empty();
        }
    }

    public static Optional<Identifier> identifier(final String value) {
        return value == null || value.isBlank()
            ? Optional.empty()
            : Optional.ofNullable(Identifier.tryParse(value));
    }

    public static Optional<UUID> uuid(final CompoundTag tag, final String key) {
        return uuid(tag.getStringOr(key, ""));
    }

    public static Optional<String> nonBlank(final CompoundTag tag, final String key) {
        final String value = tag.getStringOr(key, "");
        return value.isBlank() ? Optional.empty() : Optional.of(value);
    }

    public static Optional<Long> storedLong(final CompoundTag tag, final String key) {
        final long value = tag.getLongOr(key, Long.MIN_VALUE);
        return value == Long.MIN_VALUE ? Optional.empty() : Optional.of(value);
    }

    /** For saves that use Long.MIN_VALUE as the missing position. */
    public static Optional<BlockPos> storedPosition(final CompoundTag tag, final String key) {
        final long value = tag.getLongOr(key, Long.MIN_VALUE);
        return value == Long.MIN_VALUE ? Optional.empty() : Optional.of(BlockPos.of(value));
    }

    /** For saves where the key alone indicates presence and every packed position is valid. */
    public static Optional<BlockPos> positionIfPresent(final CompoundTag tag, final String key) {
        return tag.contains(key) ? Optional.of(BlockPos.of(tag.getLongOr(key, 0L))) : Optional.empty();
    }

    public static <T extends Enum<T>> Optional<T> enumName(final T[] values, final String name) {
        for (final T candidate : values) {
            if (candidate.name().equalsIgnoreCase(name)) return Optional.of(candidate);
        }
        return Optional.empty();
    }

    public static <T extends Enum<T>> T enumName(final T[] values, final String name, final T fallback) {
        return enumName(values, name).orElse(fallback);
    }
}
