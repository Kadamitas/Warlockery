package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.Warlockery;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

/** The start chunk survives moving the town bell. Finished lots stay finished even after demolition. */
final class VillageDistrictData extends SavedData {
    record District(long start, BlockPos center, Map<String, BlockPos> shops, boolean walled,
                    boolean grounded, List<BlockPos> perimeter,
                    int wallRevision, Optional<BlockPos> church) {
        // The original boolean survey flag predates repairs to corner seams and cave lips.
        static final int CURRENT_WALL_REVISION = 2;

        boolean needsRepair() {
            return walled && perimeter.isEmpty() && wallRevision < CURRENT_WALL_REVISION;
        }

        private static final Codec<District> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("start").forGetter(District::start),
            BlockPos.CODEC.fieldOf("center").forGetter(District::center),
            Codec.unboundedMap(Codec.STRING, BlockPos.CODEC).fieldOf("shops").forGetter(District::shops),
            Codec.BOOL.fieldOf("walled").forGetter(District::walled),
            Codec.BOOL.optionalFieldOf("grounded", false).forGetter(District::grounded),
            Codec.LONG.xmap(BlockPos::of, BlockPos::asLong).listOf()
                .optionalFieldOf("perimeter", List.of()).forGetter(District::perimeter),
            Codec.INT.optionalFieldOf("wall_revision", 0).forGetter(District::wallRevision),
            BlockPos.CODEC.optionalFieldOf("church").forGetter(District::church)
        ).apply(instance, District::new));
    }

    private static final SavedDataType<VillageDistrictData> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "village_districts"),
        VillageDistrictData::new, District.CODEC.listOf().xmap(VillageDistrictData::new,
            data -> List.copyOf(data.sites.values())), DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final Map<Long, District> sites = new HashMap<>();
    private final Map<Long, Long> retryAfter = new HashMap<>();

    private VillageDistrictData() {}

    private VillageDistrictData(List<District> districts) {
        for (District district : districts) sites.put(district.start(), district);
    }

    static VillageDistrictData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    @Nullable District find(long key) {
        return sites.get(key);
    }

    void save(District district) {
        if (!district.equals(sites.put(district.start(), district))) setDirty();
    }

    boolean ready(long key, long now) {
        return retryAfter.getOrDefault(key, 0L) <= now;
    }

    void defer(long key, long now, int delay) {
        retryAfter.values().removeIf(deadline -> deadline <= now);
        retryAfter.put(key, now + delay);
    }
}
