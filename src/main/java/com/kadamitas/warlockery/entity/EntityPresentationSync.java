package com.kadamitas.warlockery.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;

/** Small, client-safe encoding helpers for primitive entity presentation fields. */
public final class EntityPresentationSync {
    // getEnumConstants clones its array. Keep a private copy per presentation enum.
    private static final ClassValue<Enum<?>[]> CONSTANTS = new ClassValue<>() {
        @Override
        protected Enum<?>[] computeValue(final Class<?> type) {
            return (Enum<?>[]) type.getEnumConstants();
        }
    };

    private EntityPresentationSync() {
    }

    public static byte encode(final Enum<?> value) {
        return (byte) value.ordinal();
    }

    public static <E extends Enum<E>> E decode(final int stored, final E fallback) {
        final Class<E> type = fallback.getDeclaringClass();
        final Enum<?>[] values = CONSTANTS.get(type);
        return stored >= 0 && stored < values.length ? type.cast(values[stored]) : fallback;
    }

    public static void setPhase(
        final SynchedEntityData data, final EntityDataAccessor<Byte> key, final Enum<?> phase
    ) {
        final byte encoded = encode(phase);
        if (data.get(key) != encoded) data.set(key, encoded);
    }

    public static boolean flag(final byte flags, final int mask) {
        return (flags & mask) != 0;
    }
}
