package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.block.MirrorDisguise;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerDisguiseMixin {
    @Inject(method = "restoreFrom", at = @At("TAIL"))
    private void warlockery$copyMirrorProfile(final ServerPlayer previous, final boolean keepEverything, final CallbackInfo ci) {
        ((MirrorDisguise.Wearer) this).warlockery$setMirrorProfile(((MirrorDisguise.Wearer) previous).warlockery$mirrorProfile());
    }
}
