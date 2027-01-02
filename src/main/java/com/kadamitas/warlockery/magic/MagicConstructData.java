package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.Warlockery;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class MagicConstructData extends SavedData {
    private static final Codec<MagicConstructData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Construct.CODEC.listOf().optionalFieldOf("constructs", List.of()).forGetter(data -> data.constructs),
        EarthWave.Column.CODEC.listOf().optionalFieldOf("columns", List.of()).forGetter(data -> data.columns)
    ).apply(instance, MagicConstructData::new));
    public static final SavedDataType<MagicConstructData> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "magic_constructs"),
        MagicConstructData::new,
        CODEC,
        DataFixTypes.SAVED_DATA_COMMAND_STORAGE
    );

    private final List<Construct> constructs;
    private final List<EarthWave> waves = new ArrayList<>();
    private final List<EarthWave.Column> columns = new ArrayList<>();

    public MagicConstructData() {
        constructs = new ArrayList<>();
    }

    private MagicConstructData(final List<Construct> constructs, final List<EarthWave.Column> displaced) {
        columns.addAll(displaced);
        this.constructs = new ArrayList<>(constructs);
    }

    public static MagicConstructData get(final ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    static List<BlockPos> wall(final BlockPos origin, final Direction facing) {
        final Direction side = (facing.getAxis().isHorizontal() ? facing : Direction.NORTH).getClockWise();
        final List<BlockPos> cells = new ArrayList<>(9);
        for (int width = -1; width <= 1; width++) {
            final BlockPos column = origin.relative(side, width);
            for (int height = 0; height < 3; height++) cells.add(column.above(height));
        }
        return cells;
    }

    void startWave(final net.minecraft.server.level.ServerPlayer caster, final int seconds) {
        waves.add(new EarthWave(caster, seconds));
    }

    void scheduleThaw(final List<Cell> cells, final long expiration) {
        constructs.add(new Construct(cells, expiration, true));
        setDirty();
    }

    /** Restore only the matching temporary block. Keep unloaded cells until their chunk returns. */
    public void tick(final ServerLevel level) {
        if (EarthWave.Column.settle(level, columns)) setDirty();
        if (!waves.isEmpty()) {
            final int previous = columns.size();
            waves.removeIf(wave -> wave.advance(level, columns));
            if (columns.size() != previous) setDirty();
        }
        if (constructs.isEmpty()) return;
        final var cursor = constructs.listIterator();
        while (cursor.hasNext()) {
            final Construct construct = cursor.next();
            if (level.getGameTime() < construct.expiration()) continue;
            final List<Cell> pending = new ArrayList<>();
            for (final Cell cell : construct.cells()) {
                final BlockPos pos = BlockPos.of(cell.position());
                if (!level.isLoaded(pos)) {
                    pending.add(cell);
                } else if (level.getBlockState(pos).is(construct.frost() ? Blocks.FROSTED_ICE : Blocks.BARRIER)) {
                    level.setBlockAndUpdate(pos, cell.previous());
                }
            }
            if (pending.size() == construct.cells().size()) continue;
            if (pending.isEmpty()) cursor.remove();
            else cursor.set(new Construct(pending, construct.expiration(), construct.frost()));
            setDirty();
        }
    }

    public int activeConstructs() {
        return constructs.size();
    }

    public record Cell(long position, BlockState previous) {
        private static final Codec<Cell> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("position").forGetter(Cell::position),
            BlockState.CODEC.fieldOf("previous").forGetter(Cell::previous)
        ).apply(instance, Cell::new));
    }

    public record Construct(List<Cell> cells, long expiration, boolean frost) {
        private static final Codec<Construct> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Cell.CODEC.listOf().fieldOf("cells").forGetter(Construct::cells),
            Codec.LONG.fieldOf("expiration").forGetter(Construct::expiration),
            Codec.BOOL.optionalFieldOf("frost", false).forGetter(Construct::frost)
        ).apply(instance, Construct::new));

        public Construct {
            cells = List.copyOf(cells);
        }
    }
}
