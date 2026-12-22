package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.Warlockery;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.NestedLootTable;
import net.minecraftforge.event.LootTableLoadEvent;

public final class GrassHerbDrops {
    private static final ResourceKey<LootTable> HERBS = ResourceKey.create(
        Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "blocks/grass_herbs"));

    private GrassHerbDrops() {}

    public static void addToGrass(final LootTableLoadEvent event) {
        final Identifier id = event.getName();
        if (!id.getNamespace().equals("minecraft")
            || !(id.getPath().equals("blocks/short_grass") || id.getPath().equals("blocks/tall_grass"))) {
            return;
        }
        final LootTable table = event.getTable();
        if (table != null) {
            table.addPool(LootPool.lootPool().add(NestedLootTable.lootTableReference(HERBS)).build());
        }
    }
}
