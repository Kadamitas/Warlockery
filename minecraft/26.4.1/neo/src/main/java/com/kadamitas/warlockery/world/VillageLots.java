package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.world.VillageAssaultRules.SettlementKind;
import com.kadamitas.warlockery.world.VillageDistrictData.District;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/** Find a plot beside a village street. Survey the building and approach before touching either. */
final class VillageLots {
    private static final int REACH = 80;
    private static final int PLOT = 4;
    private static final int MAX_APPROACH = 32;
    private final ServerLevel level;
    private final BlockPos center;
    private final VillageStyle style;
    private final List<BoundingBox> buildings = new ArrayList<>();
    private final Map<BlockPos, @Nullable BlockPos> columns = new HashMap<>();
    private final Set<BlockPos> visited = new HashSet<>();
    private final ArrayDeque<Route> routes = new ArrayDeque<>();
    private final BoundingBox district;
    private final List<BlockPos> perimeter;
    private final boolean upgrading;
    private final Set<BlockPos> reserved = new HashSet<>();

    record Site(BlockPos center, Direction front) {}

    private record Route(BlockPos feet, @Nullable Route previous, int length, int cost) {}
    private record Lot(BlockPos center, Direction front, Route route, int score) {}

    private VillageLots(ServerLevel level, BlockPos center, VillageStyle style, @Nullable District previous) {
        this.level = level;
        this.center = center;
        this.style = style;
        var layout = SettlementFortificationRuntime.findRegisteredCenter(level, center, SettlementKind.HUMAN, 8)
            .flatMap(pos -> SettlementFortificationRuntime.registeredLayout(level, pos));
        district = layout.map(VillageLots::insideWalls).orElseGet(() -> new BoundingBox(center).inflatedBy(REACH));
        upgrading = previous != null || layout.isPresent() || LegacySiteKeys.villages(level).contains(center.asLong());
        perimeter = previous == null ? List.of() : previous.perimeter();
        // Keep the whole wall walk and old plots clear, including anything a player dismantled.
        for (BlockPos p : perimeter) reserve(p, 3);
        if (previous != null) {
            previous.shops().values().forEach(p -> reserve(p, PLOT));
            previous.church().ifPresent(p -> reserve(p, PLOT));
        }
    }

