package com.kadamitas.warlockery.brew.custom;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.block.BrewGasBlock;
import com.kadamitas.warlockery.block.BrewLiquidBlock;
import com.kadamitas.warlockery.block.glyph.ConnectedGlyphBlock;
import com.kadamitas.warlockery.brew.BrewArea;
import com.kadamitas.warlockery.brew.BrewRuntime;
import com.kadamitas.warlockery.registry.ModBlocks;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The cloud saves one formula. Each occupied block keeps its own grade and age. */
final class CustomBrewSpread {
    // A falling stream refills at every drop. Store it in bounded segments rather than
    // truncating its leading edge. Each segment's position/grade pairs fit in 512 KiB.
    private static final int CELLS_PER_PULSE = 4_096;
    private static final int SEGMENT_CELLS = 512 * 1_024 / (2 * Long.BYTES);
    private static final int MAX_SHIFT = Integer.numberOfTrailingZeros(CELLS_PER_PULSE);
    private static final int SHIFT_BITS = 25;
    private static final Map<ServerLevel, Long> LAST_SPLIT = new WeakHashMap<>();
    private static final int QUANTA = 6;
    private static final int NO_DROP = 1_000;
    private static final int PHYSICAL = 1 << 24;
    private static final Direction[] SIDES = {Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH};
    private static final Direction[] GAS_SIDES = {
        Direction.UP, Direction.DOWN, Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH
    };

    private final CustomBrewFormula formula;
    private final boolean gas;
    private final int lifetime;
    private final int expansion;
    private final List<CustomBrewFormula> liquidActions;
    private final LinkedHashMap<BlockPos, Cell> cells = new LinkedHashMap<>();
    private int pulseShift;

    private record Cell(int depth, int age, boolean placed) {
        Cell(final int depth) {
            this(depth, 0, true);
        }
    }

    CustomBrewSpread(final BlockPos origin, final CustomBrewFormula formula, final long @Nullable [] stored) {
        this.formula = formula;
        gas = formula.delivery() == CustomBrewDelivery.GAS;
        lifetime = formula.delivery().expiryRoll(formula.lingering());
        expansion = (int) formula.delivery().cloudRadius(formula.radius());
        liquidActions = gas ? List.of() : formula.actions().stream()
            .filter(action -> !action.skipBlocks())
            .filter(action -> action.behaviors().stream().anyMatch(CustomBrewBehaviorTargets::affectsBlocks))
            .map(CustomBrewFormula::liquidBlockAction).toList();
        if (stored != null && stored.length >= 2) {
            // Older saves leave these bits clear. Never size a queue from untrusted tag lengths.
            pulseShift = Math.min(MAX_SHIFT, ((int) stored[1] >>> SHIFT_BITS) & 15);
            for (int i = 0; i + 1 < stored.length && i < 2 * SEGMENT_CELLS; i += 2) {
                final int value = (int) stored[i + 1];
                // Earlier saves contained just a depth, without an age or a real block.
                cells.put(BlockPos.of(stored[i]), new Cell(Math.min(value & 255, gas ? 10 : QUANTA - 1),
                    value >> 8 & 0xFFFF, (value & PHYSICAL) != 0));
            }
        }
        if (cells.isEmpty()) {
            cells.put(origin, new Cell(0, 0, false));
        }
    }

    boolean plant(final ServerLevel level, final AreaEffectCloud cloud) {
        final BlockPos point = cloud.blockPosition();
        if (!place(level, cloud, point, 0, true)) {
            return false;
        }
        cells.put(point, new Cell(0));
        return true;
    }

    boolean contains(final BlockPos pos) {
        return cells.containsKey(pos);
    }

    int clear(final ServerLevel level, final BlockPos center, final int radius) {
        final int before = cells.size();
        final Set<BlockPos> circle = BrewArea.circle(center, radius).collect(Collectors.toSet());
        cells.keySet().removeIf(point -> {
            if (Math.abs(point.getY() - center.getY()) > radius || !circle.contains(point.atY(center.getY()))) {
                return false;
            }
            if (level.isLoaded(point) && level.getBlockState(point).getBlock() instanceof BrewGasBlock) {
                level.removeBlock(point, false);
            }
            return true;
        });
        return before - cells.size();
    }

    long[] save() {
        return savePrefix(cells.size(), pulseShift);
    }

    private long[] savePrefix(final int count, final int shift) {
        final long[] stored = new long[count * 2];
        int index = 0;
        for (var entry : cells.entrySet()) {
            final Cell cell = entry.getValue();
            stored[index++] = entry.getKey().asLong();
            stored[index++] = cell.depth() | Math.min(0xFFFF, cell.age()) << 8 | (cell.placed() ? PHYSICAL : 0)
                | shift << SHIFT_BITS;
            if (index == stored.length) {
                break;
            }
        }
        return stored;
    }

    CustomBrewFormula formula() {
        return formula;
    }

