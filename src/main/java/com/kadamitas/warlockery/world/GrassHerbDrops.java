package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.Warlockery;
import com.mojang.serialization.MapCodec;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraftforge.common.loot.IGlobalLootModifier;

public final class GrassHerbDrops implements IGlobalLootModifier {
    public static final MapCodec<GrassHerbDrops> CODEC = MapCodec.unit(GrassHerbDrops::new);
    private static final ResourceKey<LootTable> HERBS = ResourceKey.create(
        Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "blocks/grass_herbs"));

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }

    @Override
    public ObjectArrayList<ItemStack> apply(final LootTable table, final ObjectArrayList<ItemStack> drops,
                                             final LootContext context) {
        final Identifier id = table.getLootTableId();
        if (id != null && id.getNamespace().equals("minecraft")
            && (id.getPath().equals("blocks/short_grass") || id.getPath().equals("blocks/tall_grass"))) {
            // Reuse the harvest context so the herb table can check the tool and grass half.
            context.getLevel().getServer().reloadableRegistries().getLootTable(HERBS)
                .getRandomItemsRaw(context, drops::add);
        }
        return drops;
    }
}
