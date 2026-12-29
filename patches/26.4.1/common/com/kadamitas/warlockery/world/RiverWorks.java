package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.world.VillageRiverPort.Channel;
import com.kadamitas.warlockery.world.VillageWallSurvey.Ground;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import org.jspecify.annotations.Nullable;

/** A single uncommitted building, including its foundations and required air space. */
final class RiverWorks {
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private final Map<BlockPos, BlockState> changes = new LinkedHashMap<>();
    private final ServerLevel level;
    private final VillageWallSurvey terrain;
    final Channel river;
    private boolean valid = true;

    RiverWorks(ServerLevel level, VillageWallSurvey terrain, Channel river) {
        this.level = level;
        this.terrain = terrain;
        this.river = river;
    }

    @Nullable Ground ground(int x, int z) {
        return terrain.at(river.at(x, 0, z)).orElse(null);
    }

    boolean openWater(int x, int z) {
        BlockPos surface = river.at(x, river.water(), z);
        if (!level.isLoaded(surface)) return false;
        var water = level.getBlockState(surface);
        return VillageWallSurvey.water(water) && water.getFluidState().isSource()
            && level.getBlockState(surface.above()).isAir() && level.getBlockState(surface.above(2)).isAir();
    }

    void put(int x, int y, int z, BlockState state) {
        changes.put(river.at(x, y, z), state);
    }

    void put(int x, int y, int z, Block block) {
        put(x, y, z, block.defaultBlockState());
    }

    void pillar(int x, int bottom, int top, int z, Block block) {
        for (int y = bottom; y <= top; y++) put(x, y, z, block);
    }

    /** A thin turf roof, even one with a natural surface, is not a foundation. */
    static boolean naturalBase(ServerLevel level, BlockPos soil) {
        for (int depth = 0; depth < 3; depth++) {
            BlockPos p = soil.below(depth);
            if (!MagicBlockProtection.accessible(level, p, null)) return false;
            BlockState s = level.getBlockState(p);
            if (s.hasBlockEntity() || !s.getFluidState().isEmpty() || s.is(Blocks.FARMLAND)
                || !(s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM)
                    || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD)
                    || s.is(Blocks.CLAY) || s.is(Blocks.GRAVEL) || s.is(Blocks.MUD) || s.is(Blocks.SNOW_BLOCK)
                    || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE)
                    || s.is(Blocks.TERRACOTTA) || s.is(BlockTags.BADLANDS_TERRACOTTA))) return false;
        }
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos edge = soil.relative(d);
            if (!level.isLoaded(edge)) return false;
            BlockState s = level.getBlockState(edge);
            if (s.hasBlockEntity() || s.is(Blocks.FARMLAND) || s.is(BlockTags.BEDS) || s.is(BlockTags.DOORS)) return false;
        }
        return true;
    }

    void footing(int x, int top, int z, Block block) {
        Ground g = ground(x, z);
        if (g == null || g.road() || g.bed() > top || g.y() - g.bed() > 18
            || !naturalBase(level, river.at(x, g.bed() - 1, z))) {
            valid = false;
            return;
        }
        pillar(x, g.bed(), top, z, block);
    }

    void stair(int x, int y, int z, Block block, Direction up, boolean inverted) {
        put(x, y, z, block.defaultBlockState().setValue(StairBlock.FACING, up)
            .setValue(StairBlock.HALF, inverted ? Half.TOP : Half.BOTTOM));
    }

    void lantern(int x, int y, int z, boolean blue) {
        put(x, y, z, (blue ? Blocks.SOUL_LANTERN : Blocks.LANTERN).defaultBlockState()
            .setValue(LanternBlock.HANGING, true));
    }

    boolean build() { return build(Set.of()); }

    boolean build(Set<BlockPos> reserved) {
        if (!valid || changes.isEmpty()) return false;
        for (var entry : changes.entrySet()) {
            BlockPos p = entry.getKey();
            Ground g = terrain.at(p.atY(0)).orElse(null);
            if (reserved.contains(p.atY(0)) || g == null || g.road() || p.getY() < g.bed() || p.getY() >= g.limit()
                || !MagicBlockProtection.accessible(level, p, null)) return false;
            BlockState state = level.getBlockState(p);
            if (state.isAir()) continue;
            boolean pier = VillageWallSurvey.water(state) && !entry.getValue().isAir();
            if ((!pier && !VillageWallSurvey.canClear(state)) ||
                SettlementFortificationRuntime.isProtectedBlock(level, p)) return false;
        }
        for (var entry : changes.entrySet()) {
            if (!entry.getValue().isAir() || !level.getBlockState(entry.getKey()).isAir()) {
                level.setBlock(entry.getKey(), entry.getValue(), FLAGS);
            }
        }
        return true;
    }
}
