package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.block.BrewLilyPadBlock;
import com.kadamitas.warlockery.brew.BrewRuntime.ImpactResult;
import com.kadamitas.warlockery.registry.ModBlocks;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

final class BrewGrowthActions {
    private BrewGrowthActions() {
    }

    static ImpactResult apply(final BrewBehavior action, final BrewImpact context) {
        int blocks = 0;
        int entities = 0;
        if (!context.skipBlocks()) {
            final BlockPos origin = context.blockCenter();
            final Direction face = context.hit() instanceof BlockHitResult hit ? hit.getDirection() : Direction.UP;
            blocks = switch (action) {
                case GROW, GROW_FLOWERS, GROW_SAPLING, HARVEST_CROPS, TILL_SOIL, PLANT_DROPS, PRUNE_LEAVES,
                     FELL_LOGS -> new BrewCultivation(context, origin, action).apply();
                case GROW_OAK, GROW_SPRUCE, GROW_BIRCH, GROW_JUNGLE, GROW_ACACIA, GROW_DARK_OAK, GROW_ROWAN,
                     GROW_ALDER, GROW_HAWTHORN -> tree(context, origin, face, action);
                case PLACE_LILIES -> lily(context, origin.relative(face));
                case WRAP_VINES -> vines(context, origin, face);
                case SPIKED -> cactus(context, origin, face);
                case SPROUT_BRANCHES -> BrewBranchGrowth.extend(context.level(), origin, face,
                    8 + 2 * context.strength(), new AABB(origin), context.owner());
                default -> throw new IllegalArgumentException("Unexpected growth action " + action);
            };
        }
        if (action == BrewBehavior.PLACE_LILIES) {
            for (LivingEntity entity : context.targets()) {
                blocks += lily(context, entity.blockPosition().above());
            }
        } else {
            final BrewMarkerKind marker = switch (action) {
                case WRAP_VINES -> BrewMarkerKind.WRAPPED_IN_VINE;
                case SPIKED -> BrewMarkerKind.SPIKED;
                case SPROUT_BRANCHES -> BrewMarkerKind.SPROUTING;
                default -> null;
            };
            if (marker != null) {
                for (LivingEntity entity : context.targets()) {
                    if (context.duration(entity, marker.defaultDuration()) > 0
                        && !BrewMarkerState.apply(entity, marker, context).isEmpty()) {
                        entities++;
                    }
                }
            }
        }
        return new ImpactResult(entities, blocks, 0);
    }

    static boolean canEdit(final ServerLevel level, final BlockPos pos, final @Nullable Entity owner) {
        return MagicBlockProtection.accessible(level, pos, owner)
            && MagicBlockProtection.mutable(level, pos, level.getBlockState(pos));
    }

    private static Optional<BlockPos> plantingSpot(
        final BrewImpact context, final BlockPos origin, final Direction face
    ) {
        final ServerLevel level = context.level();
        if (!level.isLoaded(origin)) {
            return Optional.empty();
        }
        BlockPos candidate;
        if (level.getBlockState(origin).canBeReplaced()) {
            candidate = origin;
            while (candidate.getY() > level.getMinY() && level.getBlockState(candidate.below()).canBeReplaced()) {
                candidate = candidate.below();
            }
        } else if (face == Direction.DOWN) {
            return Optional.empty();
        } else {
            candidate = origin.relative(face);
        }
        return candidate.getY() > level.getMinY() && canEdit(level, candidate, context.owner())
            && level.getBlockState(candidate).canBeReplaced() && !level.getBlockState(candidate.below()).canBeReplaced()
            ? Optional.of(candidate) : Optional.empty();
    }

    private static int tree(
        final BrewImpact context, final BlockPos origin, final Direction face, final BrewBehavior action
    ) {
        final Optional<BlockPos> spot = plantingSpot(context, origin, face);
        return spot.isPresent() && BrewTreeGrowth.grow(context, spot.orElseThrow(), action) ? 1 : 0;
    }

