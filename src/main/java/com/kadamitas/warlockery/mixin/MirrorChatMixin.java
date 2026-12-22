package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.block.MirrorWorld;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class MirrorChatMixin {
    @Inject(method = "broadcastChatMessage", at = @At("HEAD"), cancellable = true)
    private void warlockery$mirrorWords(final PlayerChatMessage message, final CallbackInfo ci) {
        final var listener = (ServerGamePacketListenerImpl) (Object) this;
        if (MirrorWorld.speak(listener.getPlayer(), message.signedContent())) {
            ci.cancel();
        }
    }
}
