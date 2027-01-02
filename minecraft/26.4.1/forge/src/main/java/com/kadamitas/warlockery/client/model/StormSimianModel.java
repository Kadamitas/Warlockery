package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.wildlife.StormSimianEntity;
import com.kadamitas.warlockery.entity.wildlife.StormSimianRules;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;

public final class StormSimianModel extends EntityModel<StormSimianModel.State> {
    public static final int TEXTURE_WIDTH = 192;
    public static final int TEXTURE_HEIGHT = 64;

    // Horizontal offsets in the two material rows of the atlas.
    private static final int FUR = 0, DARK_FUR = 32, CHEST = 64;
    private static final int FACE = 96, PAW = 128, EYE = 160;
    private static final int BAND = 0, SPARK = 32, GLOW = 64;
    private static final int WING = 96, FEATHERS = 128, TRIM = 160;

    private static final PoseBlend FLIGHT = new PoseBlend(4.0F);
    private static final PoseBlend GRIP = new PoseBlend(3.0F);
    private static final PoseBlend GUST = new PoseBlend(6.0F);

    private final ModelPart head;
    private final ModelPart stormCrown;
    private final ModelPart torso;
    private final ModelPart leftArm;
    private final ModelPart leftForearm;
    private final ModelPart leftHand;
    private final ModelPart rightArm;
    private final ModelPart rightForearm;
    private final ModelPart rightHand;
    private final ModelPart leftLeg;
    private final ModelPart leftShin;
    private final ModelPart rightLeg;
    private final ModelPart rightShin;
    private final ModelPart leftFoot;
    private final ModelPart rightFoot;
    private final ModelPart leftWing;
    private final ModelPart leftWingTip;
    private final ModelPart rightWing;
    private final ModelPart rightWingTip;
    private final ModelPart tailBase;
    private final ModelPart tailMid;
    private final ModelPart tailTip;

