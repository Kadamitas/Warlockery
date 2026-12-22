package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.client.model.PoltergeistModel;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.spirit.PoltergeistDebris;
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

public final class PoltergeistDebrisRenderer extends EntityRenderer<PoltergeistDebris, PoltergeistDebrisRenderer.State> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
        Warlockery.MOD_ID, "textures/entity/poltergeist.png"
    );
    private final ModelPart[] props;
    private final float scale;

    public PoltergeistDebrisRenderer(final EntityRendererProvider.Context context) {
        super(context);
        final ModelPart root = PoltergeistModel.createBodyLayer().bakeRoot();
        scale = CreatureDisplayScale.factor(CreatureKind.POLTERGEIST, root);
        props = PoltergeistModel.propsOf(root);
        for (final ModelPart prop : props) {
            prop.setPos(0, 0, 0);
        }
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(final PoltergeistDebris entity, final State state, final float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.propIndex = entity.propIndex();
    }

    @Override
    public void submit(
        final State state,
        final PoseStack poseStack,
        final SubmitNodeCollector submitNodeCollector,
        final CameraRenderState camera
    ) {
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotation(state.ageInTicks * 0.28F));
        poseStack.mulPose(Axis.XP.rotation(state.ageInTicks * 0.42F));
        poseStack.scale(-scale, -scale, scale);
        submitNodeCollector.submitModelPart(
            props[state.propIndex], poseStack, RenderTypes.entityTranslucent(TEXTURE),
            state.lightCoords, OverlayTexture.NO_OVERLAY, null
        );
        poseStack.popPose();
        super.submit(state, poseStack, submitNodeCollector, camera);
    }

    public static final class State extends EntityRenderState {
        private int propIndex;
    }
}
