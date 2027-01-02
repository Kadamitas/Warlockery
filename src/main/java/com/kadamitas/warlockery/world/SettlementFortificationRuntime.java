package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.config.WarlockeryConfig;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.world.SettlementFortificationRules.GatePlacement;
import com.kadamitas.warlockery.world.SettlementFortificationRules.LayoutPlan;
import com.kadamitas.warlockery.world.SettlementFortificationRules.Offset;
import com.kadamitas.warlockery.world.VillageAssaultRules.SettlementKind;
import com.kadamitas.warlockery.world.SettlementFortificationRules.StairPlacement;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

public final class SettlementFortificationRuntime {
    public static final String GUARD_TAG = "warlockery_settlement_guard";
    public static final String HUMAN_GUARD_TAG = "warlockery_human_guard";
    public static final String HOBGOBLIN_GUARD_TAG = "warlockery_hobgoblin_guard";
    public static final String GUARD_CENTER_PREFIX = "warlockery_guard_center_";
    public static final String GUARD_RADIUS_PREFIX = "warlockery_guard_radius_";

    private SettlementFortificationRuntime() {
    }

    public static FortificationResult fortifyHumanVillage(final ServerLevel level, final BlockPos center) {
        if (!WarlockeryConfig.settlementFortifications()) return none();
        final var existing = registeredLayout(level, center);
        if (existing.isPresent()) return revisit(level, existing.orElseThrow());
        final int distance = SettlementFortificationRules.MAX_HUMAN_RADIUS;
        if (!VillageWallSurvey.loaded(level, center.getX() - distance, center.getZ() - distance,
            center.getX() + distance, center.getZ() + distance)) return none();
        final List<BlockPos> sites = level.getPoiManager().getInSquare(
            holder -> holder.is(PoiTypeTags.VILLAGE), center, distance, PoiManager.Occupancy.ANY
        ).map(record -> record.getPos()).toList();
        final var x = sites.stream().mapToInt(BlockPos::getX).summaryStatistics();
        final var z = sites.stream().mapToInt(BlockPos::getZ).summaryStatistics();
        return fortifyHumanVillage(level, center,
            Math.min(x.getMin(), center.getX() - 6), Math.min(z.getMin(), center.getZ() - 6),
            Math.max(x.getMax(), center.getX() + 6), Math.max(z.getMax(), center.getZ() + 6));
    }

    /** Inclusive world-space bounds of the district, including any additional structures. */
    public static FortificationResult fortifyHumanVillage(final ServerLevel level, final BlockPos center,
                                                           final int minX, final int minZ,
                                                           final int maxX, final int maxZ) {
        if (!WarlockeryConfig.settlementFortifications()) return none();
        final var existing = registeredLayout(level, center);
        if (existing.isPresent()) return revisit(level, existing.orElseThrow());
        return VillageRamparts.surround(level, center, minX, minZ, maxX, maxZ)
            .orElseGet(SettlementFortificationRuntime::none);
    }

    private static FortificationResult none() {
        return new FortificationResult(0, 0, 0, 0);
    }

    private static FortificationResult revisit(final ServerLevel level,
                                                final SettlementFortificationData.Layout layout) {
        if (!layout.gates().isEmpty()) {
            return new FortificationResult(0, reinforce(level, layout), layout.gates().size(), layout.stairs());
        }
        final LayoutPlan plan = planFor(layout);
        return new FortificationResult(0, spawnMissingGuards(level, layout.center(), plan),
            plan.gates().size(), plan.stairs().size());
    }

    static int reinforce(final ServerLevel level, final SettlementFortificationData.Layout layout) {
        final BlockPos center = layout.center();
        final int radius = layout.radius();
        final int count = layout.sentries().size();
        if (count == 0 || layout.patrol().stream().anyMatch(p -> !level.hasChunkAt(p))) return 0;
        final String tag = GUARD_CENTER_PREFIX + layout.encodedCenter();
        final int present = BoundedEntityQuery.collect(level, Mob.class,
            new AABB(center.getX() - radius - 8, level.getMinY(), center.getZ() - radius - 8,
                center.getX() + radius + 9, level.getMaxY(), center.getZ() + radius + 9),
            guard -> guard.entityTags().contains(GUARD_TAG) && guard.entityTags().contains(tag), count).size();
        int spawned = 0;
        // Stair landings can obstruct a post after the deck was surveyed. Use a
        // clear patrol square for any remaining watchmen, without stacking them on one post.
        for (final BlockPos feet : Stream.concat(layout.sentries().stream(), layout.patrol().stream()).distinct().toList()) {
            if (present + spawned == count) break;
            if (!level.getEntitiesOfClass(Mob.class, new AABB(feet).expandTowards(0, 1, 0), Mob::isAlive).isEmpty()) continue;
            if (spawnGuard(level, feet, Optional.of(layout))) spawned++;
        }
        return spawned;
    }

