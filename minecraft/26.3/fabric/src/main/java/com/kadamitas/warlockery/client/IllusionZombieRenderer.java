package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.client.model.IllusionZombieModel;
import com.kadamitas.warlockery.client.model.IllusionZombieModel.State;
import com.kadamitas.warlockery.client.model.PoseBlend;
import com.kadamitas.warlockery.entity.illusion.MimicEntity;
import com.kadamitas.warlockery.entity.illusion.MimicryRules;
import com.kadamitas.warlockery.entity.illusion.MimicryRules.Phase;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

final class IllusionZombieRenderer extends HumanoidMobRenderer<MimicEntity, State, IllusionZombieModel> {
    private static final Identifier SKIN = Identifier.withDefaultNamespace("textures/entity/zombie/zombie.png");
    private final PoseBlend recoil = new PoseBlend(3.0F);
    private final PoseBlend reveal = new PoseBlend(MimicryRules.DECOY_UNMASK_TICKS);

    IllusionZombieRenderer(final EntityRendererProvider.Context context) {
        super(context, new IllusionZombieModel(context.bakeLayer(ModelLayers.ZOMBIE)), 0.5F);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public Identifier getTextureLocation(final State state) {
        return SKIN;
    }

    @Override
    public void extractRenderState(final MimicEntity entity, final State state, final float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.isAggressive = entity.isAggressive();
        final Phase phase = entity.presentationPhase();
        final boolean fading = phase == Phase.UNMASK || phase == Phase.FADED;
        state.recoil = recoil.sample(entity, partialTicks, phase == Phase.ABSORB || fading)
            * Math.min(entity.presentationAcceptedHits(), MimicryRules.DECOY_DECISIVE_HITS) * 0.18F;
        state.reveal = reveal.sample(entity, partialTicks, fading);
    }

    @Override
    protected int getModelTint(final State state) {
        return IllusionZombieModel.tint(state);
    }

    @Override
    protected float getShadowStrength(final State state) {
        return super.getShadowStrength(state) * ARGB.alphaFloat(getModelTint(state));
    }

    @Override
    protected RenderType getRenderType(final State state, final boolean visible,
                                       final boolean transparent, final boolean glowing) {
        return visible ? RenderTypes.entityTranslucent(SKIN)
            : super.getRenderType(state, false, transparent, glowing);
    }
}
