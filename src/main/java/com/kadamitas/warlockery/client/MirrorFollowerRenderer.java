package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.entity.illusion.MirrorFollower;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.UUID;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

final class MirrorFollowerRenderer extends MobRenderer<MirrorFollower, AvatarRenderState, PlayerModel> {
    // Four stable vanilla appearances. Never request a remote skin for a randomly named rival.
    private static final PlayerSkin[] RIVALS = {
        DefaultPlayerSkin.get(new UUID(0, 0)), DefaultPlayerSkin.get(new UUID(0, 1)),
        DefaultPlayerSkin.get(new UUID(0, 4)), DefaultPlayerSkin.get(new UUID(0, 15))
    };
    private final PlayerModel wide;
    private final PlayerModel slim;

    MirrorFollowerRenderer(final EntityRendererProvider.Context context) {
        super(context, new PlayerModel(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        wide = model;
        slim = new PlayerModel(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        addLayer(new ItemInHandLayer<>(this));
        final ArmorModelSet<HumanoidModel<AvatarRenderState>> armor = ArmorModelSet.bake(
            ModelLayers.PLAYER_ARMOR, context.getModelSet(), HumanoidModel::new);
        addLayer(new HumanoidArmorLayer<>(this, armor, context.getEquipmentRenderer()));
    }

    @Override
    public AvatarRenderState createRenderState() {
        return new AvatarRenderState();
    }

    @Override
    public Identifier getTextureLocation(final AvatarRenderState state) {
        return state.skin.body().texturePath();
    }

    @Override
    public void extractRenderState(final MirrorFollower entity, final AvatarRenderState state, final float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        HumanoidMobRenderer.extractHumanoidRenderState(entity, state, partialTicks, itemModelResolver);
        state.showHat = state.showJacket = state.showLeftPants = state.showRightPants = true;
        state.showLeftSleeve = state.showRightSleeve = true;
        state.leftArmPose = pose(entity, HumanoidArm.LEFT);
        state.rightArmPose = pose(entity, HumanoidArm.RIGHT);
        if (entity.followerType() == MirrorFollower.REPLICA) {
            state.skin = entity.face().partialProfile().id().equals(Util.NIL_UUID)
                ? DefaultPlayerSkin.getDefaultSkin() : MirrorSkins.resolve(entity.face());
        } else {
            state.skin = RIVALS[entity.followerType() - 1];
        }
    }

    private static HumanoidModel.ArmPose pose(final MirrorFollower follower, final HumanoidArm arm) {
        return follower.getItemHeldByArm(arm).isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
    }

    @Override
    public void submit(final AvatarRenderState state, final PoseStack poses,
                       final SubmitNodeCollector collector, final CameraRenderState camera) {
        model = state.skin.model() == PlayerModelType.SLIM ? slim : wide;
        super.submit(state, poses, collector, camera);
    }
}
