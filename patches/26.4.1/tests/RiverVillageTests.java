package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.world.VillageRiverPort.Channel;
import com.kadamitas.warlockery.world.VillageRiverPort.Site;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** The full crossing exceeds the empty test template. Use an empty patch of sky on the test server only. */
public final class RiverVillageTests {
    private RiverVillageTests() {}

    private static final class Banks implements AutoCloseable {
        final GameTestHelper helper;
        final ServerLevel level;
        final Channel river;
        final List<BlockPos> gates;
        final int y;
        final BlockPos low, high;
        static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

        Banks(GameTestHelper helper, Direction across, int width, int rise) {
            this.helper = helper;
            level = helper.getLevel();
            helper.assertTrue(level.getServer() instanceof GameTestServer, "Use an isolated GameTest server");
            y = level.getMaxY() - 52;
            river = new Channel(helper.absolutePos(new BlockPos(15, 0, 15)).atY(y).relative(across, -width / 2),
                across, width);
            var a = river.at(-29, y - 4, -24);
            var b = river.at(29, y + 45, width + 23);
            low = new BlockPos(Math.min(a.getX(), b.getX()), a.getY(), Math.min(a.getZ(), b.getZ()));
            high = new BlockPos(Math.max(a.getX(), b.getX()), b.getY(), Math.max(a.getZ(), b.getZ()));
            for (int x = low.getX() >> 4; x <= high.getX() >> 4; ++x) {
                for (int z = low.getZ() >> 4; z <= high.getZ() >> 4; ++z) level.getChunk(x, z);
            }
            for (int x = -29; x <= 29; x++) {
                for (int z = -24; z < width + 24; z++) {
                    BlockPos p = river.at(x, y, z);
                    helper.assertTrue(level.getHeight(Heightmap.Types.WORLD_SURFACE, p.getX(), p.getZ()) <= y - 4,
                        "Test airspace is occupied");
                }
            }
            for (int x = -29; x <= 29; x++) {
                for (int z = -24; z < width + 24; z++) {
                    boolean water = z >= 0 && z < width;
                    int top = water ? y - 2 : y + (z < width ? 0 : Math.min(rise, (z - width) / 3));
                    for (int h = top - 2; h <= top; ++h) {
                        put(x, h, z, water ? Blocks.GRAVEL : h == top ? Blocks.GRASS_BLOCK : Blocks.DIRT);
                    }
                    if (water) {
                        put(x, y - 1, z, Blocks.WATER);
                        put(x, y, z, Blocks.WATER);
                    }
                }
            }
            gates = List.of(river.at(-1, y + 1, -21), river.at(0, y + 1, -21), river.at(1, y + 1, -21));
            for (BlockPos p : gates) {
                level.setBlock(p, Blocks.OAK_FENCE_GATE.defaultBlockState()
                    .setValue(FenceGateBlock.FACING, across).setValue(FenceGateBlock.OPEN, true), FLAGS);
            }
        }

        void put(int x, int h, int z, Block block) {
            level.setBlock(river.at(x, h, z), block.defaultBlockState(), FLAGS);
        }

        BlockState at(int x, int h, int z) {
            return level.getBlockState(river.at(x, h, z));
        }

        VillageWallSurvey survey(List<BoundingBox> roads) {
            return new VillageWallSurvey(level, low.getX(), low.getZ(), high.getX(), high.getZ(), roads);
        }

        Site generate() {
            var result = VillageRiverPort.place(level, gates.get(1), gates, List.of());
            helper.assertTrue(result.isPresent(), "The gate has a clear, connected river crossing");
            Site site = result.orElseThrow();
            helper.assertTrue(river.equals(site.river()), "Expected the crossing facing the gate, got " + site.river());
            for (BlockPos p : gates) helper.assertTrue(level.getBlockState(p).is(Blocks.OAK_FENCE_GATE), "Lost a gate");
            return site;
        }

