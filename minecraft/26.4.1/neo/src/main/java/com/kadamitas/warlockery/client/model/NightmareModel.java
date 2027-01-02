package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.spectral.SpectralSteedEntity;
import com.kadamitas.warlockery.entity.spectral.SpectralSteedRules.Gait;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;

/** Crouched dream-dark mount with a branching crest and three-pronged chain tail. */
public final class NightmareModel extends EntityModel<NightmareModel.State> {
    public static final int TEXTURE_WIDTH = 384;
    public static final int TEXTURE_HEIGHT = 128;

    private static final PoseBlend WARN = new PoseBlend(6.0F);
    private static final PoseBlend BALK = new PoseBlend(5.0F);
    private static final PoseBlend LEAP = new PoseBlend(4.0F);
    private static final PoseBlend REST = new PoseBlend(12.0F);

    private final ModelPart neck, skull, jaw, crest;
    private final ModelPart leftFront, rightFront, leftFrontFetlock, rightFrontFetlock;
    private final ModelPart leftRear, rightRear, leftRearFetlock, rightRearFetlock;
    private final ModelPart leftFrontHoof, rightFrontHoof, leftRearHoof, rightRearHoof;
    private final ModelPart tailAnchor, tailLink, tailEnd;

    public NightmareModel(final ModelPart root) {
        super(root);
        neck = root.getChild("arched_neck"); skull = neck.getChild("war_skull"); jaw = skull.getChild("lower_jaw");
        crest = neck.getChild("broken_crest");
        leftFront = root.getChild("left_front_pillar"); rightFront = root.getChild("right_front_pillar");
        leftFrontFetlock = leftFront.getChild("left_front_fetlock"); rightFrontFetlock = rightFront.getChild("right_front_fetlock");
        leftRear = root.getChild("left_rear_drive"); rightRear = root.getChild("right_rear_drive");
        leftRearFetlock = leftRear.getChild("left_rear_fetlock"); rightRearFetlock = rightRear.getChild("right_rear_fetlock");
        leftFrontHoof = leftFrontFetlock.getChild("left_front_cloven");
        rightFrontHoof = rightFrontFetlock.getChild("right_front_cloven");
        leftRearHoof = leftRearFetlock.getChild("left_rear_cloven");
        rightRearHoof = rightRearFetlock.getChild("right_rear_cloven");
        tailAnchor = root.getChild("chain_tail_anchor"); tailLink = tailAnchor.getChild("chain_tail_link"); tailEnd = tailLink.getChild("chain_tail_end");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("shoulder_yoke", CubeListBuilder.create().texOffs(0, 0)
            .addBox(-5.0F, -3.5F, -5.0F, 10.0F, 7.0F, 8.0F), new PartPose(0.0F, 9.35F, -4.0F, 0.0F, 0.0F, 0.0F, 0.92F, 1.4F, 1.0F));
        root.addOrReplaceChild("barrel", CubeListBuilder.create().texOffs(0, 0)
            .addBox(-4.0F, -3.0F, -6.0F, 8.0F, 6.0F, 12.0F), new PartPose(0.0F, 10.0F, 2.5F, 0.0F, 0.0F, 0.0F, 1.0F, 1.34F, 1.0F));
        root.addOrReplaceChild("croup_block", CubeListBuilder.create().texOffs(0, 0)
            .addBox(-4.5F, -3.5F, -3.5F, 9.0F, 7.0F, 7.0F), new PartPose(0.0F, 9.32F, 8.4F, 0.0F, 0.0F, 0.0F, 1.0F, 1.36F, 1.08F));
        final PartDefinition neck = root.addOrReplaceChild("arched_neck", CubeListBuilder.create().texOffs(64, 0)
            .addBox(-3.0F, -7.0F, -2.5F, 6.0F, 8.0F, 5.0F), new PartPose(0.0F, 6.82F, -6.48F, 0.48F, 0.0F, 0.0F, 0.82F, 1.44F, 1.34F));
        final PartDefinition skull = neck.addOrReplaceChild("war_skull", CubeListBuilder.create().texOffs(0, 0)
            .addBox(-4.5F, -3.0F, -5.0F, 9.0F, 7.0F, 7.0F), new PartPose(0.0F, -6.0F, -2.18F, 0.02F, 0.0F, 0.0F, 0.84F, 0.76F, 0.84F));
        skull.addOrReplaceChild("lower_jaw", CubeListBuilder.create().texOffs(128, 0)
            .addBox(-2.5F, -0.5F, -5.0F, 5.0F, 2.0F, 6.0F), new PartPose(0.0F, 2.04F, -3.92F, 0.02F, 0.0F, 0.0F, 0.87F, 0.81F, 1.03F));
        skull.addOrReplaceChild("nose_bridge", CubeListBuilder.create().texOffs(64, 0)
            .addBox(-2.5F, -1.5F, -4.0F, 5.0F, 3.0F, 4.0F),
            new PartPose(0.0F, 0.22F, -4.58F, 0.05F, 0.0F, 0.0F, 1.0F, 1.0F, 1.23F));
        skull.addOrReplaceChild("muzzle", CubeListBuilder.create().texOffs(256, 0)
            .addBox(-2.5F, -1.5F, -1.0F, 5.0F, 3.0F, 2.0F),
            new PartPose(0.0F, 0.89F, -8.69F, 0.0F, 0.0F, 0.0F, 1.07F, 0.96F, 1.0F));
        skull.addOrReplaceChild("blaze", CubeListBuilder.create().texOffs(192, 0)
            .addBox(-1.0F, -2.0F, -0.5F, 2.0F, 4.0F, 1.0F),
            new PartPose(0.0F, -1.35F, -5.03F, 0.0F, 0.0F, 0.0F, 0.64F, 0.84F, 0.86F));
        for (final int side : new int[] {-1, 1}) {
            final String prefix = side > 0 ? "left_" : "right_";
            skull.addOrReplaceChild(prefix + "eye", CubeListBuilder.create().texOffs(320, 64)
                .addBox(-1.0F, -1.0F, -0.5F, 2.0F, 2.0F, 1.0F)
                .texOffs(0, 64).addBox(-1.0F, -0.5F, -0.74F, 2.0F, 1.0F, 1.0F)
                .texOffs(128, 64).addBox(-0.5F - side * 0.14F, -0.5F, -0.9F, 1.0F, 1.0F, 1.0F),
                new PartPose(side * 2.74F, -0.93F, -4.89F, 0.0F, -side * 0.44F, -side * 0.2F, 1.15F, 1.0F, 1.0F));
            skull.addOrReplaceChild(prefix + "eyebrow", CubeListBuilder.create().texOffs(64, 0)
                .addBox(-1.5F, -0.5F, -0.5F, 3.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(side * 2.71F, -1.99F, -4.83F, 0.0F, -side * 0.38F, -side * 0.19F));
            skull.addOrReplaceChild(prefix + "nostril", CubeListBuilder.create().texOffs(320, 64)
                .addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F),
                PartPose.offset(side * 1.62F, 0.48F, -9.68F));
        }
        final PartDefinition leftHorn = skull.addOrReplaceChild("left_obsidian_horn", CubeListBuilder.create().texOffs(320, 0)
            .addBox(-0.7F, -3.0F, -0.7F, 1.0F, 3.0F, 1.0F), new PartPose(2.67F, -2.4F, 0.2F, -0.93F, 0.0F, 0.26F, 1.72F, 1.43F, 1.84F));
        leftHorn.addOrReplaceChild("left_obsidian_horn_tip", CubeListBuilder.create().texOffs(0, 64)
            .addBox(-0.5F, -2.0F, -0.5F, 1.0F, 2.0F, 1.0F), new PartPose(-0.1F, -2.73F, -0.15F, -0.45F, 0.0F, 0.08F, 0.73F, 1.0F, 0.73F));
        final PartDefinition rightHorn = skull.addOrReplaceChild("right_obsidian_horn", CubeListBuilder.create().texOffs(320, 0)
            .addBox(-0.3F, -3.0F, -0.7F, 1.0F, 3.0F, 1.0F), new PartPose(-2.67F, -2.4F, 0.2F, -0.93F, 0.0F, -0.26F, 1.72F, 1.43F, 1.84F));
        rightHorn.addOrReplaceChild("right_obsidian_horn_tip", CubeListBuilder.create().texOffs(0, 64)
            .addBox(-0.5F, -2.0F, -0.5F, 1.0F, 2.0F, 1.0F), new PartPose(0.1F, -2.73F, -0.15F, -0.45F, 0.0F, -0.08F, 0.73F, 1.0F, 0.73F));

        final PartDefinition crest = neck.addOrReplaceChild("broken_crest", CubeListBuilder.create().texOffs(192, 0)
            .addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 2.0F), PartPose.offset(0.0F, -0.44F, 2.2F));
        for (int i = 0; i < 5; ++i) {
            final float length = 0.62F - 0.055F * i - 0.085F * (i % 2);
            final PartDefinition shard = crest.addOrReplaceChild("shard_" + i,
                CubeListBuilder.create().texOffs(0, 64)
                    .addBox(-1.0F, -9.0F, -0.5F, 2.0F, 9.0F, 1.0F),
                new PartPose(0.0F, -6.5F + i * 1.46F, 0.18F, -1.26F - i * 0.067F,
                    0.0F, 0.0F, 0.81F, length, 1.56F));
            shard.addOrReplaceChild("tip", CubeListBuilder.create().texOffs(64, 64)
                .addBox(-0.5F, -2.0F, -0.5F, 1.0F, 2.0F, 1.0F),
                new PartPose(0.0F, -8.7F, 0.0F, -0.04F, 0.0F, 0.0F, 1.0F, 1.0F, 0.62F));
        }

