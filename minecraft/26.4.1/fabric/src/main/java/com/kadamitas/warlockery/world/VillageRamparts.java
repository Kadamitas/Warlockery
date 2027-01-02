package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.world.SettlementFortificationData.Layout;
import com.kadamitas.warlockery.world.SettlementFortificationRuntime.FortificationResult;
import com.kadamitas.warlockery.world.VillageAssaultRules.SettlementKind;
import com.kadamitas.warlockery.world.VillageWallSurvey.Ground;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** A curtain wall around the district, with an inward walk and vaulted road crossings. */
final class VillageRamparts {
    private static final int MARGIN = 10;
    private static final int WIDTH = 4;
    private static final int HEIGHT = 6;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private final ServerLevel level;
    private final VillageStyle style;
    private final VillageWallSurvey terrain;
    private final List<Section> circuit = new ArrayList<>();
    private final List<BlockPos> gates = new ArrayList<>();
    private final List<BlockPos> patrol = new ArrayList<>();
    private final List<BlockPos> sentries = new ArrayList<>();
    private final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
    private int stairs;

    private final Map<BlockPos, Section> owners = new HashMap<>();

    private VillageRamparts(final ServerLevel level, final BlockPos center,
                            final int x0, final int z0, final int x1, final int z1, List<BoundingBox> roads) {
        this.level = level;
        style = VillageStyle.at(level, center);
        int margin = SettlementFortificationRules.SURVEY_MARGIN + WIDTH;
        terrain = new VillageWallSurvey(level, x0 - margin, z0 - margin, x1 + margin, z1 + margin, roads);
        for (var post : new VillageWallRoute(terrain, x0, z0, x1, z1).trace()) {
            Section section = new Section(post);
            circuit.add(section);
            owners.put(section.origin, section);
        }
        // Reserve every outside column before widening the walk. At a bend the nearest
        // section owns each inside column, so an adjoining deck cannot erase the parapet.
        for (int depth = 0; depth < WIDTH; depth++) {
            for (Section section : circuit) {
                for (int along = 0; along < section.width; along++) {
                    BlockPos column = section.at(along, depth);
                    if (owners.putIfAbsent(column, section) == null) {
                        terrain.at(column).ifPresent(ground -> {
                            if (ground.y() <= section.outer.y() + 3) {
                                section.height = Math.max(section.height, ground.y() + HEIGHT - 1);
                            }
                        });
                    }
                }
            }
        }
    }

    static Optional<FortificationResult> surround(final ServerLevel level, final BlockPos center,
                                                 final int minX, final int minZ, final int maxX, final int maxZ) {
        return surround(level, center, minX, minZ, maxX, maxZ, List.of(), new ArrayList<>());
    }

    static Optional<FortificationResult> surround(final ServerLevel level, final BlockPos center,
                                                 final int minX, final int minZ, final int maxX, final int maxZ,
                                                 List<BoundingBox> roads, List<BlockPos> perimeter) {
        final int margin = SettlementFortificationRules.SURVEY_MARGIN;
        if (minX > maxX || minZ > maxZ) return Optional.empty();
        final int x0 = Math.min(minX, center.getX());
        final int z0 = Math.min(minZ, center.getZ());
        final int x1 = Math.max(maxX, center.getX());
        final int z1 = Math.max(maxZ, center.getZ());
        final long reach = margin + Math.max(
            Math.max((long) center.getX() - x0, (long) x1 - center.getX()),
            Math.max((long) center.getZ() - z0, (long) z1 - center.getZ()));
        if (reach > SettlementFortificationRules.MAX_DISTRICT_REACH ||
            !VillageWallSurvey.loaded(level, x0 - margin, z0 - margin, x1 + margin, z1 + margin)) {
            return Optional.empty();
        }
        final VillageRamparts wall = new VillageRamparts(level, center, x0, z0, x1, z1, roads);
        final var result = wall.build(center, (int) reach);
        if (result.isPresent()) {
            for (Section section : wall.circuit) perimeter.add(section.origin.above(section.height));
        }
        return result;
    }

