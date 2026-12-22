package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.registry.ModBlocks;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** Legacy trunk and crown dimensions shared by brews and the seven woodland rites. */
public final class BrewTreeGrowth {
    private final @Nullable Entity owner;
    private final ServerLevel level;
    private final BlockPos base;
    private final BlockState trunk;
    private final BlockState foliage;
    private final boolean magical;

    private BrewTreeGrowth(final BrewImpact context, final BlockPos base, final Block log, final Block leaves,
        final boolean magical) {
        this(context.level(), context.owner(), base, log, leaves, magical);
    }

    private BrewTreeGrowth(final ServerLevel level, final @Nullable Entity owner, final BlockPos base,
        final Block log, final Block leaves, final boolean magical) {
        this.owner = owner;
        this.level = level;
        this.base = base;
        this.trunk = log.defaultBlockState();
        this.foliage = leaves.defaultBlockState();
        this.magical = magical;
    }

    private static boolean magical(final ServerLevel level, final @Nullable Entity owner, final BlockPos base,
        final String species) {
        final var tree = new BrewTreeGrowth(level, owner, base, ModBlocks.ALL.get(species + "_log").get(),
            ModBlocks.ALL.get(species + "_leaves").get(), true);
        return switch (species) {
            case "rowan" -> tree.straight(5, 1);
            case "alder" -> tree.branching(7, 0.5, 0.5, 0.5);
            case "hawthorn" -> tree.branching(9, 1.2, 1.0, 0.381);
            default -> throw new IllegalArgumentException("Unsupported tree " + species);
        };
    }

    /** Apply one dose with the sapling's own growth chance and branch selection. */
    public static boolean fertilizeRitualSapling(final ServerLevel level, final BlockPos pos,
        final @Nullable Entity owner) {
        final BlockState state = level.getBlockState(pos);
        if (fertilizeMagicalSapling(level, pos, owner)) return true;
        if (!state.is(Blocks.OAK_SAPLING) && !state.is(Blocks.BIRCH_SAPLING)
            && !state.is(Blocks.SPRUCE_SAPLING) && !state.is(Blocks.JUNGLE_SAPLING)) return false;
        final RandomSource random = level.getRandom();
        if (random.nextFloat() >= 0.45D || !MagicBlockProtection.mayReplace(level, pos, owner)) return true;
        if (state.getValue(SaplingBlock.STAGE) == 0) {
            level.setBlock(pos, state.setValue(SaplingBlock.STAGE, 1), Block.UPDATE_CLIENTS);
            return true;
        }
        if (!state.canSurvive(level, pos)) return true;

        // This draw predates species selection. Only oak keeps the resulting large-tree choice.
        final boolean branching = random.nextInt(10) == 0;
        final boolean grew;
        if (state.is(Blocks.OAK_SAPLING)) {
            final var oak = new BrewTreeGrowth(level, owner, pos, Blocks.OAK_LOG, Blocks.OAK_LEAVES, false);
            grew = branching ? oak.branching(12, 1.0, 1.0, 0.381) : oak.straight(4, 0);
        } else if (state.is(Blocks.BIRCH_SAPLING)) {
            grew = new BrewTreeGrowth(level, owner, pos, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES, false)
                .straight(5, 0);
        } else {
            final boolean jungle = state.is(Blocks.JUNGLE_SAPLING);
            final BlockPos base = square(level, pos, state.getBlock());
            final boolean giant = base != null;
            if (giant) {
                for (BlockPos root : BlockPos.betweenClosed(base, base.south().east())) {
                    if (!root.equals(pos) && !MagicBlockProtection.mayReplace(level, root, owner)) return true;
                }
            }
            final var tree = new BrewTreeGrowth(level, owner, giant ? base : pos,
                jungle ? Blocks.JUNGLE_LOG : Blocks.SPRUCE_LOG, jungle ? Blocks.JUNGLE_LEAVES : Blocks.SPRUCE_LEAVES, false);
            grew = giant ? tree.giant(random, jungle)
                : jungle ? tree.straight(4 + random.nextInt(7), 0) : tree.spruce(random);
            if (!grew && giant) {
                for (BlockPos root : BlockPos.betweenClosed(base, base.south().east())) {
                    resetSapling(level, root, state.getBlock());
                }
                return true;
            }
        }
        if (!grew) resetSapling(level, pos, state.getBlock());
        return true;
    }

