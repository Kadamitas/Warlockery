package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.ArcaneMob;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.FelineRenderState;
import net.minecraft.util.Mth;

public final class FamiliarCatModel extends EntityModel<FamiliarCatModel.State> {
    public static final int TEXTURE_WIDTH = 64;
    public static final int TEXTURE_HEIGHT = 32;
    private static final PoseBlend POUNCE = new PoseBlend(3.0F);
    private static final PoseBlend STALK = new PoseBlend(5.0F);

    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart leftEar;
    private final ModelPart rightEar;
    private final ModelPart charm;
    private final ModelPart leftFrontLeg;
    private final ModelPart rightFrontLeg;
    private final ModelPart leftHindLeg;
    private final ModelPart rightHindLeg;
    private final ModelPart tail;
    private final ModelPart plume;
    private final ModelPart tip;

    public FamiliarCatModel(final ModelPart root) {
        super(root);
        body = root.getChild("body");
        head = body.getChild("head");
        leftEar = head.getChild("left_ear");
        rightEar = head.getChild("right_ear");
        charm = body.getChild("charm");
        leftFrontLeg = body.getChild("left_front_leg");
        rightFrontLeg = body.getChild("right_front_leg");
        leftHindLeg = body.getChild("left_hind_leg");
        rightHindLeg = body.getChild("right_hind_leg");
        tail = body.getChild("tail");
        plume = tail.getChild("plume");
        tip = plume.getChild("tip");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition body = mesh.getRoot().addOrReplaceChild(
            "body",
            CubeListBuilder.create()
                .texOffs(20, 8).addBox(-2.0F, -2.5F, -3.0F, 4.0F, 5.0F, 6.0F)
                .texOffs(20, 9).addBox(-2.5F, -3.0F, -6.0F, 5.0F, 4.0F, 5.0F)
                .texOffs(20, 9).addBox(-2.5F, -3.25F, 1.5F, 5.0F, 4.0F, 5.0F)
                .texOffs(20, 11).addBox(-2.0F, -4.0F, -6.5F, 4.0F, 4.0F, 2.0F)
                .texOffs(40, 10).addBox(-1.5F, -0.5F, -6.7F, 3.0F, 1.0F, 1.0F)
                .texOffs(40, 10).addBox(-1.0F, 0.5F, -6.6F, 2.0F, 1.0F, 1.0F)
                .texOffs(20, 6).addBox(-2.5F, -1.6F, -6.8F, 5.0F, 1.0F, 1.0F),
            PartPose.offset(0.0F, 17.0F, 0.0F)
        );
        body.addOrReplaceChild(
            "charm",
            CubeListBuilder.create()
                .texOffs(20, 6).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 1.0F, 1.0F)
                .texOffs(25, 6).addBox(-1.0F, 1.0F, -0.55F, 2.0F, 1.0F, 1.0F)
                .texOffs(20, 6).addBox(-0.5F, 2.0F, -0.5F, 1.0F, 1.0F, 1.0F),
            PartPose.offset(0.0F, -0.8F, -6.95F)
        );
        final PartDefinition head = body.addOrReplaceChild(
            "head",
            CubeListBuilder.create()
                .texOffs(20, 9).addBox(-2.5F, -2.0F, -4.0F, 5.0F, 4.0F, 5.0F)
                .texOffs(0, 24).addBox(-1.5F, 0.5F, -5.0F, 3.0F, 2.0F, 2.0F)
                .texOffs(26, 6).addBox(-0.5F, -2.3F, -4.1F, 1.0F, 1.0F, 1.0F),
            PartPose.offset(0.0F, -3.7F, -5.9F)
        );
        addSide(body, head, "left", 1);
        addSide(body, head, "right", -1);

