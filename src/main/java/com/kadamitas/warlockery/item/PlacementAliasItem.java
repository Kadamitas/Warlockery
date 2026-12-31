package com.kadamitas.warlockery.item;

import java.util.Map;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/** A second placeable item must not replace the block's existing pick-block item. */
public final class PlacementAliasItem extends BlockItem {
    public PlacementAliasItem(final Block block, final Properties properties) {
        super(block, properties);
    }

    @Override
    public void registerBlocks(final Map<Block, Item> blockToItem, final Item item) {
    }
}
