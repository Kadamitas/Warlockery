package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.BonemealableBlock;

final class SlipperEffects {
    private SlipperEffects() {}

    static void tick(final ServerLevel level, final Player player) {
        final ItemStack feet = player.getItemBySlot(EquipmentSlot.FEET);
        if (feet.isEmpty() || player.isSpectator() || !player.isAlive()) return;
        if (feet.is(ModItems.ALL.get("iceslippers").get())) {
            freezeFootprint(level, player);
        }
        if (feet.is(WarlockeryTags.Items.POISON_REDIRECTING_FOOTWEAR)
            && seepingPulse(level.getGameTime(), player.onGround())) {
            boolean cleansed = player.removeEffect(MobEffects.POISON);
            cleansed |= player.removeEffect(MobEffects.WITHER);
            if (cleansed) {
                forEachGrowthTarget(player.blockPosition(), pos -> fertilize(level, player, pos));
            }
        }
    }

    static BlockPos footSample(final double x, final double y, final double z, final int corner) {
        return BlockPos.containing(x + ((corner & 1) == 0 ? -0.5 : 0.5), y - 1.0,
            z + ((corner & 2) == 0 ? -0.5 : 0.5));
    }

    private static void freezeFootprint(final ServerLevel level, final Player player) {
        for (int corner = 0; corner < 4; corner++) {
            final BlockPos pos = footSample(player.getX(), player.getY(), player.getZ(), corner);
            if (!level.isLoaded(pos)) continue;
            final var state = level.getBlockState(pos);
            final boolean lava = state.is(Blocks.LAVA);
            // Frost Walker can already have frozen these cells. Leave its wider ring temporary.
            if (!lava && !state.is(Blocks.WATER) && !state.is(Blocks.FROSTED_ICE)) continue;
            if (!MagicBlockProtection.mayReplace(level, pos, player)) continue;
            final var replacement = lava ? Blocks.OBSIDIAN : Blocks.ICE;
            level.setBlockAndUpdate(pos, replacement.defaultBlockState());
        }
    }

    static boolean seepingPulse(final long gameTime, final boolean onGround) {
        return onGround && gameTime % 20 == 0;
    }

    static void forEachGrowthTarget(final BlockPos center, final Consumer<BlockPos> visit) {
        // The original search includes the four corners and visits each column from bottom to top.
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                for (int y = -1; y <= 1; y++) {
                    visit.accept(center.offset(x, y, z));
                }
            }
        }
    }

    private static void fertilize(final ServerLevel level, final Player player, final BlockPos pos) {
        if (!level.isLoaded(pos)) return;
        final var state = level.getBlockState(pos);
        if (state.getBlock() instanceof BonemealableBlock growable && level.isEmptyBlock(pos.above())
            && growable.isValidBonemealTarget(level, pos, state, BonemealSource.INTERACTION)
            && growable.isBonemealSuccess(level, level.getRandom(), pos, state, BonemealSource.INTERACTION)
            && MagicBlockProtection.mayReplace(level, pos, player)) {
            growable.performBonemeal(level, level.getRandom(), pos, state, BonemealSource.INTERACTION);
        }
    }
}
