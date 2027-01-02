package com.kadamitas.warlockery.registry;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.AltarBlock;
import com.kadamitas.warlockery.block.BrewCactusBlock;
import com.kadamitas.warlockery.block.BrewGasBlock;
import com.kadamitas.warlockery.block.BrewLiquidBlock;
import com.kadamitas.warlockery.block.BrewLilyPadBlock;
import com.kadamitas.warlockery.block.DisturbedCottonBlock;
import com.kadamitas.warlockery.block.ErosionBrewLiquidBlock;
import com.kadamitas.warlockery.block.FumeFunnelBlock;
import com.kadamitas.warlockery.block.HollowTearsLiquidBlock;
import com.kadamitas.warlockery.block.LegacyPlantBlockFactory;
import com.kadamitas.warlockery.block.AlchemicalOvenBlock;
import com.kadamitas.warlockery.block.MagicMachineBlock;
import com.kadamitas.warlockery.block.MagicalPlantBlockFactory;
import com.kadamitas.warlockery.block.MagicalWoodBlockFactory;
import com.kadamitas.warlockery.block.ModernBlockFactory;
import com.kadamitas.warlockery.block.PerpetualIceBlock;
import com.kadamitas.warlockery.block.ShadedGlassBlock;
import com.kadamitas.warlockery.block.SpiritLiquidBlock;
import com.kadamitas.warlockery.block.SpiritPortalBlock;
import com.kadamitas.warlockery.block.UtilityDeviceBlockFactory;
import com.kadamitas.warlockery.block.WarlockeryCropBlock;
import com.kadamitas.warlockery.block.glyph.ConnectedGlyphBlock;
import com.kadamitas.warlockery.block.trap.PlantMineBlock;
import com.kadamitas.warlockery.block.trap.WolfTrapBlock;
import com.kadamitas.warlockery.crafting.MachineProfiles;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DragonEggBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