    public static FortificationResult fortifyHobgoblinSettlement(final ServerLevel level, final BlockPos center) {
        return fortifyIfEnabled(level, center, SettlementFortificationRules.plan(SettlementKind.HOBGOBLIN));
    }

    private static FortificationResult fortifyIfEnabled(
        final ServerLevel level,
        final BlockPos center,
        final LayoutPlan plan
    ) {
        return WarlockeryConfig.settlementFortifications()
            ? fortify(level, center, plan)
            : new FortificationResult(0, 0, plan.gates().size(), plan.stairs().size());
    }

    static FortificationResult fortify(
        final ServerLevel level,
        final BlockPos center,
        final LayoutPlan plan
    ) {
        final SettlementFortificationData data = SettlementFortificationData.get(level);
        if (data.contains(center)) {
            final int guards = spawnMissingGuards(level, center, plan);
            return new FortificationResult(0, guards, plan.gates().size(), plan.stairs().size());
        }
        final Map<Offset, Integer> terrain = terrainSnapshot(level, center, plan);
        final OptionalInt boundedDeck = SettlementFortificationRules.boundedPatrolDeckY(
            plan,
            terrain::get,
            surfaceY(level, center.getX(), center.getZ())
        );
        if (boundedDeck.isEmpty()) {
            return new FortificationResult(0, 0, plan.gates().size(), plan.stairs().size());
        }
        return build(level, center, plan, terrain, boundedDeck.orElseThrow());
    }

    private static FortificationResult build(
        final ServerLevel level,
        final BlockPos center,
        final LayoutPlan plan,
        final Map<Offset, Integer> terrain,
        final int deckY
    ) {
        int placed = 0;
        for (Offset offset : plan.perimeter()) {
            final BlockPos base = absolute(center, offset, terrain.get(offset));
            final GatePlacement gate = plan.gates().stream()
                .filter(candidate -> candidate.offset().equals(offset))
                .findFirst()
                .orElse(null);
            placed += gate == null
                ? buildWallColumn(level, base, offset, deckY, plan)
                : buildGateColumn(level, base, gate, deckY, plan);
        }
        final Set<Offset> approaches = Set.copyOf(SettlementFortificationRules.gateApproachOffsets(plan));
        for (Offset offset : plan.patrolDeck()) {
            final BlockPos ground = absolute(center, offset, terrain.get(offset));
            if (!approaches.contains(offset)) {
                placed += fillColumn(level, ground, deckY, plan.materials().foundation());
            }
            final BlockPos deck = new BlockPos(ground.getX(), deckY, ground.getZ());
            placed += place(level, deck, plan.materials().patrolDeck().defaultBlockState());
            placed += clearHeadroom(level, deck.above(), 3);
        }
        for (StairPlacement stair : plan.stairs()) {
            final BlockPos ground = absolute(center, stair.offset(), terrain.get(stair.offset()));
            final int stepY = deckY - (plan.wallHeight() - stair.rise() - 1);
            placed += fillColumn(level, ground, stepY - 1, plan.materials().foundation());
            final BlockPos step = new BlockPos(ground.getX(), Math.max(ground.getY(), stepY), ground.getZ());
            placed += place(level, step, plan.materials().stairs().defaultBlockState()
                .setValue(StairBlock.FACING, stair.facing()));
            placed += clearHeadroom(level, step.above(), 3);
        }
        placed += extendAccessStairs(level, center, terrain, deckY, plan);
        if (plan.radius() > 1) {
            placed += buildGateApproaches(level, center, terrain, deckY, plan);
        }
        final int guards = spawnMissingGuards(level, center, plan);
        SettlementFortificationData.get(level).mark(center, plan.kind(), plan.radius(), deckY);
        return new FortificationResult(placed, guards, plan.gates().size(), plan.stairs().size());
    }

