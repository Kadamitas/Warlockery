package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.item.divination.Fortunes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
abstract class FortuneHurtMixin {
    @Inject(method = "hurtServer", at = @At("RETURN"))
    private void warlockery$fortuneHurt(final ServerLevel level, final DamageSource source, final float amount,
        final CallbackInfoReturnable<Boolean> callback) {
        if (callback.getReturnValueZ()) Fortunes.hurt((ServerPlayer) (Object) this, source);
    }
}
