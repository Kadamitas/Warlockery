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

public final class DreamrootModel extends EntityModel<DreamrootModel.State>
    implements ArmedModel<DreamrootModel.State> {
    public static final int TEXTURE_WIDTH = 384;
    public static final int TEXTURE_HEIGHT = 128;

    private static final int BARK = 0, ROOT = 64, SAPWOOD = 128;
    private static final int LEAF = 192, HUSK = 256, VEIN = 320;
    private static final int BUD = 128, PETAL = 192, PINK = 256, POLLEN = 320;

    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart crown;
    private final ModelPart[] petals = new ModelPart[8];
    private final ModelPart rightHindLeg;
    private final ModelPart rightTasselDistal;
    private final ModelPart leftHindLeg;
    private final ModelPart leftTasselDistal;
    private final ModelPart rightArm;
    private final ModelPart rightOuterTassel;
    private final ModelPart leftArm;
    private final ModelPart leftOuterTassel;

    public DreamrootModel(final ModelPart root) {
        super(root);
        body = root.getChild("body");
        head = body.getChild("head");
        crown = head.getChild("crown");
        for (int i = 0; i < petals.length; ++i) {
            petals[i] = crown.getChild("petal_" + i);
        }
        rightHindLeg = root.getChild("right_hind_leg");
        rightTasselDistal = rightHindLeg.getChild("right_tassel_distal");
        leftHindLeg = root.getChild("left_hind_leg");
        leftTasselDistal = leftHindLeg.getChild("left_tassel_distal");
        rightArm = body.getChild("right_arm");
        rightOuterTassel = rightArm.getChild("right_outer_tassel");
        leftArm = body.getChild("left_arm");
        leftOuterTassel = leftArm.getChild("left_outer_tassel");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition body = root.addOrReplaceChild(
            "body",
            CubeListBuilder.create()
                .texOffs(BARK, 0).addBox(-2.5F, -9.0F, -2.5F, 5.0F, 10.0F, 5.0F)
                .texOffs(BARK, 0).addBox(-3.5F, -4.5F, -3.0F, 7.0F, 6.0F, 6.0F)
                .texOffs(ROOT, 0).addBox(-2.0F, 1.0F, -2.0F, 4.0F, 4.0F, 4.0F),
            PartPose.offset(0.0F, 15.0F, 0.0F)
        );
        final PartDefinition head = body.addOrReplaceChild(
            "head",
            CubeListBuilder.create()
                .texOffs(SAPWOOD, 0).addBox(-3.0F, -4.0F, -3.0F, 6.0F, 6.0F, 6.0F)
                .texOffs(ROOT, 0).addBox(-2.5F, -3.0F, -3.5F, 5.0F, 3.0F, 1.0F)
                .texOffs(ROOT, 0).addBox(-1.5F, 0.0F, -3.4F, 3.0F, 1.0F, 1.0F),
            PartPose.offset(0.0F, -8.5F, -0.75F)
        );
        final PartDefinition bloom = head.addOrReplaceChild(
            "crown",
            CubeListBuilder.create()
                .texOffs(HUSK, 0).addBox(-2.0F, -3.0F, -2.0F, 4.0F, 4.0F, 4.0F)
                .texOffs(BUD, 64).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                .texOffs(POLLEN, 64).addBox(-0.5F, -5.0F, -0.5F, 1.0F, 1.0F, 1.0F),
            PartPose.offset(0.0F, -4.0F, 0.0F)
        );
        // Alternate upright buds and open petals around the same central bulb.
        for (int i = 0; i < 8; ++i) {
            final float yaw = i * Mth.PI / 4.0F;
            final boolean bud = i % 2 == 1;
            bloom.addOrReplaceChild(
                "petal_" + i,
                CubeListBuilder.create()
                    .texOffs(BUD, 64).addBox(-1.5F, -2.0F, -0.75F, 3.0F, 3.0F, 1.5F)
                    .texOffs(PETAL, 64).addBox(-2.0F, -5.0F, -0.75F, 4.0F, 3.0F, 1.5F)
                    .texOffs(PETAL, 64).addBox(-1.5F, -6.0F, -0.75F, 3.0F, 1.0F, 1.5F)
                    .texOffs(bud ? PETAL : PINK, 64).addBox(-1.0F, -6.65F, -0.75F, 2.0F, 0.65F, 1.5F),
                PartPose.offsetAndRotation(-1.5F * Mth.sin(yaw), 0.0F, -1.5F * Mth.cos(yaw),
                    bud ? 0.46F : 1.22F, yaw, 0.0F)
            );
        }
        addSide(root, body, head, "right", -1);
        addSide(root, body, head, "left", 1);
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void addSide(
        final PartDefinition root, final PartDefinition body, final PartDefinition head, final String side, final int sign
    ) {
        final boolean mirror = sign < 0;
        head.addOrReplaceChild(
            side + "_eye",
            CubeListBuilder.create().texOffs(POLLEN, 64).addBox(-0.6F, -0.9F, -0.5F, 1.2F, 1.8F, 1.0F),
            PartPose.offsetAndRotation(sign * 1.35F, -1.4F, -3.25F, 0.0F, 0.0F, sign * 0.05F)
        );
        head.addOrReplaceChild(
            side + "_husk",
            CubeListBuilder.create()
                .texOffs(LEAF, 0).mirror(mirror).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 6.0F, 2.0F)
                .texOffs(HUSK, 0).addBox(-0.5F, 5.0F, -0.5F, 1.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(sign * 3.2F, -3.2F, -1.8F, 0.16F, 0.0F, sign * -0.18F)
        );
        body.addOrReplaceChild(
            side + "_leaf",
            CubeListBuilder.create()
                .texOffs(LEAF, 0).addBox(-1.5F, 0.0F, -0.5F, 3.0F, 4.0F, 1.0F)
                .texOffs(LEAF, 0).addBox(-1.0F, 4.0F, -0.5F, 2.0F, 1.0F, 1.0F)
                .texOffs(VEIN, 0).addBox(-0.5F, 0.0F, -0.61F, 1.0F, 3.0F, 1.0F),
            PartPose.offsetAndRotation(sign * 2.8F, -6.45F, -2.65F, -0.12F, -sign * 0.2F, sign * 0.32F)
        );
        final PartDefinition arm = body.addOrReplaceChild(
            side + "_arm",
            CubeListBuilder.create()
                .texOffs(BARK, 0).mirror(mirror).addBox(-1.0F, -0.5F, -1.0F, 2.0F, 7.0F, 2.0F)
                .texOffs(HUSK, 0).addBox(-2.0F, -1.5F, -2.0F, 4.0F, 4.0F, 4.0F),
            PartPose.offsetAndRotation(sign * 3.0F, -5.0F, 0.0F, 0.08F, 0.0F, sign * -0.54F)
        );
        arm.addOrReplaceChild(
            side + "_outer_tassel",
            CubeListBuilder.create()
                .texOffs(BARK, 0).mirror(mirror).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                .texOffs(ROOT, 0).addBox(-1.0F, 5.0F, -1.0F, 1.0F, 1.0F, 1.0F)
                .texOffs(ROOT, 0).addBox(0.0F, 5.0F, 0.0F, 1.0F, 3.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 5.8F, 0.0F, -0.55F, 0.0F, sign * 0.67F)
        );
        final PartDefinition leg = root.addOrReplaceChild(
            side + "_hind_leg",
            CubeListBuilder.create()
                .texOffs(BARK, 0).mirror(mirror).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 7.0F, 2.0F),
            PartPose.offsetAndRotation(sign * 2.4F, 15.0F, 0.0F, 0.17F, 0.0F, sign * -0.21F)
        );
        leg.addOrReplaceChild(
            side + "_tassel_distal",
            CubeListBuilder.create()
                .texOffs(ROOT, 0).mirror(mirror).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                .texOffs(ROOT, 0).addBox(-1.0F, 3.0F, -3.0F, 1.0F, 1.0F, 2.0F)
                .texOffs(ROOT, 0).addBox(0.0F, 3.0F, -2.6F, 1.0F, 1.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, 5.2F, 0.0F, -0.17F, sign * -0.18F, sign * 0.21F)
        );
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float phase = state.walkAnimationPos * 0.63F;
        final float stride = Math.min(state.walkAnimationSpeed, 1.0F);
        final float sway = Mth.sin(state.ageInTicks * 0.085F);
        final float step = Mth.cos(phase) * stride;
        body.zRot += 0.045F * sway + 0.08F * step;
        body.y += 0.22F * step * step;
        head.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD, -1.0F, 1.0F);
        head.xRot += Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.52F, 0.56F);
        crown.zRot -= body.zRot * 0.65F;
        for (int i = 0; i < petals.length; ++i) {
            petals[i].xRot += 0.09F * Mth.sin(state.ageInTicks * 0.11F - i * 0.78F) + 0.12F * step;
        }
        rightArm.xRot -= 0.58F * step;
        leftArm.xRot += 0.58F * step;
        final float trail = 0.18F * sway + Mth.cos(phase - 0.8F) * stride * 0.37F;
        rightOuterTassel.xRot -= trail;
        leftOuterTassel.xRot += trail;
        rightHindLeg.xRot += 0.56F * step;
        leftHindLeg.xRot -= 0.56F * step;
        rightTasselDistal.xRot += 0.20F * Math.max(0.0F, Mth.sin(phase)) * stride - 0.56F * step;
        leftTasselDistal.xRot += 0.20F * Math.max(0.0F, -Mth.sin(phase)) * stride + 0.56F * step;
        final float lift = Mth.sin(phase) * stride;
        final float rest = Mth.cos(0.17F);
        rightHindLeg.y += 5.2F * (rest - Mth.cos(rightHindLeg.xRot)) - Math.max(0.0F, lift) * 1.4F;
        leftHindLeg.y += 5.2F * (rest - Mth.cos(leftHindLeg.xRot)) + Math.min(0.0F, lift) * 1.4F;
    }

    @Override
    public void translateToHand(final State state, final HumanoidArm arm, final PoseStack poseStack) {
        body.translateAndRotate(poseStack);
        (arm == HumanoidArm.LEFT ? leftArm : rightArm).translateAndRotate(poseStack);
        (arm == HumanoidArm.LEFT ? leftOuterTassel : rightOuterTassel).translateAndRotate(poseStack);
        poseStack.translate(0.0F, 0.3125F, 0.0F);
    }

    public static final class State extends ArmedEntityRenderState {
    }
}
