package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.wildlife.HexBatEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;

public final class HexBatModel extends EntityModel<HexBatModel.State> {
    public static final int TEXTURE_WIDTH = 384;
    public static final int TEXTURE_HEIGHT = 128;

    // Two rows of 64-pixel material tiles, in atlas order.
    private enum Tile {
        SHADOW, MEMBRANE, FUR, MUZZLE, RIDGE, INK,
        PINK, GLOW, IVORY, BRONZE, GOLD, PALE_GOLD;

        final int u = (ordinal() % 6) * 64;
        final int v = (ordinal() / 6) * 64;
    }

    private static final PoseBlend ROOST = new PoseBlend(8.0F);
    private static final PoseBlend SWOOP = new PoseBlend(4.0F);

    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart leftEar;
    private final ModelPart rightEar;
    private final ModelPart leftWingRoot;
    private final ModelPart rightWingRoot;
    private final ModelPart leftWingForearm;
    private final ModelPart rightWingForearm;
    private final ModelPart leftWingTip;
    private final ModelPart rightWingTip;
    private final ModelPart leftLeg;
    private final ModelPart rightLeg;
    private final ModelPart leftClaw;
    private final ModelPart rightClaw;
    private final ModelPart tailMembrane;

    public HexBatModel(final ModelPart root) {
        super(root);
        body = root.getChild("body");
        head = body.getChild("head");
        leftEar = head.getChild("left_ear");
        rightEar = head.getChild("right_ear");
        leftWingRoot = body.getChild("left_wing_root");
        rightWingRoot = body.getChild("right_wing_root");
        leftWingForearm = leftWingRoot.getChild("left_wing_forearm");
        rightWingForearm = rightWingRoot.getChild("right_wing_forearm");
        leftWingTip = leftWingForearm.getChild("left_wing_tip");
        rightWingTip = rightWingForearm.getChild("right_wing_tip");
        leftLeg = body.getChild("left_leg");
        rightLeg = body.getChild("right_leg");
        leftClaw = leftLeg.getChild("left_claw");
        rightClaw = rightLeg.getChild("right_claw");
        tailMembrane = body.getChild("tail_membrane");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition body = mesh.getRoot().addOrReplaceChild(
            "body",
            CubeListBuilder.create()
                .texOffs(Tile.FUR.u, Tile.FUR.v).addBox(-4.5F, -3.0F, -5.0F, 9.0F, 6.0F, 10.0F),
            PartPose.offset(0.0F, 15.5F, 1.0F)
        );
        final PartDefinition head = body.addOrReplaceChild(
            "head",
            CubeListBuilder.create()
                .texOffs(Tile.FUR.u, Tile.FUR.v).addBox(-5.0F, -2.5F, -3.5F, 10.0F, 5.0F, 7.0F)
                .texOffs(Tile.MUZZLE.u, Tile.MUZZLE.v).addBox(-2.0F, 0.0F, -5.0F, 4.0F, 2.0F, 3.0F)
                .texOffs(Tile.INK.u, Tile.INK.v).addBox(-1.0F, -0.5F, -5.5F, 2.0F, 1.0F, 1.0F),
            PartPose.offset(0.0F, -0.8F, -5.8F)
        );
        head.addOrReplaceChild(
            "hex_mark",
            CubeListBuilder.create()
                .texOffs(Tile.PINK.u, Tile.PINK.v).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, -1.5F, -3.25F, 0.0F, 0.0F, Mth.PI * 0.25F)
        );
        addSide(body, head, "left", 1);
        addSide(body, head, "right", -1);
        body.addOrReplaceChild(
            "tail_membrane",
            CubeListBuilder.create()
                .texOffs(Tile.MEMBRANE.u, Tile.MEMBRANE.v).addBox(-2.5F, 0.0F, -1.0F, 5.0F, 1.0F, 5.0F)
                .texOffs(Tile.RIDGE.u, Tile.RIDGE.v).addBox(-1.0F, 0.0F, 4.0F, 2.0F, 1.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, 1.0F, 4.5F, -0.28F, 0.0F, 0.0F)
        );
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void addSide(final PartDefinition body, final PartDefinition head, final String side, final int sign) {
        final boolean mirror = sign < 0;
        head.addOrReplaceChild(
            side + "_ear",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(Tile.FUR.u, Tile.FUR.v).addBox(-1.5F, -3.5F, -1.0F, 3.0F, 4.0F, 1.0F)
                .texOffs(Tile.FUR.u, Tile.FUR.v).addBox(-1.0F, -5.5F, -0.5F, 2.0F, 6.0F, 3.0F)
                .texOffs(Tile.RIDGE.u, Tile.RIDGE.v).addBox(-0.5F, -3.5F, -1.15F, 1.0F, 3.0F, 1.0F)
                .texOffs(Tile.MUZZLE.u, Tile.MUZZLE.v).addBox(-0.5F, -6.5F, 0.0F, 1.0F, 1.0F, 2.0F),
            PartPose.offsetAndRotation(sign * 3.2F, -2.0F, -1.0F, -0.22F, 0.0F, sign * 0.32F)
        );
        head.addOrReplaceChild(
            side + "_eye",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(Tile.INK.u, Tile.INK.v).addBox(-1.5F, -1.0F, -0.5F, 3.0F, 2.0F, 1.0F)
                .texOffs(Tile.GLOW.u, Tile.GLOW.v).addBox(-1.0F, -0.4F, -0.65F, 2.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(sign * 2.7F, -0.45F, -3.25F, 0.0F, 0.0F, sign * -0.18F)
        );
        head.addOrReplaceChild(
            side + "_fang",
            CubeListBuilder.create()
                .texOffs(Tile.IVORY.u, Tile.IVORY.v).addBox(-0.5F, -0.3F, -0.5F, 1.0F, 1.0F, 1.0F),
            PartPose.offset(sign * 1.35F, 2.0F, -4.55F)
        );

        final PartDefinition wing = body.addOrReplaceChild(
            side + "_wing_root",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(Tile.MEMBRANE.u, Tile.MEMBRANE.v).addBox(mirror ? -5.0F : 0.0F, -0.5F, -3.25F, 5.0F, 1.0F, 8.0F)
                .texOffs(Tile.MUZZLE.u, Tile.MUZZLE.v).addBox(mirror ? -4.89F : 3.89F, -0.6F, -2.9F, 1.0F, 1.0F, 7.0F)
                .texOffs(Tile.FUR.u, Tile.FUR.v).addBox(mirror ? -6.0F : 0.0F, -1.0F, -4.0F, 6.0F, 2.0F, 2.0F),
            PartPose.offsetAndRotation(sign * 3.65F, -1.25F, -0.65F, 0.12F, sign * 0.16F, sign * -0.3F)
        );
        final PartDefinition wrist = wing.addOrReplaceChild(
            side + "_wing_forearm",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(Tile.MEMBRANE.u, Tile.MEMBRANE.v).addBox(mirror ? -5.0F : 0.0F, -0.5F, -3.5F, 5.0F, 1.0F, 10.0F)
                .texOffs(Tile.MUZZLE.u, Tile.MUZZLE.v).addBox(mirror ? -4.89F : 3.89F, -0.6F, -2.9F, 1.0F, 1.0F, 9.0F)
                .texOffs(Tile.FUR.u, Tile.FUR.v).addBox(mirror ? -5.5F : -0.5F, -0.85F, -4.25F, 6.0F, 2.0F, 2.0F)
                .texOffs(Tile.MUZZLE.u, Tile.MUZZLE.v).addBox(mirror ? -5.0F : 4.0F, -1.25F, -5.5F, 1.0F, 2.0F, 2.0F),
            PartPose.offsetAndRotation(sign * 4.8F, 0.0F, 0.0F, 0.0F, sign * 0.22F, sign * -0.08F)
        );
        wrist.addOrReplaceChild(
            side + "_wing_tip",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(Tile.MEMBRANE.u, Tile.MEMBRANE.v).addBox(mirror ? -5.0F : 0.0F, -0.5F, -3.5F, 5.0F, 1.0F, 8.0F)
                .texOffs(Tile.MEMBRANE.u, Tile.MEMBRANE.v).addBox(mirror ? -7.0F : 5.0F, -0.5F, -3.5F, 2.0F, 1.0F, 3.0F)
                .texOffs(Tile.FUR.u, Tile.FUR.v).addBox(mirror ? -8.0F : 0.0F, -0.65F, -4.0F, 8.0F, 1.0F, 2.0F),
            PartPose.offsetAndRotation(sign * 4.8F, 0.0F, 0.0F, 0.0F, sign * -0.38F, sign * 0.45F)
        );

        final PartDefinition leg = body.addOrReplaceChild(
            side + "_leg",
            CubeListBuilder.create()
                .texOffs(Tile.FUR.u, Tile.FUR.v).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F),
            PartPose.offset(sign * 2.5F, 2.7F, 2.2F)
        );
        leg.addOrReplaceChild(
            side + "_claw",
            CubeListBuilder.create()
                .texOffs(Tile.SHADOW.u, Tile.SHADOW.v).mirror(mirror)
                .addBox(-1.5F, 0.0F, -3.0F, 3.0F, 2.0F, 4.0F),
            PartPose.offset(0.0F, 3.8F, -0.4F)
        );
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float roost = state.roost;
        final float swoop = state.swoop * (1.0F - roost);
        final float flap = 1.0F - roost - swoop;
        final float phase = state.ageInTicks * 0.86F;
        final float pulse = Mth.sin(state.ageInTicks * 0.16F);
        body.zRot = Mth.PI * roost;
        body.xRot = 0.50F * swoop + 0.035F * Mth.sin(phase) * flap;
        body.y += 0.46F * Mth.sin(phase - 1.0F) * flap - 0.75F * roost;
        head.yRot = Math.clamp(state.yRot * Mth.DEG_TO_RAD, -0.9F, 0.9F) * (1.0F - 2.0F * roost);
        head.xRot = Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.55F, 0.55F) - body.xRot * 0.82F - 0.22F * roost;
        leftEar.xRot -= swoop * 0.4F + pulse * 0.08F;
        rightEar.xRot -= swoop * 0.4F - pulse * 0.08F;