    private Optional<FortificationResult> build(final BlockPos center, final int radius) {
        final int count = circuit.size();
        if (count < 12 || owners.size() < count) return Optional.empty();
        final int[] heights = SettlementFortificationRules.walkHeights(
            circuit.stream().mapToInt(s -> s.height).toArray());
        for (int i = 0; i < count; i++) {
            final Section s = circuit.get(i);
            s.height = heights[i];
            if (!s.supported(s.outer) || owners.get(s.origin) != s
                || s.origin.distManhattan(circuit.get((i + 1) % count).origin) != 1) return Optional.empty();
        }
        for (int i = 0; i < count; i++) {
            if (!circuit.get(i).corner) continue;
            int end = i + 1;
            while (end < count && !circuit.get(end).corner) end++;
            chooseEntrances(circuit.subList(i + 1, end));
        }
        if (circuit.stream().filter(s -> s.gate).count() < 3) return Optional.empty();

        final List<BlockPos> corners = circuit.stream().filter(s -> s.corner).map(s -> s.origin).toList();
        int high = level.getMinY();
        boolean needsStairs = true;
        int guardDistance = 0;
        for (int i = 0; i < count; i++) {
            final Section s = circuit.get(i);
            final Section left = circuit.get(Math.floorMod(i - 1, count));
            final Section right = circuit.get((i + 1) % count);
            if (s.corner) {
                needsStairs = true;
            }
            high = Math.max(high, s.height);
            s.construct(i, left, right);
            if (s.corner) {
                s.tower();
                continue;
            }
            if (!s.gate) guardDistance++;
            if (needsStairs && s.straight(right, 1) && !left.corner && !s.gate && !right.corner && !right.gate && !left.gate
                && right.height == s.height && s.walkable() && right.walkable() && access(s, right)) {
                needsStairs = false;
            }
            if (left.corner || right.corner || !left.walkable() || !s.walkable() || !right.walkable()
                || left.height > s.height || right.height > s.height) continue;
            final BlockPos feet = s.at(0, 2).above(s.height + 1);
            // A tower occupies four inward columns. Keep a guard's full width clear of its
            // ladder and gallery posts, even when the deck turns immediately after the corner.
            if (corners.stream().anyMatch(p -> Math.abs(p.getX() - feet.getX()) <= WIDTH
                && Math.abs(p.getZ() - feet.getZ()) <= WIDTH)) continue;
            if (patrol.isEmpty() || patrol.getLast().distSqr(feet) >= 64) patrol.add(feet);
            if (guardDistance > 200) {
                sentries.add(feet);
                guardDistance = 0;
            }
        }
        // A sloping stretch can finish before reaching another level firing point.
        if (guardDistance > 200 && !patrol.isEmpty()) sentries.add(patrol.getLast());
        // Every parapet must have continuous masonry down to its footing or an operable gate.
        for (Section section : circuit) {
            if (section.gate) continue;
            for (int y = section.outer.foot(); y <= section.height; y++) {
                BlockState state = blocks.get(section.origin.above(y));
                if (state == null || state.isAir()) return Optional.empty();
            }
        }
        // Nothing is changed until the complete plan, including headroom, passes this check.
        if (gates.isEmpty() || blocks.keySet().stream().anyMatch(p -> !available(p))) {
            return Optional.empty();
        }
        int placed = 0;
        for (final var entry : blocks.entrySet()) {
            if (level.setBlock(entry.getKey(), entry.getValue(), FLAGS)) placed++;
        }
        final Layout layout = new Layout(center.asLong(), SettlementKind.HUMAN, radius, high,
            gates, patrol, sentries, stairs);
        SettlementFortificationData.get(level).mark(layout);
        final int guards = SettlementFortificationRuntime.reinforce(level, layout);
        return Optional.of(new FortificationResult(placed, guards, gates.size(), stairs));
    }

    private boolean available(BlockPos pos) {
        if (!MagicBlockProtection.accessible(level, pos, null) || level.getBlockEntity(pos) != null) return false;
        BlockState state = level.getBlockState(pos);
        return VillageWallSurvey.canClear(state) || VillageWallSurvey.water(state);
    }

    /** Prefer a three-wide passage over a street, with a supported jamb on each side. */
    private void chooseEntrances(final List<Section> side) {
        int chosen = -1;
        int best = Integer.MAX_VALUE;
        for (int i = 2; i < side.size() - 2; i++) {
            final Section s = side.get(i);
            if (!s.straight(side.get(i - 2), -2) || !s.straight(side.get(i + 2), 2)
                || !s.passable() || !side.get(i - 1).passable() || !side.get(i + 1).passable()) continue;
            int distance = Math.abs(side.size() / 2 - i);
            for (int depth = 0; depth < MARGIN; depth++) {
                final Ground ground = terrain.at(s.at(0, depth)).orElse(null);
                if (ground == null || ground.wet()) break;
                if (ground.road()) {
                    distance -= side.size() * (depth < WIDTH ? 2 : 1);
                    break;
                }
            }
            if (distance < best) {
                chosen = i;
                best = distance;
            }
        }
        if (chosen >= 0) {
            for (int i = chosen - 1; i <= chosen + 1; i++) side.get(i).gate = true;
        }
    }

