package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.StatueBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;

/** The four fences mark a square at the Crown's base Y. Even widths use the southeast centre block. */
final class GoblinQuarryPlan {
    static final int MIN_WIDTH = 7;
    static final int MAX_WIDTH = 96;

    private GoblinQuarryPlan() {}

    /** A clear row between the statue and a seven-block pit leaves room to stand and worship. */
    static BlockPos starter(final ServerLevel level, final BlockPos heart) {
        return heart.relative(level.getBlockState(heart).getValue(StatueBlock.FACING), 5);
    }

    static boolean available(final ServerLevel level, final BlockPos center, final int width) {
        final BlockPos nw = center.offset(-width / 2, 0, -width / 2);
        final BlockPos se = nw.offset(width - 1, 0, width - 1);
        return level.getWorldBorder().isWithinBounds(nw) && level.getWorldBorder().isWithinBounds(se)
            && level.hasChunksAt(nw, se);
    }

    static boolean valid(final ServerLevel level, final BlockPos heart, final BlockPos center, final int width) {
        if (!level.isLoaded(heart) || !(level.getBlockState(heart).getBlock() instanceof StatueBlock)) return false;
        return center.getY() == heart.getY()
            ? width == MIN_WIDTH && starter(level, heart).equals(center) && available(level, center, width)
            : marked(level, center, width) && HollowCrown.find(level, heart)
                .filter(crown -> crown.center().equals(center) && crown.maxWidth() >= width).isPresent();
    }

    static int markedWidth(final ServerLevel level, final HollowCrown crown) {
        for (int width = MIN_WIDTH; width <= crown.maxWidth(); width++) {
            if (marked(level, crown.center(), width)) return width;
        }
        return 0;
    }

    static boolean marked(final ServerLevel level, final BlockPos center, final int width) {
        if (width < MIN_WIDTH || width > MAX_WIDTH) return false;
        final BlockPos nw = center.offset(-width / 2, 0, -width / 2);
        final BlockPos se = nw.offset(width - 1, 0, width - 1);
        return fence(level, nw) && fence(level, se) && fence(level, nw.east(width - 1))
            && fence(level, nw.south(width - 1)) && level.hasChunksAt(nw, se);
    }

    private static boolean fence(final ServerLevel level, final BlockPos pos) {
        return level.isLoaded(pos) && level.getWorldBorder().isWithinBounds(pos)
            && level.getBlockState(pos).is(BlockTags.FENCES);
    }

    static boolean contains(final BlockPos center, final int width, final BlockPos pos) {
        final int x = pos.getX() - center.getX() + width / 2;
        final int z = pos.getZ() - center.getZ() + width / 2;
        return pos.getY() < center.getY() && x >= 0 && x < width && z >= 0 && z < width;
    }

    /** One unbroken spiral down the wall. Returning to a corner happens many layers below it. */
    static BlockPos step(final BlockPos center, final int width, final int y) {
        final int edge = width - 1;
        final int index = Math.floorMod(center.getY() - y, 4 * edge);
        final int t = index % edge;
        final BlockPos nw = center.offset(-width / 2, y - center.getY(), -width / 2);
        return switch (index / edge) {
            case 0 -> nw.east(t);
            case 1 -> nw.east(edge).south(t);
            case 2 -> nw.east(edge - t).south(edge);
            default -> nw.south(edge - t);
        };
    }

    /**
     * Work back toward the stair to keep a route across a cave roof.
     * On the final row, approach the step from each end and leave it intact.
     */
    static BlockPos cell(final BlockPos center, final int width, final int y, final int index) {
        final BlockPos stair = step(center, width, y);
        final BlockPos nw = center.offset(-width / 2, y - center.getY(), -width / 2);
        final int edge = width - 1;
        final int sx = stair.getX() - nw.getX();
        final int sz = stair.getZ() - nw.getZ();
        final boolean across = sz == 0 || sz == edge;
        final int row = index / width;
        int col = index % width;
        if (row == edge) {
            final int split = across ? sx : sz;
            if (col >= split) col = edge - (col - split);
        } else if ((row & 1) != 0) col = edge - col;
        return across ? nw.offset(col, 0, sz == 0 ? edge - row : row)
            : nw.offset(sx == 0 ? edge - row : row, 0, col);
    }
}
