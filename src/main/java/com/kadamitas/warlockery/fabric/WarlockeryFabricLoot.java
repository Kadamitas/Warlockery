package com.kadamitas.warlockery.fabric;

import com.kadamitas.warlockery.Warlockery;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.NestedLootTable;

final class WarlockeryFabricLoot {
    private static final ResourceKey<LootTable> GRASS_HERBS = ResourceKey.create(
        Registries.LOOT_TABLE,
        Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "blocks/grass_herbs")
    );

    private WarlockeryFabricLoot() {
    }

    static void initialize() {
        final var shortGrass = Blocks.SHORT_GRASS.getLootTable().orElseThrow();
        final var tallGrass = Blocks.TALL_GRASS.getLootTable().orElseThrow();
        LootTableEvents.MODIFY.register((key, table, source, registries) -> {
            if (source.isBuiltin() && (key.equals(shortGrass) || key.equals(tallGrass))) {
                final var herbs = registries.getOrThrow(GRASS_HERBS);
                table.withPool(LootPool.lootPool().add(NestedLootTable.lootTableReference(herbs)));
            }
        });
    }
}
