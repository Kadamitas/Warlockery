package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.illusion.MimicEntity;
import com.kadamitas.warlockery.entity.illusion.MimicryRules.Phase;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.monster.creeper.CreeperModel;
import net.minecraft.client.renderer.entity.state.CreeperRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** Use the active resource pack's creeper, including its normal proportions and gait. */
public final class IllusionCreeperModel extends CreeperModel {
    public static final Identifier SKIN = Identifier.withDefaultNamespace("textures/entity/creeper/creeper.png");
    public static final int TINT = 0xFF53BDFF;
    private static final PoseBlend INFLATE = new PoseBlend(6.0F);
    private static final PoseBlend FOLD = new PoseBlend(5.0F);

    public IllusionCreeperModel(final ModelPart root) {
        super(root);
    }

    public static LayerDefinition createBodyLayer() {
        return CreeperModel.createBodyLayer(CubeDeformation.NONE);
    }

    @Override
    public void setupAnim(final CreeperRenderState renderState) {
        super.setupAnim(renderState);
        if (renderState instanceof State state) {
            // Retain the false fuse and deflation cues on the intact creeper.
            final float swell = state.pressure * (0.055F + 0.018F * Mth.sin(state.ageInTicks * 0.65F));
            final float height = 1.0F + swell - state.fold * 0.21F;
            root().xScale = root().zScale = 1.0F + swell;
            root().yScale = height;
            root().y = 24.0F * (1.0F - height);
        }
    }

    public static void extractRenderState(final MimicEntity entity, final State state, final float partialTicks) {
        final Phase phase = entity.presentationPhase();
        state.pressure = INFLATE.sample(entity, partialTicks, phase == Phase.TELL || phase == Phase.HOLD);
        state.fold = FOLD.sample(entity, partialTicks, phase == Phase.COLLAPSE || phase == Phase.SPENT);
        state.swelling = state.pressure * (phase == Phase.HOLD ? 0.75F : 0.45F) + state.fold * 0.3F;
    }

    public static final class State extends CreeperRenderState {
        public float pressure;
        public float fold;
    }
}
