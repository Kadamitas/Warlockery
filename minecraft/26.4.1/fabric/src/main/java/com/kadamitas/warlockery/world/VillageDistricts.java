package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.config.WarlockeryConfig;
import com.kadamitas.warlockery.world.VillageDistrictData.District;
import com.kadamitas.warlockery.world.VillageShops.Kind;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/** A loaded village start is authoritative. A player-placed meeting point alone never triggers construction. */
final class VillageDistricts {
    private static final Kind[] SHOPS = Kind.values();

    private VillageDistricts() {}

    static void visit(ServerLevel level) {
        final var players = level.players();
        if (players.isEmpty()) return;
        final var structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        final var data = VillageDistrictData.get(level);
        final long now = level.getGameTime();
        final int first = Math.floorMod(now / 100, players.size());
        for (int i = 0; i < players.size(); ++i) {
            final var player = players.get((first + i) % players.size());
            if (player.isSpectator()) continue;
            final var pos = player.chunkPosition();
            for (int x = pos.x() - 5; x <= pos.x() + 5; ++x) {
                for (int z = pos.z() - 5; z <= pos.z() + 5; ++z) {
                    final var chunk = level.getChunkSource().getChunkNow(x, z);
                    if (chunk == null) continue;
                    for (StructureStart start : chunk.getAllStarts().values()) {
                        if (start == null || !structures.wrapAsHolder(start.getStructure()).is(StructureTags.VILLAGE)) continue;
                        final long key = start.getChunkPos().pack();
                        if (!data.ready(key, now) || finished(data.find(key))) continue;
                        enrich(level, start);
                        return;
                    }
                }
            }
        }
    }

    private static boolean finished(@Nullable District district) {
        if (district == null || district.church().isEmpty() || WarlockeryConfig.settlementFortifications()
            && (!district.walled() || !district.grounded() || district.needsRepair())) return false;
        for (Kind kind : SHOPS) if (!district.shops().containsKey(kind.name())) return false;
        return true;
    }

    static void enrich(ServerLevel level, StructureStart start) {
        if (start == null || start.getPieces().isEmpty()) return;
        final var data = VillageDistrictData.get(level);
        final long key = start.getChunkPos().pack();
        final District old = data.find(key);
        if (finished(old)) return;
        data.defer(key, level.getGameTime(), 200);
        final var plaza = start.getPieces().getFirst().getBoundingBox();
        if (!VillageWallSurvey.loaded(level, plaza.minX(), plaza.minZ(), plaza.maxX(), plaza.maxZ())) return;
        final BlockPos center = old == null ? meetingPoint(level, plaza, start.getBoundingBox()) : old.center();
        if (center == null) return;
        final Map<String, BlockPos> shops = new HashMap<>();
        if (old != null) {
            shops.putAll(old.shops());
        } else if (LegacySiteKeys.villages(level).contains(center.asLong())) {
            // Older versions built these as a pair and recorded only the bell.
            shops.put(Kind.APOTHECARY.name(), center);
            shops.put(Kind.KEEP.name(), center);
        }
        if (level.getBlockState(center).is(Blocks.BELL)) LegacySiteIndex.get(level).registerBell(center);
        final VillageStyle style = VillageStyle.at(level, center);
        final var existing = SettlementFortificationRuntime.registeredLayout(level, center);
        final boolean enabled = WarlockeryConfig.settlementFortifications();
        boolean grounded = old != null && old.grounded();
        // A saved perimeter identifies the current generator. Only rectangular legacy
        // walls need a pass, including saves that completed the earlier, narrower survey.
        int revision = old == null ? District.CURRENT_WALL_REVISION : old.wallRevision();
        if (old != null && old.needsRepair() && enabled && existing.isPresent()) {
            if (!VillageWallRepair.repair(level, center, existing.get())) return;
            revision = District.CURRENT_WALL_REVISION;
        }
        if (!grounded) {
            if (!VillageFoundations.support(level, start, style)) return;
            grounded = true;
        }
        final List<BlockPos> perimeter = new ArrayList<>();
        if (old != null) perimeter.addAll(old.perimeter());
        for (Kind kind : SHOPS) {
            if (shops.containsKey(kind.name())) continue;
            final BlockPos lot = VillageLots.place(level, start, center, kind, style);
            if (lot != null) shops.put(kind.name(), lot.immutable());
        }
        BlockPos church = old == null ? null : old.church().orElse(null);
        if (church == null) church = VillageChurch.place(level, start, center, style, old);
        boolean walled = existing.isPresent();
        if (!walled && enabled) {
            final List<BoundingBox> roads = new ArrayList<>();
            // Include houses and new businesses. Roads continue out through the gates.
            int x0 = plaza.minX(), x1 = plaza.maxX(), z0 = plaza.minZ(), z1 = plaza.maxZ();
            for (var piece : start.getPieces()) {
                if (piece instanceof PoolElementStructurePiece pool
                    && pool.getElement().getProjection() == StructureTemplatePool.Projection.TERRAIN_MATCHING) {
                    roads.add(piece.getBoundingBox());
                    continue;
                }
                final BoundingBox box = piece.getBoundingBox();
                x0 = Math.min(x0, box.minX());
                z0 = Math.min(z0, box.minZ());
                x1 = Math.max(x1, box.maxX());
                z1 = Math.max(z1, box.maxZ());
            }
            List<BlockPos> lots = new ArrayList<>(shops.values());
            if (church != null) lots.add(church);
            for (BlockPos lot : lots) {
                x0 = Math.min(x0, lot.getX() - 4);
                z0 = Math.min(z0, lot.getZ() - 4);
                x1 = Math.max(x1, lot.getX() + 4);
                z1 = Math.max(z1, lot.getZ() + 4);
            }
            perimeter.clear();
            walled = VillageRamparts.surround(level, center, x0, z0, x1, z1, roads, perimeter).isPresent();
            // Only survey the waterfront with the first wall. Never rebuild a bridge
            // after demolition, during a repair, or while retrying a missing shop.
            if (walled && (old == null || !old.walled())) {
                VillageRiverPort.place(level, center, SettlementFortificationRuntime.gatePositions(level, center), roads);
            }
        }
        data.save(new District(key, center, Map.copyOf(shops), walled, grounded, List.copyOf(perimeter),
            perimeter.isEmpty() ? revision : District.CURRENT_WALL_REVISION, Optional.ofNullable(church)));
        if ((shops.size() < SHOPS.length || church == null) && (walled || !enabled)) {
            data.defer(key, level.getGameTime(), 1_200);
        }
    }

    private static @Nullable BlockPos meetingPoint(ServerLevel level, BoundingBox plaza, BoundingBox village) {
        for (var pos : BlockPos.betweenClosed(plaza.minX(), plaza.minY() - 4, plaza.minZ(),
                plaza.maxX(), plaza.maxY() + 4, plaza.maxZ())) {
            if (level.getBlockState(pos).is(Blocks.BELL)) return pos.immutable();
        }
        // Some town-center templates omit a bell. Do not settle a deserted village.
        if (level.getEntitiesOfClass(Villager.class, AABB.of(village), Villager::isAlive).isEmpty()) return null;
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, plaza.getCenter());
    }
}
