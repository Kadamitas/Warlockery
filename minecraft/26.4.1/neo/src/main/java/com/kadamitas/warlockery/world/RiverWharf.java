package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.world.VillageRiverPort.Channel;
import com.kadamitas.warlockery.world.VillageRiverPort.Site;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** A timber cottage faces its own landing. The quay can stand alone on a shallow bank. */
final class RiverWharf {
    private final RiverWorks plan;
    private final Channel river;
    private final boolean far;
    private final boolean violet;
    private final Direction front;
    private final int x;
    private final int bank;

    private RiverWharf(ServerLevel level, VillageWallSurvey terrain, Site site, boolean far, int x, int bank) {
        river = site.river();
        plan = new RiverWorks(level, terrain, river);
        violet = site.violet() != far;
        this.far = far;
        this.x = x;
        this.bank = bank;
        front = far ? river.across().getOpposite() : river.across();
    }

    static void decorate(ServerLevel level, VillageWallSurvey terrain, Site site, Set<BlockPos> route) {
        for (boolean far : new boolean[]{false, true}) {
            int preferred = far ? -1 : 1;
            boolean built = false;
            for (boolean house : new boolean[]{true, false}) {
                for (int distance = 12; distance <= 22 && !built; distance += 2) {
                    for (int side : new int[]{preferred, -preferred}) {
                        int u = side * distance;
                        for (int depth = -4; depth <= 6 && !built; depth++) {
                            var port = new RiverWharf(level, terrain, site, far, u, depth);
                            built = port.build(house, route);
                        }
                        if (built) break;
                    }
                }
                if (built) break;
            }
        }
    }

    private int z(int inland) { return river.end(far, bank + inland); }

    private boolean build(boolean house, Set<BlockPos> route) {
        var land = plan.ground(x, z(0));
        var water = plan.ground(x, z(-1));
        if (land == null || land.wet() || land.road() || water == null || !water.wet()
            || water.y() != river.water() + 1) return false;
        int dock = land.y();
        if (dock < water.y() || dock > water.y() + 1) return false;
        for (int i = -2; i <= 2; i++) {
            // A second pier must still leave room to steer a boat past the end of the first.
            for (int d = -7; d <= -5; d++) {
                if (!plan.openWater(x + i, z(d))) return false;
            }
            for (int d = -4; d <= 0; d++) {
                var g = plan.ground(x + i, z(d));
                if (g == null || g.road() || g.y() > dock || !g.accepts(dock + 3)
                    || d <= -3 && !g.wet() || g.wet() && g.y() != water.y()) return false;
                if (d == 0 || Math.abs(i) == 2 && d == -4) {
                    plan.footing(x + i, dock, z(d), Blocks.DARK_OAK_LOG);
                }
                plan.put(x + i, dock, z(d), Blocks.SPRUCE_PLANKS);
                plan.pillar(x + i, dock + 1, dock + 3, z(d), Blocks.AIR);
            }
        }
        for (int side : new int[]{-2, 2}) {
            plan.pillar(x + side, dock, dock + 1, z(-4), Blocks.DARK_OAK_LOG);
            plan.put(x + side, dock + 2, z(-4), Blocks.LANTERN);
        }
        plan.put(x + 2, dock + 1, z(-2), Blocks.BARREL);
        if (house) {
            if (!cottage(dock)) return false;
        } else {
            var exit = plan.ground(x, z(1));
            if (exit == null || exit.wet() || Math.abs(exit.y() - dock - 1) > 1) return false;
        }
        return plan.build(route);
    }

    private boolean cottage(int dock) {
        int base = dock;
        for (int i = -4; i <= 4; i++) {
            for (int d = 5; d <= 13; d++) {
                var g = plan.ground(x + i, z(d));
                if (g == null || g.wet() || g.road() || g.y() < dock - 2 || g.y() > dock + 4) return false;
                base = Math.max(base, g.y());
            }
        }
        for (int i = -1; i <= 1; i++) {
            for (int d = 1; d <= 4; d++) {
                int y = Math.min(base, dock + d);
                var g = plan.ground(x + i, z(d));
                if (g == null || g.wet() || g.road() || g.y() > y || g.y() < y - 4) return false;
                plan.footing(x + i, y, z(d), Blocks.STONE_BRICKS);
                plan.pillar(x + i, y + 1, y + 3, z(d), Blocks.AIR);
                if (dock + d <= base) plan.stair(x + i, y, z(d), Blocks.STONE_BRICK_STAIRS, front.getOpposite(), false);
                else plan.put(x + i, y, z(d), Blocks.SPRUCE_PLANKS);
            }
        }
        walls(base);
        roof(base);
        furnish(base);
        return true;
    }

