package com.kadamitas.warlockery.brew;

import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

final class BrewFortuneDrops {
    private BrewFortuneDrops() {
    }

    static void registerEvents() {
        NeoForge.EVENT_BUS.addListener(BrewFortuneDrops::onBlockDrops);
    }

    private static void onBlockDrops(final BlockDropsEvent event) {
        if (event.getDrops().isEmpty() || event.getBlockEntity() != null) {
            return;
        }
        final var replacement = BrewFortune.reroll(event.getLevel(), event.getPos(), event.getState(),
            event.getBreaker(), event.getTool());
        if (replacement == null) {
            return;
        }
        final var pos = event.getPos();
        event.getDrops().clear();
        for (var stack : replacement) {
            final ItemEntity drop = new ItemEntity(event.getLevel(), pos.getX() + 0.5, pos.getY() + 0.5,
                pos.getZ() + 0.5, stack);
            drop.setDefaultPickUpDelay();
            event.getDrops().add(drop);
        }
    }
}
