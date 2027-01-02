package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.item.BiomeNoteState;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;

public final class BiomeRitualGameTests {
    private BiomeRitualGameTests() {
    }

    public static void climateShiftUsesBoundBookTarget(final GameTestHelper helper) {
        final BlockPos center = helper.absolutePos(new BlockPos(1, 1, 1));
        final ItemStack staleBook = new ItemStack(ModItems.ALL.get("bookbiomes2").get());
        BiomeNoteState.write(staleBook, Identifier.fromNamespaceAndPath("missing_mod", "forgotten_biome"));
        final ItemEntity staleOffering = drop(helper, center, staleBook);
        helper.assertTrue(
            RitualManager.nearbyRecordedBiome(helper.getLevel(), center).isEmpty(),
            "a removed mod biome must not satisfy the ritual"
        );
        helper.assertFalse(
            RitualManager.actionEnvironmentRequirement(RitualAction.CLIMATE_SHIFT, 16, helper.getLevel(), center)
                .orElseThrow().met(),
            "a stale biome book must leave the climate rite unready"
        );
        staleOffering.discard();

        final ItemStack book = new ItemStack(ModItems.ALL.get("bookbiomes2").get());
        BiomeNoteState.write(book, Biomes.DESERT.identifier());
        drop(helper, center, book);
        final ChunkPos centerChunk = ChunkPos.containing(center);
        final int minX = centerChunk.getMinBlockX();
        final int maxX = centerChunk.getMaxBlockX();
        final int minZ = centerChunk.getMinBlockZ();
        final int maxZ = centerChunk.getMaxBlockZ();
        final int sampleY = center.getY();
        final List<BiomeSample> neighboringBiomes = List.of(
            new BlockPos(minX - 1, sampleY, minZ + 8),
            new BlockPos(maxX + 1, sampleY, minZ + 8),
            new BlockPos(minX + 8, sampleY, minZ - 1),
            new BlockPos(minX + 8, sampleY, maxZ + 1),
            new BlockPos(minX - 1, sampleY, minZ - 1),
            new BlockPos(minX - 1, sampleY, maxZ + 1),
            new BlockPos(maxX + 1, sampleY, minZ - 1),
            new BlockPos(maxX + 1, sampleY, maxZ + 1)
        ).stream().map(position -> new BiomeSample(
            position,
            storedBiome(helper.getLevel(), position)
        )).toList();

        helper.assertValueEqual(
            RitualManager.nearbyRecordedBiome(helper.getLevel(), center).orElseThrow(),
            Biomes.DESERT.identifier(),
            "ritual target biome"
        );
        RitualManager.INSTANCE.complete(
            helper.getLevel(),
            center,
            null,
            Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "climate_change"),
            0
        );

        for (int y = helper.getLevel().getMinY(); y < helper.getLevel().getMaxY(); y += 4) {
            for (int xOffset = 0; xOffset < 16; xOffset += 4) {
                for (int zOffset = 0; zOffset < 16; zOffset += 4) {
                    final BlockPos quartCell = new BlockPos(minX + xOffset, y, minZ + zOffset);
                    helper.assertValueEqual(
                        storedBiome(helper.getLevel(), quartCell),
                        Optional.of(Biomes.DESERT),
                        "selected chunk quart biome"
                    );
                }
            }
        }
        neighboringBiomes.forEach(sample -> helper.assertValueEqual(
            storedBiome(helper.getLevel(), sample.position()),
            sample.biome(),
            "an unempowered cast must not rewrite any adjacent chunk quart cell"
        ));
        helper.succeed();
    }

    private static ItemEntity drop(final GameTestHelper helper, final BlockPos position, final ItemStack stack) {
        final ItemEntity entity = new ItemEntity(
            helper.getLevel(), position.getX() + 0.5, position.getY() + 0.5, position.getZ() + 0.5, stack
        );
        helper.getLevel().addFreshEntity(entity);
        return entity;
    }

    private static Optional<ResourceKey<Biome>> storedBiome(final ServerLevel level, final BlockPos position) {
        return level.getChunkAt(position).getNoiseBiome(
            QuartPos.fromBlock(position.getX()),
            QuartPos.fromBlock(position.getY()),
            QuartPos.fromBlock(position.getZ())
        ).unwrapKey();
    }

    private record BiomeSample(BlockPos position, Optional<ResourceKey<Biome>> biome) {
    }
}
