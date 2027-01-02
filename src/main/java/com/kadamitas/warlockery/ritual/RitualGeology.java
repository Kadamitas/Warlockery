package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.block.entity.CircleHeartBlockEntity;
import com.kadamitas.warlockery.brew.BrewArea;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

import static com.kadamitas.warlockery.ritual.RitualTerrainRuntime.arc;
import static com.kadamitas.warlockery.ritual.RitualTerrainRuntime.repeat;

/** The lifted ground, fissure and volcano each advance by one stage per pulse. */
final class RitualGeology {
    private static final int[] DX = {0, 1, 1, 1, 0, -1, -1, -1};
    private static final int[] DZ = {-1, -1, 0, 1, 1, 1, 0, -1};

    private RitualGeology() {}

    static boolean fissure(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
        final int length, final int heading) {
        final int width = RitualManager.helpers(level, center, caster) > 2 ? 3 : 1;
        final var random = level.getRandom();
        final List<BlockPos> path = new ArrayList<>();
        int direction = heading & 7;
        BlockPos pos = center.below();
        for (int step = 0; step < length - 1; step++) {
            final int turn = random.nextInt(Math.max(20 - step / 2, 6));
            if (turn <= 1) {
                final int clockwise = direction == 0 ? 1 : -1;
                direction = (direction + (turn == 0 ? clockwise : -clockwise)) & 7;
            }
            pos = pos.offset(DX[direction], 0, DZ[direction]);
            if (step >= 4) path.add(pos);
        }
        return repeat(level, center, 1, stage -> {
            final int radius = width + (random.nextInt(3) == 0 ? 1 : 0);
            final int depth = 8 + random.nextInt(5);
            // BrewArea counts the centre as the first block of its radius.
            BrewArea.circle(path.get(stage - 1), radius + 1).distinct().forEach(top -> {
                if (!level.isLoaded(top)) return;
                for (int down = 0; down < depth; down++) {
                    final BlockPos cell = top.below(down);
                    if (!level.isEmptyBlock(cell) && MagicBlockProtection.mayExcavate(level, cell, caster)) {
                        level.setBlockAndUpdate(cell, Blocks.AIR.defaultBlockState());
                    }
                }
            });
            return stage < path.size();
        });
    }

    static boolean lift(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
        final RitualDefinition definition, final boolean local) {
        final int radius = definition.radius() + 2 * Math.min(6, RitualManager.helpers(level, center, caster));
        final int headroom = 2 * definition.radius();
        final int depth = definition.count();
        begin(level, center);
        // A local rite rises with its golden heart. A waystone continues to mark a fixed point.
        final BlockPos.MutableBlockPos anchor = center.mutable();
        return repeat(level, center, 5, stage -> {
            final BlockPos origin = anchor.immutable();
            final boolean follow = local && level.getBlockEntity(origin) instanceof CircleHeartBlockEntity;
            for (int height = headroom; height >= -depth; height--) {
                final BlockPos layer = origin.above(height);
                spans(radius, (left, right, dz) -> {
                    for (int x = left; x <= right; x++) {
                        final BlockPos from = layer.offset(x, 0, dz);
                        if (!level.isLoaded(from) || level.isEmptyBlock(from)) continue;
                        if (layer.getY() != origin.getY() - 1 && (Math.abs(dz) == radius || x == left || x == right)
                            && level.getRandom().nextInt(7) == 0) continue;
                        if (MagicBlockProtection.lift(level, from, caster) && follow && from.equals(origin)) {
                            anchor.move(Direction.UP);
                        }
                    }
                });
            }
            final AABB bounds = new AABB(origin.getX() - radius, origin.getY(), origin.getZ() - radius,
                origin.getX() + radius, origin.getY() + headroom, origin.getZ() + radius);
            liftOccupants(level, origin, bounds, radius, false);
            return stage < depth - 1;
        });
    }

    private static void liftOccupants(final ServerLevel level, final BlockPos center, final AABB bounds,
        final double radius, final boolean volcano) {
        for (final Entity entity : level.getEntities((Entity) null, bounds)) {
            final double y = volcano ? bounds.minY : entity.getY();
            if (entity.distanceToSqr(center.getX(), y, center.getZ()) <= radius * radius
                && (!volcano || level.getBlockState(entity.blockPosition()).isSolid())) {
                entity.teleportTo(entity.getX(), entity.getY() + 1, entity.getZ());
            }
        }
    }

    private static void begin(final ServerLevel level, final BlockPos center) {
        level.playSound(null, center, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1, 1);
        level.sendParticles(ParticleTypes.PORTAL, center.getX() + 0.5, center.getY() + 1, center.getZ() + 0.5,
            16, 0.5, 1, 0.5, 0.05);
    }

    private static boolean lava(final ServerLevel level, final BlockPos pos) {
        final var fluid = level.getFluidState(pos);
        return fluid.isSource() && fluid.typeHolder().is(WarlockeryTags.Fluids.VOLCANIC_FLUIDS);
    }

    static int lavaNeighbors(final ServerLevel level, final BlockPos center) {
        int best = 0;
        for (BlockPos pos = center; pos.getY() >= level.getMinY(); pos = pos.below()) {
            if (level.getBlockState(pos).is(Blocks.BEDROCK)) break;
            if (!lava(level, pos)) continue;
            // The two diagonal probes are intentional. The old rite sampled an uneven lava seam.
            int count = 0;
            for (BlockPos neighbor : List.of(pos.below(), pos.west(), pos.east().below(),
                pos.north(), pos.south(), pos.south().above())) {
                if (level.isLoaded(neighbor) && lava(level, neighbor)) count++;
            }
            best = Math.max(best, count);
            if (best >= RitualTerrainRuntime.REQUIRED_VOLCANIC_SOURCES) break;
        }
        return best;
    }

