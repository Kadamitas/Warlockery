package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.entity.infernal.HellhoundEntity;
import com.kadamitas.warlockery.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;

public final class HippocampusSpawnGameTests {
    private HippocampusSpawnGameTests() {
    }

    public static void spawnsInOceanWater(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final BlockPos pool = new BlockPos(16, 16, 16);
        final BlockPos pos = helper.absolutePos(pool);
        final var biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
        final var original = level.getBiome(pos);
        final BlockPos min = pos.offset(-6, -6, -6);
        final BlockPos max = pos.offset(6, 6, 6);
        @SuppressWarnings("unchecked")
        final EntityType<HellhoundEntity> type = (EntityType<HellhoundEntity>) ModEntities.ALL.get("hellhound").get();
        helper.assertTrue(SpawnPlacements.getPlacementType(type) == SpawnPlacementTypes.IN_WATER,
            "the Hippocampus uses water placement");
        try {
            BlockPos.betweenClosedStream(pool.offset(-2, -1, -2), pool.offset(2, 2, 2))
                .forEach(block -> helper.setBlock(block, Blocks.WATER));
            FillBiomeCommand.fill(level, min, max, biomes.getOrThrow(Biomes.NETHER_WASTES));
            helper.assertFalse(listed(level, type, pos), "the old Nether spawn is gone");
            helper.assertFalse(allowed(level, type, pos), "even a pool outside ocean biomes is ineligible");

            FillBiomeCommand.fill(level, min, max, biomes.getOrThrow(Biomes.OCEAN));
            helper.assertTrue(listed(level, type, pos), "the ocean spawn table includes Hippocampus");
            helper.assertTrue(allowed(level, type, pos), "open ocean water accepts a natural spawn");
            helper.assertFalse(allowed(level, type, pos.above(2)), "a single water block at the surface is too shallow");
            helper.assertFalse(allowed(level, type, pos.above(3)), "air above an ocean is ineligible");

            final HellhoundEntity creature = helper.spawn(type, pool, EntitySpawnReason.NATURAL);
            helper.assertTrue(creature.checkSpawnRules(level, EntitySpawnReason.NATURAL)
                && creature.checkSpawnObstruction(level), "the living mob can spawn submerged");
            helper.assertTrue(creature.typeHolder().is(EntityTypeTags.CAN_BREATHE_UNDER_WATER),
                "the underwater breathing tag includes Hippocampus");
            @SuppressWarnings("deprecation")
            final boolean breathes = creature.canBreatheUnderwater();
            helper.assertTrue(breathes, "the Hippocampus can breathe underwater");
        } finally {
            FillBiomeCommand.fill(level, min, max, original);
        }
        helper.succeed();
    }

    private static boolean listed(final ServerLevel level, final EntityType<?> type, final BlockPos pos) {
        return level.getChunkSource().getGenerator()
            .getMobsAt(level.getBiome(pos), level.structureManager(), type.getCategory(), pos)
            .unwrap().stream().anyMatch(entry -> entry.value().type() == type);
    }

    private static boolean allowed(final ServerLevel level, final EntityType<?> type, final BlockPos pos) {
        return SpawnPlacements.isSpawnPositionOk(type, level, pos)
            && SpawnPlacements.checkSpawnRules(type, level, EntitySpawnReason.NATURAL, pos, level.getRandom());
    }
}
