package com.kadamitas.warlockery.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;

/** The unseen walls stop movement and the visible floor supports the passage above it. */
public class AbyssBlock extends Block {
    public AbyssBlock(final Properties properties) {
        super(protectedProperties(properties));
    }

    static Properties protectedProperties(final Properties properties) {
        return properties.strength(-1.0F, 3_600_000.0F).pushReaction(PushReaction.IMMOVEABLE).noLootTable();
    }

    @Override
    protected ItemStack getCloneItemStack(
        final LevelReader level, final BlockPos pos, final BlockState state, final boolean includeData
    ) {
        return ItemStack.EMPTY;
    }

    public static final class Force extends AbyssBlock {
        public Force(final Properties properties) {
            super(properties.noOcclusion().sound(BlockSoundSets.GLASS).isSuffocating((state, level, pos) -> false)
                .isViewBlocking((state, level, pos, box) -> false));
        }

        @Override
        protected RenderShape getRenderShape(final BlockState state) {
            return RenderShape.INVISIBLE;
        }
    }
}
