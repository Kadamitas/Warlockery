package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;

/** Underpin exposed native floors once, before laying out any new shops or walls. */
final class VillageFoundations {
    private static final int MAX_DROP = 40;
    private static final List<Block> ROADS = List.of(Blocks.DIRT_PATH, Blocks.SMOOTH_SANDSTONE, Blocks.TERRACOTTA);
    private static final List<Block> FLOORS = List.of(
        Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE_STAIRS, Blocks.BRICKS,
        Blocks.OAK_PLANKS, Blocks.OAK_LOG, Blocks.STRIPPED_OAK_LOG, Blocks.OAK_STAIRS,
        Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_LOG, Blocks.STRIPPED_SPRUCE_LOG, Blocks.STRIPPED_SPRUCE_WOOD,
        Blocks.SPRUCE_STAIRS, Blocks.ACACIA_PLANKS, Blocks.ACACIA_LOG, Blocks.STRIPPED_ACACIA_LOG,
        Blocks.ACACIA_WOOD, Blocks.ACACIA_STAIRS, Blocks.DIORITE, Blocks.DIORITE_STAIRS, Blocks.SNOW_BLOCK,
        Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT, Blocks.PODZOL, Blocks.MYCELIUM,
        Blocks.DIRT_PATH, Blocks.GRAVEL, Blocks.SAND, Blocks.SANDSTONE,
        Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.SMOOTH_SANDSTONE_STAIRS,
        Blocks.SMOOTH_SANDSTONE_SLAB, Blocks.SMOOTH_STONE_SLAB, Blocks.TERRACOTTA, Blocks.JIGSAW
    );

    private VillageFoundations() {}

    static boolean support(ServerLevel level, StructureStart start, VillageStyle style) {
        List<Floor> floors = new ArrayList<>();
        for (var piece : start.getPieces()) {
            if (!(piece instanceof PoolElementStructurePiece pool)
                || !(pool.getElement() instanceof SinglePoolElement element)) continue;
            Identifier id;
            try {
                id = element.getTemplateLocation();
            } catch (RuntimeException unregistered) {
                // Runtime templates have no saved location to compare against.
                continue;
            }
            String path = id.getPath();
            if (!id.getNamespace().equals("minecraft") || !path.startsWith("village/")
                || path.contains("/zombie/") || path.contains("farm") || path.contains("animal_pen")) continue;
            boolean road = element.getProjection() == StructureTemplatePool.Projection.TERRAIN_MATCHING;
            if (road ? !path.contains("/streets/") && !path.contains("/terminators/")
                : !path.contains("/houses/") && !path.contains("/town_centers/")) continue;
            var box = piece.getBoundingBox();
            if (!VillageWallSurvey.loaded(level, box.minX(), box.minZ(), box.maxX(), box.maxZ())) return false;
            floors.add(new Floor(pool, id, road));
        }
        for (Floor floor : floors) {
            var template = level.getStructureTemplateManager().get(floor.id());
            template.ifPresent(structure -> floor.support(level, structure, style));
        }
        return true;
    }

    private record Floor(PoolElementStructurePiece piece, Identifier id, boolean road) {
        void support(ServerLevel level, StructureTemplate template, VillageStyle style) {
            var settings = new StructurePlaceSettings().setRotation(piece.getRotation()).setBoundingBox(piece.getBoundingBox());
            BlockPos origin = piece.getPosition();
            // Street boxes include open verges and planted fields. Use the rotated template
            // footprint, then find the actual pavement height after terrain projection.
            for (Block block : road ? ROADS : FLOORS) {
                for (var tile : template.filterBlocks(origin, settings, block)) {
                    if (tile.pos().getY() != origin.getY()) continue;
                    BlockPos pos = tile.pos();
                    if (road) {
                        pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos).below();
                        if (level.getBlockState(pos).is(Blocks.SNOW)) pos = pos.below();
                    }
                    BlockState state = level.getBlockState(pos);
                    if (!state.getFluidState().isEmpty() || !matches(tile, state, style)) continue;
                    supportBelow(level, pos, style, road);
                }
            }
        }

