package com.kadamitas.warlockery.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;

/** Furnishes a newly claimed cell once. The middle five blocks and all four approaches stay clear. */
final class MirrorGallery {
    enum Hall { THRESHOLD, ARCHIVE, GEODE, BELFRY }

    private final ServerLevel level;
    private final BlockPos center;

    private MirrorGallery(final ServerLevel level, final BlockPos door) {
        this.level = level;
        this.center = door.east(4);
    }

    static Hall hall(final ServerLevel level, final BlockPos door) {
        // A walk along either axis visits all three halls, irrespective of the starting column.
        final int step = (door.getX() >> 4) - (door.getZ() >> 4) + (door.getY() >> 4);
        return switch (Math.floorMod(step + level.getSeed(), 3)) {
            case 0 -> Hall.ARCHIVE;
            case 1 -> Hall.GEODE;
            default -> Hall.BELFRY;
        };
    }

    static void build(final ServerLevel level, final BlockPos door, final boolean entrance) {
        final MirrorGallery gallery = new MirrorGallery(level, door);
        final Hall hall = entrance ? Hall.THRESHOLD : hall(level, door);
        gallery.vault(hall);
        if (!entrance) gallery.furnish(hall);
    }

    private void vault(final Hall hall) {
        final Block accent = switch (hall) {
            case THRESHOLD -> Blocks.CALCITE;
            case ARCHIVE -> Blocks.STRIPPED_DARK_OAK_WOOD;
            case GEODE -> Blocks.AMETHYST_BLOCK;
            case BELFRY -> Blocks.CUT_COPPER.waxed().weathered();
        };
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                final int radius = Math.max(Math.abs(x), Math.abs(z));
                final int diamond = Math.abs(x) + Math.abs(z);
                final boolean star = diamond == 3 || radius == 4 && diamond == 4 || radius == 0;
                place(x, -1, z, star ? accent : radius == 4 ? Blocks.POLISHED_BLACKSTONE_BRICKS
                    : radius == 2 && diamond == 4 ? Blocks.CHISELED_POLISHED_BLACKSTONE : Blocks.POLISHED_BLACKSTONE);
                if (radius == 4 || diamond == 3) place(x, 7, z, accent);
                if (radius == 3 && diamond == 6) place(x, 7, z, Blocks.SEA_LANTERN);
            }
        }
        for (int x : new int[]{-4, 4}) {
            for (int z : new int[]{-4, 4}) {
                place(x, 0, z, Blocks.CHISELED_POLISHED_BLACKSTONE);
                for (int y = 1; y < 6; y++) place(x, y, z, Blocks.POLISHED_BASALT);
                place(x, 6, z, Blocks.CHISELED_POLISHED_BLACKSTONE);
                final int dx = Integer.signum(x);
                final int dz = Integer.signum(z);
                for (int i = 1; i <= 3; i++) {
                    arch(x - i * dx, 3 + i, z, dx > 0 ? Direction.EAST : Direction.WEST);
                    arch(x, 3 + i, z - i * dz, dz > 0 ? Direction.SOUTH : Direction.NORTH);
                }
                final int chain = hall == Hall.BELFRY ? 3 : 2;
                for (int i = 1; i <= chain; i++) place(3 * dx, 7 - i, 3 * dz, Blocks.IRON_CHAIN);
                final Block lamp = hall == Hall.ARCHIVE || hall == Hall.BELFRY ? Blocks.LANTERN : Blocks.SOUL_LANTERN;
                place(3 * dx, 6 - chain, 3 * dz, lamp.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
            }
        }
        place(0, 7, 0, Blocks.SEA_LANTERN);
        place(0, 6, 0, Blocks.AMETHYST_BLOCK);
        place(0, 5, 0, Blocks.AMETHYST_CLUSTER.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.DOWN));
    }

    private void arch(final int x, final int y, final int z, final Direction towardPillar) {
        place(x, y, z, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS.defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_FACING, towardPillar)
            .setValue(BlockStateProperties.HALF, Half.TOP));
        for (int above = y + 1; above <= 6; above++) place(x, above, z, Blocks.POLISHED_BLACKSTONE_BRICKS);
    }

    private void furnish(final Hall hall) {
        for (final int sign : new int[]{-1, 1}) {
            switch (hall) {
                case ARCHIVE -> {
                    for (int x : new int[]{-3, -2, 2, 3}) {
                        for (int y = 0; y < (Math.abs(x) == 3 ? 3 : 2); y++) place(x, y, sign * 4, Blocks.BOOKSHELF);
                    }
                    place(sign * 3, 0, -sign * 2, Blocks.LECTERN.defaultBlockState()
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, sign > 0 ? Direction.WEST : Direction.EAST));
                }
                case GEODE -> {
                    for (int x : new int[]{-3, -2, 2, 3}) {
                        final int height = Math.abs(x) == 3 ? 2 : 1;
                        for (int y = 0; y < height; y++) place(x, y, sign * 4, Blocks.AMETHYST_BLOCK);
                        place(x, height, sign * 4, Blocks.AMETHYST_CLUSTER);
                    }
                    place(sign * 3, 0, sign * 3, Blocks.MOSS_BLOCK);
                    place(sign * 3, 1, sign * 3, Blocks.AZALEA);
                }
                case BELFRY -> {
                    place(sign * 4, 0, -sign * 2, Blocks.CHISELED_TUFF);
                    place(sign * 4, 1, -sign * 2, Blocks.BELL);
                    place(sign * 3, 0, -sign * 4, Blocks.CUT_COPPER.waxed().weathered());
                    place(sign * 3, 1, -sign * 4, Blocks.LANTERN);
                    place(sign * 2, 0, -sign * 4, Blocks.CHISELED_TUFF);
                }
                default -> { }
            }
        }
        // Supplies are modest, and only appear on first generation beyond the paid passage.
        if (place(-4, 0, -2, Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST))
            && level.getBlockEntity(center.offset(-4, 0, -2)) instanceof Container barrel) {
            barrel.setItem(11, new ItemStack(Items.QUARTZ, 3));
            barrel.setItem(15, switch (hall) {
                case ARCHIVE -> new ItemStack(Items.BOOK, 2);
                case GEODE -> new ItemStack(Items.AMETHYST_SHARD, 3);
                default -> new ItemStack(Items.COPPER_INGOT, 2);
            });
            barrel.setChanged();
        }
    }

    private boolean place(final int x, final int y, final int z, final Block block) {
        return place(x, y, z, block.defaultBlockState());
    }

    private boolean place(final int x, final int y, final int z, final BlockState state) {
        final BlockPos pos = center.offset(x, y, z);
        return level.isEmptyBlock(pos) && level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }
}