        final PartDefinition lf = root.addOrReplaceChild("left_front_pillar", CubeListBuilder.create().texOffs(0, 0)
            .addBox(-1.0F, 0.0F, -1.6F, 3.0F, 6.0F, 3.0F), PartPose.offset(3.11F, 11.44F, -5.74F));
        final PartDefinition lff = lf.addOrReplaceChild("left_front_fetlock", CubeListBuilder.create().texOffs(128, 0)
            .addBox(-0.7F, 0.0F, -1.0F, 2.0F, 6.0F, 2.0F), PartPose.offset(0.0F, 5.65F, 0.0F));
        lff.addOrReplaceChild("left_front_cloven", CubeListBuilder.create().texOffs(320, 0)
            .addBox(-1.2F, 0.0F, -2.8F, 3.0F, 2.0F, 4.0F), PartPose.offset(0.0F, 5.69F, 0.0F));
        final PartDefinition rf = root.addOrReplaceChild("right_front_pillar", CubeListBuilder.create().texOffs(0, 0)
            .addBox(-2.0F, 0.0F, -1.6F, 3.0F, 6.0F, 3.0F), PartPose.offset(-3.11F, 11.44F, -5.74F));
        final PartDefinition rff = rf.addOrReplaceChild("right_front_fetlock", CubeListBuilder.create().texOffs(128, 0)
            .addBox(-1.3F, 0.0F, -1.0F, 2.0F, 6.0F, 2.0F), PartPose.offset(0.0F, 5.65F, 0.0F));
        rff.addOrReplaceChild("right_front_cloven", CubeListBuilder.create().texOffs(320, 0)
            .addBox(-1.8F, 0.0F, -2.8F, 3.0F, 2.0F, 4.0F), PartPose.offset(0.0F, 5.69F, 0.0F));
        final PartDefinition lr = root.addOrReplaceChild("left_rear_drive", CubeListBuilder.create().texOffs(0, 0)
            .addBox(-1.2F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F), PartPose.offset(2.94F, 11.44F, 8.2F));
        final PartDefinition lrf = lr.addOrReplaceChild("left_rear_fetlock", CubeListBuilder.create().texOffs(128, 0)
            .addBox(-0.7F, 0.0F, -1.0F, 2.0F, 6.0F, 2.0F), PartPose.offset(0.0F, 5.65F, 0.0F));
        lrf.addOrReplaceChild("left_rear_hook", CubeListBuilder.create().texOffs(64, 0)
            .addBox(-0.5F, -0.5F, 0.0F, 1.0F, 2.0F, 3.0F), new PartPose(0.3F, 2.0F, 0.8F, -0.7F, 0.0F, 0.0F, 1.0F, 1.0F, 0.7F));
        lrf.addOrReplaceChild("left_rear_cloven", CubeListBuilder.create().texOffs(320, 0)
            .addBox(-1.2F, 0.0F, -2.5F, 3.0F, 2.0F, 4.0F), PartPose.offset(0.0F, 5.69F, 0.0F));
        final PartDefinition rr = root.addOrReplaceChild("right_rear_drive", CubeListBuilder.create().texOffs(0, 0)
            .addBox(-2.8F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F), PartPose.offset(-2.94F, 11.44F, 8.2F));
        final PartDefinition rrf = rr.addOrReplaceChild("right_rear_fetlock", CubeListBuilder.create().texOffs(128, 0)
            .addBox(-1.3F, 0.0F, -1.0F, 2.0F, 6.0F, 2.0F), PartPose.offset(0.0F, 5.65F, 0.0F));
        rrf.addOrReplaceChild("right_rear_hook", CubeListBuilder.create().texOffs(64, 0)
            .addBox(-0.5F, -0.5F, 0.0F, 1.0F, 2.0F, 3.0F), new PartPose(-0.3F, 2.0F, 0.8F, -0.7F, 0.0F, 0.0F, 1.0F, 1.0F, 0.7F));
        rrf.addOrReplaceChild("right_rear_cloven", CubeListBuilder.create().texOffs(320, 0)
            .addBox(-1.8F, 0.0F, -2.5F, 3.0F, 2.0F, 4.0F), PartPose.offset(0.0F, 5.69F, 0.0F));

