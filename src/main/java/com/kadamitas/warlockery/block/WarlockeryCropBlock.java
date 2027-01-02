package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.entity.plant.MandrakeEntity;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;

public final class WarlockeryCropBlock extends CropBlock {
    private final HerbGrowth herb;

    public WarlockeryCropBlock(final String id, final BlockBehaviour.Properties properties) {
        super(properties);
        herb = HerbGrowth.forCrop(id);
    }

    // Retain AGE_7 so existing fields and structures with a higher saved age remain harvestable.
    @Override
    public int getMaxAge() {
        return herb.maturity;
    }

    @Override
    protected boolean mayPlaceOn(final BlockState floor, final BlockGetter level, final BlockPos pos) {
        if (herb == HerbGrowth.ARTICHOKE) return floor.is(Blocks.WATER) && floor.getFluidState().isSource();
        if (floor.is(this)) return herb == HerbGrowth.WORMWOOD && isMaxAge(floor)
            && !level.getBlockState(pos.below()).is(this);
        return floor.is(Blocks.FARMLAND) || floor.is(Blocks.GRASS_BLOCK) || floor.is(Blocks.DIRT);
    }

    @Override
    protected boolean canSurvive(final BlockState state, final LevelReader level, final BlockPos pos) {
        return mayPlaceOn(level.getBlockState(pos.below()), level, pos.below());
    }

    @Override
    protected boolean isRandomlyTicking(final BlockState state) {
        return herb == HerbGrowth.WORMWOOD || herb.eligibleAge(getAge(state));
    }

    @Override
    protected void randomTick(
        final BlockState state, final ServerLevel level, final BlockPos pos, final RandomSource random
    ) {
        final BlockPos above = pos.above();
        if (level.getMaxLocalRawBrightness(above) < 9 || level.getBlockState(pos) != state) return;
        final boolean mature = isMaxAge(state);
        if (mature && (herb != HerbGrowth.WORMWOOD || level.getBlockState(pos.below()).is(this)
            || !level.isEmptyBlock(above) || !MagicBlockProtection.mayReplace(level, above, null))) return;
        if (!level.hasChunksAt(pos.offset(-1, -1, -1), pos.offset(1, 0, 1))) return;
        final boolean grow = mature || random.nextInt((int) (25.0F / growthRate(level, pos)) + 1) == 0;
        if (!CommonHooks.canCropGrow(level, pos, state, grow) || level.getBlockState(pos) != state) return;
        if (mature) {
            if (!level.isEmptyBlock(above) || !level.setBlockAndUpdate(above, defaultBlockState())) return;
        } else if (!level.setBlock(pos, getStateForAge(getAge(state) + 1), UPDATE_CLIENTS)) {
            return;
        }
        CommonHooks.fireCropGrowPost(level, pos, state);
    }

    private float growthRate(final ServerLevel level, final BlockPos pos) {
        float rate = 1.0F;
        boolean acrossX = false;
        boolean acrossZ = false;
        boolean diagonal = false;
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                final BlockPos neighbor = pos.offset(x, 0, z);
                final BlockPos soil = neighbor.below();
                final BlockState floor = level.getBlockState(soil);
                if (mayPlaceOn(floor, level, soil)) {
                    final boolean fertile = floor.getValueOrElse(BlockStateProperties.MOISTURE, 0) > 0;
                    rate += (fertile ? 3.0F : 1.0F) * (x == 0 && z == 0 ? 1.0F : 0.25F);
                }
                if (level.getBlockState(neighbor).is(this)) {
                    if (x != 0 && z != 0) diagonal = true;
                    else if (x != 0) acrossX = true;
                    else if (z != 0) acrossZ = true;
                }
            }
        }
        if (diagonal || acrossX && acrossZ) rate *= 0.5F;
        return herb == HerbGrowth.DREAMROOT ? rate / 1.5F : rate;
    }

    @Override
    protected int getBonemealAgeIncrease(final Level level) {
        return herb.singleStageMeal ? 1 : level.getRandom().nextIntBetweenInclusive(2, getMaxAge());
    }

    @Override
    protected ItemLike getBaseSeedId() {
        return ModItems.seedFor(this).orElseGet(super::getBaseSeedId);
    }

    @Override
    protected List<ItemStack> getDrops(final BlockState state, final LootParams.Builder loot) {
        if (herb == HerbGrowth.MANDRAKE && isMaxAge(state)) {
            final ServerLevel level = loot.getLevel();
            final Vec3 origin = loot.getOptionalParameter(LootContextParams.ORIGIN);
            if (origin != null && level.getDifficulty() != Difficulty.PEACEFUL
                && level.getRandom().nextDouble() <= (level.isBrightOutside() ? 0.9 : 0.1)) {
                final var mandrake = ModEntities.ALL.get("mandrake").get().create(level, EntitySpawnReason.EVENT);
                if (mandrake != null) {
                    if (mandrake instanceof MandrakeEntity dedicated) dedicated.markExtractionBorn();
                    final BlockPos pos = BlockPos.containing(origin);
                    mandrake.snapTo(pos.getX() + 0.5, pos.getY() + 0.05, pos.getZ() + 0.5);
                    if (level.addFreshEntity(mandrake)) {
                        level.sendParticles(ParticleTypes.POOF, mandrake.getX(), mandrake.getY(), mandrake.getZ(),
                            8, 0.25, 0.4, 0.25, 0.02);
                        return new java.util.ArrayList<>();
                    }
                }
            }
        }
        // Keep the ordinary crop and seed rolls when a spawn is denied.
        return super.getDrops(state, loot);
    }
}
