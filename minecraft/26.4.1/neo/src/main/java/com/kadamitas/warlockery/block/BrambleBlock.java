package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.item.WildBrambleItem;
import com.kadamitas.warlockery.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.jspecify.annotations.Nullable;

public final class BrambleBlock extends MagicalPlantBlock {
    public static final BooleanProperty WILD = BooleanProperty.create("wild");

    BrambleBlock(final BlockBehaviour.Properties properties) {
        super(MagicalPlantBlockFactory.Behavior.ENDER_BRAMBLE, properties);
        registerDefaultState(defaultBlockState().setValue(WILD, false));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WILD);
    }

    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context) {
        return defaultBlockState().setValue(WILD, context.isSecondaryUseActive()
            || context.getItemInHand().getItem() instanceof WildBrambleItem);
    }

    @Override
    protected ItemStack getCloneItemStack(final LevelReader level, final BlockPos pos, final BlockState state,
                                          final boolean includeData) {
        return new ItemStack(ModItems.ALL.get(state.getValue(WILD) ? "wild_bramble" : "bramble").get());
    }

    @Override
    protected boolean canSurvive(final BlockState state, final LevelReader level, final BlockPos pos) {
        // Cane and cactus mutations grow whole columns. Each upper section supports the next one.
        return !level.getBlockState(pos.below()).isAir();
    }

    @Override
    public void playerDestroy(final ServerLevel level, final ServerPlayer player, final BlockPos pos,
                              final BlockState state, final @Nullable BlockEntity blockEntity, final ItemStack tool) {
        super.playerDestroy(level, player, pos, state, blockEntity, tool);
        if (!state.getValue(WILD) || tool.is(Items.GOLDEN_AXE) || player.hasInfiniteMaterials()) return;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                for (int dy = -1; dy <= 1; dy++) {
                    final BlockPos target = pos.offset(dx, dy, dz);
                    if (!MagicBlockProtection.accessible(level, target, player)) continue;
                    final BlockState old = level.getBlockState(target);
                    if (!(old.isAir() || old.is(Blocks.SHORT_GRASS) || old.is(Blocks.SNOW_BLOCK))
                        || !state.canSurvive(level, target) || !level.getRandom().nextBoolean()
                        || !MagicBlockProtection.mayReplace(level, target, player)) continue;
                    if (level.setBlockAndUpdate(target, state) && level.getRandom().nextInt(3) != 0) break;
                }
            }
        }
    }

    @Override
    public void animateTick(final BlockState state, final Level level, final BlockPos pos, final RandomSource random) {
        if (!state.getValue(WILD) && random.nextBoolean()) {
            level.addParticle(ParticleTypes.PORTAL, pos.getX() + random.nextDouble(),
                pos.getY() + 0.65 + random.nextDouble() * 0.3, pos.getZ() + random.nextDouble(), 0.0, -1.2, 0.0);
        }
    }
}
