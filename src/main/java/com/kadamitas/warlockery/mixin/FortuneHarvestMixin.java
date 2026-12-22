package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.item.divination.Fortunes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Block.class)
abstract class FortuneHarvestMixin {
    @Inject(method = "playerDestroy", at = @At("RETURN"))
    private void warlockery$fortuneHarvest(final Level level, final Player player, final BlockPos pos,
        final BlockState state, final BlockEntity entity, final ItemStack tool, final CallbackInfo callback) {
        if (player instanceof ServerPlayer subject) Fortunes.harvested(subject, pos, state);
    }
}