        private boolean matches(StructureTemplate.StructureBlockInfo tile, BlockState actual, VillageStyle style) {
            Block block = tile.state().getBlock();
            if (block == Blocks.JIGSAW) {
                if (tile.nbt() == null || !FLOORS.contains(actual.getBlock()) || actual.is(Blocks.JIGSAW)) return false;
                String finalState = tile.nbt().getStringOr("final_state", "");
                return finalState.equals(BuiltInRegistries.BLOCK.getKey(actual.getBlock()).toString());
            }
            if (actual.is(block)) return true;
            if (road) {
                return block == Blocks.DIRT_PATH && (actual.is(Blocks.GRASS_BLOCK) || actual.is(Blocks.OAK_PLANKS)
                    || actual.is(Blocks.ACACIA_PLANKS) || actual.is(Blocks.SPRUCE_PLANKS));
            }
            if (block == Blocks.COBBLESTONE && actual.is(Blocks.MOSSY_COBBLESTONE)) return true;
            if (style != VillageStyle.BADLANDS) return false;
            return block == Blocks.SAND && actual.is(Blocks.RED_SAND)
                || (block == Blocks.SAND || block == Blocks.SANDSTONE) && actual.is(Blocks.RED_SANDSTONE)
                || block == Blocks.SMOOTH_SANDSTONE && actual.is(Blocks.DYED_TERRACOTTA.orange())
                || block == Blocks.CUT_SANDSTONE && actual.is(Blocks.CUT_RED_SANDSTONE)
                || block == Blocks.TERRACOTTA && actual.is(Blocks.DYED_TERRACOTTA.yellow());
        }
    }

    private static void supportBelow(ServerLevel level, BlockPos deck, VillageStyle style, boolean road) {
        // Houses need a continuous footing down to grade. Under a bridge, leave space
        // between piers for the water and avoid turning a road into a dam.
        boolean pier = (deck.getX() + deck.getZ()) % 3 == 0;
        BlockPos bottom = deck.below();
        int depth = 0;
        boolean wet = false;
        while (true) {
            BlockState state = level.getBlockState(bottom);
            if (state.is(Blocks.WATER) && state.getFluidState().isSource()) wet = true;
            else if (!state.isAir()) break;
            if (++depth > MAX_DROP || road && !pier && (wet || depth > 4)) return;
            bottom = bottom.below();
        }
        if (depth == 0 || !naturalBase(level, bottom)) return;
        AABB column = new AABB(bottom.getX(), bottom.getY() + 1, bottom.getZ(),
            deck.getX() + 1, deck.getY(), deck.getZ() + 1);
        if (!level.getEntities((Entity) null, column, Entity::isAlive).isEmpty()) return;
        for (int y = 1; y <= depth; y++) {
            BlockPos pos = bottom.above(y);
            if (!MagicBlockProtection.accessible(level, pos, null)
                || SettlementFortificationRuntime.isProtectedBlock(level, pos)) return;
        }
        BlockState footing = road && wet ? style.log() : style.wall();
        for (int y = 1; y <= depth; y++) {
            level.setBlock(bottom.above(y), footing, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    private static boolean naturalBase(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if ((state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL))
            && !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) return false;
        return state.isFaceSturdy(level, pos, Direction.UP) && state.getFluidState().isEmpty()
            && !state.hasBlockEntity() && (state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.PODZOL) || state.is(Blocks.MYCELIUM)
                || state.is(Blocks.DIRT) || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.ROOTED_DIRT)
                || state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.BADLANDS_TERRACOTTA)
                || state.is(Blocks.CLAY) || state.is(Blocks.GRAVEL) || state.is(Blocks.TERRACOTTA)
                || state.is(Blocks.SANDSTONE) || state.is(Blocks.RED_SANDSTONE) || state.is(Blocks.SNOW_BLOCK));
    }
}
