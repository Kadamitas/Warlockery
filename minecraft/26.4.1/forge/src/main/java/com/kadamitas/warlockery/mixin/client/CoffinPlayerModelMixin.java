package com.kadamitas.warlockery.mixin.client;

import com.kadamitas.warlockery.client.CoffinPose;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
abstract class CoffinPlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
    private void warlockery$restOnPillow(final AvatarRenderState state, final CallbackInfo ci) {
        if (!((CoffinPose) state).warlockery$inCoffin()) return;
        final var model = (PlayerModel) (Object) this;
        // Supine model space has negative Z pointing up. Rest the hands together above the torso.
        model.head.resetPose();
        model.head.z = -3.2F;
        model.body.resetPose();
        model.leftLeg.resetPose();
        model.rightLeg.resetPose();
        model.leftArm.setPos(4.05F, 2.85F, -1.75F);
        model.leftArm.setRotation(-0.28F, 0, 0.32F);
        model.rightArm.setPos(-4.05F, 2.85F, -1.75F);
        model.rightArm.setRotation(-0.28F, 0, -0.32F);
    }
}
