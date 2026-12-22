package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.client.model.ThornedPursuerModel;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.guardian.HuntSpear;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/** Reuse the exact hand-held mesh, with the collision point just behind the tip. */
public final class HuntSpearRenderer extends EntityRenderer<HuntSpear, HuntSpearRenderer.State> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
        Warlockery.MOD_ID, "textures/entity/thorned_pursuer.png");
    private final ModelPart spear;
    private final float scale;

    public HuntSpearRenderer(final EntityRendererProvider.Context context) {
        super(context);
        final var root = ThornedPursuerModel.createBodyLayer().bakeRoot();
        scale = CreatureDisplayScale.factor(CreatureKind.THORNED_PURSUER, root);
        spear = root.getChild("glaive");
        spear.setPos(0, 0, 0);
        spear.getChild("pennant").zRot = 1.19F;
    }

    @Override
    protected AABB getBoundingBoxForCulling(final HuntSpear entity, final float partialTicks) {
        return super.getBoundingBoxForCulling(entity, partialTicks).inflate(5.5D);
    }

    @Override public State createRenderState() { return new State(); }

    @Override
    public void extractRenderState(final HuntSpear entity, final State state, final float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        final var motion = entity.getDeltaMovement();
        state.yaw = (float) Math.atan2(-motion.z, motion.x);
        state.pitch = (float) Math.atan2(motion.y, motion.horizontalDistance());
        state.handoff = Math.clamp(1 - (entity.tickCount + partialTicks) / 4F, 0F, 1F);
    }

    @Override
    public void submit(final State state, final PoseStack stack, final SubmitNodeCollector collector,
                       final CameraRenderState camera) {
        stack.pushPose();
        stack.rotate(Axis.YP.rotation(state.yaw));
        stack.rotate(Axis.ZP.rotation(state.pitch));
        stack.scale(scale, -scale, -scale);
        // The projectile starts at the shoulder for collision. Blend from the
        // outstretched hand to tip tracking without pulling the shaft back through him.
        stack.translate(-1.27F + 1.91F * state.handoff, -0.28F * state.handoff, -0.32F * state.handoff);
        collector.submitModelPart(spear, stack, RenderTypes.entityCutout(TEXTURE),
            state.lightCoords, OverlayTexture.NO_OVERLAY, null);
        stack.popPose();
        super.submit(state, stack, collector, camera);
    }

    public static final class State extends EntityRenderState {
        private float yaw;
        private float pitch;
        private float handoff;
    }
}