    public static int approachRadius(
        final ServerLevel level,
        final BlockPos center,
        final SettlementKind kind
    ) {
        return SettlementFortificationData.get(level).layout(center)
            .filter(layout -> layout.kind() == kind)
            .map(SettlementFortificationData.Layout::radius)
            .orElse(SettlementFortificationRules.defaultRadius(kind));
    }

    public static Optional<SettlementFortificationData.Layout> registeredLayout(
        final ServerLevel level,
        final BlockPos center
    ) {
        return SettlementFortificationData.get(level).layout(center);
    }

    public static Optional<BlockPos> findRegisteredCenter(
        final ServerLevel level,
        final BlockPos origin,
        final SettlementKind kind,
        final double radius
    ) {
        final double radiusSquared = radius * radius;
        return SettlementFortificationData.get(level).layouts().stream()
            .filter(layout -> layout.kind() == kind)
            .map(SettlementFortificationData.Layout::center)
            .filter(center -> center.distSqr(origin) <= radiusSquared)
            .min(Comparator.comparingDouble(origin::distSqr));
    }

    public static List<BlockPos> gatePositions(
        final ServerLevel level,
        final BlockPos center
    ) {
        final var existing = registeredLayout(level, center);
        if (existing.isEmpty()) return List.of();
        final var layout = existing.orElseThrow();
        if (!layout.gates().isEmpty()) {
            return layout.gates().stream().filter(level::hasChunkAt)
                .filter(p -> level.getBlockState(p).getBlock() instanceof FenceGateBlock).toList();
        }
        return gatesFor(layout).stream()
            .map(gate -> findGateBlock(level, center, layout, gate))
            .flatMap(Optional::stream).toList();
    }

    public static Optional<BlockPos> nearestGate(
        final ServerLevel level,
        final BlockPos center,
        final BlockPos approachFrom
    ) {
        return gatePositions(level, center).stream()
            .min(Comparator.comparingDouble(approachFrom::distSqr));
    }

    public static void setGatesOpen(
        final ServerLevel level,
        final BlockPos center,
        final boolean open
    ) {
        for (BlockPos position : gatePositions(level, center)) {
            final var state = level.getBlockState(position);
            if (state.getValue(FenceGateBlock.OPEN) != open) {
                level.setBlock(position, state.setValue(FenceGateBlock.OPEN, open),
                    net.minecraft.world.level.block.Block.UPDATE_CLIENTS
                        | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);
            }
        }
    }