    static boolean volcano(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
        final int baseRadius, final boolean local) {
        if (lavaNeighbors(level, center) < RitualTerrainRuntime.REQUIRED_VOLCANIC_SOURCES) return false;
        final int helpers = Math.min(6, RitualManager.helpers(level, center, caster));
        final int height = 8 + 4 * helpers;
        final int radius = baseRadius + 2 * helpers;
        final var heart = local && level.getBlockEntity(center) instanceof CircleHeartBlockEntity circle
            ? circle : null;
        begin(level, center);
        return repeat(level, center, 15, stage -> {
            if (stage <= height) {
                for (int y = 1; y <= stage; y++) {
                    final float r = radius - (float) (height - stage - 1 + y) * radius / height;
                    final BlockPos layer = center.above(y - 1);
                    cone(level, layer, caster, Math.max(1, (int) Math.ceil(r)), y, true);
                    if (stage == height) {
                        for (int down = 1; down <= 4; down++) {
                            cone(level, center.below(down), caster, Math.max(radius + 1 - down, 2), y, false);
                        }
                    }
                    final AABB bounds = new AABB(center.getX() - r, layer.getY() + 1, center.getZ() - r,
                        center.getX() + r, layer.getY() + 1, center.getZ() + r);
                    liftOccupants(level, center, bounds, r, true);
                }
            } else if (stage == height * 2) {
                drain(level, center, caster, heart);
                return false;
            } else if (stage == height * 2 - 1) {
                final BlockPos summit = center.above(height - 1);
                erupt(level, summit, caster);
                change(level, center.above(), caster, Blocks.LAVA);
                if (baseRadius == 16) {
                    if (level.getRandom().nextInt(4) == 0) erupt(level, summit.above(), caster);
                } else {
                    final int spill = level.getRandom().nextInt(8);
                    if (spill < 4) {
                        final Direction side = Direction.from2DDataValue((spill + 3) & 3);
                        change(level, summit.relative(side), caster, Blocks.AIR);
                    }
                }
            } else {
                change(level, center.above(), caster, Blocks.STONE);
                change(level, center.above(stage - height), caster, Blocks.LAVA);
            }
            return true;
        });
    }

    private static void cone(final ServerLevel level, final BlockPos layer, final @Nullable Player caster,
        final int radius, final int height, final boolean replace) {
        final var random = level.getRandom();
        spans(radius, (left, right, dz) -> {
            final int start = left + (radius > 1 && random.nextInt(5) == 0 ? 1 : 0);
            final int end = right - (radius > 1 && random.nextInt(5) == 0 ? 1 : 0);
            for (int x = start; x <= end; x++) {
                if (x == 0 && dz == 0) continue;
                final BlockPos pos = layer.offset(x, 0, dz);
                if (!level.isLoaded(pos) || !replace && !level.isEmptyBlock(pos)) continue;
                final boolean foot = height < 3 && (x == start || x == end || Math.abs(dz) == radius);
                final Block material = foot && random.nextInt(5) != 0 ? Blocks.GRASS_BLOCK : Blocks.STONE;
                if (!level.getBlockState(pos).is(material) && MagicBlockProtection.mayExcavate(level, pos, caster)) {
                    level.setBlockAndUpdate(pos, material.defaultBlockState());
                }
            }
        });
    }

    private static void erupt(final ServerLevel level, final BlockPos pos, final @Nullable Player caster) {
        if (!MagicBlockProtection.mayReplace(level, pos, caster)) return;
        // Flowing lava with metadata zero was an active source. A shallow flow would evaporate.
        level.setBlockAndUpdate(pos, Blocks.LAVA.defaultBlockState());
        if (level.getBlockState(pos).is(Blocks.LAVA)) {
            level.scheduleTick(pos, Fluids.LAVA, Fluids.LAVA.getTickDelay(level));
        }
    }

    private static void drain(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
        final @Nullable CircleHeartBlockEntity heart) {
        if (heart != null && level.getBlockEntity(center) == heart
            && !RitualSessionData.get(level).isActive(center) && MagicBlockProtection.mayUse(level, center, caster)) {
            level.setBlockAndUpdate(center, Blocks.AIR.defaultBlockState());
        }
        BlockPos pos = center;
        while (pos.getY() >= level.getMinY() && !level.getBlockState(pos).is(Blocks.LAVA)) {
            if (level.getBlockState(pos).is(Blocks.BEDROCK)) return;
            change(level, pos, caster, Blocks.AIR);
            pos = pos.below();
        }
        while (pos.getY() >= level.getMinY() && level.getBlockState(pos).is(Blocks.LAVA)) {
            for (BlockPos cell : List.of(pos, pos.east(), pos.west(), pos.south(), pos.north())) {
                if (level.isLoaded(cell) && level.getBlockState(cell).is(Blocks.LAVA)) {
                    change(level, cell, caster, Blocks.AIR);
                }
            }
            pos = pos.below();
        }
    }

    private static void change(final ServerLevel level, final BlockPos pos, final @Nullable Player caster,
        final Block block) {
        if (level.getBlockState(pos) != block.defaultBlockState() && MagicBlockProtection.mayReplace(level, pos, caster)) {
            level.setBlockAndUpdate(pos, block.defaultBlockState());
        }
    }

    private static void spans(final int radius, final RitualTerrainRuntime.Arc visitor) {
        arc(radius, 1 - radius, (x, z, _) -> {
            visitor.visit(-x, x, z);
            visitor.visit(-z, z, x);
            visitor.visit(-x, x, -z);
            visitor.visit(-z, z, -x);
        });
    }
}
