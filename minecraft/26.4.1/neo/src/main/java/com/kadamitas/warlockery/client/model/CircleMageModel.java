package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.coven.CircleMageEntity;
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
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

/**
 * A player-proportioned robed scholar. The left 64x64 of the atlas is the standard player skin
 * layout (head, hat overlay, body, arms, legs and all their outer layers); the right half holds the
 * islands of the modeled wide-brim wizard hat. The Circle Magic book is rendered in the left hand
 * by the renderer's item layer.
 */
public final class CircleMageModel extends EntityModel<CircleMageModel.State>
    implements ArmedModel<CircleMageModel.State> {
    public static final int TEXTURE_WIDTH = 128;
    public static final int TEXTURE_HEIGHT = 64;

    private static final PoseBlend BOOK_LIFT = new PoseBlend(5.0F);
    private static final PoseBlend STUDY = new PoseBlend(6.0F);
    private static final PoseBlend DEFEND = new PoseBlend(4.0F);
    private static final PoseBlend WITHDRAW = new PoseBlend(5.0F);

    private final ModelPart head;
    private final ModelPart hatBrim;
    private final ModelPart hatCone1;
    private final ModelPart hatCone2;
    private final ModelPart hatCone3;
    private final ModelPart hatTip;
    private final ModelPart body;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private final ModelPart rightCoattail;
    private final ModelPart leftCoattail;

    public CircleMageModel(final ModelPart root) {
        super(root);
        head = root.getChild("head");
        hatBrim = head.getChild("hat_brim");
        hatCone1 = hatBrim.getChild("hat_cone_1");
        hatCone2 = hatCone1.getChild("hat_cone_2");
        hatCone3 = hatCone2.getChild("hat_cone_3");
        hatTip = hatCone3.getChild("hat_tip");
        body = root.getChild("body");
        rightArm = root.getChild("right_arm");
        leftArm = root.getChild("left_arm");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
        rightCoattail = body.getChild("right_coattail");
        leftCoattail = body.getChild("left_coattail");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();

        // Vanilla player-skin islands so the atlas can be authored like a 64x64 skin.
        final PartDefinition head = root.addOrReplaceChild(
            "head",
            CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F),
            PartPose.ZERO
        );
        head.addOrReplaceChild(
            "hood",
            CubeListBuilder.create().texOffs(32, 0)
                .addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(0.5F)),
            PartPose.ZERO
        );

        // Modeled wizard hat: a wide brim and a tapered cone of shrinking boxes. Its islands sit in
        // the right half of the atlas (x >= 64), outside the standard skin layout.
        final PartDefinition hatBrim = head.addOrReplaceChild(
            "hat_brim",
            CubeListBuilder.create().texOffs(64, 0).addBox(-5.5F, -1.0F, -5.5F, 11.0F, 1.0F, 11.0F, new CubeDeformation(1.45F, 0.0F, 1.45F)),
            PartPose.offsetAndRotation(0.0F, -8.1F, 0.0F, -0.045F, 0.0F, 0.065F)
        );
        final PartDefinition hatCone1 = hatBrim.addOrReplaceChild(
            "hat_cone_1",
            CubeListBuilder.create().texOffs(108, 0).addBox(-2.5F, -4.0F, -2.5F, 5.0F, 4.0F, 5.0F, new CubeDeformation(1.2F, 0.0F, 1.2F))
                .texOffs(113, 6).addBox(-1.0F, -2.0F, -4.2F, 2.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, -0.92F, 0.0F, 0.06F, 0.0F, -0.04F)
        );
        final PartDefinition hatCone2 = hatCone1.addOrReplaceChild(
            "hat_cone_2",
            CubeListBuilder.create().texOffs(64, 16).addBox(-1.5F, -4.0F, -1.5F, 3.0F, 4.0F, 3.0F, new CubeDeformation(0.85F, 0.0F, 0.85F)),
            PartPose.offsetAndRotation(0.0F, -3.5F, 0.0F, -0.14F, 0.0F, 0.22F)
        );
        final PartDefinition hatCone3 = hatCone2.addOrReplaceChild(
            "hat_cone_3",
            CubeListBuilder.create().texOffs(76, 16).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F, new CubeDeformation(0.35F, 0.0F, 0.35F)),
            PartPose.offsetAndRotation(0.0F, -3.32F, 0.0F, -0.22F, 0.0F, 0.49F)
        );
        hatCone3.addOrReplaceChild(
            "hat_tip",
            CubeListBuilder.create().texOffs(84, 16).addBox(-0.5F, -3.0F, -0.5F, 1.0F, 3.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, -3.5F, 0.0F, -0.18F, 0.0F, 0.87F)
        );

        // Base limbs plus the skin's outer layers, so the atlas renders as a skin editor shows it.
        final CubeDeformation outer = new CubeDeformation(0.25F);
        final PartDefinition body = root.addOrReplaceChild(
            "body",
            CubeListBuilder.create().texOffs(16, 16).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F),
            PartPose.ZERO
        );
        body.addOrReplaceChild(
            "jacket",
            CubeListBuilder.create().texOffs(16, 32).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, outer),
            PartPose.ZERO
        );
        for (int side = -1; side <= 1; side += 2) {
            body.addOrReplaceChild(
                side < 0 ? "right_coattail" : "left_coattail",
                CubeListBuilder.create()
                    .texOffs(75, 1).addBox(-2.5F, -1.0F, -0.5F, 5.0F, 9.0F, 1.0F)
                    .texOffs(75, 10).addBox(-2.5F, 8.0F, -0.5F, 5.0F, 1.0F, 1.0F),
                PartPose.offsetAndRotation(2.4F * side, 10.5F, 2.5F, 0.14F, 0.0F, -side * 0.08F)
            );
        }
        final PartDefinition rightArm = root.addOrReplaceChild(
            "right_arm",
            CubeListBuilder.create().texOffs(40, 16).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                .texOffs(75, 4).addBox(-3.5F, 6.0F, -2.5F, 5.0F, 2.0F, 5.0F)
                .texOffs(75, 6).addBox(-3.5F, 8.0F, -2.5F, 5.0F, 1.0F, 5.0F),
            PartPose.offset(-5.0F, 2.0F, 0.0F)
        );
        rightArm.addOrReplaceChild(
            "right_sleeve",
            CubeListBuilder.create().texOffs(40, 32).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, outer),
            PartPose.ZERO
        );
        final PartDefinition leftArm = root.addOrReplaceChild(
            "left_arm",
            CubeListBuilder.create().texOffs(32, 48).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                .texOffs(75, 4).addBox(-1.5F, 6.0F, -2.5F, 5.0F, 2.0F, 5.0F)
                .texOffs(75, 6).addBox(-1.5F, 8.0F, -2.5F, 5.0F, 1.0F, 5.0F),
            PartPose.offset(5.0F, 2.0F, 0.0F)
        );
        leftArm.addOrReplaceChild(
            "left_sleeve",
            CubeListBuilder.create().texOffs(48, 48).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, outer),
            PartPose.ZERO
        );
        final PartDefinition rightLeg = root.addOrReplaceChild(
            "right_leg",
            CubeListBuilder.create().texOffs(0, 16).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F),
            PartPose.offset(-1.9F, 12.0F, 0.0F)
        );
        rightLeg.addOrReplaceChild(
            "right_pants",
            CubeListBuilder.create().texOffs(0, 32).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, outer),
            PartPose.ZERO
        );
        final PartDefinition leftLeg = root.addOrReplaceChild(
            "left_leg",
            CubeListBuilder.create().texOffs(16, 48).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F),
            PartPose.offset(1.9F, 12.0F, 0.0F)
        );
        leftLeg.addOrReplaceChild(
            "left_pants",
            CubeListBuilder.create().texOffs(0, 48).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, outer),
            PartPose.ZERO
        );
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    public static void extractRenderState(
        final CircleMageEntity entity,
        final State state,
        final float partialTicks
    ) {
        state.activity = Activity.valueOf(entity.presentationActivity().name());
        state.focusPrepared = entity.presentationFocusPrepared();
        state.bookLift = BOOK_LIFT.sample(entity, partialTicks, state.focusPrepared && state.activity != Activity.WITHDRAWING);
        state.study = STUDY.sample(entity, partialTicks, state.activity == Activity.STUDYING);
        state.defend = DEFEND.sample(entity, partialTicks, state.activity == Activity.DEFENDING);
        state.withdraw = WITHDRAW.sample(entity, partialTicks, state.activity == Activity.WITHDRAWING);
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float pace = state.walkAnimationPos * 0.6662F;
        final float stride = Math.clamp(state.walkAnimationSpeed, 0.0F, 1.0F);
        final float step = Mth.cos(pace) * stride;
        final float breath = Mth.sin(state.ageInTicks * 0.078F);
        // Compensate for leg shortening at full extension. The trailing boot clears the floor.
        final float reach = 0.72F * step;
        final float drop = 11.5F * (1.0F - Mth.cos(reach)) - 1.9F * Math.abs(Mth.sin(reach));
        final float swing = Mth.sin(pace) * stride;
        rightLeg.y += drop - 0.9F * Math.max(0.0F, swing);
        leftLeg.y += drop - 0.9F * Math.max(0.0F, -swing);
        head.yRot = Math.clamp(state.yRot * Mth.DEG_TO_RAD, -1.25F, 1.25F);
        head.xRot = Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.68F, 0.62F)
            + 0.36F * state.study - 0.1F * state.defend - 0.18F * state.withdraw;
        rightLeg.xRot = reach;
        leftLeg.xRot = -reach;
        body.y += drop;
        head.y += drop;
        rightArm.y += drop;
        leftArm.y += drop;
        body.yRot = -0.1F * state.defend + 0.055F * step;
        body.xRot = 0.1F * state.withdraw;
        rightArm.xRot = -step * 0.76F;
        leftArm.xRot = step * 0.76F;
        rightArm.zRot = 0.105F + breath * 0.033F;
        leftArm.zRot = -rightArm.zRot;

        // The tip of the hat trails the crown, and the split coat lifts behind the passing leg.
        hatBrim.xRot += 0.025F * step - 0.1F * state.withdraw;
        hatCone2.zRot += 0.04F * step;
        hatCone3.zRot += 0.055F * Mth.cos(pace - 0.48F) * stride;
        hatTip.zRot += 0.08F * Mth.cos(pace - 0.95F) * stride + 0.05F * breath;
        rightCoattail.xRot += 0.5F * (stride + step) + 0.025F * breath;
        leftCoattail.xRot += 0.5F * (stride - step) + 0.025F * breath;

        leftArm.xRot = Mth.lerp(state.bookLift, leftArm.xRot, -0.75F);
        leftArm.yRot = 0.25F * state.bookLift;
        leftArm.xRot = Mth.lerp(state.study, leftArm.xRot, -1.15F);
        leftArm.yRot = Mth.lerp(state.study, leftArm.yRot, 0.42F);
        rightArm.xRot = Mth.lerp(state.study, rightArm.xRot, -1.0F + 0.04F * breath);
        rightArm.yRot = -0.48F * state.study;

        rightArm.xRot = Mth.lerp(state.defend, rightArm.xRot, -1.55F);
        rightArm.yRot = Mth.lerp(state.defend, rightArm.yRot, -0.15F);
        rightArm.zRot = Mth.lerp(state.defend, rightArm.zRot, 0.02F);
        leftArm.xRot = Mth.lerp(state.defend, leftArm.xRot, -0.85F);
        leftArm.yRot = Mth.lerp(state.defend, leftArm.yRot, 0.55F);
        leftArm.zRot = Mth.lerp(state.defend, leftArm.zRot, -0.05F);
        rightArm.xRot = Mth.lerp(state.withdraw, rightArm.xRot, 0.55F);
        leftArm.xRot = Mth.lerp(state.withdraw, leftArm.xRot, 0.55F);
        rightArm.zRot += 0.21F * state.withdraw;
        leftArm.zRot -= 0.21F * state.withdraw;
    }

    @Override
    public void translateToHand(final State state, final HumanoidArm arm, final PoseStack poseStack) {
        final ModelPart part = arm == HumanoidArm.LEFT ? leftArm : rightArm;
        part.translateAndRotate(poseStack);
        poseStack.translate(arm == HumanoidArm.LEFT ? 0.03F : -0.03F, 0.05F, 0.0F);
    }

    public enum Activity {
        IDLE,
        FOLLOWING,
        DEFENDING,
        STUDYING,
        WITHDRAWING
    }

    /** Armed so the renderer's item layer can put the Circle Magic book in the left hand. */
    public static final class State extends ArmedEntityRenderState {
        public Activity activity = Activity.IDLE;
        public boolean focusPrepared;
        public float bookLift;
        public float study;
        public float defend;
        public float withdraw;
    }
}