    private static int lily(final BrewImpact context, final BlockPos start) {
        final ServerLevel level = context.level();
        if (!level.isLoaded(start)) {
            return 0;
        }
        for (BlockPos pos = start; pos.getY() < level.getMaxY(); pos = pos.above()) {
            final BlockPos surface = pos.above();
            if (level.getFluidState(pos).is(FluidTags.WATER) && level.isEmptyBlock(surface)) {
                final BlockState lily = ModBlocks.BREW_LILY.get().defaultBlockState()
                    .setValue(BrewLilyPadBlock.GROWTH, context.strength() & 3);
                return lily.canSurvive(level, surface) && MagicBlockProtection.mayReplace(level, surface, context.owner())
                    && level.setBlockAndUpdate(surface, lily) ? 1 : 0;
            }
        }
        return 0;
    }

    private static int cactus(final BrewImpact context, final BlockPos origin, final Direction face) {
        final ServerLevel level = context.level();
        final BlockState cactus = ModBlocks.BREW_CACTUS.get().defaultBlockState();
        BlockPos next = origin;
        if (level.getBlockState(origin).is(cactus.getBlock())) {
            while (next.getY() <= level.getMaxY() && level.getBlockState(next).is(cactus.getBlock())) {
                next = next.above();
            }
        } else {
            final Optional<BlockPos> spot = plantingSpot(context, origin, face);
            if (spot.isEmpty()) {
                return 0;
            }
            next = spot.orElseThrow();
        }
        int changed = 0;
        while (changed < 3 + context.strength() && canEdit(level, next, context.owner())
            && level.getBlockState(next).canBeReplaced() && cactus.canSurvive(level, next)
            && MagicBlockProtection.mayReplace(level, next, context.owner()) && level.setBlockAndUpdate(next, cactus)) {
            changed++;
            next = next.above();
        }
        return changed;
    }

    private static int vines(final BrewImpact context, final BlockPos origin, final Direction face) {
        if (face.getAxis().isVertical()) {
            return 0;
        }
        final ServerLevel level = context.level();
        final BlockPos start = origin.relative(face);
        final Direction wall = face.getOpposite();
        final BlockState vine = ModBlocks.ALL.get("vine").get().defaultBlockState()
            .setValue(VineBlock.getPropertyForFace(wall), true);
        int changed = 0;
        for (Direction step : new Direction[]{Direction.DOWN, Direction.UP}) {
            BlockPos next = step == Direction.DOWN ? start : start.above();
            while (canEdit(level, next, context.owner())) {
                final BlockState state = level.getBlockState(next);
                if (!state.canBeReplaced() && !(step == Direction.UP && state.is(BlockTags.LEAVES))) {
                    break;
                }
                if ((step == Direction.UP || context.strength() == 0)
                    && !VineBlock.isAcceptableNeighbour(level, next.relative(wall), wall)) {
                    break;
                }
                if (!MagicBlockProtection.mayReplace(level, next, context.owner())) break;
                if (level.setBlockAndUpdate(next, vine)) {
                    changed++;
                }
                next = next.relative(step);
            }
        }
        return changed;
    }

    static float fireMultiplier(final LivingEntity victim) {
        final BrewMarkerKind kind = BrewMarkerKind.WRAPPED_IN_VINE;
        return BrewMarkerState.isActive(victim, kind) ? Math.min(1 + BrewMarkerState.strength(victim, kind), 4) : 1.0F;
    }

    static void tick(final ServerLevel level, final LivingEntity entity) {
        final long time = level.getGameTime();
        if (time % 5L == 3L && BrewMarkerState.isActive(entity, BrewMarkerKind.SPIKED)) {
            final int strength = BrewMarkerState.strength(entity, BrewMarkerKind.SPIKED);
            final double range = 0.2 + 0.1 * strength;
            final AABB contact = entity.getBoundingBox().inflate(range, 0.0, range);
            for (LivingEntity nearby : level.getEntitiesOfClass(LivingEntity.class, contact,
                other -> other != entity && other.isAlive())) {
                nearby.hurtServer(level, level.damageSources().cactus(), 1.0F + strength);
            }
        }
        if (time % 20L == 9L && BrewMarkerState.isActive(entity, BrewMarkerKind.SPROUTING)
            && level.getRandom().nextInt(4) == 0) {
            BrewBranchGrowth.extend(level, entity.blockPosition().below(), Direction.UP,
                1 + BrewMarkerState.strength(entity, BrewMarkerKind.SPROUTING),
                entity.getBoundingBox().inflate(0.5), entity);
        }
    }
}
