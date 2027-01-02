package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** A room belongs to the physical mirror. A visitor remembers the room they entered through. */
final class MirrorRooms extends SavedData {
    record Link(GlobalPos source, BlockPos door, boolean defeated, boolean detached) {
        static final Codec<Link> CODEC = RecordCodecBuilder.create(i -> i.group(
            GlobalPos.CODEC.fieldOf("source").forGetter(Link::source),
            BlockPos.CODEC.fieldOf("door").forGetter(Link::door),
            Codec.BOOL.fieldOf("defeated").forGetter(Link::defeated),
            Codec.BOOL.optionalFieldOf("detached", false).forGetter(Link::detached)
        ).apply(i, Link::new));
    }

    private static final Codec<MirrorRooms> CODEC = RecordCodecBuilder.create(i -> i.group(
        Link.CODEC.listOf().fieldOf("links").forGetter(r -> List.copyOf(r.links.values())),
        BlockPos.CODEC.listOf().fieldOf("cells").forGetter(r -> List.copyOf(r.cells)),
        Codec.unboundedMap(Codec.STRING, BlockPos.CODEC).fieldOf("visitors").forGetter(r -> r.visitors)
    ).apply(i, MirrorRooms::new));
    private static final SavedDataType<MirrorRooms> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "mirror_rooms"), MirrorRooms::new,
        CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE
    );

    private final Map<BlockPos, Link> links = new HashMap<>();
    private final Map<GlobalPos, BlockPos> doors = new HashMap<>();
    private final Set<BlockPos> cells = new HashSet<>();
    private final Map<String, BlockPos> visitors = new HashMap<>();
    private final Map<GlobalPos, BlockPos> removed = new HashMap<>();
    private long removalTick = Long.MIN_VALUE;

    private MirrorRooms() {}

    private MirrorRooms(final List<Link> links, final List<BlockPos> cells, final Map<String, BlockPos> visitors) {
        for (final Link link : links) {
            this.links.put(link.door(), link);
            if (!link.detached()) doors.put(link.source(), link.door());
        }
        this.cells.addAll(cells);
        this.visitors.putAll(visitors);
    }

    static MirrorRooms get(final ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    static BlockPos doorOf(final BlockPos pos) {
        return new BlockPos((pos.getX() & ~15) + 4, (pos.getY() & ~15) + 7, (pos.getZ() & ~15) + 8);
    }

    Link from(final GlobalPos source) {
        return links.get(doors.get(source));
    }

    Link at(final BlockPos door) {
        return links.get(door);
    }

    BlockPos entry(final String player) {
        return visitors.get(player);
    }

    void remember(final String player, final BlockPos door) {
        visitors.put(player, door);
        setDirty();
    }

    void leave(final String player) {
        if (visitors.remove(player) != null) setDirty();
    }

    // Vanilla can compute loot before or after the two halves have been removed.
    BlockPos forDrop(final ServerLevel level, final BlockPos base) {
        final GlobalPos key = GlobalPos.of(level.dimension(), base);
        if (doors.containsKey(key)) return doors.get(key);
        return removalTick == level.getGameTime() ? removed.get(key) : null;
    }

    void placed(final ServerLevel level, final BlockPos pos) {
        removed.remove(GlobalPos.of(level.dimension(), pos));
    }

    void reattach(final ServerLevel level, final BlockPos pos, final BlockPos door) {
        final Link link = links.get(door);
        final GlobalPos source = GlobalPos.of(level.dimension(), pos.immutable());
        if (link == null || !link.detached() || doors.containsKey(source)) return;
        links.put(door, new Link(source, door, link.defeated(), false));
        doors.put(source, door);
        removed.remove(link.source());
        setDirty();
    }

    void detach(final GlobalPos source, final long tick) {
        final BlockPos door = doors.remove(source);
        if (door != null) {
            if (tick != removalTick) {
                removed.clear();
                removalTick = tick;
            }
            removed.put(source, door);
            // A player can still be inside. Never give a replacement mirror their old room.
            links.put(door, new Link(source, door, links.get(door).defeated(), true));
            setDirty();
        }
    }

    void defeat(final BlockPos door) {
        final Link link = links.get(door);
        if (link != null && !link.defeated()) {
            links.put(door, new Link(link.source(), door, true, link.detached()));
            setDirty();
        }
    }

    Link allocate(final ServerLevel level, final GlobalPos source) {
        // Fifteen storeys per column. Side passages reserve their own cells too.
        int index = links.size();
        BlockPos door;
        do {
            final int column = index / 15;
            door = new BlockPos((column % 256) * 16 + 4, (index % 15) * 16 + 7, (column / 256) * 16 + 8);
            index++;
        } while (cells.contains(door));
        prepare(level, door, true);
        final Link link = new Link(source, door, false, false);
        links.put(door, link);
        doors.put(source, door);
        final var exit = ModBlocks.ALL.get("mirrorblock2").get().defaultBlockState()
            .setValue(MirrorBlock.SEALED, true).setValue(MirrorBlock.FACING, Direction.EAST);
        level.setBlockAndUpdate(door, exit.setValue(MirrorBlock.PART, MirrorBlock.Part.LOWER));
        level.setBlockAndUpdate(door.above(), exit.setValue(MirrorBlock.PART, MirrorBlock.Part.UPPER));
        setDirty();
        return link;
    }

    // Create only touched cells. The inner room occupies x,z = 4..12 and y = 6..14.
    void prepare(final ServerLevel level, final BlockPos door) {
        prepare(level, door, false);
    }

    private void prepare(final ServerLevel level, final BlockPos door, final boolean entrance) {
        if (!cells.add(door)) return;
        final BlockPos origin = door.offset(-4, -7, -8);
        final var wall = ModBlocks.ALL.get("mirrorwall").get().defaultBlockState().setValue(MirrorBlock.SEALED, true);
        for (final BlockPos pos : BlockPos.betweenClosed(origin, origin.offset(15, 15, 15))) {
            final int x = pos.getX() & 15;
            final int y = pos.getY() & 15;
            final int z = pos.getZ() & 15;
            if (x >= 4 && x <= 12 && y >= 6 && y <= 14 && z >= 4 && z <= 12) continue;
            if (level.isEmptyBlock(pos)) {
                level.setBlock(pos, wall, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        MirrorGallery.build(level, door, entrance);
        setDirty();
    }
}
