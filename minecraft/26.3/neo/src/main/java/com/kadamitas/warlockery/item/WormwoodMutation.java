package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;

final class WormwoodMutation {
    private WormwoodMutation() {}

    static boolean matches(final Level level, final BlockPos pos) {
        final var state = level.getBlockState(pos);
        if (!state.is(Blocks.WHEAT) || !((CropBlock) state.getBlock()).isMaxAge(state)) return false;
        for (var direction : Direction.Plane.HORIZONTAL) {
            final var plant = pos.relative(direction);
            final var water = plant.relative(direction.getClockWise()).below();
            if (!level.isLoaded(plant) || !level.isLoaded(water)
                || !level.getBlockState(plant).is(ModBlocks.ALL.get("somniancotton").get())
                || !level.getBlockState(water).is(Blocks.WATER) || !level.getFluidState(water).isSource()) return false;
        }
        return true;
    }

    static InteractionResult apply(final UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        final var pos = context.getClickedPos();
        final var player = context.getPlayer();
        if (player == null || !MagicBlockProtection.mayReplace(level, pos, player)) return InteractionResult.FAIL;
        for (var direction : Direction.Plane.HORIZONTAL) {
            if (!MagicBlockProtection.mayReplace(level, pos.relative(direction), player)) return InteractionResult.FAIL;
        }
        if (!level.setBlockAndUpdate(pos, ModBlocks.ALL.get("wormwood").get().defaultBlockState())) return InteractionResult.FAIL;
        for (var direction : Direction.Plane.HORIZONTAL) level.removeBlock(pos.relative(direction), false);
        level.sendParticles(ParticleTypes.ITEM_SLIME, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
            8, 1.0, 0.4, 1.0, 0.05);
        if (!player.hasInfiniteMaterials()) context.getItemInHand().hurtAndBreak(1, player, context.getHand().asEquipmentSlot());
        return InteractionResult.SUCCESS;
    }
}
