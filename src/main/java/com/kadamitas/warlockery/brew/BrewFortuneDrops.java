package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.Warlockery;
import com.mojang.serialization.MapCodec;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

public final class BrewFortuneDrops implements IGlobalLootModifier {
    public static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> REGISTRY =
        DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, Warlockery.MOD_ID);
    private static final MapCodec<BrewFortuneDrops> CODEC = MapCodec.unit(BrewFortuneDrops::new);

    static {
        REGISTRY.register("brew_fortune", () -> CODEC);
        REGISTRY.register("grass_herbs", () -> com.kadamitas.warlockery.world.GrassHerbDrops.CODEC);
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }

    @Override
    public ObjectArrayList<ItemStack> apply(final LootTable table, final ObjectArrayList<ItemStack> drops,
                                             final LootContext context) {
        final var state = context.getOptional(LootContextParams.BLOCK_STATE);
        final var origin = context.getOptional(LootContextParams.ORIGIN);
        if (drops.isEmpty() || state == null || origin == null || context.hasParameter(LootContextParams.BLOCK_ENTITY)) {
            return drops;
        }
        final var replacement = BrewFortune.reroll(context.getLevel(), BlockPos.containing(origin), state,
            context.getOptional(LootContextParams.THIS_ENTITY), context.getOptional(LootContextParams.TOOL));
        return replacement == null ? drops : new ObjectArrayList<>(replacement);
    }
}
