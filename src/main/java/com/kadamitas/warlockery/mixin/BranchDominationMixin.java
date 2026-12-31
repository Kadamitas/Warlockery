package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.item.EquipmentSetEffects;
import com.kadamitas.warlockery.magic.BranchDomination;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
abstract class BranchDominationMixin {
    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
    private void warlockery$protectCaster(final LivingEntity target, final CallbackInfo callback) {
        final Mob mob = (Mob) (Object) this;
        if (target != null && (BranchDomination.protects(mob, target)
                || EquipmentSetEffects.robesPreventTargeting(mob, target))) callback.cancel();
    }
}
