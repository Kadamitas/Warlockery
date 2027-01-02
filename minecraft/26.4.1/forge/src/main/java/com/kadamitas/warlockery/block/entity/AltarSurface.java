package com.kadamitas.warlockery.block.entity;

import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** The server and renderer use the same positions. Items and their upgrades stay with their original block. */
public final class AltarSurface {
    private AltarSurface() {}

    public record Offering(AltarBlockEntity owner, int slot, ItemStack stack, BlockPos tile,
                           double x, double z, float width, float yaw, boolean flat) {
        private double distanceTo(final Vec3 hit) {
            return (hit.x - x) * (hit.x - x) + (hit.z - z) * (hit.z - z);
        }
    }

    private record Source(AltarBlockEntity owner, int slot, boolean knife, boolean pentacle, boolean tall) {
        static Source of(final AltarBlockEntity owner, final int slot, final ItemStack stack) {
            final boolean tall = stack.is(WarlockeryTags.Items.ALTAR_CANDELABRA_UPGRADES)
                || stack.is(WarlockeryTags.Items.ALTAR_TORCH_UPGRADES)
                || stack.is(WarlockeryTags.Items.ALTAR_SKULL_UPGRADES)
                || stack.is(WarlockeryTags.Items.ALTAR_WITHER_SKULL_UPGRADES)
                || stack.is(WarlockeryTags.Items.ALTAR_PLAYER_HEAD_UPGRADES);
            return new Source(owner, slot, stack.is(WarlockeryTags.Items.ALTAR_RANGE_FOCI),
                stack.is(WarlockeryTags.Items.ALTAR_PENTACLE_UPGRADES), tall);
        }
    }

    public static Set<BlockPos> connected(final AltarBlockEntity altar) {
        final var level = altar.getLevel();
        if (level == null || altar.isRemoved()) return Set.of();
        final Set<BlockPos> blocks = new LinkedHashSet<>();
        final ArrayDeque<BlockPos> frontier = new ArrayDeque<>();
        frontier.add(altar.getBlockPos());
        while (!frontier.isEmpty() && blocks.size() < 64) {
            final BlockPos pos = frontier.removeFirst();
            if (blocks.contains(pos) || !level.hasChunkAt(pos) || !level.getBlockState(pos).is(ModBlocks.ALTAR.get())) continue;
            blocks.add(pos);
            frontier.add(pos.north());
            frontier.add(pos.south());
            frontier.add(pos.east());
            frontier.add(pos.west());
        }
        return blocks;
    }

    public static ItemStack take(final AltarBlockEntity clicked, final Vec3 hit) {
        return offerings(clicked).stream()
            .filter(entry -> entry.tile().equals(clicked.getBlockPos()))
            .min(Comparator.comparingDouble((Offering entry) -> entry.distanceTo(hit))
                .thenComparingInt(entry -> -entry.slot()))
            .map(entry -> entry.owner().removeAttachment(entry.slot()))
            .orElse(ItemStack.EMPTY);
    }

    public static boolean complete(final Set<BlockPos> blocks) {
        if (blocks.size() != 6) return false;
        final int width = extent(blocks, true);
        final int depth = extent(blocks, false);
        return width == 3 && depth == 2 || width == 2 && depth == 3;
    }

    private static int extent(final Set<BlockPos> blocks, final boolean x) {
        final var stats = blocks.stream().mapToInt(x ? BlockPos::getX : BlockPos::getZ).summaryStatistics();
        return stats.getMax() - stats.getMin() + 1;
    }

    public static List<Offering> offerings(final AltarBlockEntity altar) {
        return offerings(altar, connected(altar));
    }