public final class ModBlocks {
    private static final Map<String, RegistrationHandle<Block>> MUTABLE_BLOCKS = new LinkedHashMap<>();
    private static final FactoryCatalog<BlockBehaviour.Properties, Block> FIXED_FACTORIES = new FactoryCatalog<>(
        "block",
        Map.ofEntries(
            FactoryCatalog.entry("altar", AltarBlock::new),
            FactoryCatalog.entry("force", com.kadamitas.warlockery.block.AbyssBlock.Force::new),
            FactoryCatalog.entry("abyssal_stone", com.kadamitas.warlockery.block.AbyssBlock::new),
            FactoryCatalog.entry("abyssal_portal", com.kadamitas.warlockery.block.AbyssPortalBlock::new),
            FactoryCatalog.entry("refillingchest", com.kadamitas.warlockery.block.RefillingChestBlock::new),
            FactoryCatalog.entry("barrier", com.kadamitas.warlockery.block.SentinelBarrierBlock::new),
            FactoryCatalog.entry("glowglobe", com.kadamitas.warlockery.block.WarlockLightBlock::new),
            FactoryCatalog.entry("circle", properties -> new com.kadamitas.warlockery.block.GoldenCircleBlock(
                properties.noCollision().noOcclusion().instabreak().noLootTable().sound(BlockSoundSets.STONE))),
            FactoryCatalog.entry("spiritportal", SpiritPortalBlock::new),
            FactoryCatalog.entry("fumefunnel", properties -> new FumeFunnelBlock(properties.noOcclusion())),
            FactoryCatalog.entry("filteredfumefunnel", properties -> new FumeFunnelBlock(properties.noOcclusion())),
            FactoryCatalog.entry("wolftrap", properties -> new WolfTrapBlock(properties.noOcclusion())),
            FactoryCatalog.entry("spiritflowing", properties -> new SpiritLiquidBlock(
                ModFluids.SPIRIT_SOURCE.get(),
                liquidProperties(properties).lightLevel(state -> 4)
            )),
            FactoryCatalog.entry("hollowtears", properties -> new HollowTearsLiquidBlock(
                ModFluids.HOLLOW_TEARS_SOURCE.get(),
                liquidProperties(properties).lightLevel(state -> 2)
            )),
            FactoryCatalog.entry("brewgas", BrewGasBlock::new),
            FactoryCatalog.entry("brewliquid", properties -> new BrewLiquidBlock(
                ModFluids.COLORED_BREW_WATER_SOURCE.get(),
                liquidProperties(properties)
            )),
            FactoryCatalog.entry("erosionbrew", properties -> new ErosionBrewLiquidBlock(
                ModFluids.EROSION_SOURCE.get(),
                liquidProperties(properties)
            )),
            FactoryCatalog.entry("somniancotton", properties ->
                new DisturbedCottonBlock(properties.noCollision().noOcclusion())),
            FactoryCatalog.entry("plantmine", properties -> new PlantMineBlock(
                properties.noCollision().noOcclusion().instabreak().sound(BlockSoundSets.GRASS)
            )),
            FactoryCatalog.entry("perpetualice", PerpetualIceBlock::new),
            FactoryCatalog.entry("paradox_egg", properties -> new DragonEggBlock(properties.noOcclusion()))
        )
    );
    private static final List<BlockFactoryRule> FACTORY_RULES = List.of(
        new BlockFactoryRule(ConnectedGlyphBlock::supports, (_, properties) -> new ConnectedGlyphBlock(
            properties.noCollision().noOcclusion().instabreak().noLootTable().sound(BlockSoundSets.STONE)
        )),
        new BlockFactoryRule(MachineProfiles::isMachineBlock, (id, properties) -> {
            properties.lightLevel(state -> state.getValue(MagicMachineBlock.LIT) ? 10 : 0);
            return "alchemical_oven".equals(MachineProfiles.forBlock(id).recipeType())
                ? new AlchemicalOvenBlock(properties) : new MagicMachineBlock(properties);
        }),
        new BlockFactoryRule(id -> id.startsWith("plant_mine_"), PlantMineBlock::preloaded),
        new BlockFactoryRule(id -> id.endsWith("_shaded_glass"), (id, properties) ->
            new ShadedGlassBlock(properties.noOcclusion().strength(0.3F))),
        new BlockFactoryRule(id -> id.contains("shadedglass"), (id, properties) ->
            new ShadedGlassBlock(properties.noOcclusion(), id.endsWith("_active"))),
        new BlockFactoryRule(UtilityDeviceBlockFactory::supports, UtilityDeviceBlockFactory::create),
        new BlockFactoryRule(MagicalPlantBlockFactory::supports, MagicalPlantBlockFactory::create),
        new BlockFactoryRule(ContentCatalog.CROPS::contains, (id, properties) -> new WarlockeryCropBlock(
            id, properties.noCollision().randomTicks().instabreak().sound(BlockSoundSets.CROP)
        )),
        new BlockFactoryRule(LegacyPlantBlockFactory::supports, LegacyPlantBlockFactory::create),
        new BlockFactoryRule(MagicalWoodBlockFactory::supports, MagicalWoodBlockFactory::create),
        new BlockFactoryRule(ModernBlockFactory::supports, ModernBlockFactory::create)
    );

    // These are brew-created blocks only. Keep them outside the catalog that generates block items.
    public static final RegistrationHandle<Block> BREW_CACTUS = RegistrationHandle.create(
        "brew_cactus", () -> new BrewCactusBlock(properties("brew_cactus"))
    );
    public static final RegistrationHandle<Block> BREW_LILY = RegistrationHandle.create(
        "brew_lily", () -> new BrewLilyPadBlock(properties("brew_lily"))
    );
    public static final RegistrationHandle<Block> ALTAR;
    public static final Map<String, RegistrationHandle<Block>> ALL;

