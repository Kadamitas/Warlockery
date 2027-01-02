package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.brew.BrewArea;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SpellParticleOption;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/** An offering selects a biome family. Glowstone indexes its members in the old registration order. */
final class ClimateFocus {
    // Several once-distinct hills, shores and lowlands now share a biome. Keep their selection slots.
    private static final Map<Item, List<ResourceKey<Biome>>> FAMILIES = Map.ofEntries(
        Map.entry(Items.OAK_SAPLING, List.of(Biomes.FOREST, Biomes.TAIGA, Biomes.TAIGA, Biomes.FOREST,
            Biomes.SPARSE_JUNGLE, Biomes.BIRCH_FOREST, Biomes.BIRCH_FOREST, Biomes.DARK_FOREST,
            Biomes.SNOWY_TAIGA, Biomes.SNOWY_TAIGA, Biomes.OLD_GROWTH_PINE_TAIGA, Biomes.OLD_GROWTH_PINE_TAIGA,
            Biomes.WINDSWEPT_FOREST, Biomes.FLOWER_FOREST, Biomes.OLD_GROWTH_SPRUCE_TAIGA,
            Biomes.WOODED_BADLANDS)),
        Map.entry(Items.SHORT_GRASS, List.of(Biomes.PLAINS, Biomes.SAVANNA, Biomes.SAVANNA_PLATEAU,
            Biomes.SUNFLOWER_PLAINS, Biomes.DESERT, Biomes.ERODED_BADLANDS, Biomes.BADLANDS)),
        Map.entry(Items.OBSIDIAN, List.of(Biomes.WINDSWEPT_HILLS, Biomes.SNOWY_SLOPES,
            Biomes.WINDSWEPT_HILLS, Biomes.WINDSWEPT_FOREST)),
        Map.entry(Items.STONE, List.of(Biomes.WINDSWEPT_HILLS, Biomes.TAIGA, Biomes.DESERT, Biomes.JUNGLE,
            Biomes.FOREST, Biomes.BIRCH_FOREST, Biomes.SNOWY_TAIGA, Biomes.OLD_GROWTH_PINE_TAIGA,
            Biomes.WINDSWEPT_GRAVELLY_HILLS, Biomes.FLOWER_FOREST, Biomes.TAIGA, Biomes.ICE_SPIKES, Biomes.JUNGLE,
            Biomes.SPARSE_JUNGLE, Biomes.OLD_GROWTH_BIRCH_FOREST, Biomes.OLD_GROWTH_BIRCH_FOREST,
            Biomes.DARK_FOREST, Biomes.SNOWY_TAIGA, Biomes.WINDSWEPT_GRAVELLY_HILLS, Biomes.WINDSWEPT_SAVANNA,
            Biomes.WINDSWEPT_SAVANNA)),
        Map.entry(Items.SLIME_BALL, List.of(Biomes.SWAMP, Biomes.SWAMP)),
        Map.entry(Items.WATER_BUCKET, List.of(Biomes.OCEAN, Biomes.RIVER, Biomes.FROZEN_OCEAN,
            Biomes.FROZEN_RIVER, Biomes.DEEP_OCEAN)),
        Map.entry(Items.CACTUS, List.of(Biomes.DESERT, Biomes.DESERT, Biomes.BADLANDS, Biomes.WOODED_BADLANDS,
            Biomes.BADLANDS, Biomes.DESERT, Biomes.ERODED_BADLANDS, Biomes.WOODED_BADLANDS, Biomes.BADLANDS)),
        Map.entry(ModItems.ALL.get("ingredient_icy_needle").get(), List.of(Biomes.FROZEN_OCEAN,
            Biomes.FROZEN_RIVER, Biomes.SNOWY_PLAINS, Biomes.SNOWY_SLOPES, Biomes.SNOWY_BEACH, Biomes.SNOWY_TAIGA,
            Biomes.SNOWY_TAIGA, Biomes.ICE_SPIKES, Biomes.SNOWY_TAIGA)),
        Map.entry(Items.JUNGLE_SAPLING, List.of(Biomes.JUNGLE, Biomes.JUNGLE, Biomes.SPARSE_JUNGLE)),
        Map.entry(Items.NETHERRACK, List.of(Biomes.SNOWY_PLAINS)),
        Map.entry(Items.SAND, List.of(Biomes.BEACH, Biomes.MUSHROOM_FIELDS, Biomes.STONY_SHORE, Biomes.SNOWY_BEACH)),
        Map.entry(Items.RED_MUSHROOM, List.of(Biomes.MUSHROOM_FIELDS, Biomes.MUSHROOM_FIELDS))
    );
    private static final TagKey<Biome> MAGICAL = TagKey.create(Registries.BIOME,
        Identifier.fromNamespaceAndPath("c", "is_magical"));

    private ClimateFocus() {}

    static boolean allowed(final ServerLevel level, final BlockPos center) {
        return !level.dimension().equals(Level.NETHER) && !level.dimension().equals(Level.END)
            && !level.getBiome(center).is(BiomeTags.IS_NETHER) && !level.getBiome(center).is(BiomeTags.IS_END);
    }