        void checkBridge(Site site) {
            for (int x = -1; x <= 1; x++) {
                for (int z = site.first(); z <= site.last(); z++) {
                    int floor = site.pavement(z);
                    var tile = at(x, floor, z);
                    boolean step = z <= -3 || z >= river.span() + 2;
                    if (step) {
                        var up = z < 0 ? river.across() : river.across().getOpposite();
                        helper.assertTrue(tile.is(Blocks.POLISHED_DEEPSLATE_STAIRS) && tile.getValue(StairBlock.FACING) == up,
                            "Missing or reversed step at " + x + ", " + z);
                    } else {
                        helper.assertTrue(tile.is(Blocks.POLISHED_DEEPSLATE), "Broken deck at " + x + ", " + z);
                    }
                    for (int h = 1; h <= 2; ++h) {
                        helper.assertTrue(at(x, floor + h, z).isAir(), "Blocked road at " + x + ", " + z);
                    }
                }
                for (int end : new int[]{site.first(), site.last()}) {
                    BlockPos toe = river.at(x, 0, end + Integer.signum(end));
                    int next = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, toe.getX(), toe.getZ());
                    helper.assertTrue(Math.abs(site.pavement(end) + 0.5 - next) <= 0.5, "Jump at end of stairs");
                }
            }
            for (int x = -7; x <= 7; ++x) {
                for (int z = river.span() / 2 - 2; z <= river.span() / 2 + 2; z++) {
                    helper.assertTrue(at(x, y, z).is(Blocks.WATER), "Blocked boat lane");
                    for (int h = 1; h <= 4; h++) helper.assertTrue(at(x, y + h, z).isAir(), "Low arch");
                }
            }
            for (int end : new int[]{-3, river.span() + 2}) {
                for (int h = 1; h <= 5; h++) {
                    helper.assertTrue(at(3, site.deck() + h, end).is(Blocks.LADDER), "Broken lookout ladder");
                }
                helper.assertTrue(at(0, site.deck() + 23, end).is(Blocks.HONEYCOMB_BLOCK), "Missing spire");
            }
            helper.assertTrue(at(0, y, -20).is(Blocks.DIRT_PATH), "The trail must reach the village gate");
            for (BlockPos p : BlockPos.betweenClosed(low, high)) {
                BlockState state = level.getBlockState(p);
                if (!state.isAir()) helper.assertTrue(state.canSurvive(level, p), "Unsupported " + state + " at " + p);
            }
        }

        @Override
        public void close() {
            for (BlockPos p : BlockPos.betweenClosed(low, high)) {
                if (!level.getBlockState(p).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
            }
        }
    }

    public static void crossing(GameTestHelper helper) {
        try (var b = new Banks(helper, Direction.SOUTH, 20, 0)) {
            var site = b.generate();
            b.checkBridge(site);
            for (boolean far : new boolean[]{false, true}) {
                int x = far ? -12 : 12;
                int bank = b.river.end(far, 1);
                int door = b.river.end(far, 6);
                helper.assertTrue(b.at(x, b.y + 1, bank).is(Blocks.SPRUCE_PLANKS), "Missing wharf");
                helper.assertTrue(b.at(x, b.y + 2, door).is(Blocks.SPRUCE_DOOR)
                    && b.at(x, b.y + 3, door).is(Blocks.SPRUCE_DOOR), "Incomplete cottage entrance");
                for (int d = 1; d <= 5; d++) {
                    helper.assertTrue(b.at(x, b.y + 2, b.river.end(far, d)).isAir(), "Walkway blocked");
                }
                helper.assertTrue(b.at(x - 3, b.y + 6, b.river.end(far, 11)).is(Blocks.LADDER), "Loft sealed");
            }
            helper.assertTrue(VillageRiverPort.place(b.level, b.gates.get(1), b.gates, List.of()).isEmpty(),
                "A second pass must not displace the crossing");
        }
        helper.succeed();
    }

    public static void hillside(GameTestHelper helper) {
        try (var b = new Banks(helper, Direction.EAST, 38, 3)) {
            var site = b.generate();
            b.checkBridge(site);
            helper.assertTrue(-site.first() > site.last() - b.river.span() + 1, "Unequal banks need unequal stairs");
        }
        helper.succeed();
    }