    static {
        ContentCatalog.BLOCKS.forEach(catalogName -> {
            final String id = ContentCatalog.modernize(catalogName);
            MUTABLE_BLOCKS.put(id, RegistrationHandle.create(id, () -> create(id)));
        });
        ALTAR = MUTABLE_BLOCKS.get("altar");
        ALL = Collections.unmodifiableMap(new LinkedHashMap<>(MUTABLE_BLOCKS));
    }

    private ModBlocks() {
    }

    public static void register() {
        ALL.values().forEach(handle -> handle.register(BuiltInRegistries.BLOCK));
        BREW_CACTUS.register(BuiltInRegistries.BLOCK);
        BREW_LILY.register(BuiltInRegistries.BLOCK);
    }

    private static Block create(final String id) {
        final BlockBehaviour.Properties properties = properties(id);
        return FIXED_FACTORIES.factoryFor(id)
            .map(factory -> factory.create(properties))
            .orElseGet(() -> FACTORY_RULES.stream()
                .filter(rule -> rule.supports(id))
                .findFirst()
                .map(rule -> rule.create(id, properties))
                .orElseGet(() -> new Block(properties)));
    }

    private static BlockBehaviour.Properties liquidProperties(final BlockBehaviour.Properties properties) {
        return properties.noCollision().noOcclusion().replaceable().liquid().noLootTable();
    }

    private static BlockBehaviour.Properties properties(final String id) {
        final var properties = BlockBehaviour.Properties.of()
            .setId(ResourceKey.create(
                Registries.BLOCK,
                Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, id)
            ))
            .mapColor(mapColor(id))
            .strength(id.contains("barrier") ? -1.0F : 1.5F, 6.0F)
            .sound(sound(id));
        if ("perpetualice".equals(id)) {
            properties.friction(0.98F);
        }
        if (isMetalBlock(id)) {
            properties.requiresCorrectToolForDrops();
        }
        if (ContentCatalog.NON_SOLID.contains(id) && !id.equals("barrier") && !id.equals("force")) {
            properties.noCollision().noOcclusion();
        }
        if (SculptedBlockCatalog.contains(id)) {
            properties.noOcclusion();
        }
        if (id.endsWith("_shaded_glass")) {
            final String color = id.substring(0, id.length() - "_shaded_glass".length());
            properties.mapColor(net.minecraft.world.level.material.MapColor.DYE_TO_DEFAULT_COLOR.pick(
                net.minecraft.world.item.DyeColor.byName(color, net.minecraft.world.item.DyeColor.WHITE)));
        } else if (id.contains("light") || id.contains("glow") || id.contains("ember") || id.contains("portal")) {
            properties.lightLevel(_ -> 12);
        }
        return properties;
    }

    private static boolean isMetalBlock(final String id) {
        return id.contains("silver") || id.contains("delvealloy");
    }

    private static boolean wooden(final String id) {
        return id.contains("wood") || id.contains("log") || id.contains("leaves")
            || id.endsWith("stockade") || id.endsWith("_slab");
    }

    private static MapColor mapColor(final String id) {
        if (id.contains("ice") || id.contains("snow")) {
            return MapColor.ICE;
        }
        if (wooden(id)) {
            return MapColor.WOOD;
        }
        return id.contains("blood") ? MapColor.COLOR_RED : MapColor.STONE;
    }

    private static net.minecraft.resources.ResourceKey<net.minecraft.world.level.block.sounds.BlockSoundSet> sound(final String id) {
        if (id.contains("glass") || id.contains("ice") || id.contains("mirror")) {
            return BlockSoundSets.GLASS;
        }
        if (wooden(id)) {
            return BlockSoundSets.WOOD;
        }
        return BlockSoundSets.STONE;
    }

    private record BlockFactoryRule(
        Predicate<String> selector,
        BiFunction<String, BlockBehaviour.Properties, Block> factory
    ) {
        private boolean supports(final String id) {
            return selector.test(id);
        }

        private Block create(final String id, final BlockBehaviour.Properties properties) {
            return factory.apply(id, properties);
        }
    }
}
