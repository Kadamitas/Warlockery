package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.ArcaneMob;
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

public final class OwlModel extends EntityModel<OwlModel.State> {
    public static final int TEXTURE_WIDTH = 128;
    public static final int TEXTURE_HEIGHT = 128;

    private static final PoseBlend FLIGHT = new PoseBlend(5.0F);
    private static final PoseBlend DIVE = new PoseBlend(4.0F);

    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart leftWing;
    private final ModelPart rightWing;
    private final ModelPart leftPrimaries;
    private final ModelPart rightPrimaries;
    private final ModelPart leftLeg;
    private final ModelPart rightLeg;
    private final ModelPart tail;

    public OwlModel(final ModelPart root) {
        super(root);
        body = root.getChild("body");
        head = body.getChild("head");
        leftWing = body.getChild("left_wing");
        rightWing = body.getChild("right_wing");
        leftPrimaries = leftWing.getChild("primaries");
        rightPrimaries = rightWing.getChild("primaries");
        leftLeg = body.getChild("left_leg");
        rightLeg = body.getChild("right_leg");
        tail = body.getChild("tail");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition body = mesh.getRoot().addOrReplaceChild(
            "body",
            CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4.0F, -4.5F, -3.0F, 8.0F, 9.0F, 6.0F)
                .texOffs(2, 6).addBox(-3.0F, 4.0F, -2.5F, 6.0F, 2.0F, 5.0F)
                .texOffs(3, 6).addBox(-3.0F, -4.0F, 2.25F, 6.0F, 4.0F, 1.0F)
                .texOffs(3, 6).addBox(-2.0F, 0.0F, 2.25F, 4.0F, 2.0F, 1.0F),
            PartPose.offset(0.0F, 14.5F, 0.5F)
        );
        body.addOrReplaceChild(
            "belly",
            CubeListBuilder.create()
                .texOffs(28, 0).addBox(-3.0F, -3.5F, -0.5F, 6.0F, 7.0F, 1.0F)
                .texOffs(29, 1).addBox(-2.0F, 3.5F, -0.45F, 4.0F, 1.0F, 1.0F)
                .texOffs(7, 0).addBox(-2.0F, -1.0F, -0.65F, 1.0F, 1.0F, 1.0F)
                .texOffs(7, 0).addBox(1.0F, -1.0F, -0.65F, 1.0F, 1.0F, 1.0F)
                .texOffs(7, 0).addBox(-0.5F, 0.0F, -0.65F, 1.0F, 1.0F, 1.0F)
                .texOffs(35, 0).addBox(-2.0F, 1.5F, -0.65F, 1.0F, 1.0F, 1.0F)
                .texOffs(35, 0).addBox(1.0F, 1.5F, -0.65F, 1.0F, 1.0F, 1.0F),
            PartPose.offset(0.0F, 0.5F, -3.0F)
        );
        final PartDefinition head = body.addOrReplaceChild(
            "head",
            CubeListBuilder.create().texOffs(48, 0).addBox(-4.0F, -3.5F, -3.5F, 8.0F, 7.0F, 7.0F),
            PartPose.offset(0.0F, -6.25F, -1.5F)
        );
        head.addOrReplaceChild(
            "face_disk",
            CubeListBuilder.create()
                .texOffs(78, 0).addBox(-4.0F, -2.0F, -0.5F, 8.0F, 4.0F, 1.0F,
                    new CubeDeformation(-0.12F, 0.0F, 0.0F))
                .texOffs(78, 1).addBox(-3.0F, 2.0F, -0.45F, 6.0F, 1.0F, 1.0F)
                .texOffs(78, 1).addBox(-2.0F, 3.0F, -0.4F, 4.0F, 1.0F, 1.0F),
            PartPose.offset(0.0F, -0.25F, -3.5F)
        );
        head.addOrReplaceChild(
            "beak",
            CubeListBuilder.create()
                .texOffs(112, 0).addBox(-1.0F, -0.5F, -1.75F, 2.0F, 2.0F, 2.0F)
                .texOffs(112, 2).addBox(-0.5F, 1.5F, -1.5F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 0.35F, -3.8F, 0.18F, 0.0F, 0.0F)
        );
        addSide(body, head, "left", 1);
        addSide(body, head, "right", -1);
        body.addOrReplaceChild(
            "tail",
            CubeListBuilder.create()
                .texOffs(88, 28).addBox(-2.5F, 0.0F, -1.0F, 5.0F, 2.0F, 6.0F)
                .texOffs(12, 0).addBox(-1.5F, 0.5F, 5.0F, 3.0F, 1.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, 2.5F, 2.0F, -0.55F, 0.0F, 0.0F)
        );
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void addSide(final PartDefinition body, final PartDefinition head, final String side, final int sign) {
        head.addOrReplaceChild(
            side + "_eye",
            CubeListBuilder.create().texOffs(96, 0).mirror(sign > 0)
                .addBox(-1.0F, -1.0F, -0.5F, 2.0F, 2.0F, 1.0F),
            PartPose.offset(sign * 2.0F, -0.4F, -3.85F)
        );
        head.addOrReplaceChild(
            side + "_brow",
            CubeListBuilder.create()
                .texOffs(6, 0).addBox(-2.0F, -0.5F, -0.5F, 4.0F, 1.0F, 1.0F)
                .texOffs(6, 1).addBox(sign - 1.0F, -2.5F, 0.0F, 2.0F, 2.0F, 3.0F)
                .texOffs(13, 0).addBox(sign * 1.5F - 0.5F, -3.5F, 0.5F, 1.0F, 1.0F, 2.0F),
            PartPose.offsetAndRotation(sign * 2.0F, -2.15F, -3.75F, -0.16F, 0.0F, sign * -0.22F)
        );
        final PartDefinition wing = body.addOrReplaceChild(
            side + "_wing",
            CubeListBuilder.create()
                .texOffs(0, 28).mirror(sign < 0).addBox(-1.0F, -0.5F, -2.5F, 2.0F, 7.0F, 5.0F)
                .texOffs(6, 0).addBox(sign * 0.75F - 0.5F, 0.0F, -1.5F, 1.0F, 3.0F, 3.0F)
                .texOffs(32, 1).addBox(sign * 0.75F - 0.5F, 3.0F, -1.5F, 1.0F, 1.0F, 2.0F),
            PartPose.offsetAndRotation(sign * 4.4F, -3.8F, 0.0F, 0.13F, 0.0F, sign * -0.06F)
        );
        wing.addOrReplaceChild(
            "primaries",
            CubeListBuilder.create()
                .texOffs(13, 0).addBox(-0.5F, -0.5F, -2.25F, 1.0F, 4.0F, 2.0F)
                .texOffs(8, 6).addBox(-0.5F, -0.5F, -0.25F, 1.0F, 5.0F, 2.0F)
                .texOffs(13, 0).addBox(-0.5F, -0.5F, 1.75F, 1.0F, 3.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, 5.8F, 0.0F, 0.19F, 0.0F, sign * 0.16F)
        );
        body.addOrReplaceChild(
            side + "_leg",
            CubeListBuilder.create()
                .texOffs(54, 28).addBox(-1.0F, 0.6F, -1.0F, 2.0F, 3.0F, 2.0F)
                .texOffs(70, 28).addBox(-1.5F, 3.5F, -2.5F, 3.0F, 1.0F, 4.0F)
                .texOffs(12, 0).addBox(-1.5F, 3.5F, -3.5F, 1.0F, 1.0F, 1.0F)
                .texOffs(12, 0).addBox(0.5F, 3.5F, -3.5F, 1.0F, 1.0F, 1.0F),
            PartPose.offset(sign * 2.0F, 5.0F, -0.5F)
        );
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float flight = state.flight;
        final float dive = flight * state.dive;
        final float flap = flight - dive;
        final float phase = state.ageInTicks * 0.59F;
        final float breath = Mth.sin(state.ageInTicks * 0.11F);
        final float step = Mth.sin(state.walkAnimationPos * 0.7F) * state.walkAnimationSpeed * (1.0F - flight);

        body.xRot = 0.78F * flight + 0.49F * dive;
        body.y += Mth.sin(phase - 1.1F) * 0.42F * flap - Math.abs(step) * 0.95F;
        head.yRot = Math.clamp(state.yRot * Mth.DEG_TO_RAD, -1.55F, 1.55F);
        head.xRot = Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.7F, 0.65F) - body.xRot * 0.8F;
        head.zRot = (1.0F - flight) * (0.065F * breath + 0.08F * step);
        head.y += 0.12F * breath;

