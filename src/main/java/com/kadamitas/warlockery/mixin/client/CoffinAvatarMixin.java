package com.kadamitas.warlockery.mixin.client;

import com.kadamitas.warlockery.block.CoffinBlock;
import com.kadamitas.warlockery.block.CoffinRest;
import com.kadamitas.warlockery.client.CoffinPose;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
abstract class CoffinAvatarMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;"
        + "Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
    private void warlockery$positionSleeper(final Avatar avatar, final AvatarRenderState state,
                                            final float partialTicks, final CallbackInfo ci) {
        final var pose = (CoffinPose) state;
        pose.warlockery$setInCoffin(false);
        if (!state.hasPose(Pose.SLEEPING) || state.bedOrientation == null || state.scale != 1.0F
            || state.isBaby || state.isSpectator || !(avatar instanceof Player)) return;
        final var head = avatar.getSleepingPos().orElse(null);
        if (head == null) return;
        final var level = avatar.level();
        final var block = level.getBlockState(head);
        if (!CoffinRest.canLieDown(block) || block.getValue(CoffinBlock.PART) != CoffinBlock.Part.HEAD) return;
        final var foot = level.getBlockState(head.relative(state.bedOrientation.getOpposite()));
        if (!foot.is(block.getBlock()) || foot.getValue(CoffinBlock.PART) != CoffinBlock.Part.FOOT
            || foot.getValue(BlockStateProperties.HORIZONTAL_FACING) != state.bedOrientation) return;

        pose.warlockery$setInCoffin(true);
        // Vanilla translates sleepers by eyeHeight minus 0.1 from the head block's center.
        // Keep the feet 0.85 pixels inside the end without changing player size or camera position.
        state.eyeHeight = 0.1F + (31.15F - 8.0F) / 16.0F;
        state.xRot = state.yRot = 0.0F;
        state.walkAnimationSpeed = 0.0F;
        state.isCrouching = false;
    }
}
