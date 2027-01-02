package com.kadamitas.warlockery.mixin.client;

import com.kadamitas.warlockery.block.MirrorDisguise;
import com.kadamitas.warlockery.client.MirrorSkins;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayer.class)
abstract class MirrorSkinMixin {
    @Inject(method = "getSkin", at = @At("HEAD"), cancellable = true)
    private void warlockery$borrowSkin(final CallbackInfoReturnable<PlayerSkin> ci) {
        final var face = MirrorDisguise.profile((AbstractClientPlayer) (Object) this);
        if (face != null) ci.setReturnValue(MirrorSkins.resolve(face));
    }
}