        final PartDefinition anchor = root.addOrReplaceChild("chain_tail_anchor", CubeListBuilder.create().texOffs(0, 0)
            .addBox(-0.5F, -1.0F, 0.0F, 1.0F, 2.0F, 3.5F), new PartPose(0.0F, 8.24F, 11.0F, -0.18F, 0.0F, 0.0F, 1.88F, 1.47F, 1.26F));
        final PartDefinition link = anchor.addOrReplaceChild("chain_tail_link", CubeListBuilder.create().texOffs(64, 0)
            .addBox(-0.5F, -1.0F, 0.0F, 1.0F, 2.0F, 3.0F), PartPose.offsetAndRotation(0.0F, 0.0F, 3.16F, -0.24F, 0.0F, 0.0F));
        final PartDefinition end = link.addOrReplaceChild("chain_tail_end", CubeListBuilder.create().texOffs(192, 0)
            .addBox(-0.5F, -0.7F, 0.0F, 1.0F, 1.0F, 2.5F), PartPose.offsetAndRotation(0.0F, 0.0F, 2.8F, 0.22F, 0.0F, 0.0F));
        final PartDefinition leftBarb = end.addOrReplaceChild("left_ember_barb", CubeListBuilder.create().texOffs(0, 64)
            .addBox(-0.5F, -0.5F, 0.0F, 1.0F, 2.0F, 1.0F), PartPose.offsetAndRotation(0.55F, -0.4F, 2.2F, -0.51F, 0.62F, 0.0F));
        leftBarb.addOrReplaceChild("left_ember_branch_tip", CubeListBuilder.create().texOffs(64, 64)
            .addBox(-0.5F, -0.5F, 0.0F, 1.0F, 1.0F, 1.0F), PartPose.offsetAndRotation(0.0F, 0.0F, 0.9F, -0.18F, 0.0F, 0.0F));
        final PartDefinition centerBarb = end.addOrReplaceChild("center_ember_barb", CubeListBuilder.create().texOffs(0, 64)
            .addBox(-0.5F, -0.5F, 0.0F, 1.0F, 2.0F, 1.0F), PartPose.offsetAndRotation(0.0F, 0.3F, 2.2F, 0.24F, 0.0F, 0.0F));
        centerBarb.addOrReplaceChild("center_ember_branch_tip", CubeListBuilder.create().texOffs(64, 64)
            .addBox(-0.5F, -0.5F, 0.0F, 1.0F, 1.0F, 1.0F), PartPose.offsetAndRotation(0.0F, 0.0F, 0.9F, -0.18F, 0.0F, 0.0F));
        final PartDefinition rightBarb = end.addOrReplaceChild("right_ember_barb", CubeListBuilder.create().texOffs(0, 64)
            .addBox(-0.5F, -0.5F, 0.0F, 1.0F, 2.0F, 1.0F), PartPose.offsetAndRotation(-0.55F, -0.4F, 2.2F, -0.51F, -0.62F, 0.0F));
        rightBarb.addOrReplaceChild("right_ember_branch_tip", CubeListBuilder.create().texOffs(64, 64)
            .addBox(-0.5F, -0.5F, 0.0F, 1.0F, 1.0F, 1.0F), PartPose.offsetAndRotation(0.0F, 0.0F, 0.9F, -0.18F, 0.0F, 0.0F));
        final PartDefinition leftShadow = root.addOrReplaceChild("left_after_shadow", CubeListBuilder.create().texOffs(128, 0)
            .addBox(-0.5F, -0.5F, 0.0F, 1.0F, 1.0F, 4.0F), PartPose.offsetAndRotation(3.0F, 11.92F, 10.54F, -0.54F, 0.35F, 0.0F));
        leftShadow.addOrReplaceChild("left_after_shadow_tip", CubeListBuilder.create().texOffs(192, 0)
            .addBox(-0.4F, -0.4F, 0.0F, 0.8F, 0.8F, 3.0F), PartPose.offsetAndRotation(0.0F, 0.0F, 3.7F, -0.22F, 0.2F, 0.0F));
        final PartDefinition rightShadow = root.addOrReplaceChild("right_after_shadow", CubeListBuilder.create().texOffs(128, 0)
            .addBox(-0.5F, -0.5F, 0.0F, 1.0F, 1.0F, 4.0F), PartPose.offsetAndRotation(-3.0F, 11.92F, 10.54F, -0.54F, -0.35F, 0.0F));
        rightShadow.addOrReplaceChild("right_after_shadow_tip", CubeListBuilder.create().texOffs(192, 0)
            .addBox(-0.4F, -0.4F, 0.0F, 0.8F, 0.8F, 3.0F), PartPose.offsetAndRotation(0.0F, 0.0F, 3.7F, -0.22F, -0.2F, 0.0F));
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        // The oscillator stays in phase through gait changes. Vary only the reach.
        final float pace = state.walkAnimationPos * 0.77F;
        final float drive = Math.clamp(state.walkAnimationSpeed, 0.0F, 1.0F);
        final float stride = (3.32F + drive * 0.68F) * drive * (1.0F - state.leap);
        StridePose.step(leftFront, leftFrontFetlock, leftFrontHoof, pace, stride, 2.0F, true);
        StridePose.step(rightFront, rightFrontFetlock, rightFrontHoof, pace + Mth.PI, stride, 2.0F, true);
        StridePose.step(leftRear, leftRearFetlock, leftRearHoof, pace + Mth.PI, stride, 2.0F, false);
        StridePose.step(rightRear, rightRearFetlock, rightRearHoof, pace, stride, 2.0F, false);
        leftFront.xRot -= state.leap * 0.52F;
        rightFront.xRot -= state.leap * 0.46F;
        leftRear.xRot += state.leap * 0.55F;
        rightRear.xRot += state.leap * 0.62F;