    public StormSimianModel(final ModelPart root) {
        super(root);
        torso = root.getChild("torso");
        head = torso.getChild("head");
        stormCrown = head.getChild("storm_crown");
        leftArm = torso.getChild("left_arm");
        leftForearm = leftArm.getChild("left_forearm");
        leftHand = leftForearm.getChild("left_hand");
        rightArm = torso.getChild("right_arm");
        rightForearm = rightArm.getChild("right_forearm");
        rightHand = rightForearm.getChild("right_hand");
        leftLeg = root.getChild("left_leg");
        leftShin = leftLeg.getChild("left_shin");
        rightLeg = root.getChild("right_leg");
        rightShin = rightLeg.getChild("right_shin");
        leftFoot = leftShin.getChild("left_foot");
        rightFoot = rightShin.getChild("right_foot");
        leftWing = torso.getChild("left_wing");
        leftWingTip = leftWing.getChild("left_wing_tip");
        rightWing = torso.getChild("right_wing");
        rightWingTip = rightWing.getChild("right_wing_tip");
        tailBase = torso.getChild("tail_base");
        tailMid = tailBase.getChild("tail_mid");
        tailTip = tailMid.getChild("tail_tip");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition torso = root.addOrReplaceChild(
            "torso",
            CubeListBuilder.create()
                .texOffs(FUR, 0).addBox(-3.0F, -6.0F, -2.0F, 6.0F, 7.0F, 4.0F)
                .texOffs(CHEST, 0).addBox(-2.0F, -4.0F, -2.45F, 4.0F, 2.0F, 4.0F)
                .texOffs(CHEST, 0).addBox(-1.0F, -3.0F, -2.4F, 2.0F, 3.0F, 1.0F)
                .texOffs(BAND, 32).addBox(-3.5F, -6.0F, -2.5F, 7.0F, 1.0F, 5.0F)
                .texOffs(SPARK, 32).addBox(-0.5F, -5.0F, -2.7F, 1.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 17.0F, 0.5F, 0.26F, 0.0F, 0.0F)
        );
        final PartDefinition head = torso.addOrReplaceChild(
            "head",
            CubeListBuilder.create()
                .texOffs(FUR, 0).addBox(-3.0F, -2.5F, -2.5F, 6.0F, 5.0F, 5.0F)
                .texOffs(FACE, 0).addBox(-2.0F, -0.1F, -4.25F, 4.0F, 2.0F, 4.0F)
                .texOffs(CHEST, 0).addBox(-1.5F, 1.9F, -4.0F, 3.0F, 1.0F, 2.0F)
                .texOffs(EYE, 0).addBox(-1.0F, 0.0F, -4.55F, 2.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, -8.0F, -0.75F, -0.26F, 0.0F, 0.0F)
        );
        head.addOrReplaceChild(
            "storm_crown",
            CubeListBuilder.create()
                .texOffs(BAND, 32).addBox(-2.0F, -1.0F, -1.5F, 4.0F, 1.0F, 3.0F)
                .texOffs(SPARK, 32).addBox(-0.5F, -3.0F, -0.6F, 2.0F, 2.0F, 2.0F)
                .texOffs(SPARK, 32).addBox(-1.0F, -4.0F, 0.0F, 1.0F, 2.0F, 1.0F)
                .texOffs(GLOW, 32).addBox(-1.5F, -4.8F, 0.25F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, -2.1F, 0.0F, -0.38F, 0.0F, 0.0F)
        );
        addSide(root, torso, head, "left", 1);
        addSide(root, torso, head, "right", -1);
        final PartDefinition base = torso.addOrReplaceChild(
            "tail_base",
            CubeListBuilder.create().texOffs(FUR, 0).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, -0.5F, 1.5F, 1.12F, 0.3F, 0.0F)
        );
        final PartDefinition mid = base.addOrReplaceChild(
            "tail_mid",
            CubeListBuilder.create().texOffs(FUR, 0).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, 4.5F, 0.0F, 0.88F, 0.0F, -0.3F)
        );
        mid.addOrReplaceChild(
            "tail_tip",
            CubeListBuilder.create()
                .texOffs(DARK_FUR, 0).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                .texOffs(SPARK, 32).addBox(-0.5F, 4.0F, -0.5F, 1.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 4.5F, 0.0F, 1.04F, 0.0F, 0.2F)
        );
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void addSide(
        final PartDefinition root, final PartDefinition torso, final PartDefinition head, final String side, final int sign
    ) {
        final boolean mirror = sign < 0;
        head.addOrReplaceChild(
            side + "_ear",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(DARK_FUR, 0).addBox(-1.0F, -1.5F, -1.0F, 2.0F, 3.0F, 2.0F)
                .texOffs(CHEST, 0).addBox(-0.9F, -1.0F, -1.25F, 1.8F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(sign * 3.55F, -0.3F, 0.1F, 0.0F, -sign * 0.24F, 0.0F)
        );
        head.addOrReplaceChild(
            side + "_mask",
            CubeListBuilder.create()
                .texOffs(FACE, 0).addBox(-1.0F, -1.0F, -0.5F, 2.0F, 2.0F, 1.0F)
                .texOffs(EYE, 0).addBox(-0.5F, -0.5F, -0.75F, 1.0F, 1.0F, 1.0F),
            PartPose.offset(sign * 1.5F, -0.85F, -2.25F)
        );
        final PartDefinition wing = torso.addOrReplaceChild(
            side + "_wing",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(WING, 32).addBox(mirror ? -6.0F : 0.0F, -1.0F, -1.0F, 6.0F, 5.0F, 2.0F)
                .texOffs(SPARK, 32).addBox(mirror ? -5.0F : 1.0F, -1.5F, -0.5F, 4.0F, 1.0F, 1.0F)
                .texOffs(FEATHERS, 32).addBox(mirror ? -6.0F : 2.0F, 4.0F, -0.5F, 4.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(sign * 1.8F, -5.1F, 2.3F, 0.22F, -sign * 0.58F, -sign * 1.03F)
        );
        wing.addOrReplaceChild(
            side + "_wing_tip",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(FEATHERS, 32).addBox(mirror ? -5.0F : 0.0F, -1.0F, -0.5F, 5.0F, 4.0F, 1.0F)
                .texOffs(TRIM, 32).addBox(mirror ? -5.0F : 3.0F, 3.0F, -0.5F, 2.0F, 4.0F, 1.0F)
                .texOffs(WING, 32).addBox(mirror ? -3.0F : 1.0F, 3.0F, -0.5F, 2.0F, 6.0F, 1.0F)
                .texOffs(SPARK, 32).addBox(mirror ? -3.0F : 1.0F, 9.0F, -0.5F, 2.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(sign * 5.6F, 1.3F, 0.0F, 0.0F, -sign * 0.12F, sign * 1.33F)
        );

        final PartDefinition arm = torso.addOrReplaceChild(
            side + "_arm",
            CubeListBuilder.create().texOffs(FUR, 0).mirror(mirror)
                .addBox(-1.5F, -0.75F, -1.5F, 3.0F, 6.0F, 3.0F),
            PartPose.offsetAndRotation(sign * 4.0F, -5.5F, 0.0F, -0.24F, 0.0F, sign * -0.16F)
        );
        final PartDefinition forearm = arm.addOrReplaceChild(
            side + "_forearm",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(DARK_FUR, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 6.0F, 3.0F)
                .texOffs(SPARK, 32).addBox(-2.0F, 4.0F, -2.0F, 4.0F, 1.0F, 4.0F),
            PartPose.offsetAndRotation(0.0F, 4.7F, 0.0F, -0.55F, 0.0F, sign * 0.22F)
        );
        forearm.addOrReplaceChild(
            side + "_hand",
            CubeListBuilder.create().texOffs(PAW, 0).mirror(mirror)
                .addBox(-2.0F, 0.0F, -2.5F, 4.0F, 2.0F, 4.0F),
            PartPose.offsetAndRotation(0.0F, 5.35F, -0.3F, 0.4F, 0.0F, 0.0F)
        );
        final PartDefinition leg = root.addOrReplaceChild(
            side + "_leg",
            CubeListBuilder.create().texOffs(FUR, 0).mirror(mirror)
                .addBox(-1.5F, 0.0F, -1.5F, 3.0F, 4.0F, 3.0F),
            PartPose.offsetAndRotation(sign * 1.8F, 16.8F, 0.5F, -0.45F, 0.0F, sign * -0.08F)
        );
        final PartDefinition shin = leg.addOrReplaceChild(
            side + "_shin",
            CubeListBuilder.create().texOffs(DARK_FUR, 0).mirror(mirror)
                .addBox(-1.0F, 0.0F, -1.0F, 2.0F, 3.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, 3.0F, 0.0F, 0.6F, 0.0F, sign * 0.08F)
        );
        shin.addOrReplaceChild(
            side + "_foot",
            CubeListBuilder.create().texOffs(PAW, 0).mirror(mirror)
                .addBox(-1.5F, 0.0F, -3.5F, 3.0F, 2.0F, 5.0F),
            PartPose.offsetAndRotation(0.0F, 2.5F, -0.5F, -0.15F, -sign * 0.12F, 0.0F)
        );
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float time = state.ageInTicks;
        final float pace = state.walkAnimationPos * 0.61F;
        final float stride = Math.min(state.walkAnimationSpeed, 1.0F) * (1.0F - state.flight);
        final float swing = Mth.cos(pace) * stride;
        final float lift = Mth.sin(pace) * stride;
        final float gust = state.gust;
        final float grip = state.grip;
        final float charge = Math.clamp(state.charge / (float) StormSimianRules.MAX_CHARGE, 0.0F, 1.0F);

        torso.xRot += 0.16F * gust + 0.025F * Mth.sin(time * 0.12F);
        torso.y -= 0.5F * Math.abs(swing);
        head.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD, -1.15F, 1.15F);
        head.xRot = Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.5F, 0.55F) - torso.xRot;
        stormCrown.yScale += charge * (0.3F + 0.1F * Mth.sin(time * 0.55F));

        leftArm.xRot = Mth.lerp(gust, leftArm.xRot - swing * 0.7F, -1.6F);
        rightArm.xRot = Mth.lerp(gust, rightArm.xRot + swing * 0.7F, -1.6F);
        leftArm.yRot = -0.45F * gust;
        rightArm.yRot = 0.45F * gust;
        leftForearm.xRot += 0.2F * lift - 0.36F * grip - 0.32F * gust;
        rightForearm.xRot -= 0.2F * lift + 0.36F * grip + 0.32F * gust;
        leftHand.yRot -= 0.32F * grip;
        rightHand.yRot += 0.32F * grip;
        step(leftLeg, leftShin, leftFoot, swing, Math.max(0.0F, lift), state.flight);
        step(rightLeg, rightShin, rightFoot, -swing, Math.max(0.0F, -lift), state.flight);

        tailBase.yRot += Mth.sin(time * 0.1F) * 0.3F;
        tailMid.zRot += Mth.sin(time * 0.1F - 0.8F) * 0.27F;
        tailTip.zRot += Mth.sin(time * 0.1F - 1.6F) * 0.34F;
        final float open = Math.max(state.flight, gust);
        final float beat = 0.07F + 0.42F * state.flight + 0.08F * charge;
        leftWing.yRot += open * 0.50F;
        rightWing.yRot = -leftWing.yRot;
        leftWing.zRot += open * 0.42F - beat * Mth.sin(time * 0.54F);
        rightWing.zRot = -leftWing.zRot;
        leftWingTip.zRot -= open * 1.48F + beat * 0.62F * Mth.sin(time * 0.54F - 0.87F);
        rightWingTip.zRot = -leftWingTip.zRot;
    }

    private static void step(
        final ModelPart thigh, final ModelPart shin, final ModelPart foot,
        final float swing, final float lift, final float flight
    ) {
        thigh.xRot += swing * 0.52F - 0.38F * flight;
        shin.xRot += 0.48F * lift + 0.42F * flight - swing * 0.22F;
        final float ankle = thigh.xRot + shin.xRot;
        foot.xRot = -ankle + 0.23F * lift + 0.27F * flight;
        // Resolve the two bone lengths and ankle offset vertically to keep the sole level on contact.
        final float reach = 3.0F * Mth.cos(thigh.xRot) + 2.5F * Mth.cos(ankle) + 0.5F * Mth.sin(ankle);
        thigh.y = Mth.lerp(flight, 22.0F - reach - 1.75F * lift, thigh.y);
    }

    public static void extractRenderState(
        final StormSimianEntity entity,
        final State state,
        final float partialTicks
    ) {
        state.charge = entity.presentationCharge();
        state.chargedGustReady = StormSimianRules.chargedGustReady(state.charge);
        state.hasGrip = entity.presentationHasGrip();
        state.airborne = PoseBlend.airborne(entity);
        state.flight = FLIGHT.sample(entity, partialTicks, state.airborne);
        state.grip = GRIP.sample(entity, partialTicks, state.hasGrip);
        state.gust = GUST.sample(entity, partialTicks, state.chargedGustReady);
    }

    public static final class State extends LivingEntityRenderState {
        public int charge;
        public boolean chargedGustReady;
        public boolean hasGrip;
        public boolean airborne;
        public float flight;
        public float grip;
        public float gust;
    }
}
