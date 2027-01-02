package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.brew.BrewPersistentRuntime;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class RandomTeleportMixin {
    @Inject(method = "randomTeleport(DDDZLjava/util/function/Predicate;)Z", at = @At("HEAD"), cancellable = true)
    private void warlockery$checkTeleport(CallbackInfoReturnable<Boolean> result) {
        if (BrewPersistentRuntime.inhibitsTeleport((LivingEntity) (Object) this)) result.setReturnValue(false);
    }
}
