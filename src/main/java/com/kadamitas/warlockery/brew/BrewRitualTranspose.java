package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.brew.BrewRuntime.ImpactResult;
import com.kadamitas.warlockery.registry.ModBlocks;
import java.util.LinkedHashMap;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

final class BrewRitualTranspose {
    private BrewRitualTranspose() {
    }

    static ImpactResult apply(final BrewImpact c) {
        final GlobalPos destination = c.destination();
        if (destination == null) {
            return ImpactResult.ZERO;
        }
        final ServerLevel level = c.level();
        final ServerLevel end = level.getServer().getLevel(destination.dimension());
        final BlockPos to = destination.pos();
        if (end == null || !end.isLoaded(to) || !end.getWorldBorder().isWithinBounds(to)) {
            return ImpactResult.ZERO;
        }
        if (c.taglock()) {
            final LivingEntity target = c.target();
            if (target == null || !hasVeilCircle(end, to)
                || BrewMarkerState.isActive(target, BrewMarkerKind.ENDER_INHIBITION)
                && BrewMarkerState.strength(target, BrewMarkerKind.ENDER_INHIBITION) >= 3) {
                return ImpactResult.ZERO;
            }
            return ImpactResult.entities(target.teleportTo(end, to.getX() + 0.5, to.getY(), to.getZ() + 0.5,
                Set.of(), target.getYRot(), target.getXRot(), true) ? 1 : 0);
        }
        final BlockPos from = c.blockCenter();
        if (c.skipBlocks() || level == end && from.equals(to) || !hasVeilCircle(level, from)) {
            return ImpactResult.ZERO;
        }
        // Snapshot before writing so overlapping waystones cannot duplicate or lose blocks.
        final BlockPos delta = to.subtract(from);
        final var moves = new LinkedHashMap<BlockPos, BlockState>();
        for (int dy = 0; dy < 3; dy++) {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    // The asymmetric vertical term is part of the original transposition footprint.
                    if (dx * dx + dy * dz >= 9) {
                        continue;
                    }
                    final BlockPos source = from.offset(dx, dy, dz);
                    if (BrewAdvancedTerrain.writable(c, level, source)
                        && BrewAdvancedTerrain.writable(c, end, source.offset(delta))) {
                        moves.put(source, level.getBlockState(source));
                    }
                }
            }
        }
        final int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        for (final BlockPos pos : moves.keySet()) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), flags);
        }
        moves.forEach((pos, state) -> end.setBlock(pos.offset(delta), state, flags));
        for (final BlockPos pos : moves.keySet()) {
            level.updateNeighborsAt(pos, level.getBlockState(pos).getBlock());
            end.updateNeighborsAt(pos.offset(delta), end.getBlockState(pos.offset(delta)).getBlock());
        }
        return ImpactResult.blocks(moves.size());
    }

    private static boolean hasVeilCircle(final ServerLevel level, final BlockPos center) {
        final Block veil = ModBlocks.ALL.get("circleglyph_veil").get();
        for (final var offset : CauldronChalkCircles.offsets(CauldronChalkCircles.Size.MEDIUM)) {
            final BlockPos pos = offset.at(center);
            if (!level.isLoaded(pos) || !level.getBlockState(pos).is(veil)) {
                return false;
            }
        }
        return true;
    }
}
