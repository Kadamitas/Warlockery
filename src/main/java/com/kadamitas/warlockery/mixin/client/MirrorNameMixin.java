package com.kadamitas.warlockery.mixin.client;

import com.kadamitas.warlockery.block.MirrorDisguise;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.PlayerTeam;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
abstract class MirrorNameMixin {
    // Change only the visible nameplate. The player's profile and signed chat stay intact.
    @Inject(method = "getNameTag", at = @At("HEAD"), cancellable = true)
    private void warlockery$borrowName(final Entity entity, final CallbackInfoReturnable<Component> ci) {
        if (entity instanceof Player player) {
            final var face = MirrorDisguise.profile(player);
            if (face != null) ci.setReturnValue(PlayerTeam.formatNameForTeam(player.getTeam(),
                Component.literal(face.partialProfile().name())));
        }
    }
}
