package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.Warlockery;
import com.mojang.serialization.Codec;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

final class LegacySiteKeys extends SavedData {
    private static final Codec<LegacySiteKeys> CODEC = Codec.LONG.listOf().xmap(
        LegacySiteKeys::new,
        LegacySiteKeys::entries
    );
    private static final SavedDataType<LegacySiteKeys> LANDMARKS = type("legacy_landmarks");
    private static final SavedDataType<LegacySiteKeys> VILLAGES = type("village_legacy_sites");

    private static SavedDataType<LegacySiteKeys> type(final String id) {
        return new SavedDataType<>(Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, id),
            LegacySiteKeys::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
    }

    private final Set<Long> keys;

    public LegacySiteKeys() {
        keys = new HashSet<>();
    }

    private LegacySiteKeys(final List<Long> regions) {
        keys = new HashSet<>(regions);
    }

    static LegacySiteKeys landmarks(final ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(LANDMARKS);
    }

    static LegacySiteKeys villages(final ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(VILLAGES);
    }

    public boolean contains(final long region) {
        return keys.contains(region);
    }

    public void mark(final long region) {
        if (keys.add(region)) {
            setDirty();
        }
    }

    private List<Long> entries() {
        return List.copyOf(keys);
    }
}