    public static void obstruction(GameTestHelper helper) {
        try (var b = new Banks(helper, Direction.SOUTH, 20, 0)) {
            var site = new Site(b.river, b.y + 10, -12, 31, true);
            b.put(0, b.y + 1, 25, Blocks.CHEST);
            helper.assertFalse(new RiverBridge(b.level, b.survey(List.of()), site).build(Set.of()), "Chest in stairway");
            helper.assertTrue(b.at(0, b.y + 1, 25).is(Blocks.CHEST), "Container changed");
            b.put(0, b.y + 1, 25, Blocks.AIR);
            b.put(0, b.y, -5, Blocks.GRAVEL);
            var road = BoundingBox.fromCorners(b.river.at(-2, b.y, -5), b.river.at(2, b.y, -5));
            helper.assertFalse(new RiverBridge(b.level, b.survey(List.of(road)), site).build(Set.of()), "Existing road");
            helper.assertTrue(b.at(0, b.y, -5).is(Blocks.GRAVEL), "Road changed");
            helper.assertTrue(b.at(0, b.y, 0).is(Blocks.WATER) && b.at(0, site.deck(), 10).isAir(),
                "A rejected bridge left a partial pier or deck");
        }
        helper.succeed();
    }

    public static void foundations(GameTestHelper helper) {
        try (var b = new Banks(helper, Direction.SOUTH, 20, 0)) {
            var site = new Site(b.river, b.y + 10, -12, 31, true);
            b.put(0, b.y - 1, -5, Blocks.AIR);
            helper.assertFalse(new RiverBridge(b.level, b.survey(List.of()), site).build(Set.of()),
                "A lawn over a cellar cannot support a pier");
            helper.assertTrue(b.at(0, b.y + 1, -5).isAir() && b.at(0, b.y - 1, -5).isAir(),
                "Change to a buried room");
            b.put(0, b.y - 1, -5, Blocks.DIRT);
            var post = b.river.at(5, 0, -3);
            helper.assertFalse(new RiverBridge(b.level, b.survey(List.of()), site).build(Set.of(post)),
                "A pennant must not block the reserved way");
            helper.assertTrue(b.at(0, b.y, 0).is(Blocks.WATER), "Partial bridge over reserved approach");
        }
        helper.succeed();
    }

    public static void towpath(GameTestHelper helper) {
        try (var b = new Banks(helper, Direction.SOUTH, 11, 0)) {
            for (int x = -29; x <= 29; x++) {
                b.put(x, b.y + 1, -18, Blocks.OAK_LEAVES);
                b.put(x, b.y + 2, -18, Blocks.OAK_LEAVES);
            }
            helper.assertTrue(VillageRiverPort.place(b.level, b.gates.get(1), b.gates, List.of()).isEmpty(),
                "A solid canopy severs the walking route");
            for (int x = -29; x <= 29; x++) {
                b.put(x, b.y + 1, -18, Blocks.AIR);
                b.put(x, b.y + 2, -18, Blocks.AIR);
            }
            // Steer both quays to the same side of a narrow stream.
            for (int x = -26; x <= -7; x++) b.put(x, b.y + 1, 10, Blocks.BRICKS);
            b.checkBridge(b.generate());
            for (int x = 8; x <= 24; x++) {
                int run = 0, widest = 0;
                for (int z = 0; z < b.river.span(); z++) {
                    if (b.at(x, b.y, z).is(Blocks.WATER) && b.at(x, b.y + 1, z).isAir()
                        && b.at(x, b.y + 2, z).isAir()) ++run;
                    else run = 0;
                    widest = Math.max(run, widest);
                }
                helper.assertTrue(widest >= 3, "Opposing piers pinch the boat channel at " + x);
            }
        }
        helper.succeed();
    }

    public static void inlet(GameTestHelper helper) {
        try (var b = new Banks(helper, Direction.EAST, 9, 0)) {
            var center = b.gates.get(1);
            helper.assertTrue(VillageRiverPort.place(b.level, center, List.of(), List.of()).isEmpty(), "No gate");
            helper.assertTrue(VillageRiverPort.place(b.level, center, b.gates, List.of()).isEmpty(), "Narrow inlet");
            helper.assertTrue(b.at(0, b.y, 0).is(Blocks.WATER) && b.at(0, b.y, -20).is(Blocks.GRASS_BLOCK),
                "An unsuitable site must stay untouched");
        }
        helper.succeed();
    }
}
