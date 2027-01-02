package com.kadamitas.warlockery.registry;

import com.kadamitas.warlockery.Warlockery;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModFluids {
    public static final DeferredRegister<Fluid> REGISTRY = DeferredRegister.create(
        BuiltInRegistries.FLUID, Warlockery.MOD_ID
    );
    public static final DeferredHolder<Fluid, FlowingFluid> SPIRIT_SOURCE =
        register("spirit", "bucketspirit", "spiritflowing", 8, 3, 2, 10, 4);
    public static final DeferredHolder<Fluid, FlowingFluid> HOLLOW_TEARS_SOURCE =
        register("hollow_tears", "buckethollowtears", "hollowtears", 12, 2, 2, 12, 2);
    public static final DeferredHolder<Fluid, FlowingFluid> COLORED_BREW_WATER_SOURCE =
        register("colored_brew_water", "bucketbrew", "brewliquid", 6, 4, 1, 5, 0);
    public static final DeferredHolder<Fluid, FlowingFluid> EROSION_SOURCE =
        register("erosion_brew", "bucketerosionbrew", "erosionbrew", 14, 2, 2, 8, 0);

    private ModFluids() {}

    private static DeferredHolder<Fluid, FlowingFluid> register(
        final String id, final String bucket, final String block, final int tickDelay,
        final int slope, final int dropOff, final float resistance, final int light
    ) {
        REGISTRY.addAlias(key("flowing_" + id), key(id));
        return REGISTRY.register(id, () -> new BaseFlowingFluid(
            Fluid.Properties.of().bucketItem(ResourceKey.create(Registries.ITEM, key(bucket)))
                .descriptionId("fluid_type.warlockery." + id).rarity(Rarity.UNCOMMON)
                .lightEmission(light).canDrown(false).explosionResistance(resistance)
                .soundEvent(SoundEvents.BUCKET_FILL)
                .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY),
            () -> (LiquidBlock) ModBlocks.ALL.get(block).get()
        ) {
            @Override public int getTickDelay(final LevelReader level) { return tickDelay; }
            @Override protected int getSlopeFindDistance(final LevelReader level) { return slope; }
            @Override protected int getDropOff(final LevelReader level) { return dropOff; }
        });
    }

    private static Identifier key(final String path) {
        return Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, path);
    }
}