        final float sweep = 0.06F + 1.46F * flight + 0.62F * Mth.sin(phase) * flap - 0.66F * dive;
        final float flex = 0.16F - 0.28F * flight + 0.46F * Mth.sin(phase - 1.0F) * flap;
        leftWing.zRot = -sweep;
        rightWing.zRot = sweep;
        leftWing.yRot = -0.35F * dive;
        rightWing.yRot = 0.35F * dive;
        leftPrimaries.zRot = -flex * flight + 0.16F * (1.0F - flight);
        rightPrimaries.zRot = -leftPrimaries.zRot;
        leftLeg.xRot = 0.34F * step + 0.55F * flight;
        rightLeg.xRot = -0.34F * step + 0.55F * flight;
        final float lift = Mth.cos(state.walkAnimationPos * 0.7F) * state.walkAnimationSpeed * (1.0F - flight);
        leftLeg.y -= Math.max(0.0F, lift) * 0.8F;
        rightLeg.y += Math.min(0.0F, lift) * 0.8F;
        tail.xRot += 0.25F * flight + 0.045F * breath + 0.12F * Mth.sin(phase - 1.4F) * flap;
        tail.yRot = -0.14F * step;
    }

    public static void extractRenderState(final ArcaneMob entity, final State state, final float partialTicks) {
        state.flying = PoseBlend.airborne(entity);
        state.diving = state.flying && entity.getDeltaMovement().y < -0.12D;
        state.flight = FLIGHT.sample(entity, partialTicks, state.flying);
        state.dive = DIVE.sample(entity, partialTicks, state.diving);
    }

    public static final class State extends LivingEntityRenderState {
        public boolean flying;
        public boolean diving;
        public float flight;
        public float dive;
    }
}
