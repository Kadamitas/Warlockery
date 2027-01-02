package com.kadamitas.warlockery.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The market, gatehouses and curtain wall take their materials from the same village center. */
enum VillageStyle {
    BADLANDS(Blocks.RED_SANDSTONE, Blocks.CUT_RED_SANDSTONE, Blocks.ACACIA_LOG, Blocks.ACACIA_PLANKS,
        Blocks.SMOOTH_RED_SANDSTONE, Blocks.ACACIA_FENCE_GATE, Blocks.RED_SANDSTONE_STAIRS, Blocks.ACACIA_FENCE,
        Blocks.RED_SANDSTONE_SLAB, Blocks.DYED_TERRACOTTA.cyan(), Blocks.ACACIA_DOOR),
    DESERT(Blocks.SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.JUNGLE_LOG, Blocks.JUNGLE_PLANKS,
        Blocks.SMOOTH_SANDSTONE, Blocks.JUNGLE_FENCE_GATE, Blocks.SANDSTONE_STAIRS, Blocks.JUNGLE_FENCE,
        Blocks.SANDSTONE_SLAB, Blocks.DYED_TERRACOTTA.orange(), Blocks.JUNGLE_DOOR),
    SAVANNA(Blocks.COBBLESTONE, Blocks.TERRACOTTA, Blocks.ACACIA_LOG, Blocks.ACACIA_PLANKS,
        Blocks.ACACIA_PLANKS, Blocks.ACACIA_FENCE_GATE, Blocks.ACACIA_STAIRS, Blocks.ACACIA_FENCE,
        Blocks.ACACIA_SLAB, Blocks.DYED_TERRACOTTA.yellow(), Blocks.ACACIA_DOOR),
    SNOW(Blocks.STONE_BRICKS, Blocks.POLISHED_ANDESITE, Blocks.SPRUCE_LOG, Blocks.SPRUCE_PLANKS,
        Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_FENCE_GATE, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_FENCE,
        Blocks.SPRUCE_SLAB, Blocks.PACKED_ICE, Blocks.SPRUCE_DOOR),
    TAIGA(Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.SPRUCE_LOG, Blocks.SPRUCE_PLANKS,
        Blocks.DARK_OAK_PLANKS, Blocks.SPRUCE_FENCE_GATE, Blocks.DARK_OAK_STAIRS, Blocks.SPRUCE_FENCE,
        Blocks.DARK_OAK_SLAB, Blocks.MOSSY_STONE_BRICKS, Blocks.SPRUCE_DOOR),
    JUNGLE(Blocks.MOSSY_COBBLESTONE, Blocks.STONE_BRICKS, Blocks.JUNGLE_LOG, Blocks.JUNGLE_PLANKS,
        Blocks.JUNGLE_PLANKS, Blocks.JUNGLE_FENCE_GATE, Blocks.JUNGLE_STAIRS, Blocks.JUNGLE_FENCE,
        Blocks.JUNGLE_SLAB, Blocks.MOSSY_STONE_BRICKS, Blocks.JUNGLE_DOOR),
    SWAMP(Blocks.MUD_BRICKS, Blocks.PACKED_MUD, Blocks.MANGROVE_LOG, Blocks.MANGROVE_PLANKS,
        Blocks.MANGROVE_PLANKS, Blocks.MANGROVE_FENCE_GATE, Blocks.MANGROVE_STAIRS, Blocks.MANGROVE_FENCE,
        Blocks.MANGROVE_SLAB, Blocks.DYED_TERRACOTTA.cyan(), Blocks.MANGROVE_DOOR),
    PLAINS(Blocks.COBBLESTONE, Blocks.STONE_BRICKS, Blocks.OAK_LOG, Blocks.OAK_PLANKS,
        Blocks.OAK_PLANKS, Blocks.OAK_FENCE_GATE, Blocks.OAK_STAIRS, Blocks.OAK_FENCE,
        Blocks.OAK_SLAB, Blocks.DYED_TERRACOTTA.white(), Blocks.OAK_DOOR);

    static VillageStyle at(final ServerLevel level, final BlockPos center) {
        final var biome = level.getBiome(center);
        if (biome.is(BiomeTags.IS_BADLANDS)) return BADLANDS;
        if (biome.is(BiomeTags.HAS_VILLAGE_DESERT)) return DESERT;
        if (biome.is(BiomeTags.IS_SAVANNA)) return SAVANNA;
        if (biome.is(BiomeTags.HAS_VILLAGE_SNOWY) || biome.is(Biomes.SNOWY_TAIGA)) return SNOW;
        if (biome.is(BiomeTags.IS_TAIGA)) return TAIGA;
        if (biome.is(BiomeTags.IS_JUNGLE)) return JUNGLE;
        if (biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP)) return SWAMP;
        return PLAINS;
    }

    private final Block wall, trim, log, planks, roof, gate, stairs, fence, slab, accent, door;

    VillageStyle(Block wall, Block trim, Block log, Block planks, Block roof, Block gate, Block stairs,
                 Block fence, Block slab, Block accent, Block door) {
        this.wall = wall;
        this.trim = trim;
        this.log = log;
        this.planks = planks;
        this.roof = roof;
        this.gate = gate;
        this.stairs = stairs;
        this.fence = fence;
        this.slab = slab;
        this.accent = accent;
        this.door = door;
    }

    BlockState wall() { return wall.defaultBlockState(); }
    BlockState trim() { return trim.defaultBlockState(); }
    BlockState log() { return log.defaultBlockState(); }
    BlockState planks() { return planks.defaultBlockState(); }
    BlockState roof() { return roof.defaultBlockState(); }
    BlockState gate() { return gate.defaultBlockState(); }
    BlockState stairs() { return stairs.defaultBlockState(); }
    BlockState fence() { return fence.defaultBlockState(); }
    BlockState slab() { return slab.defaultBlockState(); }
    BlockState accent() { return accent.defaultBlockState(); }
    BlockState door() { return door.defaultBlockState(); }
}
