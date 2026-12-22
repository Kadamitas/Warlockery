package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.jspecify.annotations.Nullable;

public record BiomeShiftPlan(boolean empowered, int netherStars) {
    public static final int MAX_NETHER_STARS = 3;
    public static final int MAX_CHUNK_RADIUS = MAX_NETHER_STARS + 1;

    public BiomeShiftPlan {
        netherStars = Math.clamp(netherStars, 0, MAX_NETHER_STARS);
    }

    public static BiomeShiftPlan create(final boolean empowered, final int offeredNetherStars) {
        return new BiomeShiftPlan(empowered, offeredNetherStars);
    }

    public int chunkRadius() {
        return (empowered ? 1 : 0) + netherStars;
    }

    public List<ChunkPos> chunksAround(final ChunkPos center) {
        return chunksAround(center, chunkRadius());
    }

    public static List<ChunkPos> chunksAround(final ChunkPos center, final int requestedRadius) {
        final int radius = Math.clamp(requestedRadius, 0, MAX_CHUNK_RADIUS);
        return IntStream.rangeClosed(-radius, radius)
            .boxed()
            .flatMap(xOffset -> IntStream.rangeClosed(-radius, radius)
                .mapToObj(zOffset -> new ChunkPos(center.x() + xOffset, center.z() + zOffset)))
            .toList();
    }

    public int chunkCount() {
        final int diameter = chunkRadius() * 2 + 1;
        return diameter * diameter;
    }

    static int apply(
        final ServerLevel level,
        final BlockPos center,
        final @Nullable Player caster,
        final Holder<Biome> target,
        final int chunkRadius
    ) {
        final Footprint footprint = new Footprint(level, caster);
        for (ChunkPos position : chunksAround(ChunkPos.containing(center), chunkRadius)) {
            for (int dx = 0; dx < 16; dx += 4) {
                for (int dz = 0; dz < 16; dz += 4) {
                    footprint.include(new BlockPos(position.getMinBlockX() + dx, center.getY(), position.getMinBlockZ() + dz));
                }
            }
        }
        return footprint.apply(target);
    }

    /** The book and focus both write whole biome columns, with the same protection and client updates. */
    static final class Footprint {
        private final ServerLevel level;
        private final @Nullable Player caster;
        private final Set<Long> columns = new HashSet<>();
        private final Set<ChunkPos> chunks = new HashSet<>();

        Footprint(final ServerLevel level, final @Nullable Player caster) {
            this.level = level;
            this.caster = caster;
        }

        private static long column(final BlockPos pos) {
            return ChunkPos.pack(QuartPos.fromBlock(pos.getX()), QuartPos.fromBlock(pos.getZ()));
        }

        boolean contains(final BlockPos pos) {
            return columns.contains(column(pos));
        }

        void include(final BlockPos corner) {
            // The smallest addressable biome cell spans four blocks on each axis. No part of a
            // protected plot may be rewritten just because one of its neighbours was available.
            for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(3, 0, 3))) {
                if (!MagicBlockProtection.mayUse(level, pos, caster)) return;
            }
            columns.add(column(corner));
            chunks.add(ChunkPos.containing(corner));
        }

        int apply(final Holder<Biome> target) {
            final var sampler = level.getChunkSource().randomState().sampler();
            final List<ChunkAccess> touched = new ArrayList<>();
            for (ChunkPos pos : chunks) {
                final ChunkAccess chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
                if (chunk == null) continue;
                chunk.fillBiomesFromNoise((x, y, z, _) -> columns.contains(ChunkPos.pack(x, z))
                    ? target : chunk.getNoiseBiome(x, y, z), sampler);
                chunk.markUnsaved();
                touched.add(chunk);
            }
            if (!touched.isEmpty()) level.getChunkSource().chunkMap.resendBiomesForChunks(touched);
            return touched.size();
        }
    }
}