    private void walls(int base) {
        for (int i = -4; i <= 4; i++) {
            for (int d = 5; d <= 13; d++) {
                boolean outer = Math.abs(i) == 4 || d == 5 || d == 13;
                plan.footing(x + i, base, z(d), Blocks.STONE_BRICKS);
                if (!outer) plan.put(x + i, base, z(d), Blocks.SPRUCE_PLANKS);
                for (int h = 1; h < 12 - Math.abs(i); h++) {
                    Block block = h == 5 ? Blocks.SPRUCE_PLANKS : Blocks.AIR;
                    if (outer) {
                        int along = Math.abs(i) == 4 ? Math.abs(d - 9) : Math.abs(i);
                        if (along == 4 || along == 0 || h == 5 || h == 8) block = Blocks.DARK_OAK_LOG;
                        else if (h == 1) block = Blocks.STONE_BRICKS;
                        else if (along == 2 && (h == 2 || h == 3 || h == 6 || h == 7)) block = Blocks.GLASS;
                        else block = violet ? Blocks.DYED_TERRACOTTA.white() : Blocks.STRIPPED_SPRUCE_LOG;
                    }
                    plan.put(x + i, base + h, z(d), block);
                }
            }
        }
        var door = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, front);
        plan.put(x, base + 1, z(5), door);
        plan.put(x, base + 2, z(5), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        var shutter = Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, front)
            .setValue(TrapDoorBlock.OPEN, true);
        for (int side : new int[]{-1, 1}) {
            for (int i = 1; i <= 3; i++) {
                if (i != 2) {
                    plan.put(x + i * side, base + 2, z(4), shutter);
                    plan.put(x + i * side, base + 3, z(4), shutter);
                }
                plan.stair(x + i * side, base + 4, z(4), Blocks.DARK_OAK_STAIRS, front.getOpposite(), false);
            }
            plan.put(x + side * 2, base + 1, z(4), Blocks.DARK_OAK_PLANKS);
            plan.put(x + side * 2, base + 2, z(4), Blocks.POTTED_ORANGE_TULIP);
            plan.put(x + side * 4, base + 5, z(4), Blocks.DARK_OAK_LOG);
            plan.lantern(x + side * 4, base + 4, z(4), false);
        }
    }

    private void roof(int base) {
        Block tiles = violet ? Blocks.CRIMSON_STAIRS : Blocks.WARPED_STAIRS;
        for (int i = -5; i <= 5; i++) {
            Direction up = i < 0 ? river.across().getCounterClockWise() : river.across().getClockWise();
            for (int d = 4; d <= 14; d++) {
                boolean gable = d == 4 || d == 14;
                int top = base + 13 - Math.abs(i) + (gable ? 1 : 0);
                plan.put(x + i, top - 1, z(d), Blocks.SPRUCE_PLANKS);
                if (i == 0) plan.put(x, top, z(d), Blocks.POLISHED_BLACKSTONE_BRICKS);
                else plan.stair(x + i, top, z(d), gable ? Blocks.DEEPSLATE_TILE_STAIRS : tiles, up, false);
            }
        }
        plan.pillar(x + 3, base + 10, base + 13, z(11), Blocks.BRICKS);
        plan.put(x + 3, base + 14, z(11), Blocks.BRICK_SLAB);
    }

    private void furnish(int base) {
        for (int h = 1; h <= 5; h++) {
            plan.put(x - 3, base + h, z(10), Blocks.LADDER.defaultBlockState()
                .setValue(LadderBlock.FACING, river.across().getCounterClockWise()));
        }
        plan.put(x + 3, base + 1, z(11), Blocks.FURNACE.defaultBlockState()
            .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,
                river.across().getClockWise()));
        plan.put(x + 3, base + 1, z(10), Blocks.CRAFTING_TABLE);
        plan.put(x + 3, base + 1, z(9), Blocks.SPRUCE_PLANKS);
        plan.put(x + 3, base + 2, z(9), Blocks.FLOWER_POT);
        plan.put(x - 3, base + 1, z(7), Blocks.BOOKSHELF);
        plan.put(x - 3, base + 2, z(7), Blocks.CANDLE);
        plan.lantern(x, base + 4, z(9), false);
        plan.put(x + 2, base + 6, z(11), Blocks.BARREL);
        plan.put(x + 2, base + 6, z(7), Blocks.LANTERN);
        plan.put(x - 2, base + 6, z(11), Blocks.LANTERN);
    }
}
