package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.registry.ModBlocks;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;

public final class SeawolfHeadItem extends Item {
    public SeawolfHeadItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        // Share the ordinary head's placement rules without taking over its block-to-item mapping.
        final var head = ModBlocks.ALL.get("wolfhead").get().asItem();
        return head instanceof BlockItem block ? block.place(new BlockPlaceContext(context)) : InteractionResult.PASS;
    }
}
