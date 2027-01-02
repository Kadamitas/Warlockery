package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.registry.ModBlocks;
import java.util.Map;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/** A second inventory form of the same plant. Keep the original item as the block's default. */
public final class WildBrambleItem extends BlockItem {
    public WildBrambleItem(final Properties properties) {
        super(ModBlocks.ALL.get("bramble").get(), properties);
    }

    @Override
    public void registerBlocks(final Map<Block, Item> map, final Item item) {
    }
}