    private final class Section {
        private final BlockPos origin;
        private final Direction face;
        private final boolean corner;
        private final int width;
        private int height;
        private final Ground outer;
        private boolean gate;

        Section(VillageWallRoute.Post post) {
            origin = post.column();
            face = post.face();
            corner = post.corner();
            width = corner ? WIDTH : 1;
            outer = post.ground();
            height = outer.y() + HEIGHT - 1;
        }

        boolean straight(Section other, int offset) {
            return face == other.face && at(offset, 0).equals(other.origin);
        }

        BlockPos at(final int along, final int depth) {
            return origin.relative(face.getClockWise(), along).relative(face.getOpposite(), depth);
        }

        private boolean supported(final Ground g) {
            return g != null && g.accepts(height + 3) && height >= g.y() + 2;
        }

        boolean walkable() {
            for (int depth = 1; depth < WIDTH; depth++) {
                if (!supported(terrain.at(at(0, depth)).orElse(null))) return false;
            }
            return true;
        }

        boolean passable() {
            int last = 0;
            for (int depth = -1; depth <= WIDTH + 1; depth++) {
                final Ground ground = terrain.at(at(0, depth)).orElse(null);
                if (ground == null || ground.wet() || depth >= 0 && Math.abs(ground.y() - last) > 1
                    || depth >= 0 && depth < WIDTH && (!supported(ground)
                        || owners.get(at(0, depth)) != this || height - ground.y() < 4)) return false;
                last = ground.y();
            }
            return true;
        }

        void construct(final int index, final Section left, final Section right) {
            final boolean pier = !gate && (left.gate || right.gate || index % 8 == 0);
            for (int along = 0; along < width; along++) {
                for (int depth = 0; depth < WIDTH; depth++) {
                    final BlockPos p = at(along, depth);
                    final Ground ground = terrain.at(p).orElse(null);
                    if (owners.get(p) != this || !supported(ground)) continue;
                    final boolean outer = depth == 0 || corner && along == 0;
                    if (ground.road()) {
                        for (int y = ground.bed(); y < ground.y() - 1; y++) put(p.above(y), style.wall());
                    }
                    if (gate && depth == 0) {
                        final BlockPos entry = p.above(ground.y());
                        put(entry, style.gate().setValue(FenceGateBlock.FACING, face)
                            .setValue(FenceGateBlock.OPEN, true));
                        gates.add(entry);
                    }
                    if (gate) {
                        clear(p, ground.y() + (gate && depth == 0 ? 1 : 0), height - 2);
                        if (gate && (depth == 0 || depth == WIDTH - 1) && (!left.gate || !right.gate)) {
                            final Direction towardPost = !left.gate ? face.getCounterClockWise() : face.getClockWise();
                            put(p.above(height - 2), style.stairs().setValue(StairBlock.FACING, towardPost)
                                .setValue(StairBlock.HALF, Half.TOP));
                        }
                    } else {
                        for (int y = ground.foot(); y < height - 1; y++) {
                            final boolean band = y == ground.y() || pier && (outer || depth == WIDTH - 1);
                            put(p.above(y), band ? style.trim() : style.wall());
                        }
                    }
                    put(p.above(height - 1), gate ? style.log() : style.trim());
                    put(p.above(height), outer ? style.trim() : style.planks());
                    clear(p, height + 1, height + 3);
                    if (outer) {
                        put(p.above(height + 1), pier || index % 2 == 0 ? style.wall() : style.slab());
                        if (pier) {
                            put(p.above(height + 2), style.accent());
                            put(p.above(height + 3), Blocks.LANTERN.defaultBlockState());
                        }
                    }
                }
            }
        }

