package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.trap.PlantMineBlock;
import com.kadamitas.warlockery.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Shearable;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;

public final class BolineItem extends ShearsItem {
    public BolineItem(final Properties properties) {
        super(properties);
    }

    @Override
    public float getDestroySpeed(final ItemStack stack, final BlockState state) {
        if (state.is(Blocks.COBWEB) || state.is(BlockTags.LEAVES) || state.is(ModBlocks.ALL.get("web").get())) {
            return 15.0F;
        }
        if (state.is(BlockTags.SHEARS_MAJOR_BREAKING_SPEED) || state.getBlock() instanceof PlantMineBlock) {
            return 5.0F;
        }
        return super.getDestroySpeed(stack, state);
    }

    @Override
    public boolean mineBlock(
        final ItemStack stack, final Level level, final BlockState state, final BlockPos pos, final LivingEntity miner
    ) {
        if (level.isClientSide() || state.is(Blocks.COBWEB) || state.is(Blocks.TRIPWIRE) || state.is(BlockTags.FIRE)) {
            return true;
        }
        if (state.is(ResourceCompatibilityTags.Blocks.BOLINE_SHEARABLES)) {
            stack.hurtAndBreak(1, miner, EquipmentSlot.MAINHAND);
        } else if (state.getDestroySpeed(level, pos) != 0.0F) {
            stack.hurtAndBreak(2, miner, EquipmentSlot.MAINHAND);
        }
        return true;
    }

    static void collectSacrifice(final ServerLevel level, final Player player, final LivingEntity victim) {
        for (int slot = 0; slot < 9; slot++) {
            final ItemStack cup = player.getInventory().getItem(slot);
            if (!(cup.getItem() instanceof BloodGobletItem) || BloodGobletState.isFull(cup)) continue;
            final var center = victim.blockPosition();
            for (final var pos : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
                if (!isOfferingCircle(level, pos)) continue;
                SympatheticBinding.from(victim).write(cup);
                BloodGobletState.setFull(cup, true);
                level.sendParticles(DustParticleOptions.REDSTONE, victim.getX(), victim.getEyeY(), victim.getZ(),
                    16, 0.5, 0.5, 0.5, 0.0);
                level.playSound(null, center, SoundEvents.GENERIC_DRINK.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
                return;
            }
            return;
        }
    }

    private static boolean isOfferingCircle(final ServerLevel level, final BlockPos center) {
        if (!level.isLoaded(center) || !level.getBlockState(center).is(Blocks.SKELETON_SKULL)) return false;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                final var pos = center.offset(dx, 0, dz);
                if (!level.isLoaded(pos) || !level.getBlockState(pos.below()).isSolid()
                    || !level.isEmptyBlock(pos.above()) || !level.isEmptyBlock(pos.above(2))) return false;
                final int near = Math.min(Math.abs(dx), Math.abs(dz));
                final int far = Math.max(Math.abs(dx), Math.abs(dz));
                final var state = level.getBlockState(pos);
                if (far == 1 && !state.is(Blocks.REDSTONE_WIRE)) return false;
                if (near == 3) {
                    if (!state.is(Blocks.TORCH)) return false;
                } else if ((far == 3 || near == 2) && !(dx < 0 && dz < 0) && !state.is(Blocks.TRIPWIRE)) {
                    // The original pattern leaves its northwest string segment optional.
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public InteractionResult interactLivingEntity(
        final ItemStack stack,
        final Player player,
        final LivingEntity target,
        final InteractionHand hand
    ) {
        if (!(target instanceof Shearable shearable)) {
            return super.interactLivingEntity(stack, player, target, hand);
        }
        if (!shearable.readyForShearing() || !(target.level() instanceof ServerLevel level)) {
            return InteractionResult.CONSUME;
        }
        shearable.shear(level, SoundSource.PLAYERS, stack);
        target.gameEvent(GameEvent.SHEAR, player);
        stack.hurtAndBreak(1, player, hand.asEquipmentSlot());
        return InteractionResult.SUCCESS_SERVER;
    }
}
