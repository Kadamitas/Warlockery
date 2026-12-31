package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.registry.ModBlocks;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/** Shared wood selection and straight-line growth for the two sprouting deliveries. */
final class BrewBranchGrowth {
    private static final List<Direction> AXES = List.of(Direction.EAST, Direction.UP, Direction.SOUTH);
    private static final List<Wood> WOODS = List.of(
        new Wood(Blocks.OAK_LOG, Blocks.OAK_LEAVES, Blocks.OAK_PLANKS, Blocks.OAK_SAPLING),
        new Wood(Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_SAPLING),
        new Wood(Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES, Blocks.BIRCH_PLANKS, Blocks.BIRCH_SAPLING),
        new Wood(Blocks.JUNGLE_LOG, Blocks.JUNGLE_LEAVES, Blocks.JUNGLE_PLANKS, Blocks.JUNGLE_SAPLING)
    );
    private static final List<Wood> MAGICAL = List.of(wood("rowan"), wood("alder"), wood("hawthorn"));

    private BrewBranchGrowth() {
    }

    static int extend(
        final ServerLevel level, final BlockPos root, final Direction face, final int extent,
        final AABB bounds, final @Nullable Entity owner
    ) {
        return extend(level, root, face, extent, bounds.inflate(0.0, 2.0, 0.0), owner, false);
    }

    static int extend(
        final ServerLevel level, final BlockPos root, final Direction face, final int extent,
        final AABB bounds, final @Nullable Entity owner, final boolean fixed
    ) {
        final BlockState source = level.getBlockState(root);
        final Wood wood = selectWood(level, source.getBlock());
        final BlockState log = wood.log().defaultBlockState().trySetValue(RotatedPillarBlock.AXIS, face.getAxis());
        final BlockState leaves = wood.leaves().defaultBlockState();
        int changed = 0;
        final boolean openRoot = fixed ? !FixedBrewTerrain.solid(source) : source.getCollisionShape(level, root).isEmpty();
        int step = face == Direction.UP && openRoot ? 0 : 1;
        // The fixed brew stops before its end point. A custom branch includes it.
        final int last = fixed ? extent - 1 : extent;
        for (; step <= last; step++) {
            final BlockPos pos = root.relative(face, step);
            if (!place(level, pos, log, owner, fixed)) {
                break;
            }
            changed++;
            for (Direction axis : AXES) {
                if (axis.getAxis() == face.getAxis() || level.getRandom().nextInt(4) != 0) {
                    continue;
                }
                final int offset = level.getRandom().nextInt(3) - 1;
                if (offset != 0) {
                    if (place(level, pos.relative(axis, offset), leaves, owner, fixed)) {
                        changed++;
                    }
                    break;
                }
            }
        }
        if (face == Direction.UP && changed > 0) {
            final BlockPos landing = root.above(step + (fixed ? 1 : 2));
            if (level.isInWorldBounds(landing.above())
                && level.getBlockState(landing).getCollisionShape(level, landing).isEmpty()
                && level.getBlockState(landing.above()).getCollisionShape(level, landing.above()).isEmpty()) {
                for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, bounds)) {
                    entity.teleportTo(landing.getX() + 0.5, landing.getY(), landing.getZ() + 0.5);
                }
            }
        }
        return changed;
    }

    private static boolean place(
        final ServerLevel level, final BlockPos pos, final BlockState state, final @Nullable Entity owner, final boolean fixed
    ) {
        if (!BrewGrowthActions.canEdit(level, pos, owner)) {
            return false;
        }
        final BlockState existing = level.getBlockState(pos);
        final boolean open = fixed ? !FixedBrewTerrain.solid(existing) : existing.canBeReplaced();
        return open && MagicBlockProtection.mayReplace(level, pos, owner) && level.setBlockAndUpdate(pos, state);
    }

    private static Wood selectWood(final ServerLevel level, final Block source) {
        for (Wood wood : WOODS) {
            if (wood.matches(source)) return wood;
        }
        for (Wood wood : MAGICAL) {
            if (wood.matches(source)) return wood;
        }
        final List<Wood> choices = level.getRandom().nextBoolean() ? WOODS : MAGICAL;
        return choices.get(level.getRandom().nextInt(choices.size()));
    }

    private static Wood wood(final String species) {
        return new Wood(ModBlocks.ALL.get(species + "_log").get(), ModBlocks.ALL.get(species + "_leaves").get(),
            ModBlocks.ALL.get(species + "_planks").get(), ModBlocks.ALL.get(species + "_sapling").get());
    }

    private record Wood(Block log, Block leaves, Block planks, Block sapling) {
        boolean matches(final Block source) {
            return source == log || source == leaves || source == planks || source == sapling;
        }
    }
}
