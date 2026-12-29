package com.kadamitas.warlockery.mixin.client;

import net.neoforged.neoforge.client.fluid.FluidTintSource;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** RRV 9.0.4 calls a pre-26.4.1 descriptor. Keep the original tint source and stack components. */
@Pseudo
@Mixin(targets = "cc.cassian.rrv.client.extra.FluidItemSpecialRenderer", remap = false)
abstract class RrvFluidTintMixin {
    // RRV is optional. A renderer that already uses the generic NeoForge signature needs no redirect.
    @Redirect(method = "getColor", require = 0, remap = false, at = @At(value = "INVOKE",
        target = "Lnet/neoforged/neoforge/client/fluid/FluidTintSource;"
               + "colorAsStack(Lnet/neoforged/neoforge/fluids/FluidStack;)I", remap = false))
    private static int warlockery$colorAsStack(FluidTintSource tint, FluidStack stack) {
        return tint.colorAsStack(stack);
    }
}
