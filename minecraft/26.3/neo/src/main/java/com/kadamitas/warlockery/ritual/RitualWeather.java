package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.brew.BrewMarkerState;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;

import static com.kadamitas.warlockery.ritual.RitualTerrainRuntime.arc;
import static com.kadamitas.warlockery.ritual.RitualTerrainRuntime.repeat;

final class RitualWeather {
    private RitualWeather() {}

    static boolean iceSphere(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
        final int radius, final int helpers) {
        if (helpers < 2) return false;
        final int limit = helpers == 2 ? radius : helpers <= 5 ? radius * 3 / 2 : radius * 2;
        final Block ice = ModBlocks.ALL.get("perpetualice").get();
        return repeat(level, center, 5, stage -> {
            final int current = stage + 4;
            if (stage % 2 == 0) {
                drawShell(level, center, caster, current, ice);
                drawShell(level, center, caster, current - 2, Blocks.AIR);
            }
            if (current == limit) drainInterior(level, center, caster, limit, ice);
            return current < limit;
        });
    }

    private static void drawShell(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
        final int radius, final Block block) {
        arc(radius, 1 - radius, (r, y, error) -> arc(r, error, (x, z, _) -> {
            for (int dx : new int[] {x, -x}) {
                for (int dy : new int[] {y, -y}) {
                    for (int dz : new int[] {z, -z}) {
                        shellCell(level, center.offset(dx, dy, dz), caster, block);
                        shellCell(level, center.offset(dz, dy, dx), caster, block);
                        shellCell(level, center.offset(dy, dx, dz), caster, block);
                        shellCell(level, center.offset(dz, dx, dy), caster, block);
                    }
                }
            }
        }));
    }

    private static void shellCell(final ServerLevel level, final BlockPos pos, final @Nullable Player caster,
        final Block block) {
        if (!level.isLoaded(pos)) return;
        final BlockState state = level.getBlockState(pos);
        if (!state.is(block) && (state.isAir() || state.is(Blocks.WATER) || state.is(Blocks.ICE)
            || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.SHORT_GRASS) || state.is(Blocks.FERN)
            || state.is(Blocks.VINE) || state.is(Blocks.LILY_PAD) || state.is(Blocks.CACTUS)
            || state.is(Blocks.DEAD_BUSH) || state.is(net.minecraft.tags.BlockTags.SMALL_FLOWERS)
            || state.is(ModBlocks.ALL.get("perpetualice").get())) && MagicBlockProtection.mayReplace(level, pos, caster)) {
            level.setBlockAndUpdate(pos, block.defaultBlockState());
        }
    }

    private static void drainInterior(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
        final int radius, final Block ice) {
        for (int vertical : new int[] {1, -1}) {
            for (int y = vertical > 0 ? 0 : -1; Math.abs(y) <= radius; y += vertical) {
                final BlockPos layer = center.above(y);
                if (level.getBlockState(layer).is(ice)) break;
                for (int x = -radius - 1; x <= radius; x++) {
                    for (int forward : new int[] {1, -1}) {
                        for (int z = forward > 0 ? 0 : -1; Math.abs(z) <= radius; z += forward) {
                            final BlockPos pos = layer.offset(x, 0, z);
                            if (!level.isLoaded(pos)) break;
                            final BlockState state = level.getBlockState(pos);
                            if (state.is(ice)) break;
                            if (state.is(Blocks.WATER) && MagicBlockProtection.mayReplace(level, pos, caster)) {
                                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                            }
                        }
                    }
                }
            }
        }
    }

    static boolean rainOfToads(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
        final RitualDefinition definition) {
        if (RitualManager.helpers(level, center, caster) < 1) return false;
        final var random = level.getRandom();
        return repeat(level, center, 30, stage -> {
            if (stage <= 4) {
                final var weather = level.getWeatherData();
                if (stage == 4 && !weather.isRaining()) {
                    weather.setRainTime((300 + random.nextInt(600)) * 20);
                    weather.setRaining(true);
                }
                final BlockPos pos = strike(random, center, definition.radius());
                if (MagicBlockProtection.mayUse(level, pos, caster)) {
                    final var bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
                    if (bolt != null) {
                        bolt.snapTo(pos.getX(), pos.getY(), pos.getZ());
                        level.addFreshEntity(bolt);
                    }
                }
                return true;
            }
            // Re-roll the upper bound on each attempt, just as the original shower does.
            for (int n = 0; n < 8 + random.nextInt(definition.count()); n++) {
                final BlockPos column = strike(random, center, definition.radius());
                if (!level.isLoaded(column)) continue;
                final BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
                if (!level.isEmptyBlock(pos)) continue;
                if (ModEntities.ALL.get("toad").get().create(level, EntitySpawnReason.EVENT) instanceof LivingEntity toad) {
                    toad.snapTo(pos.getX(), pos.getY() + 8 + random.nextInt(7), pos.getZ());
                    BrewMarkerState.poisonToad(toad, 30, 0);
                    level.addFreshEntity(toad);
                }
            }
            return stage * 30 < definition.duration();
        });
    }

    private static BlockPos strike(final RandomSource random, final BlockPos center, final int radius) {
        return center.offset(axis(random, radius), 0, axis(random, radius));
    }

    private static int axis(final RandomSource random, final int radius) {
        final int spread = Math.max(0, radius - 5);
        final int offset = random.nextInt(2 * spread + 1);
        return offset - radius + (offset > spread ? 10 : 0);
    }
}
