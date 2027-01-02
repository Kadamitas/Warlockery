package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.spectral.SpectralFamiliarEntity;
import com.kadamitas.warlockery.entity.spectral.SpectralFamiliarRules.Phase;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;

public final class SpectralFamiliarModel extends EntityModel<SpectralFamiliarModel.State> {
    public static final int TEXTURE_WIDTH = 384;
    public static final int TEXTURE_HEIGHT = 128;

    // Two rows of 64-pixel material tiles, in atlas order.
    private enum Tile {
        SHADOW, FUR, UNDERCOAT, RUFF, TIPS, INK,
        TEAL, GLOW, GLINT, BRONZE, GOLD, PALE_GOLD;

        final int u = (ordinal() % 6) * 64;
        final int v = (ordinal() / 6) * 64;
    }

    private static final PoseBlend SURVEY = new PoseBlend(6.0F);
    private static final FollowMotion LANTERN = new FollowMotion(3.5F);

    private final ModelPart head;
    private final ModelPart leftEar;
    private final ModelPart rightEar;
    private final ModelPart body;
    private final ModelPart frontLeft;
    private final ModelPart frontLeftLower;
    private final ModelPart frontLeftPaw;
    private final ModelPart frontRight;
    private final ModelPart frontRightLower;
    private final ModelPart frontRightPaw;
    private final ModelPart rearLeft;
    private final ModelPart rearLeftLower;
    private final ModelPart rearLeftPaw;
    private final ModelPart rearRight;
    private final ModelPart rearRightLower;
    private final ModelPart rearRightPaw;
    private final ModelPart tail;
    private final ModelPart lantern;
    private final ModelPart tailMiddle;
    private final ModelPart tailTip;

