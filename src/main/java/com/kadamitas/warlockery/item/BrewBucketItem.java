package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.brew.custom.CauldronBatch;
import com.kadamitas.warlockery.registry.ModFluids;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/** Ordinary colored water is placeable. A paid recipe can only be poured by a cauldron. */
final class BrewBucketItem extends BucketItem {
    BrewBucketItem(final Properties properties) {
        super(ModFluids.COLORED_BREW_WATER_SOURCE.get(), properties.stacksTo(1).craftRemainder(Items.BUCKET));
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        return CauldronBatch.isBrewBucket(player.getItemInHand(hand)) ? InteractionResult.FAIL : super.use(level, player, hand);
    }
}
