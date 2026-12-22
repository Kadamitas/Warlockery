package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** Nature's Power visits one irregular patch of ground each second. */
final class NatureGrowth {
    private final ServerLevel level;
    private final BlockPos center;
    private final @Nullable Player caster;
    private final RandomSource random;
    private final int range;
    private int remaining;

    NatureGrowth(final ServerLevel level, final BlockPos center, final @Nullable Player caster, final int helpers) {
        this.level = level;
        this.center = center.immutable();
        this.caster = caster;
        this.random = level.getRandom();
        this.range = 14 + 2 * helpers;
        this.remaining = 150 + 5 * helpers;
    }

    boolean pulse() {
        if (--remaining <= 0 || !level.isLoaded(center)) return false;
        if (caster != null && (caster.isRemoved() || caster.level() != level)) return false;
        final BlockPos start = center.offset(random.nextInt(range * 2) - range, -1, random.nextInt(range * 2) - range);
        level.levelEvent(2005, center.above(), 0);
        if (!level.isLoaded(start)) return true;
        for (int height = 0; height < 8; height++) {
            if (tryPatch(start.above(height), false) || height > 0 && tryPatch(start.below(height), true)) break;
        }
        return true;
    }

    private boolean tryPatch(final BlockPos pos, final boolean below) {
        if (!level.getBlockState(pos).isSolid()) return false;
        final BlockState top = level.getBlockState(pos.above());
        if (!top.isAir() && !(below && top.is(Blocks.SNOW_BLOCK))) return false;
        level.levelEvent(2005, pos.above(), 0);
        // Four reflected chords at each of the three steps of a radius-three disc.
        for (int offset = 0; offset <= 2; offset++) {
            final int extent = offset == 2 ? 2 : 3;
            line(pos, offset, extent);
            line(pos, extent, offset);
            line(pos, -offset, extent);
            line(pos, -extent, offset);
        }
        return true;
    }

    private void line(final BlockPos origin, final int z, final int halfWidth) {
        final int from = -halfWidth + (random.nextInt(5) == 0 ? 1 : 0);
        final int to = halfWidth - (random.nextInt(5) == 0 ? 1 : 0);
        for (int x = from; x <= to; x++) cultivate(origin.offset(x, 0, z));
    }

    private void cultivate(final BlockPos ground) {
        final BlockPos pos = ground.above();
        if (!level.isLoaded(pos) || !level.isInWorldBounds(pos)) return;
        final BlockState top = level.getBlockState(pos);
        if (top.isSolid()) return;
        final BlockState soil = level.getBlockState(ground);
        final boolean submerged = top.getFluidState().is(FluidTags.WATER);
        if ((soil.is(Blocks.STONE) || soil.is(Blocks.SAND) || soil.is(Blocks.GRAVEL) || soil.is(Blocks.MYCELIUM))
                && random.nextInt(8) != 0 && MagicBlockProtection.mayReplace(level, ground, caster)) {
            final boolean water = !submerged && random.nextDouble() <= (besideWater(ground) ? 0.70 : 0.02);
            level.setBlockAndUpdate(ground, (water ? Blocks.WATER : Blocks.GRASS_BLOCK).defaultBlockState());
        }
        if (!submerged && !soil.isAir() && !soil.is(BlockTags.LEAVES) && random.nextInt(4) == 0) {
            final BlockState plant = choosePlant().defaultBlockState();
            if (top.canBeReplaced() && plant.canSurvive(level, pos) && MagicBlockProtection.mayReplace(level, pos, caster)) {
                level.setBlockAndUpdate(pos, plant);
            }
        }
        if (random.nextInt(3) == 0) fertilize(pos);
    }

    private boolean besideWater(final BlockPos pos) {
        for (final Direction side : Direction.Plane.HORIZONTAL) {
            final BlockPos adjacent = pos.relative(side);
            if (level.isLoaded(adjacent) && level.getBlockState(adjacent).is(Blocks.WATER)) return true;
        }
        return false;
    }

    private Block choosePlant() {
        return switch (random.nextInt(29)) {
            case 0 -> Blocks.OAK_SAPLING;
            case 1 -> Blocks.SPRUCE_SAPLING;
            case 2 -> Blocks.BIRCH_SAPLING;
            case 3 -> Blocks.JUNGLE_SAPLING;
            case 4 -> ModBlocks.ALL.get("rowan_sapling").get();
            case 5 -> ModBlocks.ALL.get("alder_sapling").get();
            case 6 -> ModBlocks.ALL.get("hawthorn_sapling").get();
            case 7 -> ModBlocks.ALL.get("embermoss").get();
            case 10 -> Blocks.BROWN_MUSHROOM;
            case 11 -> Blocks.RED_MUSHROOM;
            case 12 -> Blocks.POPPY;
            case 13 -> Blocks.DANDELION;
            case 26 -> Blocks.PUMPKIN;
            case 27 -> Blocks.MELON;
            case 28 -> ModBlocks.ALL.get("glintweed").get();
            case 8, 14, 16, 18, 20, 22, 24 -> Blocks.SHORT_GRASS;
            default -> Blocks.FERN;
        };
    }

    private void fertilize(final BlockPos pos) {
        for (int attempt = 0; attempt < 9; attempt++) {
            final BlockState state = level.getBlockState(pos);
            if (attempt > 0 && !(state.getBlock() instanceof SaplingBlock)) return;
            if (!(state.getBlock() instanceof BonemealableBlock growable)
                || !growable.isValidBonemealTarget(level, pos, state, BonemealSource.INTERACTION)
                || !MagicBlockProtection.mayReplace(level, pos, caster)) return;
            if (growable.isBonemealSuccess(level, random, pos, state, BonemealSource.INTERACTION)) {
                growable.performBonemeal(level, random, pos, state, BonemealSource.INTERACTION);
            }
        }
    }
}