    public SpectralFamiliarModel(final ModelPart root) {
        super(root);
        head = root.getChild("head");
        leftEar = head.getChild("left_ear_fin");
        rightEar = head.getChild("right_ear_fin");
        body = root.getChild("body");
        frontLeft = root.getChild("front_left_leg");
        frontLeftLower = frontLeft.getChild("front_left_leg_lower");
        frontLeftPaw = frontLeftLower.getChild("front_left_leg_paw");
        frontRight = root.getChild("front_right_leg");
        frontRightLower = frontRight.getChild("front_right_leg_lower");
        frontRightPaw = frontRightLower.getChild("front_right_leg_paw");
        rearLeft = root.getChild("rear_left_leg");
        rearLeftLower = rearLeft.getChild("rear_left_leg_lower");
        rearLeftPaw = rearLeftLower.getChild("rear_left_leg_paw");
        rearRight = root.getChild("rear_right_leg");
        rearRightLower = rearRight.getChild("rear_right_leg_lower");
        rearRightPaw = rearRightLower.getChild("rear_right_leg_paw");
        tail = root.getChild("lantern_tail");
        lantern = root.getChild("tail_lantern");
        tailMiddle = tail.getChild("tail_middle");
        tailTip = tail.getChild("tail_middle").getChild("tail_tip");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition head = root.addOrReplaceChild(
            "head",
            CubeListBuilder.create()
                .texOffs(Tile.FUR.u, Tile.FUR.v).addBox(-3.5F, -4.0F, -4.0F, 7.0F, 7.0F, 7.0F)
                .texOffs(Tile.RUFF.u, Tile.RUFF.v).addBox(-1.5F, 0.0F, -5.1F, 3.0F, 2.0F, 2.0F)
                .texOffs(Tile.INK.u, Tile.INK.v).addBox(-0.5F, -0.34F, -5.38F, 1.0F, 1.0F, 1.0F),
            PartPose.offset(0.0F, 12.8F, -4.7F)
        );
        head.addOrReplaceChild(
            "left_ear_fin",
            CubeListBuilder.create()
                .texOffs(Tile.FUR.u, Tile.FUR.v).addBox(-1.5F, -3.5F, -1.0F, 3.0F, 4.0F, 2.0F)
                .texOffs(Tile.TIPS.u, Tile.TIPS.v).addBox(-0.5F, -3.45F, -1.15F, 1.0F, 3.0F, 1.0F)
                .texOffs(Tile.TIPS.u, Tile.TIPS.v).addBox(-1.0F, -5.0F, -0.8F, 2.0F, 2.0F, 1.0F)
                .texOffs(Tile.TEAL.u, Tile.TEAL.v).addBox(-0.5F, -6.0F, -0.8F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(-2.55F, -2.3F, 0.0F, -0.28F, 0.0F, -0.42F)
        );
        head.addOrReplaceChild(
            "right_ear_fin",
            CubeListBuilder.create()
                .texOffs(Tile.FUR.u, Tile.FUR.v).addBox(-1.5F, -3.5F, -1.0F, 3.0F, 4.0F, 2.0F)
                .texOffs(Tile.TIPS.u, Tile.TIPS.v).addBox(-0.5F, -3.45F, -1.15F, 1.0F, 3.0F, 1.0F)
                .texOffs(Tile.TIPS.u, Tile.TIPS.v).addBox(-1.0F, -5.0F, -0.8F, 2.0F, 2.0F, 1.0F)
                .texOffs(Tile.TEAL.u, Tile.TEAL.v).addBox(-0.5F, -6.0F, -0.8F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(2.55F, -2.3F, 0.0F, -0.28F, 0.0F, 0.42F)
        );
        head.addOrReplaceChild(
            "forehead_charm",
            CubeListBuilder.create()
                .texOffs(Tile.GLOW.u, Tile.GLOW.v)
                    .addBox(-1.0F, -1.0F, -0.5F, 2.0F, 2.0F, 1.0F, new CubeDeformation(-0.22F)),
            PartPose.offsetAndRotation(0.0F, -2.5F, -4.1F, 0.0F, 0.0F, 0.7854F)
        );
        root.addOrReplaceChild(
            "body",
            CubeListBuilder.create()
                .texOffs(Tile.FUR.u, Tile.FUR.v).addBox(-3.0F, -3.0F, -5.0F, 6.0F, 6.0F, 10.0F)
                .texOffs(Tile.TIPS.u, Tile.TIPS.v)
                    .addBox(-3.0F, -3.0F, -4.9F, 6.0F, 6.0F, 1.0F, new CubeDeformation(0.12F))
                .texOffs(Tile.FUR.u, Tile.FUR.v)
                    .addBox(-4.0F, -2.0F, -4.5F, 8.0F, 5.0F, 6.0F, new CubeDeformation(-0.35F))
                .texOffs(Tile.RUFF.u, Tile.RUFF.v).addBox(-2.0F, -1.0F, -5.6F, 4.0F, 3.0F, 2.0F)
                .texOffs(Tile.RUFF.u, Tile.RUFF.v).addBox(-1.0F, 2.0F, -5.2F, 2.0F, 1.0F, 2.0F),
            PartPose.offset(0.0F, 15.5F, 0.6F)
        );

        final PartDefinition frontLeft = root.addOrReplaceChild(
            "front_left_leg",
            CubeListBuilder.create()
                .texOffs(Tile.FUR.u, Tile.FUR.v).addBox(-1.0F, 0.0F, -1.5F, 2.0F, 4.0F, 3.0F),
            PartPose.offsetAndRotation(-2.5F, 16.7F, -2.9F, 0.1F, 0.0F, 0.0F)
        );
        final PartDefinition frontLeftLower = frontLeft.addOrReplaceChild(
            "front_left_leg_lower",
            CubeListBuilder.create()
                .texOffs(Tile.UNDERCOAT.u, Tile.UNDERCOAT.v)
                    .addBox(-1.0F, -0.26F, -1.5F, 2.0F, 3.0F, 3.0F, new CubeDeformation(-0.08F, -0.26F, -0.08F)),
            PartPose.offsetAndRotation(0.0F, 3.7F, 0.0F, -0.22F, 0.0F, 0.0F)
        );
        frontLeftLower.addOrReplaceChild(
            "front_left_leg_paw",
            CubeListBuilder.create()
                .texOffs(Tile.TIPS.u, Tile.TIPS.v)
                    .addBox(-1.5F, -1.35F, -2.6F, 3.0F, 2.0F, 4.0F, new CubeDeformation(-0.08F)),
            PartPose.offsetAndRotation(0.0F, 3.0F, 0.0F, 0.12F, 0.0F, 0.0F)
        );

        final PartDefinition frontRight = root.addOrReplaceChild(
            "front_right_leg",
            CubeListBuilder.create()
                .texOffs(Tile.FUR.u, Tile.FUR.v).addBox(-1.0F, 0.0F, -1.5F, 2.0F, 4.0F, 3.0F),
            PartPose.offsetAndRotation(2.5F, 16.7F, -2.9F, 0.1F, 0.0F, 0.0F)
        );
        final PartDefinition frontRightLower = frontRight.addOrReplaceChild(
            "front_right_leg_lower",
            CubeListBuilder.create()
                .texOffs(Tile.UNDERCOAT.u, Tile.UNDERCOAT.v)
                    .addBox(-1.0F, -0.26F, -1.5F, 2.0F, 3.0F, 3.0F, new CubeDeformation(-0.08F, -0.26F, -0.08F)),
            PartPose.offsetAndRotation(0.0F, 3.7F, 0.0F, -0.22F, 0.0F, 0.0F)
        );
        frontRightLower.addOrReplaceChild(
            "front_right_leg_paw",
            CubeListBuilder.create()
                .texOffs(Tile.TIPS.u, Tile.TIPS.v)
                    .addBox(-1.5F, -1.35F, -2.6F, 3.0F, 2.0F, 4.0F, new CubeDeformation(-0.08F)),
            PartPose.offsetAndRotation(0.0F, 3.0F, 0.0F, 0.12F, 0.0F, 0.0F)
        );

        final PartDefinition rearLeft = root.addOrReplaceChild(
            "rear_left_leg",
            CubeListBuilder.create()
                .texOffs(Tile.FUR.u, Tile.FUR.v).addBox(-1.5F, 0.0F, -2.0F, 3.0F, 4.0F, 4.0F),
            PartPose.offsetAndRotation(-2.5F, 16.7F, 4.0F, -0.23F, 0.0F, 0.0F)
        );
        final PartDefinition rearLeftLower = rearLeft.addOrReplaceChild(
            "rear_left_leg_lower",
            CubeListBuilder.create()
                .texOffs(Tile.UNDERCOAT.u, Tile.UNDERCOAT.v)
                    .addBox(-1.0F, -0.26F, -1.5F, 2.0F, 3.0F, 3.0F, new CubeDeformation(-0.08F, -0.26F, -0.08F)),
            PartPose.offsetAndRotation(0.0F, 3.7F, 0.0F, 0.47F, 0.0F, 0.0F)
        );
        rearLeftLower.addOrReplaceChild(
            "rear_left_leg_paw",
            CubeListBuilder.create()
                .texOffs(Tile.TIPS.u, Tile.TIPS.v)
                    .addBox(-1.5F, -1.35F, -2.6F, 3.0F, 2.0F, 4.0F, new CubeDeformation(-0.08F)),
            PartPose.offsetAndRotation(0.0F, 3.0F, 0.0F, -0.24F, 0.0F, 0.0F)
        );

        final PartDefinition rearRight = root.addOrReplaceChild(
            "rear_right_leg",
            CubeListBuilder.create()
                .texOffs(Tile.FUR.u, Tile.FUR.v).addBox(-1.5F, 0.0F, -2.0F, 3.0F, 4.0F, 4.0F),
            PartPose.offsetAndRotation(2.5F, 16.7F, 4.0F, -0.23F, 0.0F, 0.0F)
        );
        final PartDefinition rearRightLower = rearRight.addOrReplaceChild(
            "rear_right_leg_lower",
            CubeListBuilder.create()
                .texOffs(Tile.UNDERCOAT.u, Tile.UNDERCOAT.v)
                    .addBox(-1.0F, -0.26F, -1.5F, 2.0F, 3.0F, 3.0F, new CubeDeformation(-0.08F, -0.26F, -0.08F)),
            PartPose.offsetAndRotation(0.0F, 3.7F, 0.0F, 0.47F, 0.0F, 0.0F)
        );
        rearRightLower.addOrReplaceChild(
            "rear_right_leg_paw",
            CubeListBuilder.create()
                .texOffs(Tile.TIPS.u, Tile.TIPS.v)
                    .addBox(-1.5F, -1.35F, -2.6F, 3.0F, 2.0F, 4.0F, new CubeDeformation(-0.08F)),
            PartPose.offsetAndRotation(0.0F, 3.0F, 0.0F, -0.24F, 0.0F, 0.0F)
        );

        final PartDefinition tail = root.addOrReplaceChild(
            "lantern_tail",
            CubeListBuilder.create()
                .texOffs(Tile.FUR.u, Tile.FUR.v).addBox(-1.5F, -1.5F, 0.0F, 3.0F, 3.0F, 4.0F),
            PartPose.offsetAndRotation(0.6F, 14.7F, 4.4F, 0.24F, 0.46F, 0.0F)
        );
        final PartDefinition middle = tail.addOrReplaceChild(
            "tail_middle",
            CubeListBuilder.create()
                .texOffs(Tile.FUR.u, Tile.FUR.v)
                    .addBox(-1.5F, -1.5F, 0.0F, 3.0F, 3.0F, 4.0F, new CubeDeformation(-0.16F)),
            PartPose.offsetAndRotation(0.0F, 0.0F, 3.55F, 0.24F, 0.12F, 0.0F)
        );
        middle.addOrReplaceChild(
            "tail_tip",
            CubeListBuilder.create()
                .texOffs(Tile.TIPS.u, Tile.TIPS.v).addBox(-1.0F, -1.0F, 0.0F, 2.0F, 2.0F, 3.0F),
            PartPose.offsetAndRotation(0.0F, 0.0F, 3.4F, -0.19F, 0.08F, 0.0F)
        );
        root.addOrReplaceChild(
            "tail_lantern",
            CubeListBuilder.create()
                .texOffs(Tile.GLOW.u, Tile.GLOW.v).addBox(-2.0F, -2.0F, -2.0F, 4.0F, 4.0F, 4.0F)
                .texOffs(Tile.BRONZE.u, Tile.BRONZE.v).addBox(-2.5F, -3.0F, -2.5F, 5.0F, 1.0F, 5.0F)
                .texOffs(Tile.BRONZE.u, Tile.BRONZE.v).addBox(-2.5F, 2.0F, -2.5F, 5.0F, 1.0F, 5.0F)
                .texOffs(Tile.GOLD.u, Tile.GOLD.v).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 1.0F, 2.0F)
                .texOffs(Tile.BRONZE.u, Tile.BRONZE.v).addBox(-2.25F, -2.0F, -2.25F, 1.0F, 4.0F, 1.0F)
                .texOffs(Tile.BRONZE.u, Tile.BRONZE.v).addBox(1.25F, -2.0F, -2.25F, 1.0F, 4.0F, 1.0F)
                .texOffs(Tile.BRONZE.u, Tile.BRONZE.v).addBox(-2.25F, -2.0F, 1.25F, 1.0F, 4.0F, 1.0F)
                .texOffs(Tile.BRONZE.u, Tile.BRONZE.v).addBox(1.25F, -2.0F, 1.25F, 1.0F, 4.0F, 1.0F)
                .texOffs(Tile.GOLD.u, Tile.GOLD.v).addBox(-0.5F, 3.0F, -0.5F, 1.0F, 2.0F, 1.0F),
            PartPose.offset(10.8F, 7.7F, 18.1F)
        );
        head.addOrReplaceChild(
            "left_eye",
            CubeListBuilder.create()
                .texOffs(Tile.INK.u, Tile.INK.v).addBox(-1.0F, -1.0F, -0.4F, 2.0F, 2.0F, 1.0F)
                .texOffs(Tile.GLOW.u, Tile.GLOW.v).addBox(-0.5F, -0.5F, -0.56F, 1.0F, 1.0F, 1.0F),
            PartPose.offset(-1.95F, -1.0F, -4.05F)
        );
        head.addOrReplaceChild(
            "left_ruff",
            CubeListBuilder.create()
                .texOffs(Tile.RUFF.u, Tile.RUFF.v).addBox(-1.0F, 0.0F, -1.5F, 2.0F, 2.0F, 3.0F)
                .texOffs(Tile.RUFF.u, Tile.RUFF.v).addBox(-0.5F, 1.0F, -1.0F, 1.0F, 2.0F, 2.0F),
            PartPose.offsetAndRotation(-3.05F, 0.7F, -1.4F, 0.1F, 0.0F, 0.45F)
        );
        head.addOrReplaceChild(
            "right_eye",
            CubeListBuilder.create()
                .texOffs(Tile.INK.u, Tile.INK.v).addBox(-1.0F, -1.0F, -0.4F, 2.0F, 2.0F, 1.0F)
                .texOffs(Tile.GLOW.u, Tile.GLOW.v).addBox(-0.5F, -0.5F, -0.56F, 1.0F, 1.0F, 1.0F),
            PartPose.offset(1.95F, -1.0F, -4.05F)
        );
        head.addOrReplaceChild(
            "right_ruff",
            CubeListBuilder.create()
                .texOffs(Tile.RUFF.u, Tile.RUFF.v).addBox(-1.0F, 0.0F, -1.5F, 2.0F, 2.0F, 3.0F)
                .texOffs(Tile.RUFF.u, Tile.RUFF.v).addBox(-0.5F, 1.0F, -1.0F, 1.0F, 2.0F, 2.0F),
            PartPose.offsetAndRotation(3.05F, 0.7F, -1.4F, 0.1F, 0.0F, -0.45F)
        );
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void step(
        final ModelPart leg, final ModelPart lower, final ModelPart paw,
        final float phase, final float stride, final float bend
    ) {
        final float lift = Math.max(0.0F, Mth.sin(phase));
        leg.xRot += stride * (Mth.cos(phase) * 0.58F - lift * bend * 0.45F);
        lower.xRot += lift * stride * bend;

        // Level the sole in stance and flex the ankle on the return stroke.
        final float ankle = leg.xRot + lower.xRot;
        paw.xRot = -ankle - lift * stride * 0.22F;
        final float reach = lower.y * Mth.cos(leg.xRot) + paw.y * Mth.cos(ankle);
        leg.y = Math.min(17.65F, 24.0F - 0.57F - reach) - lift * stride * 0.72F;
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float age = state.ageInTicks;
        final float alert = state.actionWeight;
        final float phase = state.walkAnimationPos * 0.6662F;
        final float stride = Math.min(state.walkAnimationSpeed, 1.0F);
        final float breath = Mth.sin(age * 0.115F);
        final float bounce = 0.18F * Mth.cos(phase * 2.0F) * stride;
        body.y += bounce + 0.08F * breath;
        body.xRot += alert * 0.13F;
        head.y += bounce * 0.65F + alert * 0.86F;
        head.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD, -0.98F, 0.98F);
        head.xRot += Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.48F, 0.64F) - alert * 0.16F;
        leftEar.zRot += alert * 0.29F + 0.08F * Mth.sin(age * 0.18F);
        rightEar.zRot -= alert * 0.29F + 0.08F * Mth.sin(age * 0.18F - 0.5F);

        step(frontLeft, frontLeftLower, frontLeftPaw, phase, stride, -0.64F);
        step(frontRight, frontRightLower, frontRightPaw, phase + Mth.PI, stride, -0.64F);
        step(rearLeft, rearLeftLower, rearLeftPaw, phase + Mth.PI - 0.36F, stride, 0.65F);
        step(rearRight, rearRightLower, rearRightPaw, phase - 0.36F, stride, 0.65F);

        tail.y += bounce - 0.52F * alert;
        tail.yRot += Mth.sin(age * 0.1F) * 0.23F + alert * 0.31F;
        tail.xRot += breath * 0.12F + alert * 0.19F;
        tailMiddle.yRot += Mth.sin(age * 0.1F - 0.55F) * 0.24F;
        tailTip.yRot += Mth.sin(age * 0.1F - 1.1F) * 0.2F;
        hoverLantern(state.follow, age, alert);
    }

