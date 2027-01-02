package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.Warlockery;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

public final class PriorIncarnationData extends SavedData {
    private static final Codec<PriorIncarnationData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        DeathRecord.CODEC.listOf().optionalFieldOf("deaths", List.of()).forGetter(data -> data.deaths)
    ).apply(instance, PriorIncarnationData::new));

    public static final SavedDataType<PriorIncarnationData> TYPE = new SavedDataType<>(
        Identifier.parse(Warlockery.MOD_ID + ":prior_incarnations"),
        PriorIncarnationData::new,
        CODEC,
        DataFixTypes.SAVED_DATA_COMMAND_STORAGE
    );

    private final List<DeathRecord> deaths;

    public PriorIncarnationData() {
        deaths = new ArrayList<>();
    }

    private PriorIncarnationData(final List<DeathRecord> deaths) {
        this.deaths = new ArrayList<>(deaths);
    }

    public static PriorIncarnationData get(final ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public void record(
        final UUID player,
        final Identifier dimension,
        final BlockPos position,
        final long deathTime
    ) {
        record(player, dimension, Vec3.atLowerCornerOf(position), deathTime);
    }

    void record(final UUID player, final Identifier dimension, final Vec3 point, final long deathTime) {
        deaths.removeIf(record -> record.player().equals(player.toString()));
        deaths.add(new DeathRecord(player.toString(), dimension.toString(), BlockPos.containing(point).asLong(),
            deathTime, List.of(), Optional.of(point)));
        setDirty();
    }

    public Optional<DeathRecord> find(final UUID player) {
        return deaths.stream().filter(record -> record.player().equals(player.toString())).findFirst();
    }

    void store(final DeathRecord record, final List<ItemStack> stacks) {
        deaths.removeIf(previous -> previous.player().equals(record.player()));
        deaths.add(new DeathRecord(record.player(), record.dimension(), record.position(), record.deathTime(), stacks, record.point()));
        setDirty();
    }

    public void clear(final UUID player) {
        if (deaths.removeIf(record -> record.player().equals(player.toString()))) {
            setDirty();
        }
    }

    public record DeathRecord(String player, String dimension, long position, long deathTime,
                              List<ItemStack> stacks, Optional<Vec3> point) {
        public DeathRecord {
            stacks = List.copyOf(stacks);
        }

        public DeathRecord(final String player, final String dimension, final long position, final long deathTime) {
            this(player, dimension, position, deathTime, List.of(), Optional.empty());
        }

        private static final Codec<DeathRecord> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("player").forGetter(DeathRecord::player),
            Codec.STRING.fieldOf("dimension").forGetter(DeathRecord::dimension),
            Codec.LONG.fieldOf("position").forGetter(DeathRecord::position),
            Codec.LONG.fieldOf("death_time").forGetter(DeathRecord::deathTime),
            ItemStack.CODEC.listOf().optionalFieldOf("expired_stacks", List.of()).forGetter(DeathRecord::stacks),
            Vec3.CODEC.optionalFieldOf("death_point").forGetter(DeathRecord::point)
        ).apply(instance, DeathRecord::new));
    }
}