    public static List<Offering> offerings(final AltarBlockEntity altar, final Set<BlockPos> blocks) {
        final var level = altar.getLevel();
        if (level == null) return List.of();
        final boolean full = complete(blocks);
        final boolean rotated = full && extent(blocks, true) == 2;
        final List<BlockPos> positions = full ? blocks.stream().sorted().toList() : List.of(altar.getBlockPos());
        final int middle = (rotated ? positions.getFirst().getZ() : positions.getFirst().getX()) + 1;
        final List<Tile> tiles = new ArrayList<>();
        final List<Source> sources = new ArrayList<>();
        for (final BlockPos pos : positions) {
            if (!(level.getBlockEntity(pos) instanceof AltarBlockEntity owner)) continue;
            final boolean seal = full && (rotated ? pos.getZ() : pos.getX()) == middle;
            tiles.add(new Tile(pos, seal, !level.isEmptyBlock(pos.above()), new ArrayList<>()));
            for (int slot = 0; slot < AltarBlockEntity.ATTACHMENT_CAPACITY; slot++) {
                final ItemStack stack = owner.attachment(slot);
                if (!stack.isEmpty()) sources.add(Source.of(owner, slot, stack));
            }
        }
        if (sources.isEmpty()) return List.of();
        // Reserve the long edges for flat offerings, then fill the corners before sharing a tile.
        sources.sort(Comparator.comparing(Source::knife).reversed());
        for (final Source source : sources) {
            Tile best = null;
            for (final Tile tile : tiles) {
                if (tile.sources.size() >= AltarBlockEntity.ATTACHMENT_CAPACITY) continue;
                if (best == null || tile.cost(source, rotated) < best.cost(source, rotated)) best = tile;
            }
            if (best != null) best.sources.add(source);
        }
        final List<Offering> result = new ArrayList<>(sources.size());
        for (final Tile tile : tiles) tile.place(result, rotated, full, positions.getFirst());
        return result;
    }

    private record Tile(BlockPos pos, boolean seal, boolean covered, List<Source> sources) {
        int cost(final Source source, final boolean rotated) {
            final BlockPos origin = source.owner.getBlockPos();
            // Put tall pieces across the table from the clicked edge, with the knife and cup near the player.
            final boolean opposite = rotated ? origin.getX() != pos.getX() : origin.getZ() != pos.getZ();
            final boolean flat = source.knife || source.pentacle;
            final boolean backRow = source.tall || source.pentacle;
            return (covered ? 100 : 0) + 20 * sources.size() + (flat == seal ? 0 : 8)
                + (opposite == backRow ? 0 : 4) + pos.distManhattan(origin);
        }

        void place(final List<Offering> result, final boolean rotated, final boolean full, final BlockPos corner) {
            final int count = sources.size();
            if (count == 0) return;
            final boolean far = rotated ? pos.getX() == corner.getX() : pos.getZ() == corner.getZ();
            final int columns = Math.min(2, count);
            for (int i = 0; i < count; i++) {
                final Source source = sources.get(i);
                final ItemStack stack = source.owner.attachment(source.slot);
                final int row = i / columns;
                final int inRow = Math.min(columns, count - row * columns);
                final double across = (i % columns - (inRow - 1) * 0.5) * 0.47;
                final double out = seal ? (far ? -1 : 1) * (count <= 2 ? 0.205 : row == 0 ? 0.135 : 0.37)
                    : count <= 2 ? 0 : row == 0 ? -0.235 : 0.235;
                final double x = pos.getX() + 0.5 + (rotated ? out : across);
                final double z = pos.getZ() + 0.5 + (rotated ? -across : out);
                final boolean alongEdge = source.knife && seal;
                final float width = seal && count > 2 ? 0.21F : count > 1 ? 0.4F
                    : alongEdge ? 0.70F : seal ? 0.43F : source.knife ? 0.81F : 0.54F;
                final BlockPos origin = source.owner.getBlockPos();
                final boolean reverse = full && (rotated ? origin.getX() == corner.getX() : origin.getZ() == corner.getZ());
                result.add(new Offering(source.owner, source.slot, stack.copy(), pos, x, z, width,
                    (rotated ? 90 : 0) + (reverse ? 180 : 0) - (alongEdge ? 42 : 0),
                    source.knife || source.pentacle));
            }
        }
    }
}