    private static List<ItemEntity> nearby(final ServerLevel level, final BlockPos center) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(
            center.getX() - 8, center.getY() - 2, center.getZ() - 8,
            center.getX() + 8, center.getY() + 2, center.getZ() + 8), ItemEntity::isAlive);
    }

    static boolean present(final ServerLevel level, final BlockPos center) {
        return nearby(level, center).stream().anyMatch(offering -> {
            final Item item = offering.getItem().getItem();
            return FAMILIES.containsKey(item) || item == Items.SKELETON_SKULL
                && level.registryAccess().lookupOrThrow(Registries.BIOME).get(MAGICAL)
                    .filter(tag -> tag.size() > 0).isPresent();
        });
    }

    static boolean begin(final ServerLevel level, final BlockPos center, final @Nullable Player caster) {
        final int helpers = Math.min(6, RitualManager.helpers(level, center, caster));
        if (helpers < 4 || !present(level, center)) return false;
        level.playSound(null, center, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1, 1);
        return RitualTerrainRuntime.repeat(level, center, 20, stage -> {
            if (stage < 5) {
                level.sendParticles(SpellParticleOption.create(ParticleTypes.INSTANT_EFFECT, 0xFFFFFFFF, 1.0F),
                    center.getX() + 0.5, center.getY() + 1, center.getZ() + 0.5, 16,
                    1.5 * stage, 1.1 * stage, 1.5 * stage, 0.03);
                return true;
            }
            level.sendParticles(ParticleTypes.EXPLOSION, center.getX() + 0.5, center.getY() + 1,
                center.getZ() + 0.5, 16, 10, 7.5, 10, 0);
            shift(level, center, caster, 16 * (helpers - 3));
            return false;
        });
    }

    private static boolean apply(final ServerLevel level, final BlockPos center, final int radius,
        final @Nullable Player caster, final Holder<Biome> target, final boolean dry) {
        // A biome column used to be one block wide. Count the original circle's distinct columns per
        // 4x4 cell. Taking cells at least half full minimizes boundary error without inflating the radius.
        final Map<BlockPos, Integer> coverage = new HashMap<>();
        final List<BlockPos> footprint = BrewArea.circle(center, radius + 1).distinct().toList();
        for (BlockPos pos : footprint) {
            final BlockPos corner = new BlockPos(pos.getX() & ~3, pos.getY(), pos.getZ() & ~3);
            coverage.merge(corner, 1, Integer::sum);
        }
        final var area = new BiomeShiftPlan.Footprint(level, caster);
        coverage.forEach((corner, count) -> {
            if (count >= 8) area.include(corner);
        });
        if (area.apply(target) == 0) return false;
        if (dry) {
            for (BlockPos pos : footprint) {
                if (!area.contains(pos) || !level.isLoaded(pos)) continue;
                final BlockPos top = level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE, pos).below();
                if (level.getBlockState(top).is(Blocks.SNOW_BLOCK)
                    && MagicBlockProtection.mayReplace(level, top, caster)) {
                    level.setBlockAndUpdate(top, Blocks.AIR.defaultBlockState());
                }
            }
        }
        return true;
    }

    private static void take(final ServerLevel level, final ItemEntity item) {
        level.sendParticles(SpellParticleOption.create(ParticleTypes.INSTANT_EFFECT, 0xFFFFFFFF, 1.0F),
            item.getX(), item.getY(), item.getZ(), 16, 0.5, 1, 0.5, 0.03);
        level.playSound(null, item.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.4F, 1);
        item.discard();
    }

    private static void shift(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
        final int radius) {
        final var registry = level.registryAccess().lookupOrThrow(Registries.BIOME);
        List<? extends Holder<Biome>> biomes = List.of();
        final List<ItemEntity> taken = new ArrayList<>();
        int dust = 0;
        int weather = 0;
        for (ItemEntity entity : nearby(level, center)) {
            final Item item = entity.getItem().getItem();
            if (item == Items.GLOWSTONE_DUST) {
                dust += entity.getItem().getCount();
            } else if (item == Items.SKELETON_SKULL) {
                final var magical = registry.get(MAGICAL);
                if (magical.isEmpty() || magical.get().size() == 0) continue;
                biomes = magical.get().stream().toList();
            } else if (FAMILIES.containsKey(item)) {
                biomes = FAMILIES.get(item).stream().map(registry::getOrThrow).toList();
                if (item == Items.CACTUS) weather = -1;
                if (item == ModItems.ALL.get("ingredient_icy_needle").get()) weather = 1;
            } else continue;
            taken.add(entity);
        }
        if (biomes.isEmpty()) return;
        final int index = dust > 0 ? Math.min(dust, biomes.size()) - 1
            : biomes.size() >= 3 ? level.getRandom().nextInt(3) : 0;
        final Holder<Biome> target = biomes.get(index);
        final boolean dry = weather < 0;
        if (!apply(level, center, radius, caster, target, dry)) return;
        taken.forEach(item -> take(level, item));
        final var sky = level.getWeatherData();
        if (dry && (sky.isRaining() || sky.isThundering())) {
            sky.setRainTime(0);
            sky.setThunderTime(0);
            sky.setRaining(false);
            sky.setThundering(false);
        } else if (weather > 0 && !sky.isRaining() && !sky.isThundering()) {
            final int duration = (300 + level.getRandom().nextInt(600)) * 20;
            sky.setRainTime(duration);
            sky.setThunderTime(duration);
            sky.setRaining(true);
            sky.setThundering(false);
        }
    }
}
