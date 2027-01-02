package com.kadamitas.warlockery.mixin.client;

import com.kadamitas.warlockery.block.CoffinRest;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class CoffinSleepPositionMixin {
    @Inject(method = "setPosToBed(DLnet/minecraft/core/BlockPos;)V", at = @At("TAIL"))
    private void warlockery$settleSleeper(final double height, final BlockPos pos, final CallbackInfo ci) {
        if ((Object) this instanceof RemotePlayer player && CoffinRest.canLieDown(player.level().getBlockState(pos))) {
            // The sleep metadata just moved the player. Do not apply the queued move a second time.
            player.getInterpolation().cancel();
            player.setOldPosAndRot();
        }
    }
}
