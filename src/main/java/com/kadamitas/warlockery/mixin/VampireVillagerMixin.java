package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.transformation.VampireVillagerBlood;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Villager.class)
abstract class VampireVillagerMixin {
    @Unique private int warlockery$sleepTicks;

    @Inject(method = "tick", at = @At("HEAD"))
    private void warlockery$countRest(final CallbackInfo callback) {
        final Villager villager = (Villager) (Object) this;
        if (!villager.level().isClientSide() && villager.isSleeping()) warlockery$sleepTicks++;
    }

    @Inject(method = "stopSleeping", at = @At("HEAD"))
    private void warlockery$restoreBlood(final CallbackInfo callback) {
        if (warlockery$sleepTicks > 0) {
            VampireVillagerBlood.wake((Villager) (Object) this, warlockery$sleepTicks);
            warlockery$sleepTicks = 0;
        }
    }
}
