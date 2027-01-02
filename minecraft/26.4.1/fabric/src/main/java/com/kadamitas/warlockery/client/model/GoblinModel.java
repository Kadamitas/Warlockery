package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.goblin.GoblinEnclaveRules.Intent;
import com.kadamitas.warlockery.entity.goblin.GoblinEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

/** A quick, rockhopper-shaped enclave miner with its tools carried against an avian body. */
public final class GoblinModel extends EntityModel<GoblinModel.State>
    implements ArmedModel<GoblinModel.State> {
    public static final int TEXTURE_WIDTH = 128;
    public static final int TEXTURE_HEIGHT = 256;

    private static final PoseBlend ASSAULT = new PoseBlend(5.0F);
    private static final PoseBlend LEAD = new PoseBlend(5.0F);

    private final ModelPart body;
    private final ModelPart head;
    private final GoblinWorkwear clothes;
    private final ModelPart rightCrest;
    private final ModelPart leftCrest;
    private final ModelPart lampCap;
    private final ModelPart tailWedge;
    private final ModelPart satchel;
    private final ModelPart pickHarness;
    private final ModelPart rightFlipper;
    private final ModelPart rightFlipperTip;
    private final ModelPart leftFlipper;
    private final ModelPart leftFlipperTip;
    private final ModelPart rightLeg;
    private final ModelPart rightFoot;
    private final ModelPart leftLeg;
    private final ModelPart leftFoot;

    public GoblinModel(final ModelPart root) {
        super(root);
        body = root.getChild("body");
        head = body.getChild("head");
        clothes = new GoblinWorkwear(root, body);
        rightCrest = head.getChild("right_crest");
        leftCrest = head.getChild("left_crest");
        lampCap = head.getChild("lamp_cap");
        tailWedge = body.getChild("tail_wedge");
        satchel = body.getChild("satchel");
        pickHarness = body.getChild("pick_harness");
        rightFlipper = root.getChild("right_flipper");
        rightFlipperTip = rightFlipper.getChild("right_flipper_tip");
        leftFlipper = root.getChild("left_flipper");
        leftFlipperTip = leftFlipper.getChild("left_flipper_tip");
        rightLeg = root.getChild("right_leg");
        rightFoot = rightLeg.getChild("right_webbed_foot");
        leftLeg = root.getChild("left_leg");
        leftFoot = leftLeg.getChild("left_webbed_foot");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition body = root.addOrReplaceChild(
            "body",
            CubeListBuilder.create().texOffs(0, 0)
                .addBox(-3.5F, -3.5F, -3.0F, 7.0F, 10.0F, 7.0F)
                .texOffs(0, 7).addBox(-3.54F, 5.8F, -2.65F, 7.0F, 3.0F, 6.0F)
                .texOffs(34, 21).addBox(-1.5F, 5.0F, -3.82F, 3.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 11.9F, 0.0F, 0.035F, 0.0F, 0.0F)
        );
        final PartDefinition head = body.addOrReplaceChild(
            "head",
            CubeListBuilder.create().texOffs(32, 0)
                .addBox(-4.0F, -4.0F, -3.3F, 8.0F, 6.0F, 7.0F)
                .texOffs(35, 21).addBox(-3.95F, -2.7F, -3.5F, 2.0F, 3.0F, 1.0F)
                .texOffs(35, 21).addBox(1.95F, -2.7F, -3.5F, 2.0F, 3.0F, 1.0F)
                .texOffs(49, 0).addBox(-3.35F, -1.96F, -3.76F, 1.0F, 1.0F, 1.0F)
                .texOffs(49, 0).addBox(2.35F, -1.96F, -3.76F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, -3.1F, -1.05F, -0.08F, 0.0F, 0.0F)
        );
        head.addOrReplaceChild(
            "beak",
            CubeListBuilder.create().texOffs(65, 1)
                .addBox(-2.0F, -1.0F, -3.0F, 4.0F, 2.0F, 3.0F)
                .texOffs(67, 3).addBox(-1.0F, -0.96F, -3.9F, 2.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 0.58F, -3.22F, 0.06F, 0.0F, 0.0F)
        );
        head.addOrReplaceChild(
            "right_crest",
            CubeListBuilder.create().texOffs(88, 0)
                .addBox(-4.0F, -1.5F, -1.0F, 4.0F, 3.0F, 2.0F)
                .texOffs(68, 1).addBox(-4.5F, -0.74F, -0.72F, 2.0F, 1.0F, 2.0F),
            PartPose.offsetAndRotation(-2.0F, -3.15F, -0.45F, -0.08F, 0.41F, 0.57F)
        );
        head.addOrReplaceChild(
            "left_crest",
            CubeListBuilder.create().texOffs(100, 0)
                .addBox(0.0F, -1.5F, -1.0F, 4.0F, 3.0F, 2.0F)
                .texOffs(68, 1).addBox(2.5F, -0.74F, -0.72F, 2.0F, 1.0F, 2.0F),
            PartPose.offsetAndRotation(2.0F, -3.15F, -0.45F, -0.08F, -0.41F, -0.57F)
        );
        final PartDefinition lampCap = head.addOrReplaceChild(
            "lamp_cap",
            CubeListBuilder.create().texOffs(0, 20)
                .addBox(-3.0F, -1.0F, -2.5F, 6.0F, 2.0F, 5.0F)
                .texOffs(42, 82).addBox(-3.5F, 0.48F, -3.63F, 7.0F, 1.0F, 1.0F)
                .texOffs(2, 82).addBox(-1.5F, -1.33F, -3.75F, 3.0F, 3.0F, 2.0F)
                .texOffs(82, 82).addBox(-1.0F, -1.57F, -3.8F, 2.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, -4.5F, -0.45F, -0.045F, 0.0F, 0.0F)
        );
        lampCap.addOrReplaceChild(
            "lamp",
            CubeListBuilder.create().texOffs(24, 20)
                .addBox(-1.0F, -1.0F, -2.0F, 2.0F, 2.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, 0.0F, -2.43F, -0.04F, 0.0F, 0.0F)
        );
        body.addOrReplaceChild(
            "belly_keel",
            CubeListBuilder.create().texOffs(34, 20)
                .addBox(-2.5F, -4.0F, -1.0F, 5.0F, 8.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 1.1F, -3.1F, -0.045F, 0.0F, 0.0F)
        );
        body.addOrReplaceChild(
            "neck_band",
            CubeListBuilder.create().texOffs(50, 20)
                .addBox(-3.5F, -1.0F, -3.5F, 7.0F, 2.0F, 7.0F),
            PartPose.offsetAndRotation(0.0F, -2.4F, 0.0F, 0.03F, 0.0F, 0.0F)
        );
        body.addOrReplaceChild(
            "tail_wedge",
            CubeListBuilder.create().texOffs(0, 34)
                .addBox(-2.5F, 0.0F, -0.5F, 5.0F, 3.0F, 4.0F),
            PartPose.offsetAndRotation(0.0F, 4.1F, 3.2F, 0.58F, 0.0F, 0.0F)
        );
        body.addOrReplaceChild(
            "satchel_strap",
            CubeListBuilder.create()
                .texOffs(24, 36).addBox(-0.5F, -5.0F, -0.5F, 1.0F, 5.0F, 1.0F)
                .texOffs(24, 36).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 5.0F, 1.0F)
                .texOffs(2, 82).addBox(-1.5F, -1.1F, -0.85F, 3.0F, 3.0F, 1.0F)
                .texOffs(42, 82).addBox(-1.25F, -0.85F, -1.08F, 2.5F, 2.5F, 1.0F)
                .texOffs(82, 82).addBox(-0.5F, -0.1F, -1.26F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(-0.11F, 1.38F, -3.96F, -0.04F, 0.0F, 0.86F)
        );
        final PartDefinition satchel = body.addOrReplaceChild(
            "satchel",
            CubeListBuilder.create().texOffs(22, 34)
                .addBox(-4.0F, -2.5F, -1.5F, 4.0F, 5.0F, 3.0F),
            PartPose.offsetAndRotation(-3.15F, 3.0F, -1.7F, 0.0F, 0.12F, 0.12F)
        );
        satchel.addOrReplaceChild(
            "ore_cluster",
            CubeListBuilder.create().texOffs(42, 82)
                .addBox(-2.5F, -1.85F, -1.5F, 3.0F, 3.0F, 3.0F)
                .texOffs(82, 82).addBox(-2.15F, -2.65F, -1.2F, 2.0F, 1.0F, 2.0F),
            PartPose.offsetAndRotation(-0.22F, -2.0F, -0.3F, 0.2F, 0.13F, -0.2F)
        );
        final PartDefinition harness = body.addOrReplaceChild(
            "pick_harness",
            CubeListBuilder.create().texOffs(54, 34)
                .addBox(-1.0F, -3.5F, -1.0F, 2.0F, 7.0F, 2.0F),
            PartPose.offsetAndRotation(2.15F, 1.0F, 4.0F, 0.01F, 0.0F, 0.53F)
        );
        harness.addOrReplaceChild(
            "pick_head",
            CubeListBuilder.create().texOffs(42, 82)
                .addBox(-3.5F, -1.0F, -1.1F, 7.0F, 2.0F, 2.0F, new CubeDeformation(0.0F, 0.0F, 0.2F))
                .texOffs(82, 82).addBox(-3.38F, 0.7F, -0.87F, 1.0F, 1.0F, 2.0F)
                .texOffs(82, 82).addBox(2.38F, 0.7F, -0.87F, 1.0F, 1.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, -3.0F, 0.0F, 0.0F, 0.0F, 0.12F)
        );

        final PartDefinition rightFlipper = root.addOrReplaceChild(
            "right_flipper",
            CubeListBuilder.create().texOffs(82, 34)
                .addBox(-2.0F, -1.0F, -1.5F, 2.0F, 7.0F, 4.0F),
            PartPose.offsetAndRotation(-3.05F, 10.3F, 0.28F, -0.07F, 0.09F, 0.36F)
        );
        final PartDefinition rightTip = rightFlipper.addOrReplaceChild(
            "right_flipper_tip",
            CubeListBuilder.create().texOffs(96, 34)
                .addBox(-1.5F, 0.0F, -1.2F, 2.0F, 5.0F, 3.0F)
                .texOffs(10, 6).addBox(-1.0F, 4.95F, -0.72F, 1.0F, 1.0F, 2.0F),
            PartPose.offsetAndRotation(-0.7F, 5.0F, 0.2F, 0.08F, 0.0F, 0.28F)
        );
        final PartDefinition leftFlipper = root.addOrReplaceChild(
            "left_flipper",
            CubeListBuilder.create().texOffs(0, 50)
                .addBox(0.0F, -1.0F, -1.5F, 2.0F, 7.0F, 4.0F),
            PartPose.offsetAndRotation(3.05F, 10.3F, 0.28F, -0.07F, -0.09F, -0.36F)
        );
        final PartDefinition leftTip = leftFlipper.addOrReplaceChild(
            "left_flipper_tip",
            CubeListBuilder.create().texOffs(14, 50)
                .addBox(-0.5F, 0.0F, -1.2F, 2.0F, 5.0F, 3.0F)
                .texOffs(10, 6).addBox(0.0F, 4.95F, -0.72F, 1.0F, 1.0F, 2.0F),
            PartPose.offsetAndRotation(0.7F, 5.0F, 0.2F, 0.08F, 0.0F, -0.28F)
        );
        leftFlipper.addOrReplaceChild(
            "goblinite_cuff",
            CubeListBuilder.create().texOffs(2, 82).addBox(-1.3F, -1.0F, -2.25F, 2.6F, 2.0F, 4.5F)
                .texOffs(42, 82).addBox(-1.45F, -0.67F, -2.39F, 2.9F, 1.3F, 4.78F)
                .texOffs(82, 82).addBox(-0.51F, -0.5F, -2.73F, 1.0F, 1.0F, 1.0F),
            PartPose.offset(1.0F, 4.6F, 0.5F)
        );
        final PartDefinition rightLeg = root.addOrReplaceChild(
            "right_leg",
            CubeListBuilder.create().texOffs(28, 50)
                .addBox(-1.5F, 0.0F, -1.5F, 3.0F, 4.0F, 3.0F),
            PartPose.offsetAndRotation(-2.45F, 18.45F, 0.5F, -0.05F, 0.0F, 0.04F)
        );
        rightLeg.addOrReplaceChild(
            "right_webbed_foot",
            CubeListBuilder.create().texOffs(42, 50)
                .addBox(-2.0F, 0.0F, -4.0F, 4.0F, 2.0F, 5.0F)
                .texOffs(45, 53).addBox(-1.5F, 0.92F, -4.85F, 3.0F, 1.0F, 2.0F)
                .texOffs(47, 53).addBox(-0.5F, 0.85F, -5.7F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 3.55F, -0.2F, 0.05F, 0.14F, -0.04F)
        );
        final PartDefinition leftLeg = root.addOrReplaceChild(
            "left_leg",
            CubeListBuilder.create().texOffs(62, 50)
                .addBox(-1.5F, 0.0F, -1.5F, 3.0F, 4.0F, 3.0F),
            PartPose.offsetAndRotation(2.45F, 18.45F, 0.5F, -0.05F, 0.0F, -0.04F)
        );
        leftLeg.addOrReplaceChild(
            "left_webbed_foot",
            CubeListBuilder.create().texOffs(76, 50)
                .addBox(-2.0F, 0.0F, -4.0F, 4.0F, 2.0F, 5.0F)
                .texOffs(45, 53).addBox(-1.5F, 0.92F, -4.85F, 3.0F, 1.0F, 2.0F)
                .texOffs(47, 53).addBox(-0.5F, 0.85F, -5.7F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 3.55F, -0.2F, 0.05F, -0.14F, 0.04F)
        );
        GoblinWorkwear.add(body, head, rightTip, leftTip, false);
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        head.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD, -1.12F, 1.12F);
        head.xRot += Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.55F, 0.46F);
        final float pace = state.walkAnimationPos * 0.82F;
        final float stride = Math.min(state.walkAnimationSpeed, 1.0F);
        final float waddle = Mth.sin(pace) * stride;
        final float step = Mth.cos(pace) * stride;
        final float breath = Mth.sin(state.ageInTicks * 0.094F);
        final float bob = -0.31F * step * step - 0.08F * breath;
        body.y += bob;
        body.zRot += waddle * 0.13F;
        head.zRot -= waddle * 0.075F;
        head.xRot += 0.022F * breath;
        rightLeg.xRot += step * 0.74F;
        leftLeg.xRot -= step * 0.74F;
        // Lift the advancing foot and keep the supporting web flat.
        final float rightLift = Math.max(0.0F, waddle);
        final float leftLift = Math.max(0.0F, -waddle);
        rightLeg.y -= 0.85F * rightLift;
        leftLeg.y -= 0.85F * leftLift;
        rightFoot.xRot -= step * 0.67F + 0.14F * rightLift;
        leftFoot.xRot += step * 0.67F - 0.14F * leftLift;
        rightFlipper.y += bob;
        leftFlipper.y += bob;
        rightFlipper.xRot -= step * 0.38F;
        leftFlipper.xRot += step * 0.38F;
        rightFlipper.zRot += 0.026F * breath;
        leftFlipper.zRot -= 0.026F * breath;
        rightFlipperTip.zRot += 0.05F * breath + 0.06F * waddle;
        leftFlipperTip.zRot -= 0.05F * breath + 0.06F * waddle;
        tailWedge.yRot += Mth.sin(state.ageInTicks * 0.16F) * 0.12F;
        satchel.zRot -= waddle * 0.05F;
        pickHarness.zRot += waddle * 0.035F;
        final float rank = Math.clamp(state.assaultWave, 1, 5) * 0.025F;
        body.xRot += (0.22F + rank) * state.assault;
        head.xRot -= 0.18F * state.assault;
        rightFlipper.xRot = Mth.lerp(state.assault, rightFlipper.xRot, -1.05F);
        rightFlipper.zRot += 0.28F * state.assault;
        leftFlipper.xRot = Mth.lerp(state.assault, leftFlipper.xRot, 0.62F);
        leftFlipper.zRot -= 0.18F * state.assault;
        rightCrest.zRot += 0.22F * state.assault + 0.04F * breath;
        leftCrest.zRot -= 0.22F * state.assault + 0.04F * breath;
        lampCap.xRot -= 0.18F * state.lead;
        leftFlipper.xRot = Mth.lerp(state.lead, leftFlipper.xRot, -1.2F);
        leftFlipper.zRot -= 0.48F * state.lead;
        head.yRot += Mth.sin(state.ageInTicks * 0.22F) * 0.2F * state.lead;
        pickHarness.visible = state.miner() && state.emptyMain;
        satchel.visible = state.miner() || state.surveyor();
        satchel.getChild("ore_cluster").visible = state.miner();
        body.getChild("satchel_strap").visible = state.miner();
        state.mining.animate(body, head, rightFlipper, rightFlipperTip, leftFlipper, leftFlipperTip, 1 - state.assault);
        clothes.animate(state, 1 - state.assault);
    }

    @Override
    public void translateToHand(final State state, final HumanoidArm arm, final PoseStack poseStack) {
        final ModelPart flipper = arm == HumanoidArm.LEFT ? leftFlipper : rightFlipper;
        final ModelPart tip = arm == HumanoidArm.LEFT ? leftFlipperTip : rightFlipperTip;
        flipper.translateAndRotate(poseStack);
        tip.translateAndRotate(poseStack);
        state.mining.grip(poseStack, arm, state.isBaby);
    }

    public static void extractRenderState(
        final GoblinEntity entity,
        final State state,
        final float partialTicks
    ) {
        state.intent = entity.presentationIntent();
        state.extractWorkwear(entity, partialTicks);
        state.assaultMember = entity.presentationAssaultMember();
        state.assaultLeader = entity.presentationAssaultLeader();
        state.assaultWave = entity.presentationAssaultWave();
        state.assault = ASSAULT.sample(entity, partialTicks, state.intent == Intent.ASSAULT && state.assaultMember);
        state.lead = LEAD.sample(entity, partialTicks, state.assaultLeader && state.assaultMember && state.intent == Intent.ASSAULT);
    }

    public static final class State extends GoblinWorkwear.State {
        public Intent intent = Intent.IDLE;
        public boolean assaultMember;
        public boolean assaultLeader;
        public int assaultWave;
        public float assault;
        public float lead;
    }
}
