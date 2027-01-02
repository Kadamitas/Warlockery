package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.block.CoffinRest;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.function.BooleanSupplier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.clock.ClockTimeMarker;
import net.minecraft.world.clock.ClockTimeMarkers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leave the player count, deep sleep, clock rules and loader hooks to the server. */
@Mixin(ServerLevel.class)
abstract class CoffinClockMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void warlockery$checkCoffins(final BooleanSupplier timeLeft, final CallbackInfo ci) {
        CoffinRest.beforeVote((ServerLevel) (Object) this);
    }

    @ModifyExpressionValue(method = "tick", at = @At(value = "FIELD",
        target = "Lnet/minecraft/world/clock/ClockTimeMarkers;WAKE_UP_FROM_SLEEP:Lnet/minecraft/resources/ResourceKey;"))
    private ResourceKey<ClockTimeMarker> warlockery$wakeAtDusk(final ResourceKey<ClockTimeMarker> normal) {
        return CoffinRest.skippingDay((ServerLevel) (Object) this, true) ? ClockTimeMarkers.NIGHT : normal;
    }

    @ModifyConstant(method = "announceSleepStatus", constant = @Constant(stringValue = "sleep.skipping_night"))
    private String warlockery$describeDaytimeVote(final String normal) {
        return CoffinRest.skippingDay((ServerLevel) (Object) this, false) ? "message.warlockery.coffin.skipping_day" : normal;
    }

    @Inject(method = "wakeUpAllPlayers", at = @At("HEAD"))
    private void warlockery$rewardCompletedSleep(final CallbackInfo ci) {
        CoffinRest.completingVote((ServerLevel) (Object) this);
    }
}