    private static Optional<BlockPos> findGateBlock(
        final ServerLevel level,
        final BlockPos center,
        final SettlementFortificationData.Layout layout,
        final GatePlacement gate
    ) {
        final int x = center.getX() + gate.offset().x();
        final int z = center.getZ() + gate.offset().z();
        if (!level.hasChunkAt(new BlockPos(x, layout.deckY(), z))) return Optional.empty();
        final int bottom = layout.deckY() - SettlementFortificationRules.MAX_DECK_RISE - 4;
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = layout.deckY(); y >= bottom; y--) {
            pos.set(x, y, z);
            if (level.getBlockState(pos).getBlock() instanceof FenceGateBlock) {
                return Optional.of(pos.immutable());
            }
        }
        return Optional.empty();
    }

    private static List<GatePlacement> gatesFor(final SettlementFortificationData.Layout layout) {
        return layout.radius() == 1
            ? SettlementFortificationRules.compactPlan(layout.kind()).gates()
            : SettlementFortificationRules.gates(layout.radius());
    }

    private static LayoutPlan planFor(final SettlementFortificationData.Layout layout) {
        return layout.radius() == 1
            ? SettlementFortificationRules.compactPlan(layout.kind())
            : SettlementFortificationRules.plan(layout.kind(), layout.radius());
    }

    public static boolean isProtectedBlock(final ServerLevel level, final BlockPos position) {
        final var state = level.getBlockState(position);
        return level.getBlockEntity(position) != null
            || state.getBlock() instanceof BedBlock
            || state.getBlock() instanceof DoorBlock
            || level.getPoiManager().exists(position, holder -> true);
    }

    private static Map<Offset, Integer> terrainSnapshot(
        final ServerLevel level,
        final BlockPos center,
        final LayoutPlan plan
    ) {
        final Map<Offset, Integer> result = new HashMap<>();
        Stream.of(
                plan.perimeter().stream(),
                plan.patrolDeck().stream(),
                plan.stairs().stream().map(StairPlacement::offset),
                plan.guardSpawns().stream()
            )
            .flatMap(stream -> stream)
            .distinct()
            .forEach(offset -> result.put(offset, surfaceY(level, center.getX() + offset.x(), center.getZ() + offset.z())));
        return result;
    }

    private static int buildWallColumn(
        final ServerLevel level,
        final BlockPos base,
        final Offset offset,
        final int deckY,
        final LayoutPlan plan
    ) {
        int placed = place(level, base.below(), plan.materials().foundation().defaultBlockState());
        placed += fillColumn(level, base, deckY, plan.materials().wall());
        if (plan.radius() > 1 && (Math.abs(offset.x()) + Math.abs(offset.z())) % 2 == 0) {
            placed += place(level, new BlockPos(base.getX(), deckY + 1, base.getZ()),
                plan.materials().wall().defaultBlockState());
        }
        return placed;
    }

    private static int buildGateColumn(
        final ServerLevel level,
        final BlockPos base,
        final GatePlacement gate,
        final int deckY,
        final LayoutPlan plan
    ) {
        int placed = place(level, base.below(), plan.materials().foundation().defaultBlockState());
        placed += place(level, base, plan.materials().gate().defaultBlockState()
            .setValue(FenceGateBlock.FACING, gate.facing()));
        placed += place(level, base.above(), Blocks.AIR.defaultBlockState());
        placed += fillColumn(level, base.above(2), deckY, plan.materials().wall());
        return placed;
    }

    private static int extendAccessStairs(
        final ServerLevel level,
        final BlockPos center,
        final Map<Offset, Integer> terrain,
        final int deckY,
        final LayoutPlan plan
    ) {
        int placed = 0;
        for (StairPlacement bottom : plan.stairs().stream().filter(stair -> stair.rise() == 0).toList()) {
            Offset offset = bottom.offset();
            for (int depth = plan.wallHeight() + 1; depth < plan.radius() - 2; depth++) {
                offset = new Offset(
                    offset.x() - bottom.facing().getStepX(),
                    offset.z() - bottom.facing().getStepZ()
                );
                final int groundY = terrain.computeIfAbsent(
                    offset,
                    key -> surfaceY(level, center.getX() + key.x(), center.getZ() + key.z())
                );
                final int desiredY = deckY - depth + 1;
                if (desiredY < groundY) {
                    break;
                }
                final BlockPos ground = absolute(center, offset, groundY);
                placed += fillColumn(level, ground, desiredY - 1, plan.materials().foundation());
                final BlockPos step = new BlockPos(ground.getX(), desiredY, ground.getZ());
                placed += place(level, step, plan.materials().stairs().defaultBlockState()
                    .setValue(StairBlock.FACING, bottom.facing()));
                placed += clearHeadroom(level, step.above(), 3);
                if (desiredY == groundY) {
                    break;
                }
            }
        }
        return placed;
    }

    private static int buildGateApproaches(
        final ServerLevel level,
        final BlockPos center,
        final Map<Offset, Integer> terrain,
        final int deckY,
        final LayoutPlan plan
    ) {
        int placed = 0;
        for (Offset offset : SettlementFortificationRules.gateApproachOffsets(plan)) {
            final int surfaceY = terrain.computeIfAbsent(
                offset,
                key -> surfaceY(level, center.getX() + key.x(), center.getZ() + key.z())
            );
            final BlockPos firstAir = absolute(center, offset, surfaceY);
            placed += place(level, firstAir.below(), plan.materials().foundation().defaultBlockState());
            placed += clearHeadroom(level, firstAir, Math.max(2, deckY - surfaceY));
        }
        return placed;
    }

    private static int fillColumn(
        final ServerLevel level,
        final BlockPos start,
        final int inclusiveTopY,
        final net.minecraft.world.level.block.Block material
    ) {
        if (start.getY() > inclusiveTopY) {
            return 0;
        }
        int placed = 0;
        for (int y = start.getY(); y <= inclusiveTopY; y++) {
            final BlockPos position = new BlockPos(start.getX(), y, start.getZ());
            if (level.getBlockEntity(position) == null) {
                placed += place(level, position, material.defaultBlockState());
            }
        }
        return placed;
    }

    private static int clearHeadroom(final ServerLevel level, final BlockPos first, final int height) {
        int changed = 0;
        for (int offset = 0; offset < height; offset++) {
            final BlockPos position = first.above(offset);
            if (level.getBlockEntity(position) == null) {
                changed += place(level, position, Blocks.AIR.defaultBlockState());
            }
        }
        return changed;
    }

    /** A stationary keep lookout has no wall patrol assignment. */
    public static boolean spawnLookout(final ServerLevel level, final BlockPos feet) {
        return spawnGuard(level, feet, Optional.empty());
    }

    private static boolean spawnGuard(final ServerLevel level, final BlockPos feet,
                                      final Optional<SettlementFortificationData.Layout> assignment) {
        if (!level.hasChunkAt(feet.offset(-1, 0, -1)) || !level.hasChunkAt(feet.offset(1, 0, 1))
            || !level.hasChunkAt(feet.offset(-1, 0, 1)) || !level.hasChunkAt(feet.offset(1, 0, -1))
            || !level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), net.minecraft.core.Direction.UP)) {
            return false;
        }
        final var guard = VillageGuardDuty.create(level, EntitySpawnReason.STRUCTURE);
        if (guard == null) return false;
        guard.snapTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, 0.0F, 0.0F);
        if (!level.noCollision(guard, guard.getBoundingBox())) return false;
        assignment.ifPresent(layout -> {
            guard.setHomeTo(layout.center(), (int) (layout.radius() * 1.5));
            guard.addTag(GUARD_CENTER_PREFIX + layout.encodedCenter());
            guard.addTag(GUARD_RADIUS_PREFIX + layout.radius());
        });
        return level.addFreshEntity(guard);
    }

    private static int spawnMissingGuards(
        final ServerLevel level,
        final BlockPos center,
        final LayoutPlan plan
    ) {
        final String centerTag = GUARD_CENTER_PREFIX + center.asLong();
        final int present = BoundedEntityQuery.collect(
            level, Mob.class,
            new AABB(center).inflate(plan.radius() + 8.0, 24.0, plan.radius() + 8.0),
            guard -> guard.entityTags().contains(GUARD_TAG) && guard.entityTags().contains(centerTag),
            plan.guardSpawns().size()
        ).size();
        int spawned = 0;
        for (int index = present; index < plan.guardSpawns().size(); index++) {
            final Offset offset = plan.guardSpawns().get(index);
            if (!level.hasChunkAt(center.offset(offset.x(), 0, offset.z()))) continue;
            final BlockPos position = surface(level, center.offset(offset.x(), 0, offset.z()));
            if (plan.kind() == SettlementKind.HUMAN) {
                if (spawnGuard(level, position, registeredLayout(level, center))) spawned++;
                continue;
            }
            final IronGolem guard = EntityTypes.IRON_GOLEM.create(level, EntitySpawnReason.STRUCTURE);
            if (guard == null) {
                continue;
            }
            guard.snapTo(position.getX() + 0.5, position.getY(), position.getZ() + 0.5, 0.0F, 0.0F);
            guard.setPlayerCreated(false);
            guard.setPersistenceRequired();
            guard.addTag(GUARD_TAG);
            guard.addTag(HOBGOBLIN_GUARD_TAG);
            guard.addTag(centerTag);
            guard.addTag(GUARD_RADIUS_PREFIX + plan.radius());
            if (level.addFreshEntity(guard)) {
                spawned++;
            }
        }
        return spawned;
    }

    private static int place(
        final ServerLevel level,
        final BlockPos position,
        final net.minecraft.world.level.block.state.BlockState state
    ) {
        if (level.getBlockState(position).equals(state)) {
            return 0;
        }
        if (isProtectedBlock(level, position)) {
            return 0;
        }
        level.setBlockAndUpdate(position, state);
        return 1;
    }

    private static BlockPos absolute(final BlockPos center, final Offset offset, final int y) {
        return new BlockPos(center.getX() + offset.x(), y, center.getZ() + offset.z());
    }

    private static BlockPos surface(final ServerLevel level, final BlockPos position) {
        return new BlockPos(position.getX(), surfaceY(level, position.getX(), position.getZ()), position.getZ());
    }

    private static int surfaceY(final ServerLevel level, final int x, final int z) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    public record FortificationResult(int blocksPlaced, int guardsSpawned, int gateColumns, int stairBlocks) {
    }
}
