package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.Warlockery;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import com.kadamitas.warlockery.registry.ModSounds;
import net.minecraft.world.phys.Vec3;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;

public final class MagicMirrorMemory extends SavedData {
    private static final String ITEM_MEMORY = "WarlockeryMirrorMemory";
    private static final int SPEAKING_TICKS = 200;
    private static final int SPAWN_DELAY = 2 * 60 * 20;
    private static final String[] DIRECTIONS = {
        "north", "northeast", "east", "southeast", "south", "southwest", "west", "northwest"
    };
    private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
    private static final Codec<MagicMirrorMemory> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Entry.CODEC.listOf().optionalFieldOf("mirrors", List.of()).forGetter(data -> List.copyOf(data.entries.values()))
    ).apply(instance, MagicMirrorMemory::new));
    public static final SavedDataType<MagicMirrorMemory> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "magic_mirror_memory"),
        MagicMirrorMemory::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE
    );

    private final Map<Long, Entry> entries = new HashMap<>();
    private final Map<Long, Long> speakingUntil = new HashMap<>();
    private final Map<Long, Entry> removed = new HashMap<>();
    private long removalTick = Long.MIN_VALUE;

    public MagicMirrorMemory() {}

    private MagicMirrorMemory(final List<Entry> saved) {
        saved.forEach(entry -> entries.put(entry.position(), entry));
    }

    public static MagicMirrorMemory get(final ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    /** The glass sees a five-block strip beginning at its upper half, three blocks across. */
    void observe(final ServerLevel level, final BlockPos pos, final BlockState state) {
        if (level.players().isEmpty()) return;
        final Direction front = state.getValue(MirrorBlock.FACING);
        final boolean alongX = front.getAxis() == Direction.Axis.X;
        final BlockPos eye = state.getValue(MirrorBlock.PART) == MirrorBlock.Part.LOWER ? pos.above() : pos;
        final AABB strip = new AABB(eye).inflate(alongX ? 0 : 1, 0, alongX ? 1 : 0)
            .expandTowards(4 * front.getStepX(), 0, 4 * front.getStepZ());
        for (final Player player : level.getEntitiesOfClass(Player.class, strip,
                candidate -> candidate.isAlive() && !candidate.isSpectator())) {
            record(pos, player.getGameProfile().name());
        }
    }

    public List<String> record(final BlockPos pos, final String visitor) {
        final long key = pos.asLong();
        final Entry entry = entries.computeIfAbsent(key, Entry::empty);
        if (entry.visitors().contains(visitor)) return entry.visitors();
        final List<String> names = new ArrayList<>(entry.visitors());
        names.add(visitor);
        final Entry next = new Entry(key, List.copyOf(names), entry.favorite(), entry.fairest(), entry.lastSpawn());
        entries.put(key, next);
        setDirty();
        return next.visitors();
    }

    void answer(final ServerLevel level, final BlockPos pos, final ServerPlayer player) {
        final long key = pos.asLong();
        final long now = level.getGameTime();
        final String speaker = player.getGameProfile().name();
        final List<String> names = record(pos, speaker);
        if (now <= speakingUntil.getOrDefault(key, Long.MIN_VALUE)) return;
        speakingUntil.put(key, now + SPEAKING_TICKS);
        // A single-block mirror from an existing save may predate the periodic visitor scan.
        level.scheduleTick(pos, level.getBlockState(pos).getBlock(), 40);
        final Entry entry = entries.get(key);
        final UUID favorite = entry.favorite().orElse(player.getUUID());
        final boolean favored = favorite.equals(player.getUUID());
        final BlockPos eye = level.getBlockState(pos).getValue(MirrorBlock.PART) == MirrorBlock.Part.LOWER
            ? pos.above() : pos;
        MirrorSounds.play(level, Vec3.atCenterOf(eye), ModSounds.MIRROR_SPEECH.get(), SoundSource.NEUTRAL);
        level.sendParticles(ParticleTypes.ENCHANT, eye.getX() + 0.5, eye.getY() + 0.5, eye.getZ() + 0.5,
            16, 0.25, 0.25, 0.25, 0.0);

        long lastSpawn = entry.lastSpawn();
        LivingEntity rival = MirrorFairest.find(level, eye, entry.fairest());
        final var random = level.getRandom();
        if (rival == null && favored && now > lastSpawn + SPAWN_DELAY && random.nextDouble() < 0.01) {
            rival = MirrorFairest.spawn(level, eye, random);
            if (rival != null) lastSpawn = now;
        }
        if (rival != null) {
            say(player, "rival", rival.getName());
            bearing(player, eye, rival);
        } else if (!favored) {
            say(player, "another");
            final Player other = level.getPlayerByUUID(favorite);
            if (other != null) bearing(player, eye, other);
        } else {
            say(player, "favorite");
        }

        final List<String> others = names.stream().filter(name -> !speaker.equals(name)).sorted().toList();
        if (others.isEmpty()) say(player, "unseen");
        else say(player, "remembers", String.join(", ", others));
        final Entry next = new Entry(key, favored ? List.of() : names, Optional.of(favorite),
            Optional.ofNullable(rival).map(LivingEntity::getUUID), lastSpawn);
        if (!next.equals(entry)) {
            entries.put(key, next);
            setDirty();
        }
    }

    private static void bearing(final ServerPlayer player, final BlockPos pos, final LivingEntity other) {
        final double angle = Math.atan2(pos.getZ() + 0.5 - other.getZ(), pos.getX() + 0.5 - other.getX());
        final int index = (int) ((Math.toDegrees(angle) + 270.0) % 360.0) / 45;
        say(player, "bearing", Component.translatable("message.warlockery.spirit_locator.direction." + DIRECTIONS[index]),
            ARROWS[index]);
    }

    private static void say(final ServerPlayer player, final String key, final Object... args) {
        player.sendSystemMessage(Component.translatable("message.warlockery.mirror." + key, args)
            .withStyle(ChatFormatting.AQUA));
    }

    // Block loot can run either side of the removal callback. Retain only this tick's transfers.
    void remove(final ServerLevel level, final BlockPos pos) {
        speakingUntil.remove(pos.asLong());
        final Entry entry = entries.remove(pos.asLong());
        if (entry == null) return;
        if (removalTick != level.getGameTime()) {
            removed.clear();
            removalTick = level.getGameTime();
        }
        removed.put(pos.asLong(), entry);
        setDirty();
    }

    void saveItem(final ServerLevel level, final BlockPos pos, final ItemStack stack) {
        final long key = pos.asLong();
        final Entry entry = entries.getOrDefault(key, removalTick == level.getGameTime() ? removed.get(key) : null);
        if (entry != null) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack,
                tag -> tag.store(ITEM_MEMORY, Entry.CODEC, entry.at(0)));
        }
    }

    /** Visitors and chamber links are independent. Either makes a standing mirror irreplaceable. */
    public static boolean carriesState(final ItemStack stack) {
        if (!stack.has(DataComponents.CUSTOM_DATA)) return false;
        final var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return tag.contains(ITEM_MEMORY) || tag.contains(MirrorBlock.CHAMBER);
    }

    void restoreItem(final BlockPos pos, final ItemStack stack) {
        removed.remove(pos.asLong());
        stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
            .read(ITEM_MEMORY, Entry.CODEC).ifPresent(entry -> {
                entries.put(pos.asLong(), entry.at(pos.asLong()));
                setDirty();
            });
    }

    private record Entry(long position, List<String> visitors, Optional<UUID> favorite,
                         Optional<UUID> fairest, long lastSpawn) {
        private static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("position").forGetter(Entry::position),
            Codec.STRING.listOf().fieldOf("visitors").forGetter(Entry::visitors),
            UUIDUtil.CODEC.optionalFieldOf("favorite").forGetter(Entry::favorite),
            UUIDUtil.CODEC.optionalFieldOf("fairest").forGetter(Entry::fairest),
            Codec.LONG.optionalFieldOf("last_spawn", 0L).forGetter(Entry::lastSpawn)
        ).apply(instance, Entry::new));

        static Entry empty(final long key) {
            return new Entry(key, List.of(), Optional.empty(), Optional.empty(), 0);
        }

        Entry at(final long key) {
            return new Entry(key, visitors, favorite, fairest, lastSpawn);
        }
    }
}
