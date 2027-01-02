package com.kadamitas.warlockery.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

public final class MandrakeModel extends EntityModel<MandrakeModel.State>
    implements ArmedModel<MandrakeModel.State> {
    public static final int TEXTURE_WIDTH = 192;
    public static final int TEXTURE_HEIGHT = 64;

    // Horizontal offsets in the two material rows of the atlas.
    private static final int ROOT = 0, ROOT_SHADE = 32, BARK = 64;
    private static final int CHEEK = 96, NOSE = 128, SOCKET = 160;
    private static final int MOUTH = 0, EYE = 32, STEM = 64;
    private static final int LEAF = 96, VEIN = 128, TIP = 160;


    private final ModelPart head;
    private final ModelPart recessedMouth;
    private final ModelPart body;
    private final ModelPart crown;
    private final ModelPart leftLeaf;
    private final ModelPart rightLeaf;
    private final ModelPart rightArm;
    private final ModelPart rightArmDistal;
    private final ModelPart leftArm;
    private final ModelPart leftArmDistal;
    private final ModelPart rightHindLeg;
    private final ModelPart rightRootDistal;
    private final ModelPart leftHindLeg;
    private final ModelPart leftRootDistal;

    public MandrakeModel(final ModelPart root) {
        super(root);
        body = root.getChild("body");
        head = body.getChild("head");
        recessedMouth = head.getChild("recessed_mouth");
        crown = head.getChild("crown");
        leftLeaf = crown.getChild("left_leaf");
        rightLeaf = crown.getChild("right_leaf");
        rightArm = body.getChild("right_arm");
        rightArmDistal = rightArm.getChild("right_arm_distal");
        leftArm = body.getChild("left_arm");
        leftArmDistal = leftArm.getChild("left_arm_distal");
        rightHindLeg = root.getChild("right_hind_leg");
        rightRootDistal = rightHindLeg.getChild("right_root_distal");
        leftHindLeg = root.getChild("left_hind_leg");
        leftRootDistal = leftHindLeg.getChild("left_root_distal");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition body = root.addOrReplaceChild(
            "body",
            CubeListBuilder.create()
                .texOffs(ROOT, 0).addBox(-4.0F, -4.0F, -2.5F, 8.0F, 7.0F, 5.0F)
                .texOffs(ROOT_SHADE, 0).addBox(-2.0F, 2.5F, -2.0F, 4.0F, 2.0F, 4.0F),
            PartPose.offset(0.0F, 15.0F, 0.0F)
        );
        final PartDefinition head = body.addOrReplaceChild(
            "head",
            CubeListBuilder.create()
                .texOffs(BARK, 0).addBox(-3.0F, -4.0F, -3.0F, 6.0F, 4.0F, 6.0F)
                .texOffs(BARK, 0).addBox(-3.0F, -0.5F, -2.9F, 6.0F, 2.0F, 5.0F)
                .texOffs(NOSE, 0).addBox(-0.5F, -2.5F, -3.28F, 1.0F, 2.0F, 1.0F),
            PartPose.offset(0.0F, -3.5F, -0.75F)
        );
        head.addOrReplaceChild(
            "recessed_mouth",
            CubeListBuilder.create()
                .texOffs(MOUTH, 32).addBox(-1.5F, 0.0F, -0.5F, 3.0F, 2.0F, 1.0F)
                .texOffs(MOUTH, 32).addBox(-0.5F, 2.0F, -0.48F, 1.0F, 1.0F, 1.0F),
            PartPose.offset(0.0F, -1.1F, -3.0F)
        );
        final PartDefinition crown = head.addOrReplaceChild(
            "crown",
            CubeListBuilder.create().texOffs(STEM, 32).addBox(-2.0F, -1.0F, -2.0F, 4.0F, 2.0F, 4.0F),
            PartPose.offset(0.0F, -4.0F, 0.0F)
        );
        addLeaf(crown, "left_leaf", 1.0F, 0.0F, -0.16F, -0.24F, 0.78F);
        addLeaf(crown, "right_leaf", -1.0F, 0.0F, -0.08F, 0.18F, -0.93F);
        addLeaf(crown, "top_leaf", 0.0F, -0.3F, 0.22F, 0.3F, 0.14F);
        addLeaf(crown, "rear_leaf", 0.0F, 1.0F, -0.82F, 0.0F, -0.26F);
        addLeaf(crown, "front_leaf", 0.0F, -1.0F, 0.68F, -0.12F, -0.3F);
        addSide(root, body, head, "left", 1);
        addSide(root, body, head, "right", -1);
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void addLeaf(
        final PartDefinition crown, final String name, final float x, final float z,
        final float xRot, final float yRot, final float zRot
    ) {
        crown.addOrReplaceChild(
            name,
            CubeListBuilder.create()
                .texOffs(STEM, 32).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 3.0F, 1.0F)
                .texOffs(LEAF, 32).addBox(-1.5F, -6.0F, -0.5F, 3.0F, 4.0F, 1.0F)
                .texOffs(TIP, 32).addBox(-0.5F, -7.0F, -0.5F, 1.0F, 1.0F, 1.0F)
                .texOffs(VEIN, 32).addBox(-0.5F, -5.0F, -0.7F, 1.0F, 3.0F, 1.0F),
            PartPose.offsetAndRotation(x, 0.0F, z, xRot, yRot, zRot)
        );
    }

    private static void addSide(
        final PartDefinition root, final PartDefinition body, final PartDefinition head, final String side, final int sign
    ) {
        final boolean mirror = sign < 0;
        head.addOrReplaceChild(
            side + "_cheek",
            CubeListBuilder.create().texOffs(CHEEK, 0).mirror(mirror).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 4.0F, 2.0F),
            PartPose.offsetAndRotation(sign * 3.0F, -1.0F, -2.0F, -0.06F, 0.0F, sign * 0.16F)
        );
        head.addOrReplaceChild(
            side + "_eye",
            CubeListBuilder.create()
                .texOffs(SOCKET, 0).addBox(-1.5F, -1.0F, -0.5F, 3.0F, 2.0F, 1.0F)
                .texOffs(EYE, 32).addBox(-0.5F, -0.5F, -0.68F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(sign * 2.0F, -2.25F, -3.15F, 0.0F, 0.0F, -sign * 0.21F)
        );
        final PartDefinition arm = body.addOrReplaceChild(
            side + "_arm",
            CubeListBuilder.create().texOffs(ROOT, 0).mirror(mirror)
                .addBox(-1.0F, -0.5F, -1.0F, 2.0F, 5.0F, 2.0F),
            PartPose.offsetAndRotation(sign * 3.9F, -2.0F, 0.0F, -0.2F, 0.0F, sign * -0.73F)
        );
        arm.addOrReplaceChild(
            side + "_arm_distal",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(ROOT_SHADE, 0).addBox(-0.75F, 0.0F, -0.75F, 1.5F, 3.0F, 1.5F)
                .texOffs(ROOT_SHADE, 0).addBox(-0.5F, 3.0F, -0.6F, 1.0F, 1.0F, 1.0F)
                .texOffs(ROOT_SHADE, 0).addBox(-0.5F, 2.0F, -1.65F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 4.0F, 0.0F, -0.55F, 0.0F, sign * 0.44F)
        );
        final PartDefinition leg = root.addOrReplaceChild(
            side + "_hind_leg",
            CubeListBuilder.create().texOffs(ROOT, 0).mirror(mirror)
                .addBox(-1.5F, 0.0F, -1.5F, 3.0F, 3.0F, 3.0F),
            PartPose.offsetAndRotation(sign * 2.15F, 17.5F, 0.0F, -0.18F, 0.0F, sign * -0.22F)
        );
        leg.addOrReplaceChild(
            side + "_root_distal",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(ROOT_SHADE, 0).addBox(-1.0F, -0.25F, -1.0F, 2.0F, 4.0F, 2.0F)
                .texOffs(ROOT_SHADE, 0).addBox(-1.0F, 2.75F, -3.0F, 1.0F, 1.0F, 2.0F)
                .texOffs(ROOT_SHADE, 0).addBox(0.0F, 2.75F, -2.25F, 1.0F, 1.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, 2.85F, 0.0F, 0.18F, sign * -0.22F, sign * 0.22F)
        );
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float pace = state.walkAnimationPos * 0.85F;
        final float stride = Math.min(state.walkAnimationSpeed, 1.0F);
        final float swing = Mth.cos(pace) * stride;
        final float lift = Mth.sin(pace) * stride;
        final float rustle = Mth.sin(state.ageInTicks * 0.18F);
        head.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD, -1.1F, 1.1F);
        head.xRot += Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.55F, 0.5F) - 0.09F * stride;
        recessedMouth.yScale = 0.74F + rustle * 0.1F + 0.23F * stride;
        body.zRot += 0.04F * rustle + 0.09F * swing;
        body.y += 0.25F * swing * swing;
        crown.zRot -= body.zRot * 0.84F;
        leftLeaf.zRot += 0.15F * rustle + 0.19F * lift;
        rightLeaf.zRot -= 0.15F * rustle - 0.19F * lift;
        rightArm.xRot -= swing * 0.73F;
        leftArm.xRot += swing * 0.73F;
        rightArmDistal.zRot -= 0.19F * rustle + 0.25F * lift;
        leftArmDistal.zRot += 0.19F * rustle - 0.25F * lift;
        rightHindLeg.xRot += swing * 0.87F;
        leftHindLeg.xRot -= swing * 0.87F;
        rightRootDistal.xRot += 0.18F * Math.max(0.0F, lift) - 0.79F * swing;
        leftRootDistal.xRot += 0.18F * Math.max(0.0F, -lift) + 0.79F * swing;
        // Pull the arms in on the breath, then throw the crown back on the cry.
        final float breath = state.windup;
        final float cry = state.wail;
        final float tremor = cry * Mth.sin(state.ageInTicks * 1.65F);
        final float spread = 1.03F * cry - 0.56F * breath;
        body.y += 0.98F * breath - 0.48F * cry;
        head.xRot += 0.24F * breath - 0.42F * cry;
        recessedMouth.yScale += 0.62F * cry - 0.32F * breath + 0.06F * tremor;
        recessedMouth.xScale += 0.31F * cry - 0.22F * breath;
        leftArm.zRot -= spread;
        rightArm.zRot += spread;
        leftArm.xRot -= 0.88F * breath;
        rightArm.xRot -= 0.88F * breath;
        leftArmDistal.zRot -= 0.38F * cry;
        rightArmDistal.zRot += 0.38F * cry;
        leftLeaf.zRot += 0.26F * cry - 0.22F * breath + 0.12F * tremor;
        rightLeaf.zRot -= 0.26F * cry - 0.22F * breath + 0.12F * tremor;
        final float rest = Mth.cos(0.18F);
        rightHindLeg.y += 2.85F * (rest - Mth.cos(rightHindLeg.xRot)) - Math.max(0.0F, lift) * 1.25F;
        leftHindLeg.y += 2.85F * (rest - Mth.cos(leftHindLeg.xRot)) + Math.min(0.0F, lift) * 1.25F;
    }

    @Override
    public void translateToHand(final State state, final HumanoidArm arm, final PoseStack poseStack) {
        body.translateAndRotate(poseStack);
        (arm == HumanoidArm.LEFT ? leftArm : rightArm).translateAndRotate(poseStack);
        (arm == HumanoidArm.LEFT ? leftArmDistal : rightArmDistal).translateAndRotate(poseStack);
        poseStack.translate(0.0F, 0.1875F, 0.0F);
    }

    public static final class State extends ArmedEntityRenderState {
        public float windup;
        public float wail;
    }
}
