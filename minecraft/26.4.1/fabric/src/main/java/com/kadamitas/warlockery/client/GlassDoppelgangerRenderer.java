package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.client.model.GlassDoppelgangerModel;
import com.kadamitas.warlockery.client.model.GlassDoppelgangerModel.State;
import com.kadamitas.warlockery.client.model.PoseBlend;
import com.kadamitas.warlockery.client.model.WerewolfModel;
import com.kadamitas.warlockery.entity.illusion.MimicEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.BowItem;

final class GlassDoppelgangerRenderer extends MobRenderer<MimicEntity, State, GlassDoppelgangerModel> {
    private final GlassDoppelgangerModel wide;
    private final GlassDoppelgangerModel slim;
    private final WolfmanReflection wolfman;
    private final PoseBlend fracture = new PoseBlend(5.0F);

    GlassDoppelgangerRenderer(final EntityRendererProvider.Context context) {
        super(context, new GlassDoppelgangerModel(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        wide = model;
        slim = new GlassDoppelgangerModel(context.bakeLayer(ModelLayers.PLAYER_SLIM));
        wolfman = new WolfmanReflection(context);
        addLayer(new ItemInHandLayer<>(this));
        final ArmorModelSet<HumanoidModel<State>> armor = ArmorModelSet.bake(
            ModelLayers.PLAYER_ARMOR, context.getModelSet(), HumanoidModel::new);
        addLayer(new HumanoidArmorLayer<>(this, armor, context.getEquipmentRenderer()));
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public Identifier getTextureLocation(final State state) {
        return state.skin.body().texturePath();
    }

    @Override
    protected int getModelTint(final State state) {
        return state.hasReflectedProfile ? super.getModelTint(state) : GlassDoppelgangerModel.TINT;
    }

    @Override
    protected RenderType getRenderType(final State state, final boolean visible,
                                       final boolean transparent, final boolean glowing) {
        return visible ? RenderTypes.entityTranslucent(getTextureLocation(state))
            : super.getRenderType(state, false, transparent, glowing);
    }

    @Override
    public void extractRenderState(final MimicEntity entity, final State state, final float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.wolfman = entity.reflectsWolfman() ? wolfman.createRenderState(entity, partialTicks) : null;
        HumanoidMobRenderer.extractHumanoidRenderState(entity, state, partialTicks, itemModelResolver);
        state.rightArmPose = armPose(entity, HumanoidArm.RIGHT);
        state.leftArmPose = armPose(entity, HumanoidArm.LEFT);
        final var face = entity.reflectedProfile();
        state.hasReflectedProfile = face != null;
        state.skin = face == null ? viewerSkin() : MirrorSkins.resolve(face);
        state.fracture = fracture.sample(entity, partialTicks, switch (entity.presentationPhase()) {
            case RECOGNISED, CONFRONT, WITHDRAWING, WITHDRAWN -> true;
            default -> false;
        });
    }

    private static ArmPose armPose(final MimicEntity entity, final HumanoidArm arm) {
        final var held = entity.getItemHeldByArm(arm);
        if (held.getItem() instanceof BowItem && entity.isAggressive()) return ArmPose.BOW_AND_ARROW;
        return held.isEmpty() ? ArmPose.EMPTY : ArmPose.ITEM;
    }

    private static PlayerSkin viewerSkin() {
        final Minecraft client = Minecraft.getInstance();
        // Unbound mirrors have no player of their own. Reflect whoever is looking.
        return client.player == null ? DefaultPlayerSkin.getDefaultSkin() : client.player.getSkin();
    }

    @Override
    public void submit(final State state, final PoseStack poses, final SubmitNodeCollector collector,
                       final CameraRenderState camera) {
        if (state.wolfman != null) {
            wolfman.submit(state.wolfman, poses, collector, camera);
            return;
        }
        model = state.skin.model() == PlayerModelType.SLIM ? slim : wide;
        super.submit(state, poses, collector, camera);
    }

    private static final class WolfmanReflection extends MobRenderer<MimicEntity, WerewolfModel.State, WerewolfModel> {
        WolfmanReflection(final EntityRendererProvider.Context context) {
            super(context, new WerewolfModel(WerewolfModel.createBodyLayer().bakeRoot()), 0.52F);
        }

        @Override public WerewolfModel.State createRenderState() { return new WerewolfModel.State(); }

        @Override
        public Identifier getTextureLocation(final WerewolfModel.State state) {
            return LycanTextures.WEREWOLF.textureFor(state.wolfVariant);
        }

        @Override
        protected void scale(final WerewolfModel.State state, final PoseStack poses) {
            poses.scale(1.06F, 1.06F, 1.06F);
        }

        @Override
        public void extractRenderState(final MimicEntity entity, final WerewolfModel.State state, final float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            entity.reflectedPlayer().ifPresent(id -> state.wolfVariant = PlayerWolfVisualState.wolfVariant(id));
            state.aggressive = entity.isAggressive();
            state.airborne = !entity.onGround();
            WerewolfModel.extractPose(entity, state, partialTicks);
        }
    }
}
