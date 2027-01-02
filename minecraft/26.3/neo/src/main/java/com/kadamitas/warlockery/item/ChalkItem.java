package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.glyph.ConnectedGlyphBlock;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModSounds;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class ChalkItem extends Item {
    private final Function<UseOnContext, Block> glyph;

    public ChalkItem(final Properties properties, final Supplier<Block> glyph) {
        this(properties, _ -> glyph.get());
    }

    public ChalkItem(final Properties properties, final Function<UseOnContext, Block> glyph) {
        super(properties);
        this.glyph = glyph;
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        final Block block = glyph.apply(context);
        final BlockState clickedState = context.getLevel().getBlockState(context.getClickedPos());
        final boolean replacingGlyph = clickedState.getBlock() instanceof ConnectedGlyphBlock;
        final Block heart = ModBlocks.ALL.get("circle").get();
        if (replacingGlyph ? clickedState.is(heart) || block == heart : context.getClickedFace() != Direction.UP) {
            return InteractionResult.FAIL;
        }
        final BlockPos target = replacingGlyph
            ? context.getClickedPos()
            : context.getClickedPos().relative(context.getClickedFace());
        if (!replacingGlyph && !context.getLevel().getBlockState(target).canBeReplaced()) {
            return InteractionResult.FAIL;
        }
        BlockState placement = block instanceof ConnectedGlyphBlock connected
            ? connected.connectedState(context.getLevel(), target)
            : block.defaultBlockState();
        if (!placement.canSurvive(context.getLevel(), target)) {
            return InteractionResult.FAIL;
        }
        if (!context.getLevel().isClientSide()) {
            if (block != heart && block instanceof ConnectedGlyphBlock) {
                final var random = context.getLevel().getRandom();
                final int rune = clickedState.is(block)
                    ? (clickedState.getValue(ConnectedGlyphBlock.RUNE) + 1 + random.nextInt(2)) % 3
                    : random.nextInt(3);
                placement = placement.setValue(ConnectedGlyphBlock.RUNE, rune);
            }
            if (!context.getLevel().setBlockAndUpdate(target, placement)) return InteractionResult.FAIL;
            context.getLevel().playSound(null, target, ModSounds.CHALK.get(), SoundSource.BLOCKS, 0.7F, 0.9F + context.getLevel().getRandom().nextFloat() * 0.2F);
            if (context.getPlayer() != null && !context.getPlayer().hasInfiniteMaterials()) {
                final var player = context.getPlayer();
                final var chalk = context.getItemInHand();
                // Damageable stacks must be singles. Keep the used stick in hand until it wears out.
                final var spare = chalk.getCount() > 1 ? chalk.split(chalk.getCount() - 1)
                    : net.minecraft.world.item.ItemStack.EMPTY;
                if (!chalk.has(net.minecraft.core.component.DataComponents.MAX_DAMAGE)) {
                    chalk.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 1);
                    chalk.set(net.minecraft.core.component.DataComponents.MAX_DAMAGE, 64);
                    if (!chalk.has(net.minecraft.core.component.DataComponents.DAMAGE)) {
                        chalk.set(net.minecraft.core.component.DataComponents.DAMAGE, 0);
                    }
                }
                chalk.hurtAndBreak(1, player, context.getHand());
                if (!spare.isEmpty() && !player.getInventory().add(spare)) player.drop(spare, false, net.minecraft.util.Prediction.SERVER_ONLY);
            }
        }
        return InteractionResult.SUCCESS;
    }
}
