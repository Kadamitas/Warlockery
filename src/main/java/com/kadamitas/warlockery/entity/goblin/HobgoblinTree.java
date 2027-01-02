package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.MangrovePropaguleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

/** The numeric IDs are stored in forestry plots. Keep them stable across saves. */
enum HobgoblinTree {
    OAK(1, Blocks.OAK_SAPLING, Blocks.OAK_LOG, Blocks.OAK_LEAVES),
    BIRCH(2, Blocks.BIRCH_SAPLING, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES),
    SPRUCE(3, Blocks.SPRUCE_SAPLING, Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES),
    JUNGLE(4, Blocks.JUNGLE_SAPLING, Blocks.JUNGLE_LOG, Blocks.JUNGLE_LEAVES),
    ACACIA(5, Blocks.ACACIA_SAPLING, Blocks.ACACIA_LOG, Blocks.ACACIA_LEAVES),
    DARK_OAK(6, Blocks.DARK_OAK_SAPLING, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_LEAVES),
    PALE_OAK(7, Blocks.PALE_OAK_SAPLING, Blocks.PALE_OAK_LOG, Blocks.PALE_OAK_LEAVES),
    CHERRY(8, Blocks.CHERRY_SAPLING, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES),
    MANGROVE(9, Blocks.MANGROVE_PROPAGULE, Blocks.MANGROVE_LOG, Blocks.MANGROVE_LEAVES),
    POPLAR(10, Blocks.POPLAR_SAPLING, Blocks.POPLAR_LOG,
        Blocks.RED_POPLAR_LEAVES, Blocks.ORANGE_POPLAR_LEAVES, Blocks.YELLOW_POPLAR_LEAVES),
    AZALEA(11, Blocks.AZALEA, Blocks.OAK_LOG, Blocks.AZALEA_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES),
    FLOWERING_AZALEA(12, Blocks.FLOWERING_AZALEA, Blocks.OAK_LOG, Blocks.AZALEA_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES),
    CRIMSON(13, Blocks.CRIMSON_FUNGUS, Blocks.CRIMSON_STEM, Blocks.NETHER_WART_BLOCK),
    WARPED(14, Blocks.WARPED_FUNGUS, Blocks.WARPED_STEM, Blocks.WARPED_WART_BLOCK),
    ALDER(15, "alder"),
    HAWTHORN(16, "hawthorn"),
    ROWAN(17, "rowan"),
    HEX(18, "hex");

    private static final Map<Integer, HobgoblinTree> BY_ID = new HashMap<>();
    private static final Map<Block, HobgoblinTree> BY_SAPLING = new HashMap<>();
    private static final Map<Block, HobgoblinTree> BY_LOG = new HashMap<>();

    static {
        for (final HobgoblinTree tree : values()) {
            BY_ID.put(tree.id, tree);
            BY_SAPLING.put(tree.sapling, tree);
            // Azaleas share oak logs. Only a recorded shrub identifies the azalea variety.
            BY_LOG.putIfAbsent(tree.log, tree);
        }
    }

    private final int id;
    private final Block sapling;
    private final Block log;
    private final Set<Block> foliage;

    HobgoblinTree(final int id, final Block sapling, final Block log, final Block... foliage) {
        this.id = id;
        this.sapling = sapling;
        this.log = log;
        this.foliage = Set.of(foliage);
    }

    HobgoblinTree(final int id, final String wood) {
        this(id, ModBlocks.ALL.get(wood + "_sapling").get(), ModBlocks.ALL.get(wood + "_log").get(),
            ModBlocks.ALL.get(wood + "_leaves").get());
    }

    int id() { return id; }
    Block sapling() { return sapling; }
    Block log() { return log; }

    boolean foliage(final BlockState state) {
        return foliage.contains(state.getBlock()) && (fungus() || !state.getValue(LeavesBlock.PERSISTENT));
    }

    boolean mega() {
        return this == SPRUCE || this == JUNGLE || this == DARK_OAK || this == PALE_OAK;
    }

    boolean fungus() {
        return this == CRIMSON || this == WARPED;
    }

    boolean acceptsDrop(final ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.is(sapling.asItem())) return true;
        if (fungus()) return false;
        if (stack.is(Items.STICK)) return this != HEX;
        if (stack.is(Items.APPLE)) return this == OAK || this == DARK_OAK;
        if (this == AZALEA || this == FLOWERING_AZALEA) {
            return stack.is(Items.AZALEA) || stack.is(Items.FLOWERING_AZALEA);
        }
        // The hex leaves loot table supplies rowan berries.
        return this == HEX && stack.is(ModItems.ALL.get("ingredient_berries_rowan").get());
    }

    BlockState planting(final ServerLevel level, final BlockPos root) {
        final BlockState plant = sapling.defaultBlockState();
        if (this != MANGROVE) return plant;
        return plant.setValue(MangrovePropaguleBlock.AGE, MangrovePropaguleBlock.MAX_AGE)
            .setValue(BlockStateProperties.WATERLOGGED, level.getFluidState(root).is(Fluids.WATER));
    }

    static @Nullable HobgoblinTree byId(final int positiveId) {
        return BY_ID.get(positiveId);
    }

    static @Nullable HobgoblinTree fromSapling(final BlockState state) {
        if (state.is(Blocks.MANGROVE_PROPAGULE) && state.getValue(MangrovePropaguleBlock.HANGING)) return null;
        return BY_SAPLING.get(state.getBlock());
    }

    static @Nullable HobgoblinTree fromLog(final BlockState state) {
        return BY_LOG.get(state.getBlock());
    }
}