        /** The corner walk runs under the lookout. A ladder connects both decks inside the masonry. */
        void tower() {
            if (outer.road()) return;
            for (int i = -2; i <= 4; i++) {
                for (int k = -2; k <= 4; k++) {
                    final Ground g = terrain.at(at(i, k)).orElse(null);
                    if (g == null || g.road() || !g.accepts(height + 13)
                        || g.y() > height - 2) return;
                }
            }
            final int gallery = height + 5;
            for (int i = -3; i <= 3; i++) {
                for (int k = -3; k <= 3; k++) {
                    final int distance = Math.max(Math.abs(i), Math.abs(k));
                    final boolean diagonal = Math.abs(i) == Math.abs(k);
                    final BlockPos p = at(i + 1, k + 1);
                    final Direction inward = Math.abs(i) > Math.abs(k)
                        ? (i < 0 ? face.getClockWise() : face.getCounterClockWise())
                        : (k < 0 ? face.getOpposite() : face);
                    if (distance <= 2) {
                        if (distance == 2 && diagonal) {
                            final int floor = terrain.at(p).orElseThrow().foot();
                            for (int y = floor; y < gallery; y++) {
                                put(p.above(y), y <= height ? style.trim() : style.log());
                            }
                        }
                        put(p.above(gallery), distance == 2 ? style.trim() : style.planks());
                        clear(p, gallery + 1, gallery + 4);
                        if (distance == 2) {
                            if (diagonal) {
                                for (int y = gallery + 1; y <= gallery + 4; y++) put(p.above(y), style.log());
                            } else {
                                put(p.above(gallery + 1), style.wall());
                                if (i == 0 || k == 0) put(p.above(gallery + 2), style.slab());
                                put(p.above(gallery + 4), style.trim());
                            }
                        }
                    } else if (!diagonal) {
                        put(p.above(gallery), style.stairs().setValue(StairBlock.FACING, inward)
                            .setValue(StairBlock.HALF, Half.TOP));
                    }
                    final int roof = gallery + 8 - distance;
                    if (distance < 3) put(p.above(roof - 1), style.roof());
                    put(p.above(roof), diagonal ? style.roof() : style.stairs().setValue(StairBlock.FACING, inward));
                }
            }
            final BlockPos shaft = at(1, 1);
            for (int y = height + 1; y <= gallery; y++) {
                put(at(0, 1).above(y), style.trim());
                put(shaft.above(y), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, face.getClockWise()));
            }
            put(at(2, 2).above(gallery + 1), style.fence());
            put(at(2, 2).above(gallery + 2), Blocks.LANTERN.defaultBlockState());
            // The lower landing can end over open air on a slope. All four posts fit
            // on the gallery, clear of the central ladder and corner lantern.
            sentries.add(at(0, 0).above(gallery + 1));
            sentries.add(at(2, 0).above(gallery + 1));
            sentries.add(at(2, 1).above(gallery + 1));
            sentries.add(at(1, 2).above(gallery + 1));
        }
    }

    /** A pair of inward stair flights, accepted only when both land on dry, unobstructed ground. */
    private boolean access(final Section a, final Section b) {
        final List<Section> pair = List.of(a, b);
        int foot = WIDTH;
        for (; foot < MARGIN; foot++) {
            final int top = a.height - (foot - WIDTH);
            boolean landed = true;
            for (final Section s : pair) {
                final Ground ground = terrain.at(s.at(0, foot)).orElse(null);
                if (owners.containsKey(s.at(0, foot)) || ground == null || ground.road() || ground.wet() || !ground.accepts(top + 3)
                    || ground.y() > top) return false;
                landed &= ground.y() == top;
            }
            if (landed) break;
        }
        if (foot == MARGIN) return false;
        for (final Section s : pair) {
            for (int d = WIDTH; d <= foot; d++) {
                final BlockPos column = s.at(0, d);
                final int top = a.height - (d - WIDTH);
                final Ground ground = terrain.at(column).orElseThrow();
                for (int y = ground.y(); y < top; y++) put(column.above(y), style.wall());
                put(column.above(top), style.stairs().setValue(StairBlock.FACING, a.face));
                clear(column, top + 1, top + 3);
                stairs++;
            }
        }
        return true;
    }

    private void clear(final BlockPos column, final int bottom, final int top) {
        for (int y = bottom; y <= top; y++) {
            final BlockPos p = column.above(y);
            if (!level.getBlockState(p).isAir()) put(p, Blocks.AIR.defaultBlockState());
        }
    }

    private void put(final BlockPos p, final BlockState state) {
        blocks.put(p, state);
    }
}