        final PartDefinition tail = body.addOrReplaceChild(
            "tail",
            CubeListBuilder.create().texOffs(24, 8).addBox(-1.0F, -0.5F, -1.0F, 2.0F, 5.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, -2.0F, 5.6F, 2.25F, 0.56F, 0.0F)
        );
        final PartDefinition plume = tail.addOrReplaceChild(
            "plume",
            CubeListBuilder.create().texOffs(23, 9).addBox(-1.5F, -0.5F, -1.5F, 3.0F, 5.0F, 3.0F),
            PartPose.offsetAndRotation(0.0F, 4.0F, 0.0F, 0.5F, 0.0F, -0.62F)
        );
        plume.addOrReplaceChild(
            "tip",
            CubeListBuilder.create()
                .texOffs(24, 8).addBox(-1.0F, -0.5F, -1.0F, 2.0F, 3.0F, 2.0F)
                .texOffs(40, 10).addBox(-1.0F, 2.5F, -0.5F, 2.0F, 1.0F, 1.0F)
                .texOffs(40, 10).addBox(-0.5F, 3.5F, -0.5F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 4.0F, 0.0F, 0.73F, 0.0F, -0.44F)
        );
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void addSide(final PartDefinition body, final PartDefinition head, final String side, final int sign) {
        head.addOrReplaceChild(
            side + "_ear",
            CubeListBuilder.create().mirror(sign < 0)
                .texOffs(20, 10).addBox(-1.0F, -1.6F, -1.0F, 2.0F, 2.0F, 2.0F)
                .texOffs(20, 10).addBox(0.4F * sign - 0.5F, -2.6F, -0.5F, 1.0F, 1.0F, 1.0F)
                .texOffs(1, 11).addBox(-0.5F, -1.4F, -1.2F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(sign * 1.7F, -1.8F, -1.7F, -0.05F, 0.0F, sign * 0.21F)
        );
        head.addOrReplaceChild(
            side + "_eye",
            CubeListBuilder.create()
                .texOffs(25, 6).addBox(-1.0F, -0.5F, -0.5F, 2.0F, 1.0F, 1.0F)
                .texOffs(11, 0).addBox(-0.5F, -0.5F, -0.62F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(sign * 1.36F, -0.23F, -3.75F, 0.0F, 0.0F, -sign * 0.1F)
        );
        head.addOrReplaceChild(
            side + "_ruff",
            CubeListBuilder.create()
                .texOffs(24, 8).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                .texOffs(24, 8).addBox(-0.5F, 1.0F, -0.5F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(sign * 2.25F, 0.9F, -2.4F, 0.08F, 0.0F, -sign * 0.39F)
        );
        body.addOrReplaceChild(
            side + "_front_leg",
            CubeListBuilder.create().texOffs(40, 2).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 8.0F, 2.0F)
                .texOffs(40, 10).addBox(-1.0F, 7.0F, -2.0F, 2.0F, 1.0F, 1.0F),
            PartPose.offset(sign * 1.3F, -1.0F, -4.3F)
        );
        body.addOrReplaceChild(
            side + "_hind_leg",
            CubeListBuilder.create().texOffs(8, 13).addBox(-1.0F, 0.0F, -0.87F, 2.0F, 6.0F, 2.0F)
                .texOffs(23, 9).addBox(-1.5F, -2.5F, -2.0F, 3.0F, 4.0F, 3.0F)
                .texOffs(40, 10).addBox(-1.0F, 5.0F, -1.87F, 2.0F, 1.0F, 1.0F),
            PartPose.offset(sign * 1.6F, 1.0F, 4.6F)
        );
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float air = state.air;
        final float stalk = state.stalk * (1.0F - air);
        final float tick = state.ageInTicks;
        final float pace = state.walkAnimationPos * 0.67F;
        final float speed = Math.min(state.walkAnimationSpeed, 1.0F);
        final float stride = speed * (1.0F - air) * (0.67F - 0.17F * stalk);
        final float step = Mth.cos(pace) * stride;
        final float rearStep = Mth.cos(pace - 0.46F) * stride;
        final float twitch = Math.max(0.0F, Mth.sin(tick * 0.087F) - 0.82F);
        leftEar.zRot += twitch * 1.25F + 0.22F * stalk;
        rightEar.zRot -= Math.max(0.0F, Mth.sin(tick * 0.087F - 0.4F) - 0.82F) + 0.22F * stalk;
        body.y += 1.4F * stalk - Math.abs(step) * 0.22F;
        head.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD, -1.12F, 1.12F);
        head.xRot += Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.6F, 0.55F);
        head.zRot += 0.05F * Mth.sin(tick * 0.1F) * (1.0F - speed);
        head.y += 0.76F * stalk + 0.11F * Mth.sin(tick * 0.15F);
        charm.zRot += 0.19F * Mth.sin(pace) * speed;
        charm.xRot += 0.3F * air;

        leftFrontLeg.y -= 1.4F * stalk;
        rightFrontLeg.y -= 1.4F * stalk;
        leftHindLeg.y -= 1.4F * stalk;
        rightHindLeg.y -= 1.4F * stalk;
        leftFrontLeg.xRot = step - 1.1F * air;
        rightFrontLeg.xRot = -step - 1.02F * air;
        leftHindLeg.xRot = -rearStep + 0.75F * air;
        rightHindLeg.xRot = rearStep + 0.82F * air;

        final float extend = Math.max(air, Math.max(stalk, 0.75F * speed));
        tail.xRot -= 0.8F * extend;
        plume.xRot -= 0.35F * extend;
        tip.xRot -= 0.52F * extend;
        tail.yRot += 0.22F * Mth.sin(tick * 0.105F) - 0.56F * extend;
        plume.zRot += 0.27F * Mth.sin(tick * 0.105F - 0.72F) + 0.62F * extend;
        tip.zRot += 0.36F * Mth.sin(tick * 0.105F - 1.44F) + 0.44F * extend;
    }

    public static void extractRenderState(final ArcaneMob entity, final State state, final float partialTicks) {
        state.stalking = entity.isAggressive() || entity.getTarget() != null;
        state.isCrouching = state.stalking;
        state.isSprinting = entity.isSprinting();
        state.airborne = PoseBlend.airborne(entity);
        state.air = POUNCE.sample(entity, partialTicks, state.airborne);
        state.stalk = STALK.sample(entity, partialTicks, state.stalking);
    }

    public static final class State extends FelineRenderState {
        public boolean stalking;
        public boolean airborne;
        public float air;
        public float stalk;
    }
}
