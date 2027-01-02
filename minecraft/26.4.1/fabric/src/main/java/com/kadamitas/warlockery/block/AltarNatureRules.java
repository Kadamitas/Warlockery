package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.item.ResourceCompatibilityTags;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockItemTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class AltarNatureRules {
    private AltarNatureRules() {}

    public record Source(int value, int limit) {
        public int contribution(final int count) {
            return Math.clamp(count, 0, limit) * value;
        }
    }

    // The original limits apply per block, including metadata variants of one block.
    // Keep the old groups where Minecraft split their variants into distinct IDs.
    private record Kind(String group, Source source) {}
    private static final Kind NONE = new Kind("", new Source(0, 0));
    private static final Kind EGG = new Kind("paradox_egg", new Source(1_000, 1));

    public static final class Tally {
        private final Map<Block, Kind> kinds = new IdentityHashMap<>();
        private final Map<Kind, Integer> counts = new HashMap<>();

        public void add(final BlockState state) {
            if (state.isAir()) return;
            final Kind kind = kinds.computeIfAbsent(state.getBlock(), ignored -> classify(state));
            if (kind != NONE) counts.merge(kind, 1, Integer::sum);
        }

        public int capacity(final boolean attachedEgg) {
            int total = attachedEgg && !counts.containsKey(EGG) ? EGG.source.contribution(1) : 0;
            for (final var entry : counts.entrySet()) {
                total += entry.getKey().source.contribution(entry.getValue());
            }
            return total;
        }
    }

    private static Kind kind(final String group, final int value, final int limit) {
        return new Kind(group, new Source(value, limit));
    }

    private static Kind classify(final BlockState state) {
        final var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        final String key = id.toString();
        if (state.is(ResourceCompatibilityTags.Blocks.ALTAR_POWER_HEARTS)) return kind(key, 40, 2);
        if (state.is(WarlockeryTags.Blocks.ALTAR_PARADOX_EGG_UPGRADES)) return EGG;
        if (id.getNamespace().equals(Warlockery.MOD_ID)) {
            switch (id.getPath()) {
                case "hex_log", "rowan_log", "alder_log", "hawthorn_log" -> { return kind("magic_log", 3, 100); }
                case "hex_leaves", "rowan_leaves", "alder_leaves", "hawthorn_leaves" -> { return kind("magic_leaves", 4, 50); }
                case "hex_sapling", "rowan_sapling", "alder_sapling", "hawthorn_sapling" -> { return kind("magic_sapling", 4, 20); }
                case "belladonna", "mandrake", "artichoke", "snowbell", "embermoss" -> { return kind(key, 4, 20); }
                case "spanishmoss", "somniancotton" -> { return kind(key, 3, 20); }
                case "glintweed" -> { return kind(key, 2, 20); }
                case "crittersnare", "bloodrose", "grassper" -> { return kind(key, 2, 10); }
            }
        }
        if (id.getNamespace().equals("minecraft")) {
            switch (id.getPath()) {
                case "grass_block" -> { return kind(key, 2, 80); }
                case "dirt", "coarse_dirt", "podzol" -> { return kind("dirt", 1, 80); }
                case "farmland" -> { return kind(key, 1, 100); }
                case "short_grass", "fern" -> { return kind("grass", 3, 50); }
                case "dandelion" -> { return kind(key, 4, 30); }
                case "poppy", "blue_orchid", "allium", "azure_bluet", "red_tulip", "orange_tulip",
                     "white_tulip", "pink_tulip", "oxeye_daisy" -> { return kind("red_flower", 4, 30); }
                case "wheat", "carrots", "potatoes", "pumpkin", "carved_pumpkin", "melon" -> { return kind(key, 4, 20); }
                case "red_mushroom", "brown_mushroom", "brown_mushroom_block", "red_mushroom_block",
                     "cocoa" -> { return kind(key, 3, 20); }
                case "attached_pumpkin_stem", "pumpkin_stem" -> { return kind("pumpkin_stem", 3, 20); }
                case "attached_melon_stem", "melon_stem" -> { return kind("melon_stem", 3, 20); }
                case "cactus", "sugar_cane" -> { return kind(key, 3, 50); }
                case "vine" -> { return kind(key, 2, 50); }
                case "dragon_egg" -> { return kind(key, 250, 1); }
                case "oak_log", "spruce_log", "birch_log", "jungle_log" -> { return kind("log", 2, 50); }
                case "acacia_log", "dark_oak_log" -> { return kind("log2", 2, 50); }
                case "oak_leaves", "spruce_leaves", "birch_leaves", "jungle_leaves" -> { return kind("leaves", 3, 100); }
                case "acacia_leaves", "dark_oak_leaves" -> { return kind("leaves2", 3, 100); }
                case "oak_sapling", "spruce_sapling", "birch_sapling", "jungle_sapling",
                     "acacia_sapling", "dark_oak_sapling" -> { return kind("sapling", 4, 20); }
            }
        }
        if (state.is(BlockTags.LOGS)) return kind(key, 2, 50);
        if (state.is(BlockTags.LEAVES)) return kind(key, 3, 100);
        if (state.is(BlockItemTags.SAPLINGS.block())) return kind(key, 4, 20);
        if (state.is(WarlockeryTags.Blocks.ALTAR_NATURAL_GROUND)) return kind(key, 1, 80);
        if (state.is(WarlockeryTags.Blocks.ALTAR_NATURAL_WATER)) return kind(key, 1, 50);
        if (state.is(BlockTags.FLOWERS) || state.is(BlockTags.CROPS)
            || state.is(WarlockeryTags.Blocks.ALTAR_NATURAL_POWER)) return kind(key, 2, 4);
        return NONE;
    }
}
