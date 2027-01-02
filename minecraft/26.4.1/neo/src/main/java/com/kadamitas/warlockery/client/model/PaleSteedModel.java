package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.spectral.SpectralSteedEntity;
import com.kadamitas.warlockery.entity.spectral.SpectralSteedRules.Gait;
import net.minecraft.client.model.animal.equine.HorseModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.state.EquineRenderState;
import net.minecraft.util.Mth;

/** An articulated skeleton using the native adult horse animation pivots. */
public final class PaleSteedModel extends HorseModel {
    public static final int TEXTURE_WIDTH = 64;
    public static final int TEXTURE_HEIGHT = 64;

    private static final PoseBlend REAR = new PoseBlend(7.0F);
    private static final PoseBlend REST = new PoseBlend(14.0F);
    private final ModelPart tail;
    private final ModelPart tailTip;

    public PaleSteedModel(final ModelPart root) {
        super(root);
        tail = body.getChild("tail");
        tailTip = tail.getChild("tip");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        // Keep the native horse pivots for rearing, grazing, riding and head tracking.
        final PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.offset(0.0F, 11.0F, 5.0F));
        bone(body, "spine", 0.0F, -6.5F, -6.0F, 2.5F, 2.0F, 22.0F);
        bone(body, "pelvis", 0.0F, -5.5F, 2.8F, 8.0F, 3.0F, 4.0F);
        bone(body, "withers", 0.0F, -5.4F, -14.5F, 8.25F, 3.25F, 4.2F);
        bone(body, "sternum", 0.0F, 1.86F, -10.5F, 1.8F, 1.15F, 11.75F);
        for (int i = 0; i < 5; ++i) {
            final float z = -15.42F + i * 2.46F;
            final float width = 3.68F + Mth.sin(i * 0.83F) * 0.83F;
            bone(body, "rib_arch_" + i, 0.0F, -5.98F, z, 2.0F * width, 1.28F, 1.42F);
            bone(body, "rib_base_" + i, 0.0F, 1.64F, z, 2.0F * width, 0.89F, 1.18F);
            for (final int side : new int[] {-1, 1}) {
                bone(body, "rib_" + side + "_" + i, side * width, -2.26F, z, 1.0F, 8.63F, 1.36F);
            }
        }
        final PartDefinition tail = body.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(18, 42)
            .addBox(-0.5F, -0.5F, -0.5F, 1.0F, 7.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, -5.0F, 4.0F, 0.52F, 0.0F, 0.0F));
        tail.addOrReplaceChild("tip", CubeListBuilder.create().texOffs(17, 51)
            .addBox(-0.5F, 0.0F, -0.5F, 1.0F, 7.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 6.05F, 0.0F, -0.3F, 0.0F, 0.0F));

        final PartDefinition neck = root.addOrReplaceChild(HEAD_PARTS, CubeListBuilder.create(),
            PartPose.offsetAndRotation(0.0F, 4.0F, -12.0F, Mth.PI / 6.0F, 0.0F, 0.0F));
        bone(neck, "vertebrae", 0.0F, -1.85F, 1.8F, 2.36F, 11.8F, 2.5F);
        for (int i = 0; i < 4; ++i) {
            bone(neck, "crest_" + i, 0.0F, -5.5F + i * 2.41F, 2.12F, 2.7F, 1.35F, 3.38F);
        }
        bone(neck, "cranium", 0.0F, -8.9F, 1.28F, 5.6F, 4.76F, 6.14F);
        bone(neck, "bridge", 0.0F, -9.52F, -3.58F, 3.32F, 2.68F, 5.52F);
        bone(neck, "nose", 0.0F, -9.03F, -6.05F, 4.23F, 2.58F, 2.45F);
        bone(neck, "jaw", 0.0F, -6.4F, -3.25F, 3.5F, 0.86F, 6.75F);
        bone(neck, "incisors", 0.0F, -7.59F, -6.39F, 2.9F, 0.89F, 0.86F);
        for (final int side : new int[] {-1, 1}) {
            final String label = side < 0 ? "right_" : "left_";
            neck.addOrReplaceChild(label + "nostril", CubeListBuilder.create().texOffs(56, 21)
                .addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F),
                PartPose.offset(side * 1.2F, -9.0F, -7.06F));
            neck.addOrReplaceChild(label + "ear", CubeListBuilder.create().texOffs(50, 25)
                .addBox(-0.5F, -3.0F, -0.5F, 1.0F, 4.0F, 1.0F),
                PartPose.offsetAndRotation(side * 1.7F, -11.1F, 3.26F, -0.48F, 0.0F, side * 0.21F));
            bone(neck, label + "cheek", side * 2.13F, -8.53F, -1.42F, 1.0F, 4.1F, 1.25F);
            neck.addOrReplaceChild(label + "socket", CubeListBuilder.create().texOffs(56, 21)
                .addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F),
                new PartPose(side * 2.81F, -8.65F, -1.52F, 0.0F, -side * 0.4F, 0.0F, 1.33F, 1.62F, 1.91F));
            bone(body, label + "hip", side * 3.25F, -1.7F, 2.61F, 2.37F, 8.67F, 2.48F);
            bone(body, label + "shoulder", side * 3.18F, -1.48F, -14.64F, 2.32F, 9.12F, 2.65F);
            leg(root, label + "front_leg", side, -10.0F);
            leg(root, label + "hind_leg", side, 7.0F);
        }
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    // The skeleton skin has transparent ribs. Sample the solid bone strip on every face of the new volumes.
    private static void bone(
        final PartDefinition parent, final String name, final float x, final float y, final float z,
        final float width, final float height, final float length
    ) {
        parent.addOrReplaceChild(name, CubeListBuilder.create().texOffs(16, 48)
            .addBox(-1.0F, -1.5F, -1.0F, 2.0F, 3.0F, 2.0F),
            new PartPose(x, y, z, 0.0F, 0.0F, 0.0F, width / 2.0F, height / 3.0F, length / 2.0F));
    }

    private static void leg(final PartDefinition root, final String name, final int side, final float z) {
        final PartDefinition leg = root.addOrReplaceChild(name, CubeListBuilder.create().texOffs(18, 42)
            .addBox(-0.5F, -1.0F, -0.5F, 1.0F, 10.0F, 1.0F),
            PartPose.offset(side * 3.2F, 14.0F, z));
        bone(leg, "knee", 0.0F, 3.55F, 0.0F, 1.83F, 1.72F, 2.0F);
        bone(leg, "fetlock", 0.0F, 7.64F, 0.0F, 1.74F, 1.82F, 1.68F);
        leg.addOrReplaceChild("hoof", CubeListBuilder.create().texOffs(49, 33)
            .addBox(-1.0F, 0.0F, -1.0F, 2.0F, 1.0F, 2.0F),
            new PartPose(0.0F, 8.23F, -0.56F, 0.0F, 0.0F, 0.0F, 1.42F, 1.77F, 1.86F));
    }

    @Override
    public void setupAnim(final EquineRenderState state) {
        super.setupAnim(state);
        final float swish = state.ageInTicks * 0.16F;
        // Native horse motion offsets the tail inside a solid rump. The skeleton has a narrow pelvis.
        tail.setPos(0.0F, -5.0F, 4.0F);
        tail.yRot = Mth.sin(swish) * (0.1F + state.walkAnimationSpeed * 0.22F);
        tailTip.yRot += Mth.sin(swish - 0.8F) * 0.25F;
        tailTip.xRot += Mth.sin(swish * 0.75F) * 0.09F + state.standAnimation * 1.1F;
        levelHoof(leftFrontLeg);
        levelHoof(rightFrontLeg);
        levelHoof(leftHindLeg);
        levelHoof(rightHindLeg);
    }

    private static void levelHoof(final ModelPart leg) {
        leg.getChild("hoof").xRot = -Math.clamp(leg.xRot, -0.47F, 0.47F);
    }

    public static void extractRenderState(
        final SpectralSteedEntity entity,
        final State state,
        final float partialTicks
    ) {
        state.gait = entity.presentationGait();
        state.bond = entity.presentationBond();
        state.fatigue = entity.presentationFatigue();
        state.balking = entity.presentationBalking();
        state.resting = entity.presentationResting();
        state.carrying = entity.isVehicle();
        state.airborne = !entity.onGround();
        state.isRidden = state.carrying;
        state.standAnimation = REAR.sample(entity, partialTicks, state.balking);
        state.eatAnimation = REST.sample(entity, partialTicks, state.resting) * (1.0F - state.standAnimation);
        state.animateTail = state.gait != Gait.HALT || state.airborne;
    }

    public static final class State extends EquineRenderState {
        public Gait gait = Gait.HALT;
        public int bond;
        public int fatigue;
        public boolean balking;
        public boolean resting;
        public boolean carrying;
        public boolean airborne;
    }
}