        final float breath = Mth.sin(state.ageInTicks * 0.12F);
        final float bend = breath * 0.026F + Mth.sin(pace * 2.0F) * drive * 0.055F
            - state.warn * 0.4F + state.rest * 0.64F;
        neck.xRot += bend;
        neck.yRot += Mth.sin(state.ageInTicks * 0.46F) * 0.16F * state.balk;
        skull.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD, -0.78F, 0.78F);
        skull.xRot += Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.46F, 0.45F) - bend * 0.35F;
        jaw.xRot += 0.46F * state.warn + state.rest * (0.1F + 0.08F * Mth.sin(state.ageInTicks * 0.42F));
        crest.zRot += Mth.sin(state.ageInTicks * 0.19F) * 0.06F;
        final float swish = state.ageInTicks * 0.17F;
        tailAnchor.xRot += drive * 0.41F + state.warn * 0.32F;
        tailAnchor.yRot += Mth.sin(swish) * 0.22F;
        tailLink.yRot += Mth.sin(swish - 0.72F) * 0.25F;
        tailEnd.yRot += Mth.sin(swish - 1.35F) * 0.26F;
    }

    public static void extractRenderState(final SpectralSteedEntity entity, final State state, final float partialTicks) {
        state.gait = entity.presentationGait();
        state.bond = entity.presentationBond();
        state.fatigue = entity.presentationFatigue();
        state.balking = entity.presentationBalking();
        state.resting = entity.presentationResting();
        state.carrying = entity.isVehicle(); state.airborne = !entity.onGround();
        state.warning = entity.presentationWarning();
        state.warn = WARN.sample(entity, partialTicks, state.warning);
        state.balk = BALK.sample(entity, partialTicks, state.balking);
        state.leap = LEAP.sample(entity, partialTicks, state.airborne);
        state.rest = REST.sample(entity, partialTicks, state.resting);
    }

    public static final class State extends LivingEntityRenderState {
        public float warn;
        public float balk;
        public float leap;
        public float rest;
        public Gait gait = Gait.HALT;
        public int bond, fatigue;
        public boolean balking, resting, carrying, airborne, warning;
    }
}