    private static @Nullable BlockPos square(final ServerLevel level, final BlockPos pos, final Block sapling) {
        for (int x = 0; x >= -1; x--) {
            for (int z = 0; z >= -1; z--) {
                final BlockPos base = pos.offset(x, 0, z);
                if (BlockPos.betweenClosedStream(base, base.south().east())
                    .allMatch(p -> level.isLoaded(p) && level.getBlockState(p).is(sapling))) return base;
            }
        }
        return null;
    }

    private static void resetSapling(final ServerLevel level, final BlockPos pos, final Block sapling) {
        if (level.getBlockState(pos).is(sapling)) {
            level.setBlock(pos, sapling.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** True means this is a magical sapling and the dose was handled, including a failed growth roll. */
    public static boolean fertilizeMagicalSapling(final ServerLevel level, final BlockPos pos,
        final @Nullable Entity owner) {
        final BlockState state = level.getBlockState(pos);
        for (String species : List.of("rowan", "alder", "hawthorn")) {
            if (!state.is(ModBlocks.ALL.get(species + "_sapling").get())) continue;
            if (level.getRandom().nextFloat() < 0.75F && MagicBlockProtection.mayReplace(level, pos, owner)) {
                if (state.getValue(SaplingBlock.STAGE) == 0) {
                    level.setBlock(pos, state.setValue(SaplingBlock.STAGE, 1), Block.UPDATE_CLIENTS);
                } else if (state.canSurvive(level, pos)) {
                    if (!magical(level, owner, pos, species)) resetSapling(level, pos, state.getBlock());
                }
            }
            return true;
        }
        return false;
    }

    static boolean grow(final BrewImpact context, final BlockPos base, final BrewBehavior action) {
        final RandomSource random = context.level().getRandom();
        final BlockState soil = context.level().getBlockState(base.below());
        if ((!soil.is(BlockTags.DIRT) && !soil.is(BlockTags.GRASS_BLOCKS) && !soil.is(Blocks.FARMLAND))
            || !MagicBlockProtection.mayReplace(context.level(), base, context.owner())) {
            return false;
        }
        return switch (action) {
            case GROW_ROWAN -> magical(context.level(), context.owner(), base, "rowan");
            case GROW_ALDER -> magical(context.level(), context.owner(), base, "alder");
            case GROW_HAWTHORN -> magical(context.level(), context.owner(), base, "hawthorn");
            case GROW_OAK -> {
                final var oak = new BrewTreeGrowth(context, base, Blocks.OAK_LOG, Blocks.OAK_LEAVES, false);
                yield context.strength() > 1 ? oak.branching(12, 1.0, 1.0, 0.381) : oak.straight(4, 0);
            }
            case GROW_BIRCH -> new BrewTreeGrowth(context, base, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES, false)
                .straight(5, 0);
            case GROW_JUNGLE -> {
                final var jungle = new BrewTreeGrowth(context, base, Blocks.JUNGLE_LOG, Blocks.JUNGLE_LEAVES, false);
                yield context.strength() > 2 ? jungle.giant(random, true) : jungle.straight(4 + random.nextInt(7), 0);
            }
            case GROW_ACACIA -> new BrewTreeGrowth(context, base, Blocks.ACACIA_LOG, Blocks.ACACIA_LEAVES, false)
                .acacia(random);
            case GROW_DARK_OAK -> new BrewTreeGrowth(context, base, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_LEAVES, false)
                .darkOak(random);
            case GROW_SPRUCE -> {
                final var spruce = new BrewTreeGrowth(context, base, Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES, false);
                yield context.strength() > 1 ? spruce.giant(random, false) : spruce.spruce(random);
            }
            default -> throw new IllegalArgumentException("Unsupported tree " + action);
        };
    }

    private void place(final BlockPos pos, final BlockState state) {
        // The root is checked before generating a canopy. Only request events for actual writes.
        if (pos.equals(base) || MagicBlockProtection.mayReplace(level, pos, owner)) {
            level.setBlockAndUpdate(pos, state);
        }
    }

    private boolean space(final BlockPos pos) {
        if (!BrewGrowthActions.canEdit(level, pos, owner)) {
            return false;
        }
        final BlockState state = level.getBlockState(pos);
        return state.isAir() || state.is(BlockTags.LEAVES)
            || pos.equals(base) && state.getBlock() instanceof SaplingBlock
            || !magical && (state.getBlock() instanceof SaplingBlock || state.is(Blocks.VINE));
    }

    private boolean room(final int height, final int lowerWidth, final int bare, final int radius) {
        for (int y = 0; y <= height + 1; y++) {
            final int width = y >= bare ? radius : y == 0 ? 0 : lowerWidth;
            for (int x = -width; x <= width; x++) {
                for (int z = -width; z <= width; z++) {
                    final BlockPos pos = base.offset(x, y, z);
                    if (!space(pos)) {
                        return false;
                    }
                }
            }
        }
        final BlockPos soil = base.below();
        if (!MagicBlockProtection.mayReplace(level, soil, owner)) {
            return false;
        }
        level.setBlockAndUpdate(soil, Blocks.DIRT.defaultBlockState());
        return true;
    }

    private boolean straight(final int minimum, final int spread) {
        final RandomSource random = level.getRandom();
        final int height = minimum + random.nextInt(3);
        if (!room(height, 1, height - 1, 2)) {
            return false;
        }
        for (int layer = -3; layer <= 0; layer++) {
            final int width = spread + 1 - layer / 2;
            for (int x = -width; x <= width; x++) {
                for (int z = -width; z <= width; z++) {
                    if (Math.abs(x) == width && Math.abs(z) == width && (random.nextInt(2) == 0 || layer == 0)) {
                        continue;
                    }
                    leaf(base.offset(x, height + layer, z));
                }
            }
        }
        verticalTrunk(height);
        return true;
    }

    private static Direction bendDirection(final RandomSource random) {
        return switch (random.nextInt(4)) {
            case 0 -> Direction.SOUTH;
            case 1 -> Direction.WEST;
            case 2 -> Direction.NORTH;
            default -> Direction.EAST;
        };
    }

    private boolean acacia(final RandomSource random) {
        final int height = 5 + random.nextInt(3) + random.nextInt(3);
        if (!room(height, 1, height - 1, 2)) {
            return false;
        }
        final Direction bend = bendDirection(random);
        final int fork = height - 1 - random.nextInt(4);
        int steps = 3 - random.nextInt(3);
        BlockPos top = base;
        for (int y = 0; y < height; y++) {
            top = top.atY(base.getY() + y);
            if (y >= fork && steps > 0) {
                top = top.relative(bend);
                steps--;
            }
            if (space(top)) {
                place(top, trunk);
            }
        }
        acaciaCrown(top, 3);
        final Direction arm = bendDirection(random);
        if (arm != bend) {
            final int start = fork - random.nextInt(2) - 1;
            final int length = 1 + random.nextInt(3);
            BlockPos tip = null;
            int offset = 0;
            for (int y = start; y < height && y < start + length; y++) {
                if (y < 1) continue;
                final BlockPos pos = base.above(y).relative(arm, ++offset);
                if (space(pos)) {
                    place(pos, trunk);
                    tip = pos;
                }
            }
            if (tip != null) acaciaCrown(tip, 2);
        }
        return true;
    }

    private void acaciaCrown(final BlockPos top, final int radius) {
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                if (Math.abs(x) < radius || Math.abs(z) < radius) leaf(top.offset(x, 0, z));
                if (Math.abs(x) <= 1 && Math.abs(z) <= 1 || radius == 3 && Math.abs(x) + Math.abs(z) == 2) {
                    leaf(top.offset(x, 1, z));
                }
            }
        }
    }

    private boolean darkOak(final RandomSource random) {
        final int height = 6 + random.nextInt(3) + random.nextInt(2);
        final BlockPos soil = base.below();
        for (BlockPos pos : BlockPos.betweenClosed(soil, soil.east().south())) {
            if (!pos.equals(soil) && !MagicBlockProtection.mayReplace(level, pos, owner)) {
                return false;
            }
        }
        if (!room(height, 1, height - 1, 2)) return false;
        for (BlockPos pos : BlockPos.betweenClosed(soil, soil.east().south())) {
            level.setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState());
        }
        final Direction bend = bendDirection(random);
        final int fork = height - random.nextInt(4);
        int steps = 2 - random.nextInt(3);
        BlockPos top = base;
        for (int y = 0; y < height; y++) {
            top = top.atY(base.getY() + y);
            if (y >= fork && steps > 0) {
                top = top.relative(bend);
                steps--;
            }
            for (BlockPos pos : BlockPos.betweenClosed(top, top.east().south())) {
                if (space(pos)) place(pos, trunk);
            }
        }
        // The lower fringe, broad middle and upper crown are centered on the bent trunk.
        final boolean cap = random.nextBoolean();
        for (int x = -3; x <= 4; x++) {
            for (int z = -3; z <= 4; z++) {
                final int dx = Math.max(-x, x - 1);
                final int dz = Math.max(-z, z - 1);
                if (dx < 3 && dz < 3) leaf(top.offset(x, -1, z));
                if (dx + dz < 6) leaf(top.offset(x, 0, z));
                if (dx + dz <= 2) leaf(top.offset(x, 1, z));
                if (cap && dx == 0 && dz == 0) leaf(top.offset(x, 2, z));
            }
        }
        // Short hanging branches stay on the original trunk axis even as their crowns move with the bend.
        for (int x = -1; x <= 2; x++) {
            for (int z = -1; z <= 2; z++) {
                if (x >= 0 && x <= 1 && z >= 0 && z <= 1 || random.nextInt(3) != 0) continue;
                final int depth = 2 + random.nextInt(3);
                for (int y = 1; y <= depth; y++) {
                    final BlockPos branch = base.offset(x, height - 1 - y, z);
                    if (space(branch)) place(branch, trunk);
                }
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) leaf(top.offset(x + dx, -2, z + dz));
                        if (Math.abs(dx) < 2 || Math.abs(dz) < 2) leaf(top.offset(x + dx, -1, z + dz));
                    }
                }
            }
        }
        return true;
    }

    private boolean spruce(final RandomSource random) {
        final int height = 6 + random.nextInt(4);
        final int bare = 1 + random.nextInt(2);
        final int maximum = 2 + random.nextInt(2);
        if (!room(height, 0, bare, maximum)) {
            return false;
        }
        int radius = random.nextInt(2);
        int limit = 1;
        int reset = 0;
        for (int y = height; y >= bare; y--) {
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    if (radius == 0 || Math.abs(x) < radius || Math.abs(z) < radius) {
                        leaf(base.offset(x, y, z));
                    }
                }
            }
            if (radius >= limit) {
                radius = reset;
                reset = 1;
                limit = Math.min(maximum, limit + 1);
            } else {
                radius++;
            }
        }
        verticalTrunk(height - random.nextInt(3));
        return true;
    }

    private void verticalTrunk(final int height) {
        for (int y = 0; y < height; y++) {
            place(base.above(y), trunk);
        }
    }

    private void leaf(final BlockPos pos) {
        if (space(pos)) {
            place(pos, foliage);
        }
    }

    private boolean giant(final RandomSource random, final boolean jungle) {
        // Mega spruce has two equally likely canopy depths. It does not run the biome's ground decorator.
        final boolean deepCrown = !jungle && random.nextBoolean();
        final int height = (jungle ? 10 : 13) + random.nextInt(3) + random.nextInt(jungle ? 20 : 15);
        for (int y = 0; y <= height + 1; y++) {
            final int width = y == 0 ? 1 : 2;
            for (int dx = -width; dx <= width; dx++) {
                for (int dz = -width; dz <= width; dz++) {
                    if (!space(base.offset(dx, y, dz))) {
                        return false;
                    }
                }
            }
        }
        final BlockPos soil = base.below();
        for (BlockPos pos : BlockPos.betweenClosed(soil, soil.south().east())) {
            if (!MagicBlockProtection.mayReplace(level, pos, owner)) {
                return false;
            }
        }
        for (BlockPos pos : BlockPos.betweenClosed(soil, soil.south().east())) {
            level.setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState());
        }
        if (jungle) {
            jungleCrown(random, height);
        } else {
            final int depth = random.nextInt(5) + (deepCrown ? 13 : 3);
            int previous = 0;
            for (int y = height - depth; y <= height; y++) {
                final int radius = (int) ((height - y) * 3.5F / depth);
                final boolean expand = y < height && radius == previous && (base.getY() + y) % 2 == 0;
                leafDisk(base.above(y), expand ? radius + 1 : radius, 1);
                previous = radius;
            }
        }
        for (int y = 0; y < height; y++) {
            final BlockPos pos = base.above(y);
            giantLog(random, pos, jungle && y > 0, Direction.WEST, Direction.NORTH);
            if (y < height - 1) {
                giantLog(random, pos.east(), jungle && y > 0, Direction.EAST, Direction.NORTH);
                giantLog(random, pos.east().south(), jungle && y > 0, Direction.EAST, Direction.SOUTH);
                giantLog(random, pos.south(), jungle && y > 0, Direction.WEST, Direction.SOUTH);
            }
        }
        return true;
    }

    private void giantLog(final RandomSource random, final BlockPos pos, final boolean vines,
        final Direction first, final Direction second) {
        place(pos, trunk);
        if (vines) {
            vine(random, pos, first);
            vine(random, pos, second);
        }
    }

    private void vine(final RandomSource random, final BlockPos log, final Direction side) {
        final BlockPos pos = log.relative(side);
        if (random.nextInt(3) > 0 && level.isEmptyBlock(pos)
            && BrewGrowthActions.canEdit(level, pos, owner)) {
            place(pos, Blocks.VINE.defaultBlockState()
                .setValue(VineBlock.getPropertyForFace(side.getOpposite()), true));
        }
    }

    private void jungleCrown(final RandomSource random, final int height) {
        for (int layer = -2; layer <= 0; layer++) {
            leafDisk(base.above(height + layer), 3 - layer, 1);
        }
        for (int y = height - 2 - random.nextInt(4); y > height / 2; y -= 2 + random.nextInt(4)) {
            final double angle = random.nextFloat() * Math.PI * 2.0;
            int dx = 0;
            int dz = 0;
            for (int step = 0; step < 5; step++) {
                dx = (int) (1.5 + Math.cos(angle) * step);
                dz = (int) (1.5 + Math.sin(angle) * step);
                final BlockPos pos = base.offset(dx, y - 3 + step / 2, dz);
                if (space(pos)) {
                    place(pos, trunk);
                }
            }
            for (int layer = -1 - random.nextInt(2); layer <= 0; layer++) {
                leafDisk(base.offset(dx, y + layer, dz), 1 - layer, 0);
            }
        }
    }

    private void leafDisk(final BlockPos center, final int radius, final int extraWidth) {
        for (int x = -radius; x <= radius + extraWidth; x++) {
            for (int z = -radius; z <= radius + extraWidth; z++) {
                final int dx = Math.min(Math.abs(x), Math.abs(x - extraWidth));
                final int dz = Math.min(Math.abs(z), Math.abs(z - extraWidth));
                if (dx * dx + dz * dz <= radius * radius) {
                    leaf(center.offset(x, 0, z));
                }
            }
        }
    }

    private record Crown(BlockPos center, int forkY) {}

    private boolean branching(final int range, final double width, final double density, final double slope) {
        // Large trees use one seed from the level and a separate stream for every branch.
        final Random random = new Random(level.getRandom().nextLong());
        int height = 5 + random.nextInt(range);
        final int clearance = obstruction(base, base.above(height - 1));
        if (clearance >= 0) {
            if (clearance < 6) {
                return false;
            }
            height = clearance;
        }
        final int top = base.getY() + (int) (height * 0.618);
        final int attempts = (int) (1.382 + Math.pow(density * height / 13.0, 2));
        final List<Crown> crowns = new ArrayList<>();
        crowns.add(new Crown(base.above(height - 4), top));
        for (int layer = height - 4; layer >= height * 0.3; layer--) {
            final float radius = 0.5F * (float) Math.sqrt(layer * (height - layer));
            for (int attempt = 0; attempt < attempts; attempt++) {
                final double distance = width * radius * (random.nextFloat() + 0.328);
                final double angle = random.nextFloat() * 2.0 * Math.PI;
                final int x = (int) Math.floor(distance * Math.sin(angle) + 0.5);
                final int z = (int) Math.floor(distance * Math.cos(angle) + 0.5);
                final BlockPos center = base.offset(x, layer - 1, z);
                final int fork = Math.min(top, (int) (center.getY() - slope * Math.sqrt(x * x + z * z)));
                if (obstruction(center, center.above(4)) < 0 && obstruction(base.atY(fork), center) < 0) {
                    crowns.add(new Crown(center, fork));
                }
            }
        }
        for (Crown crown : crowns) {
            for (int y = 0; y < 4; y++) {
                final int radius = y == 0 || y == 3 ? 2 : 3;
                for (int x = 1 - radius; x < radius; x++) {
                    for (int z = 1 - radius; z < radius; z++) {
                        final double dx = Math.abs(x) + 0.5;
                        final double dz = Math.abs(z) + 0.5;
                        if (dx * dx + dz * dz <= radius * radius) {
                            leaf(crown.center().offset(x, y, z));
                        }
                    }
                }
            }
        }
        verticalTrunk(top - base.getY() + 1);
        for (Crown crown : crowns) {
            if (crown.forkY() - base.getY() >= height * 0.2) {
                branch(base.atY(crown.forkY()), crown.center());
            }
        }
        return true;
    }

    private static int length(final BlockPos delta) {
        return Math.max(Math.abs(delta.getY()), Math.max(Math.abs(delta.getX()), Math.abs(delta.getZ())));
    }

    private static BlockPos point(final BlockPos start, final BlockPos delta, final int step, final int length,
        final double rounding) {
        return start.offset((int) Math.floor((double) step * delta.getX() / length + rounding),
            (int) Math.floor((double) step * delta.getY() / length + rounding),
            (int) Math.floor((double) step * delta.getZ() / length + rounding));
    }

    private int obstruction(final BlockPos start, final BlockPos end) {
        final BlockPos delta = end.subtract(start);
        final int length = length(delta);
        if (length > 0) {
            for (int i = 0; i <= length; i++) {
                if (!space(point(start, delta, i, length, 0.0))) {
                    return i;
                }
            }
        }
        return -1;
    }

    private void branch(final BlockPos start, final BlockPos end) {
        final BlockPos delta = end.subtract(start);
        final int length = length(delta);
        for (int step = 1; step <= length; step++) {
            final BlockPos pos = point(start, delta, step, length, 0.5);
            if (space(pos)) {
                final int dx = Math.abs(pos.getX() - start.getX());
                final int dz = Math.abs(pos.getZ() - start.getZ());
                final Direction.Axis axis = dx == 0 && dz == 0 ? Direction.Axis.Y
                    : dx >= dz ? Direction.Axis.X : Direction.Axis.Z;
                place(pos, magical ? trunk : trunk.trySetValue(RotatedPillarBlock.AXIS, axis));
            }
        }
    }
}
