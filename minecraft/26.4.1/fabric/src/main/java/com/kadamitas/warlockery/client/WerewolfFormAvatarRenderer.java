package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.client.model.WerewolfModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

/** Renders the upright player werewolf in third person and its authored forearm in first person. */
public final class WerewolfFormAvatarRenderer extends LivingEntityRenderer<
    AbstractClientPlayer,
    WerewolfModel.State,
    WerewolfModel
> {
    public WerewolfFormAvatarRenderer(final EntityRendererProvider.Context context) {
        super(context, new WerewolfModel(WerewolfModel.createBodyLayer().bakeRoot()), 0.52F);
    }

    @Override
    public WerewolfModel.State createRenderState() {
        return new WerewolfModel.State();
    }

    @Override
    public Identifier getTextureLocation(final WerewolfModel.State state) {
        return LycanTextures.WEREWOLF.textureFor(state.wolfVariant);
    }

    @Override
    public void extractRenderState(
        final AbstractClientPlayer player,
        final WerewolfModel.State state,
        final float partialTicks
    ) {
        super.extractRenderState(player, state, partialTicks);
        state.wolfVariant = PlayerWolfVisualState.wolfVariant(player.getUUID());
        state.aggressive = player.isSprinting();
        state.pouncing = player.isFallFlying();
        state.airborne = !player.onGround();
        WerewolfModel.extractPose(player, state, partialTicks);
    }

    // The wolfman stands about 2.1 blocks tall. Scale before the model's foot offset.
    @Override
    protected void scale(final WerewolfModel.State state, final PoseStack poseStack) {
        poseStack.scale(1.06F, 1.06F, 1.06F);
    }

    public void submitAvatar(
        final AbstractClientPlayer player,
        final AvatarRenderState avatarState,
        final PoseStack poseStack,
        final SubmitNodeCollector submitNodeCollector,
        final CameraRenderState cameraState
    ) {
        final float partialTicks = Math.clamp(avatarState.ageInTicks - player.tickCount, 0.0F, 1.0F);
        submit(createRenderState(player, partialTicks), poseStack, submitNodeCollector, cameraState);
    }

    public void submitFirstPersonArm(
        final AbstractClientPlayer player,
        final PoseStack poseStack,
        final SubmitNodeCollector submitNodeCollector,
        final int packedLight,
        final HumanoidArm arm,
        final float swingProgress,
        final float equipProgress
    ) {
        final var coat = PlayerWolfVisualState.wolfVariant(player.getUUID());
        poseStack.pushPose();
        WolfPawPose.apply(poseStack, arm, swingProgress, equipProgress, true);
        submitNodeCollector.submitModelPart(
            model.firstPersonArm(arm),
            poseStack,
            RenderTypes.entityTranslucent(LycanTextures.WEREWOLF.textureFor(coat)),
            packedLight,
            OverlayTexture.NO_OVERLAY,
            null
        );
        poseStack.popPose();
    }
}