    private void hoverLantern(final FollowMotion.Offset lag, final float age, final float alert) {
        // The tail stays inside 10.27 pixels of its root. The lantern's furthest
        // point is 5.56 pixels from its center even at full signal scale. Keep the
        // orbit outside both radii, including the 0.18-pixel walk bounce.
        final float turn = 0.88F * (float) Math.tanh((lag.yaw() + lag.x() * 0.052F) / 0.88F);
        final float drift = (float) Math.tanh(lag.z() * 0.15F);
        final float radius = 18.5F + (1.6F + 0.8F * drift) * drift + 0.21F * Mth.sin(age * 0.083F);
        final float azimuth = 0.64F + turn + 0.13F * alert + 0.11F * Mth.sin(age * 0.10F - 1.54F);
        final float elevation = 0.39F + 0.11F * alert + 0.066F * Mth.sin(age * 0.127F - 1.15F)
            - 0.14F * (float) Math.tanh(lag.y() * 0.24F);
        final float horizontal = radius * Mth.cos(elevation);
        lantern.x = tail.x + horizontal * Mth.sin(azimuth);
        lantern.z = tail.z + horizontal * Mth.cos(azimuth);
        lantern.y = 14.7F - 0.52F * alert - radius * Mth.sin(elevation);
        lantern.yRot = turn + 0.22F * Mth.sin(age * 0.074F);
        lantern.xRot = 0.08F * Mth.sin(age * 0.124F) - drift * 0.13F;
        lantern.zRot = 0.09F * Mth.sin(age * 0.10F - 1.6F) - turn * 0.21F;
        lantern.xScale = lantern.yScale = lantern.zScale = 1.0F + alert * 0.1F;
    }

    public static void extractRenderState(final SpectralFamiliarEntity entity, final State state, final float partialTicks) {
        state.follow = LANTERN.sample(entity, state, partialTicks);
        state.surveyPhase = entity.presentationPhase();
        state.surveying = state.surveyPhase == Phase.SIGNAL || state.surveyPhase == Phase.APPROACH;
        state.actionWeight = SURVEY.sample(entity, partialTicks, state.surveying);
    }

    public static final class State extends LivingEntityRenderState {
        public FollowMotion.Offset follow = FollowMotion.Offset.ZERO;
        public Phase surveyPhase = Phase.DORMANT;
        public boolean surveying;
        public float actionWeight;
    }
}