    private void reserve(BlockPos p, int radius) {
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) reserved.add(new BlockPos(p.getX() + x, 0, p.getZ() + z));
        }
    }

    private static BoundingBox insideWalls(SettlementFortificationData.Layout layout) {
        // Older districts have patrols and gates but no saved course. Stay within those limits.
        List<BlockPos> wall = new ArrayList<>(layout.patrol());
        wall.addAll(layout.gates());
        if (!wall.isEmpty()) {
            BoundingBox bounds = BoundingBox.encapsulatingPositions(wall).orElseThrow();
            if (bounds.getXSpan() > 6 && bounds.getZSpan() > 6) {
                return bounds.inflatedBy(-3, 0, -3);
            }
        }
        return new BoundingBox(layout.center()).inflatedBy(Math.max(0, layout.radius() - 5));
    }

    static @Nullable BlockPos place(ServerLevel level, StructureStart start, BlockPos center,
                                    VillageShops.Kind kind, VillageStyle style) {
        District previous = VillageDistrictData.get(level).find(start.getChunkPos().pack());
        Site lot = prepareSite(level, start, center, style, previous);
        if (lot == null) return null;
        if (!VillageShops.build(level, lot.center(), lot.front(), kind, style)) {
            // A cancelled entity spawn must not cause a second shop to appear on the next survey.
            Warlockery.LOGGER.warn("Could not move a resident into the {} at {}", kind, lot.center());
        }
        return lot.center();
    }

    static @Nullable Site prepareSite(ServerLevel level, StructureStart start, BlockPos center,
                                      VillageStyle style, @Nullable District previous) {
        if (previous != null && previous.walled() && previous.perimeter().isEmpty()
            && SettlementFortificationRuntime.registeredLayout(level, center).isEmpty()) return null;
        VillageLots search = new VillageLots(level, center, style, previous);
        search.frontages(start);
        Lot lot = search.findLot();
        if (lot == null) return null;
        search.prepare(lot);
        return new Site(lot.center(), lot.front());
    }

    private void frontages(StructureStart start) {
        int budget = 4096;
        for (var piece : start.getPieces()) {
            BoundingBox box = piece.getBoundingBox();
            if (piece instanceof PoolElementStructurePiece pool
                && pool.getElement().getProjection() == StructureTemplatePool.Projection.TERRAIN_MATCHING) {
                for (int x = box.minX(); x <= box.maxX() && budget > 0; x++) {
                    for (int z = box.minZ(); z <= box.maxZ() && budget > 0; z++) {
                        --budget;
                        streetAt(x, z, true);
                    }
                }
            } else {
                // A farm courtyard can look just like bare soil from above.
                buildings.add(box);
            }
        }
        if (routes.isEmpty() && !upgrading) {
            for (int x = -30; x <= 30; x++) {
                for (int z = -30; z <= 30; z++) streetAt(center.getX() + x, center.getZ() + z, false);
            }
        }
    }

    private void streetAt(int x, int z, boolean template) {
        if (!inside(x, z) || level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) return;
        BlockPos street = surface(x, z);
        BlockState road = level.getBlockState(street.below());
        if (!road.is(Blocks.DIRT_PATH) && !(template && (road.is(Blocks.GRAVEL) || road.is(Blocks.SANDSTONE)
            || road.is(Blocks.SMOOTH_SANDSTONE) || road.is(Blocks.CUT_SANDSTONE)
            || road.is(Blocks.CUT_RED_SANDSTONE) || road.is(BlockTags.PLANKS)))) return;
        columns.put(street.atY(0), null); // Do not bury this road under a shop.
        if (VillageWallSurvey.canClear(level.getBlockState(street))
            && VillageWallSurvey.canClear(level.getBlockState(street.above())) && visited.add(street.atY(0))) {
            routes.add(new Route(street, null, 0, 0));
        }
    }

    private boolean inside(int x, int z) {
        return x >= district.minX() && x <= district.maxX() && z >= district.minZ() && z <= district.maxZ()
            && Math.abs(x - center.getX()) <= REACH && Math.abs(z - center.getZ()) <= REACH
            && (reserved.isEmpty() || !reserved.contains(new BlockPos(x, 0, z)));
    }

    // Cache rejected columns as well as ground. A single tree may obstruct dozens of overlapping plots.
    private @Nullable BlockPos ground(BlockPos point) {
        BlockPos key = point.atY(0);
        if (!columns.containsKey(key)) columns.put(key, survey(key.getX(), key.getZ()));
        return columns.get(key);
    }

    private @Nullable BlockPos survey(int x, int z) {
        if (!inside(x, z) || level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) return null;
        for (BoundingBox box : buildings) if (box.intersects(x, z, x, z)) return null;
        BlockPos feet = surface(x, z);
        return feet.getY() >= level.getMinY() + 2 && soil(level.getBlockState(feet.below()))
            && VillageWallSurvey.canClear(level.getBlockState(feet)) ? feet : null;
    }

    // Grow short branches from all real streets together. Bends can follow a contour, pass behind
    // a house or reach a headland that has no straight line of sight to the original street.
    private @Nullable Lot findLot() {
        Lot best = null;
        int budget = 8192;
        while (!routes.isEmpty() && --budget >= 0) {
            Route route = routes.remove();
            if (best != null && route.length() > best.route().length() + 6) break;
            for (Direction out : Direction.Plane.HORIZONTAL) {
                boolean bend = route.previous() != null
                    && !route.feet().relative(out.getOpposite()).atY(0).equals(route.previous().feet().atY(0));
                if (!bend) {
                    Lot lot = assess(route, out);
                    if (lot != null && (best == null || lot.score() < best.score()) && safe(lot)) best = lot;
                }
                if (route.length() == MAX_APPROACH) continue;
                BlockPos next = route.feet().relative(out);
                if (visited.contains(next.atY(0))) continue;
                BlockPos ground = ground(next);
                if (ground == null) continue;
                // Keep the street landing intact. A low stair must never have two higher neighbours.
                int y = next.getY();
                boolean descending = route.previous() != null && route.previous().feet().getY() > y;
                if (route.previous() != null && !bend) {
                    y += Integer.signum(ground.getY() - y);
                    if (descending) y = Math.min(y, next.getY());
                }
                int fill = y - ground.getY();
                if (fill < -2 || fill > 2 || !safe(ground, y, 3)) continue;
                visited.add(next.atY(0));
                routes.add(new Route(next.atY(y), route, route.length() + 1,
                    route.cost() + 5 + Math.abs(fill) * 3 + (bend ? 4 : 0)));
            }
        }
        return best;
    }

    private @Nullable Lot assess(Route route, Direction out) {
        BlockPos site = route.feet().relative(out, PLOT + 1);
        int x = site.getX(), z = site.getZ();
        if (Math.abs(x - center.getX()) < 8 && Math.abs(z - center.getZ()) < 8
            || !inside(x - PLOT, z - PLOT) || !inside(x + PLOT, z + PLOT)) return null;
        for (Route step = route; step != null; step = step.previous()) {
            if (Math.abs(step.feet().getX() - x) <= PLOT && Math.abs(step.feet().getZ() - z) <= PLOT) return null;
        }
        int work = 0, relief = 0;
        for (int dx = -PLOT; dx <= PLOT; dx++) {
            for (int dz = -PLOT; dz <= PLOT; dz++) {
                BlockPos ground = ground(site.offset(dx, 0, dz));
                if (ground == null) return null;
                int fill = site.getY() - ground.getY();
                if (fill < -4 || fill > 5) return null;
                work += Math.abs(fill);
                relief = Math.max(relief, Math.abs(fill));
            }
        }
        int score = Math.abs(x - center.getX()) + Math.abs(z - center.getZ())
            + route.cost() + work / 2 + relief * 6;
        return new Lot(site, out.getOpposite(), route, score);
    }

    private BlockPos surface(int x, int z) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos feet = new BlockPos(x, y, z);
        return level.getBlockState(feet.below()).is(Blocks.SNOW) ? feet.below() : feet;
    }

    private static boolean soil(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.COARSE_DIRT)
            || state.is(Blocks.PODZOL) || state.is(Blocks.ROOTED_DIRT) || state.is(Blocks.SNOW_BLOCK)
            || state.is(Blocks.CLAY) || state.is(Blocks.MYCELIUM) || state.is(Blocks.MOSS_BLOCK)
            || state.is(Blocks.GRAVEL) || state.is(Blocks.SAND) || state.is(Blocks.RED_SAND)
            || state.is(Blocks.SANDSTONE) || state.is(Blocks.RED_SANDSTONE) || state.is(Blocks.TERRACOTTA)
            || state.is(BlockTags.BADLANDS_TERRACOTTA) || state.is(BlockTags.BASE_STONE_OVERWORLD);
    }

    // For a saved loop the building and approach must stay inside the actual turns.
    // The route is connected and cannot cross the buffer, so one crossing count suffices.
    private boolean insideSavedWall(int x, int z) {
        if (perimeter.isEmpty()) return true;
        boolean inside = false;
        BlockPos last = perimeter.getLast();
        for (BlockPos p : perimeter) {
            if ((p.getZ() > z) != (last.getZ() > z) && p.getX() > x) inside = !inside;
            last = p;
        }
        return inside;
    }

    private boolean safe(Lot lot) {
        int x = lot.center().getX(), y = lot.center().getY(), z = lot.center().getZ();
        if (!insideSavedWall(x, z) || y + 10 > level.getMaxY() || y < level.getMinY() + 2
            || !VillageWallSurvey.loaded(level, x - 6, z - 6, x + 6, z + 6)) return false;
        // Keep adjacent roofs, cultivated fields and the open water line clear of a cut.
        for (int delta = upgrading ? -PLOT - 1 : -PLOT; delta <= PLOT; delta++) {
            for (Direction edge : Direction.Plane.HORIZONTAL) {
                BlockPos rim = lot.center().relative(edge, PLOT + 1).relative(edge.getClockWise(), delta);
                BlockPos feet = surface(rim.getX(), rim.getZ());
                BlockState base = level.getBlockState(feet.below());
                if (upgrading && !clearVerge(feet, y)) return false;
                if (base.is(Blocks.WATER)) {
                    if (feet.getY() > y) return false;
                } else if (!soil(base) && !base.is(Blocks.DIRT_PATH) && !base.is(Blocks.CUT_SANDSTONE)
                    && !base.is(Blocks.SMOOTH_SANDSTONE) && !base.is(Blocks.CUT_RED_SANDSTONE)
                    && !(base.is(BlockTags.PLANKS) && visited.contains(feet.atY(0)))) return false;
            }
        }
        AABB bounds = new AABB(x - PLOT, y - 5, z - PLOT, x + PLOT + 1, y + 10, z + PLOT + 1);
        if (!level.getEntities((Entity) null, bounds, Entity::isAlive).isEmpty()) return false;
        for (int dx = -PLOT; dx <= PLOT; dx++) {
            for (int dz = -PLOT; dz <= PLOT; dz++) {
                BlockPos ground = ground(lot.center().offset(dx, 0, dz));
                if (ground == null || !safe(ground, y, 10)) return false;
            }
        }
        for (Route step = lot.route(); step.previous() != null; step = step.previous()) {
            BlockPos feet = step.feet();
            if (!VillageWallSurvey.loaded(level, feet.getX() - 1, feet.getZ() - 1, feet.getX() + 1, feet.getZ() + 1)
                || !level.getEntities((Entity) null, new AABB(feet).inflate(0, 2, 0), Entity::isAlive).isEmpty()) return false;
            if (upgrading) {
                for (Direction direction : Direction.Plane.HORIZONTAL) {
                    BlockPos neighbor = feet.relative(direction);
                    if (!clearVerge(surface(neighbor.getX(), neighbor.getZ()), feet.getY())) return false;
                }
            }
        }
        return true;
    }

    // An apparently bare roof or lawn may be part of a player build. On upgrades check
    // the edge of the excavation and hidden courses below it before changing any block.
    private boolean clearVerge(BlockPos feet, int y) {
        for (int h = Math.min(feet.getY(), y) - 2; h <= Math.max(feet.getY() + 1, y + 2); h++) {
            BlockPos pos = feet.atY(h);
            BlockState state = level.getBlockState(pos);
            if (VillageWallSurvey.canClear(state) || soil(state)) continue;
            if (h == feet.getY() - 1 && (state.is(Blocks.DIRT_PATH) || visited.contains(feet.atY(0))
                && (state.is(Blocks.SMOOTH_SANDSTONE) || state.is(Blocks.CUT_SANDSTONE)
                    || state.is(Blocks.CUT_RED_SANDSTONE) || state.is(BlockTags.PLANKS)))) continue;
            return false;
        }
        return true;
    }

    private boolean naturalGround(BlockPos ground, BlockPos footing) {
        BlockState surface = level.getBlockState(ground.below());
        if (surface.is(BlockTags.BASE_STONE_OVERWORLD)
            || level.getBlockState(ground.below(2)).is(BlockTags.BASE_STONE_OVERWORLD)
            || style != VillageStyle.DESERT && style != VillageStyle.BADLANDS
                && (surface.is(BlockTags.BADLANDS_TERRACOTTA) || surface.is(Blocks.TERRACOTTA)
                    || surface.is(Blocks.SANDSTONE) || surface.is(Blocks.RED_SANDSTONE))) return false;
        for (int i = 0; i < 3; i++) {
            BlockPos pos = footing.below(i);
            if (!soil(level.getBlockState(pos)) || !MagicBlockProtection.accessible(level, pos, null)
                || level.getBlockEntity(pos) != null) return false;
        }
        return true;
    }

    private boolean safe(BlockPos ground, int y, int height) {
        // For a cut, inspect the block *under the new floor*, not just the old surface crust.
        BlockPos footing = ground.atY(Math.min(ground.getY() - 1, y - 2));
        if (footing.getY() <= level.getMinY() || y + height > level.getMaxY()) return false;
        if (upgrading && !naturalGround(ground, footing)) return false;
        BlockState base = level.getBlockState(footing);
        if (!soil(base) || !base.isFaceSturdy(level, footing, Direction.UP)
            || !level.getBlockState(footing.below()).isFaceSturdy(level, footing.below(), Direction.UP)) return false;
        for (int h = Math.min(y - 1, ground.getY()); h < Math.max(ground.getY() + 2, y + height); h++) {
            BlockPos pos = ground.atY(h);
            BlockState state = level.getBlockState(pos);
            if ((h < ground.getY() ? !soil(state) : !VillageWallSurvey.canClear(state))
                || !MagicBlockProtection.accessible(level, pos, null)
                || !state.isAir() && SettlementFortificationRuntime.isProtectedBlock(level, pos)) return false;
        }
        return true;
    }

    private void prepare(Lot lot) {
        for (int dx = -PLOT; dx <= PLOT; dx++) {
            for (int dz = -PLOT; dz <= PLOT; dz++) {
                boolean edge = Math.max(Math.abs(dx), Math.abs(dz)) == PLOT;
                terrace(lot.center().offset(dx, 0, dz), 10, edge ? style.trim() : style.planks());
            }
        }
        BlockPos next = lot.center().relative(lot.front(), PLOT);
        for (Route step = lot.route(); step.previous() != null; step = step.previous()) {
            BlockPos feet = step.feet();
            BlockPos previous = step.previous().feet();
            BlockPos higher = next.getY() > feet.getY() ? next : previous.getY() > feet.getY() ? previous : null;
            boolean levelPath = next.getY() == feet.getY() && previous.getY() == feet.getY();
            terrace(feet, 3, levelPath && style != VillageStyle.DESERT && style != VillageStyle.BADLANDS
                ? Blocks.DIRT_PATH.defaultBlockState() : style.trim());
            if (higher != null) {
                Direction up = Direction.getApproximateNearest(higher.getX() - feet.getX(), 0, higher.getZ() - feet.getZ());
                level.setBlock(feet, style.stairs().setValue(BlockStateProperties.HORIZONTAL_FACING, up), Block.UPDATE_CLIENTS);
            }
            next = feet;
        }
    }

    private void terrace(BlockPos feet, int height, BlockState floor) {
        BlockPos ground = columns.get(feet.atY(0));
        int y = feet.getY();
        for (int h = Math.min(y, ground.getY()); h < Math.max(ground.getY() + 2, y + height); h++) {
            BlockPos pos = ground.atY(h);
            if (!level.isEmptyBlock(pos)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        // Fill every column, including the interior, right down to its surveyed bearing layer.
        for (int h = ground.getY(); h < y - 1; h++) level.setBlock(ground.atY(h), style.wall(), Block.UPDATE_CLIENTS);
        level.setBlock(feet.below(), floor, Block.UPDATE_CLIENTS);
    }
}
