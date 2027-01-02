package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.magic.BranchWorship;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class BoundStatueData extends SavedData {
    private static final Codec<BoundStatueData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Entry.CODEC.listOf().optionalFieldOf("bindings", List.of()).forGetter(data -> List.copyOf(data.bindings.values()))
    ).apply(instance, BoundStatueData::new));
    public static final SavedDataType<BoundStatueData> TYPE = new SavedDataType<>(
        Identifier.parse(Warlockery.MOD_ID + ":bound_statues"),
        BoundStatueData::new,
        CODEC,
        DataFixTypes.SAVED_DATA_COMMAND_STORAGE
    );

    private static final int DISABLED = -1;
    public static final int MAX_QUARRY_MANA = 300;
    private final Map<Long, Entry> bindings;

    public BoundStatueData() {
        bindings = new HashMap<>();
    }

    private BoundStatueData(final List<Entry> entries) {
        bindings = new HashMap<>();
        entries.forEach(entry -> bindings.put(entry.position(), entry));
    }

    public static BoundStatueData get(final ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    public void bind(final BlockPos pos, final SympatheticBinding binding) {
        bindings.put(pos.asLong(), Entry.from(pos, binding));
        setDirty();
    }

    public Optional<SympatheticBinding> binding(final BlockPos pos) {
        return Optional.ofNullable(bindings.get(pos.asLong())).flatMap(Entry::binding);
    }

    public void remove(final BlockPos pos) {
        if (bindings.remove(pos.asLong()) != null) {
            setDirty();
        }
    }

    public boolean isQuarryEnabled(final BlockPos heart) {
        final Entry entry = bindings.get(heart.asLong());
        return entry != null && entry.quarryMana() != DISABLED;
    }

    public int quarryMana(final BlockPos heart) {
        final Entry entry = bindings.get(heart.asLong());
        return entry == null ? 0 : Math.max(0, entry.quarryMana());
    }

    public void enableQuarry(final BlockPos heart) {
        final Entry entry = bindings.get(heart.asLong());
        if (entry != null && entry.quarryMana() == DISABLED && entry.playerBinding().isPresent()) {
            storeMana(entry, 0);
        }
    }

    public void disableQuarry(final BlockPos heart) {
        final Entry entry = bindings.get(heart.asLong());
        if (entry != null && entry.quarryMana() != DISABLED) storeMana(entry, DISABLED);
    }

    /** A zero-cost probe checks for at least one point without spending it. */
    public boolean spendQuarryMana(final BlockPos heart, final int cost) {
        final Entry entry = bindings.get(heart.asLong());
        if (entry == null || cost < 0 || entry.quarryMana() < Math.max(1, cost)) return false;
        if (cost > 0) storeMana(entry, entry.quarryMana() - cost);
        return true;
    }

    /** A bound statue powers its colony even before the first Crown ring is built. */
    public boolean routeQuarryPrayer(final BlockPos heart, final UUID owner, final int worshippers) {
        final Entry entry = bindings.get(heart.asLong());
        if (entry == null || entry.quarryMana() == DISABLED || worshippers < 1
            || !entry.targetId().equals(owner.toString())) return false;
        final int gain = 6 * Math.min(5, worshippers);
        if (entry.quarryMana() < MAX_QUARRY_MANA) {
            storeMana(entry, Math.min(MAX_QUARRY_MANA, entry.quarryMana() + gain));
        }
        return true;
    }

    public static final int MAX_TIMBER_CHESTS = 2;

    public int timberChests(final BlockPos heart) {
        final Entry entry = bindings.get(heart.asLong());
        return entry == null ? 0 : entry.timberChests();
    }

    /** Shared across the entire crew, including after releasing or replacing a worker. */
    public void recordTimberChest(final BlockPos heart) {
        final Entry entry = bindings.get(heart.asLong());
        if (entry == null || entry.timberChests() >= MAX_TIMBER_CHESTS) return;
        bindings.put(entry.position(), new Entry(entry.position(), entry.targetId(), entry.targetName(),
            entry.targetType(), entry.quarryMana(), entry.timberChests() + 1));
        setDirty();
    }

    private void storeMana(final Entry entry, final int amount) {
        bindings.put(entry.position(), new Entry(entry.position(), entry.targetId(), entry.targetName(),
            entry.targetType(), amount, entry.timberChests()));
        setDirty();
    }

    public void tick(final ServerLevel level) {
        if (level.getGameTime() % 100L != 0L) {
            return;
        }
        final boolean removed = bindings.entrySet().removeIf(entry -> {
            final BlockPos pos = BlockPos.of(entry.getKey());
            if (!level.isLoaded(pos)) {
                return false;
            }
            if (!(level.getBlockState(pos).getBlock() instanceof StatueBlock statue)
                || statue.profile().effect() != StatueProfile.Effect.PATRON_BLESSING) {
                return true;
            }
            entry.getValue().playerBinding()
                .ifPresent(binding -> BranchWorship.pulse(level, pos, binding.targetId()));
            return false;
        });
        if (removed) {
            setDirty();
        }
    }

    private record Entry(long position, String targetId, String targetName, String targetType, int quarryMana, int timberChests) {
        private static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("position").forGetter(Entry::position),
            Codec.STRING.fieldOf("target_id").forGetter(Entry::targetId),
            Codec.STRING.fieldOf("target_name").forGetter(Entry::targetName),
            Codec.STRING.optionalFieldOf("target_type", "").forGetter(Entry::targetType),
            Codec.intRange(DISABLED, MAX_QUARRY_MANA).optionalFieldOf("quarry_mana", DISABLED)
                .forGetter(Entry::quarryMana),
            Codec.intRange(0, MAX_TIMBER_CHESTS).optionalFieldOf("timber_chests", 0).forGetter(Entry::timberChests)
        ).apply(instance, Entry::new));

        private static Entry from(final BlockPos pos, final SympatheticBinding binding) {
            return new Entry(pos.asLong(), binding.targetId().toString(), binding.targetName(), binding.targetType(), DISABLED, 0);
        }

        private Optional<SympatheticBinding> playerBinding() {
            return targetType.isEmpty() || targetType.equals("minecraft:player") ? binding() : Optional.empty();
        }

        private Optional<SympatheticBinding> binding() {
            try {
                return Optional.of(new SympatheticBinding(UUID.fromString(targetId), targetName, targetType));
            } catch (IllegalArgumentException exception) {
                return Optional.empty();
            }
        }
    }
}