        // Each joint lags the previous one on the upstroke. Fold the same chain back on itself at rest.
        final float shoulder = (-0.24F + 0.64F * Mth.sin(phase)) * flap - 0.15F * swoop - 1.13F * roost;
        final float elbow = (-0.06F + 0.43F * Mth.sin(phase - 0.86F)) * flap + 2.65F * roost;
        final float wrist = (0.45F + 0.38F * Mth.sin(phase - 1.58F)) * flap + 0.2F * swoop - 2.79F * roost;
        leftWingRoot.zRot = shoulder;
        rightWingRoot.zRot = -shoulder;
        leftWingForearm.zRot = elbow;
        rightWingForearm.zRot = -elbow;
        leftWingTip.zRot = wrist;
        rightWingTip.zRot = -wrist;
        leftWingRoot.yRot -= 0.64F * swoop;
        rightWingRoot.yRot += 0.64F * swoop;
        leftLeg.xRot = 1.38F + 0.06F * pulse - 1.58F * roost;
        rightLeg.xRot = leftLeg.xRot;
        leftClaw.xRot = Mth.lerp(roost, -0.88F, 0.48F);
        rightClaw.xRot = leftClaw.xRot;
        tailMembrane.xRot += 0.22F * swoop + 0.14F * Mth.sin(phase - 1.3F) * flap;
    }

    public static void extractRenderState(final HexBatEntity entity, final State state, final float partialTicks) {
        state.roosting = entity.isRoosting();
        state.swooping = entity.isSwooping();
        state.roost = ROOST.sample(entity, partialTicks, state.roosting);
        state.swoop = SWOOP.sample(entity, partialTicks, state.swooping);
    }

    public static final class State extends LivingEntityRenderState {
        public boolean roosting;
        public boolean swooping;
        public float roost;
        public float swoop;
    }
}
