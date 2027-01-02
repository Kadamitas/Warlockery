package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.Warlockery;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;

public final class BrewCompatibilityTags {
    static final TagKey<Block> GASES = tag(Registries.BLOCK, "brew_gases");
    static final TagKey<Block> SUBSTITUTABLE = tag(Registries.BLOCK, "brew_substitutable");
    static final TagKey<Block> SPROUTING_BRANCHES = tag(Registries.BLOCK, "brew_sprouting_branches");
    static final TagKey<DamageType> MAGICAL = tag(Registries.DAMAGE_TYPE, "magical_damage");
    static final TagKey<EntityType<?>> REINCARNATION_CANDIDATES = tag(Registries.ENTITY_TYPE, "reincarnation_candidates");
    static final TagKey<EntityType<?>> GROTESQUE_IMMUNE = tag(Registries.ENTITY_TYPE, "grotesque_immune");
    static final TagKey<EntityType<?>> BODEGA_TARGETS = tag(Registries.ENTITY_TYPE, "bodega_targets");

    public static final TagKey<Biome> WINTER = tag(Registries.BIOME, "brew_seasons/winter");
    static final List<TagKey<Biome>> SEASONS = List.of(
        tag(Registries.BIOME, "brew_seasons/spring"),
        tag(Registries.BIOME, "brew_seasons/summer"),
        tag(Registries.BIOME, "brew_seasons/autumn"),
        WINTER
    );

    private BrewCompatibilityTags() {
    }

    private static <T> TagKey<T> tag(final ResourceKey<? extends Registry<T>> registry, final String path) {
        return TagKey.create(registry, Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, path));
    }
}
