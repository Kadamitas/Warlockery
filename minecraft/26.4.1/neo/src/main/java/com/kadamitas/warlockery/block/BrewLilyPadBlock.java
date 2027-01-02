package com.kadamitas.warlockery.block;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LilyPadBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;

public final class BrewLilyPadBlock extends LilyPadBlock {
    public static final IntegerProperty GROWTH = IntegerProperty.create("growth", 0, 3);
    // Diagonals have twice the weight of cardinal directions.
    private static final int[][] OFFSETS = {
        {-1, -1}, {-1, -1}, {-1, 0}, {-1, 1}, {-1, 1}, {0, -1},
        {0, 1}, {1, -1}, {1, -1}, {1, 0}, {1, 1}, {1, 1}
    };

    public BrewLilyPadBlock(final BlockBehaviour.Properties properties) {
        super(properties.mapColor(MapColor.PLANT).instabreak().sound(BlockSoundSets.LILY_PAD)
            .noLootTable().noOcclusion().pushReaction(PushReaction.POPPED));
        registerDefaultState(defaultBlockState().setValue(GROWTH, 0));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(GROWTH);
    }

    @Override
    protected void onPlace(
        final BlockState state, final Level level, final BlockPos pos, final BlockState previous, final boolean moving
    ) {
        if (level instanceof ServerLevel server && state.getValue(GROWTH) > 0) {
            server.scheduleTick(pos, this, 20);
        }
    }

    @Override
    protected void tick(final BlockState state, final ServerLevel level, final BlockPos pos, final RandomSource random) {
        int growth = state.getValue(GROWTH);
        if (growth == 0) {
            return;
        }
        final int[] offset = OFFSETS[random.nextInt(OFFSETS.length)];
        final BlockPos next = pos.offset(offset[0], 0, offset[1]);
        final BlockState child = state.setValue(GROWTH, growth - 1);
        if (level.isLoaded(next) && level.getWorldBorder().isWithinBounds(next)
            && level.isEmptyBlock(next) && child.canSurvive(level, next)
            && level.setBlockAndUpdate(next, child) && random.nextInt(growth) == 0) {
            level.setBlock(pos, child, Block.UPDATE_CLIENTS);
            growth--;
        }
        if (growth > 0) {
            level.scheduleTick(pos, this, 20);
        }
    }

    @Override
    protected List<ItemStack> getDrops(final BlockState state, final LootParams.Builder params) {
        return params.getLevel().getRandom().nextInt(4) == 0 ? List.of(new ItemStack(Items.LILY_PAD)) : List.of();
    }

    @Override
    public ItemStack getCloneItemStack(
        final LevelReader level, final BlockPos pos, final BlockState state, final boolean includeData,
        final net.minecraft.world.entity.player.Player player
    ) {
        return new ItemStack(Items.LILY_PAD);
    }
}