    boolean advance(final ServerLevel level, final AreaEffectCloud cloud) {
        final RandomSource random = level.getRandom();
        // Save order is also the work queue. Snapshot only this pulse's positions so fresh
        // cells wait their turn, even across a save, without copying the entire field.
        final int budget = CELLS_PER_PULSE >> pulseShift;
        final boolean backlog = cells.size() > budget;
        final List<BlockPos> batch = cells.keySet().stream().limit(budget).toList();
        for (BlockPos point : batch) {
            final Cell cell = cells.get(point);
            if (cell == null) {
                continue;
            }
            if (backlog) {
                cells.putLast(point, cell);
            }
            if (!level.isLoaded(point)) {
                continue;
            }
            if (!cell.placed() && !place(level, cloud, point, cell.depth(), true)
                || !occupied(level.getBlockState(point))) {
                cells.remove(point);
                continue;
            }
            final int age = cell.age() + 1;
            final int depth = cell.depth();
            if (gas) {
                if (age > 120 || depth >= expansion && random.nextInt(lifetime) == 0) {
                    cells.remove(point);
                    level.removeBlock(point, false);
                    continue;
                }
                boolean expanded = false;
                if (depth < expansion) {
                    for (Direction side : GAS_SIDES) {
                        final double chance = side == Direction.UP ? 0.2 : side == Direction.DOWN ? 0.4 : 0.8;
                        if (random.nextDouble() < chance) {
                            expanded |= flow(level, cloud, point.relative(side), depth + 1);
                        }
                    }
                }
                cells.put(point, new Cell(expanded ? depth + 1 : depth, age, true));
            } else {
                final int grade = depth == 0 ? 0 : suppliedDepth(level, point);
                if (grade >= QUANTA || grade == 0 && age > 3 && random.nextInt(lifetime) == 0) {
                    cells.remove(point);
                    // removeBlock would restore the fluid inside the removed block.
                    level.setBlockAndUpdate(point, Blocks.AIR.defaultBlockState());
                    continue;
                }
                if (grade != depth) {
                    level.setBlockAndUpdate(point, state(grade));
                }
                cells.put(point, new Cell(grade, age, true));
                if (flow(level, cloud, point.below(), 1) || grade + 1 >= QUANTA) {
                    continue;
                }
                if (grade == 0 || !canFlow(level, point.below())) {
                    spreadSideways(level, cloud, point, depthAt(level, point.above()) < QUANTA ? 1 : grade + 1);
                }
                if (!liquidActions.isEmpty()) {
                    touchBlocks(level, cloud, point);
                }
            }
        }
        for (BlockPos point : batch) {
            if (random.nextInt(batch.size()) < 24 && cells.containsKey(point) && level.isLoaded(point)) {
                level.sendParticles(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, ARGB.opaque(formula.color())),
                    point.getX() + 0.5, point.getY() + (gas ? 0.5 : 0.1), point.getZ() + 0.5,
                    1, 0.25, gas ? 0.25 : 0.03, 0.25, 0.0);
            }
        }
        return !cells.isEmpty();
    }

    private BlockState state(final int depth) {
        final BlockState state = ModBlocks.ALL.get(gas ? "brewgas" : "brewliquid").get().defaultBlockState();
        return gas ? state : state.setValue(BrewLiquidBlock.INFUSED, true).setValue(LiquidBlock.LEVEL, depth);
    }

    private boolean occupied(final BlockState state) {
        return gas ? state.getBlock() instanceof BrewGasBlock : infused(state);
    }

    private static boolean infused(final BlockState state) {
        return state.getBlock() instanceof BrewLiquidBlock && state.getValue(BrewLiquidBlock.INFUSED);
    }

    private boolean flow(
        final ServerLevel level, final AreaEffectCloud cloud,
        final BlockPos destination, final int depth
    ) {
        if (cells.containsKey(destination)
            || !place(level, cloud, destination, depth, false)) {
            return false;
        }
        cells.put(destination, new Cell(depth));
        return true;
    }

    private boolean split(final ServerLevel level, final AreaEffectCloud cloud) {
        // At most one allocation per world tick. A saturated outlet retries in queue order.
        final long now = level.getGameTime();
        if (LAST_SPLIT.getOrDefault(level, Long.MIN_VALUE) == now) {
            return false;
        }
        LAST_SPLIT.put(level, now);
        final int count = cells.size() / 2;
        final int shared = Math.min(MAX_SHIFT, pulseShift + 1);
        // The currently advancing cell has rotated to the back. Transfer the oldest half
        // only after its replacement carrier has joined the world with the full saved state.
        if (!CustomBrewCloudRuntime.continueSpread(level, cloud, formula, savePrefix(count, shared))) {
            return false;
        }
        for (int i = 0; i < count; i++) {
            cells.pollFirstEntry();
        }
        pulseShift = shared;
        return true;
    }

    private boolean place(
        final ServerLevel level, final AreaEffectCloud cloud, final BlockPos point,
        final int depth, final boolean initial
    ) {
        final LivingEntity owner = cloud.getOwner();
        if (!MagicBlockProtection.accessible(level, point, owner)) {
            return false;
        }
        final BlockState previous = level.getBlockState(point);
        if (occupied(previous) || previous.hasBlockEntity() || previous.getBlock() instanceof ConnectedGlyphBlock
            || !previous.getFluidState().isEmpty()) {
            return false;
        }
        if (initial ? !previous.canBeReplaced()
            : gas ? !previous.isAir() && !previous.is(Blocks.SNOW) : !displaceable(level, point, previous)) {
            return false;
        }
        if (!MagicBlockProtection.mayReplace(level, point, owner)) return false;
        if (!initial && cells.size() >= SEGMENT_CELLS && !split(level, cloud)) {
            return false;
        }
        if (!level.setBlockAndUpdate(point, state(depth))) {
            return false;
        }
        if (!gas && !initial && !previous.isAir()) {
            Block.dropResources(previous, level, point);
        }
        return true;
    }

    private static boolean displaceable(final ServerLevel level, final BlockPos pos, final BlockState state) {
        if (state.isAir()) {
            return true;
        }
        return !state.hasBlockEntity() && state.getFluidState().isEmpty() && !state.is(Blocks.STRUCTURE_VOID)
            && !(state.getBlock() instanceof ConnectedGlyphBlock) && !state.is(BlockTags.DOORS)
            && !state.is(BlockTags.SIGNS) && !state.is(Blocks.LADDER) && !state.is(Blocks.SUGAR_CANE)
            && !state.is(BlockTags.PORTALS) && state.getDestroySpeed(level, pos) >= 0
            && (state.canBeReplaced() || state.getCollisionShape(level, pos).isEmpty());
    }

    private static boolean canFlow(final ServerLevel level, final BlockPos pos) {
        if (!level.isInWorldBounds(pos) || !level.isLoaded(pos)) {
            return false;
        }
        final BlockState state = level.getBlockState(pos);
        return infused(state) || displaceable(level, pos, state);
    }

    private static int depthAt(final ServerLevel level, final BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return QUANTA;
        }
        final BlockState state = level.getBlockState(pos);
        return infused(state) ? state.getValue(LiquidBlock.LEVEL) : QUANTA;
    }

    private static int suppliedDepth(final ServerLevel level, final BlockPos pos) {
        if (depthAt(level, pos.above()) < QUANTA) {
            return 1;
        }
        int grade = QUANTA;
        for (Direction side : SIDES) {
            final BlockPos neighbor = pos.relative(side);
            if (depthAt(level, neighbor.above()) < QUANTA) {
                return 1;
            }
            grade = Math.min(grade, depthAt(level, neighbor) + 1);
        }
        return grade;
    }

    private void spreadSideways(
        final ServerLevel level, final AreaEffectCloud cloud,
        final BlockPos pos, final int depth
    ) {
        final int[] costs = new int[SIDES.length];
        int best = NO_DROP;
        boolean hasSpace = false;
        for (Direction side : SIDES) {
            final BlockPos neighbor = pos.relative(side);
            hasSpace |= depthAt(level, neighbor) == QUANTA && canFlow(level, neighbor);
        }
        if (!hasSpace) {
            return;
        }
        for (int i = 0; i < SIDES.length; i++) {
            costs[i] = dropCost(level, pos.relative(SIDES[i]), SIDES[i], 0);
            best = Math.min(best, costs[i]);
        }
        for (int i = 0; i < SIDES.length; i++) {
            if (costs[i] == best) {
                flow(level, cloud, pos.relative(SIDES[i]), depth);
            }
        }
    }

    /** Prefer a downhill outlet reached in at most four more moves, splitting equal paths. */
    private static int dropCost(final ServerLevel level, final BlockPos pos, final Direction via, final int distance) {
        if (!canFlow(level, pos) || depthAt(level, pos) == 0) {
            return NO_DROP;
        }
        if (canFlow(level, pos.below())) {
            return distance;
        }
        int best = NO_DROP;
        if (distance < 4) {
            for (Direction side : SIDES) {
                if (side != via.getOpposite()) {
                    best = Math.min(best, dropCost(level, pos.relative(side), side, distance + 1));
                    if (best == distance + 1) break;
                }
            }
        }
        return best;
    }

    private void touchBlocks(final ServerLevel level, final AreaEffectCloud cloud, final BlockPos point) {
        for (Direction side : Direction.values()) {
            if (level.getRandom().nextDouble() >= 0.01) {
                continue;
            }
            final BlockPos adjacent = point.relative(side);
            if (!level.isLoaded(adjacent) || infused(level.getBlockState(adjacent))
                || level.isEmptyBlock(adjacent) && !level.getBlockState(adjacent.below()).isFaceSturdy(level, adjacent.below(), Direction.UP)) {
                continue;
            }
            final Vec3 center = Vec3.atBottomCenterOf(point);
            final BlockHitResult hit = new BlockHitResult(center, side.getOpposite(), adjacent, false);
            for (CustomBrewFormula action : liquidActions) {
                BrewRuntime.handleCustom(level, action, center, cloud, cloud.getOwner(), null, hit, false);
            }
        }
    }
}
