package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.ArcaneMob;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.FrogRenderState;
import net.minecraft.util.Mth;

public final class ToadModel extends EntityModel<ToadModel.State> {
    public static final int TEXTURE_WIDTH = 192;
    public static final int TEXTURE_HEIGHT = 64;

    // Horizontal offsets in the two material rows of the atlas.
    private static final int BACK = 0, BELLY = 32, RIDGE = 64;
    private static final int THROAT = 96, IRIS = 128, BROW = 160;
    private static final int WART = 0, CHEEK = 32, LIMB = 64;
    private static final int TOES = 96, INK = 128, GLINT = 160;

    private static final PoseBlend HOP = new PoseBlend(3.0F);
    private static final PoseBlend LEAP = new PoseBlend(3.0F);
    private static final PoseBlend SWIM = new PoseBlend(4.0F);

    private final ModelPart body;
    private final ModelPart throat;
    private final ModelPart leftArm;
    private final ModelPart rightArm;
    private final ModelPart leftLeg;
    private final ModelPart rightLeg;
    private final ModelPart leftFoot;
    private final ModelPart rightFoot;

    public ToadModel(final ModelPart root) {
        super(root);
        body = root.getChild("body");
        throat = body.getChild("throat");
        leftArm = body.getChild("left_arm");
        rightArm = body.getChild("right_arm");
        leftLeg = body.getChild("left_leg");
        rightLeg = body.getChild("right_leg");
        leftFoot = leftLeg.getChild("foot");
        rightFoot = rightLeg.getChild("foot");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition body = mesh.getRoot().addOrReplaceChild(
            "body",
            CubeListBuilder.create()
                .texOffs(BACK, 0).addBox(-3.5F, -2.5F, -4.5F, 7.0F, 3.0F, 9.0F)
                .texOffs(INK, 32).addBox(-3.45F, -0.55F, -4.57F, 6.9F, 0.78F, 1.0F)
                .texOffs(BELLY, 0).addBox(-3.5F, 0.5F, -4.5F, 7.0F, 3.0F, 7.0F)
                .texOffs(BACK, 0).addBox(-3.5F, 0.5F, 2.5F, 7.0F, 3.0F, 2.0F)
                .texOffs(RIDGE, 0).addBox(-2.0F, -3.25F, -0.5F, 4.0F, 2.0F, 4.0F)
                .texOffs(BROW, 0).addBox(-1.5F, -3.6F, 0.0F, 3.0F, 1.0F, 2.0F),
            PartPose.offset(0.0F, 19.75F, 0.0F)
        );
        body.addOrReplaceChild(
            "throat",
            CubeListBuilder.create()
                .texOffs(THROAT, 0).addBox(-2.5F, 0.0F, -0.8F, 5.0F, 2.0F, 2.0F)
                .texOffs(THROAT, 0).addBox(-1.5F, 2.0F, -0.35F, 3.0F, 1.0F, 2.0F),
            PartPose.offset(0.0F, 0.5F, -4.5F)
        );
        addSide(body, "left", 1);
        addSide(body, "right", -1);
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void addSide(final PartDefinition body, final String side, final int sign) {
        final boolean mirror = sign < 0;
        body.addOrReplaceChild(
            side + "_eye",
            CubeListBuilder.create()
                .texOffs(IRIS, 0).mirror(mirror).addBox(-1.5F, -1.0F, -1.5F, 3.0F, 2.0F, 3.0F)
                .texOffs(INK, 32).addBox(-0.5F, -0.25F, -1.62F, 1.0F, 1.0F, 1.0F)
                .texOffs(GLINT, 32).addBox(-0.5F, -0.95F, -1.6F, 1.0F, 0.7F, 1.0F)
                .texOffs(BROW, 0).addBox(-1.56F, -1.8F, -1.25F, 3.12F, 1.0F, 3.0F)
                .texOffs(WART, 32).addBox(-0.5F, -2.25F, 0.0F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(sign * 2.6F, -3.25F, -2.35F, 0.0F, -sign * 0.1F, -sign * 0.14F)
        );
        body.addOrReplaceChild(
            side + "_cheek",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(CHEEK, 32).addBox(-1.5F, -1.0F, -2.0F, 3.0F, 3.0F, 4.0F)
                .texOffs(WART, 32).addBox(sign * 0.8F - 0.5F, -1.5F, -0.8F, 1.0F, 1.0F, 1.0F)
                .texOffs(WART, 32).addBox(sign * 0.6F - 0.5F, -1.45F, 0.75F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(sign * 3.4F, -1.3F, -0.55F, -0.08F, -sign * 0.1F, 0.0F)
        );
        final PartDefinition arm = body.addOrReplaceChild(
            side + "_arm",
            CubeListBuilder.create().texOffs(LIMB, 32).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 3.0F, 2.0F),
            PartPose.offsetAndRotation(sign * 3.75F, 0.48F, -2.5F, -0.2F, 0.0F, -sign * 0.19F)
        );
        arm.addOrReplaceChild(
            "hand", toes(), PartPose.offsetAndRotation(0.0F, 2.9F, 0.0F, 0.2F, -sign * 0.18F, sign * 0.19F)
        );
        final PartDefinition leg = body.addOrReplaceChild(
            side + "_leg",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(LIMB, 32).addBox(-2.0F, -1.5F, -2.5F, 4.0F, 3.0F, 5.0F)
                .texOffs(BROW, 0).addBox(-1.5F, -2.1F, -0.5F, 3.0F, 1.0F, 2.0F)
                .texOffs(WART, 32).addBox(-0.5F, -2.45F, 0.0F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(sign * 4.2F, 1.25F, 2.5F, -0.12F, sign * 0.16F, 0.0F)
        );
        leg.addOrReplaceChild(
            "foot",
            toes().texOffs(LIMB, 32).addBox(-1.5F, -1.0F, 0.0F, 3.0F, 2.0F, 3.5F),
            PartPose.offsetAndRotation(sign * 0.55F, 2.0F, 0.0F, 0.12F, sign * -0.26F, 0.0F)
        );
    }

    private static CubeListBuilder toes() {
        return CubeListBuilder.create()
            .texOffs(TOES, 32).addBox(-1.5F, 0.0F, -1.5F, 1.0F, 1.0F, 1.5F)
            .texOffs(TOES, 32).addBox(-0.5F, 0.0F, -2.0F, 1.0F, 1.0F, 2.0F)
            .texOffs(TOES, 32).addBox(0.5F, 0.0F, -1.5F, 1.0F, 1.0F, 1.5F);
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float hop = state.hop;
        final float swim = state.swim;
        final float stride = state.walkAnimationSpeed * (1.0F - hop) * (1.0F - swim);
        final float step = Mth.sin(state.walkAnimationPos * 0.94F) * stride;
        final float lift = Mth.cos(state.walkAnimationPos * 0.94F) * stride;
        final float inflation = (1.0F - hop) * (0.5F + 0.5F * Mth.sin(state.ageInTicks * 0.18F));
        throat.zScale += 0.7F * inflation;
        throat.yScale += 0.17F * inflation;
        throat.xScale += 0.18F * inflation;
        body.xRot -= 0.14F * hop + 0.14F * state.leap;
        body.yRot += 0.08F * step;
        body.y -= 0.25F * Math.abs(step);
        final float paddle = swim * Mth.sin(state.ageInTicks * 0.38F);
        final float reach = (-0.85F - 0.30F * state.leap) * hop - 0.44F * swim;
        final float kick = (0.9F + 0.35F * state.leap) * hop + 0.9F * swim + 0.52F * paddle;
        leftArm.xRot += reach + step * 0.56F;
        rightArm.xRot += reach - step * 0.56F;
        leftArm.y -= Math.abs(step) * 0.5F;
        rightArm.y -= Math.abs(step) * 0.5F;
        leftArm.y -= 0.6F * Math.max(0.0F, lift);
        rightArm.y += 0.6F * Math.min(0.0F, lift);
        leftLeg.xRot += kick - step * 0.35F;
        rightLeg.xRot += kick + step * 0.35F;
        leftFoot.xRot += kick * 0.4F + step * 0.25F;
        rightFoot.xRot += kick * 0.4F - step * 0.25F;
        leftFoot.y += Math.min(0.0F, lift) * 0.68F;
        rightFoot.y -= Math.max(0.0F, lift) * 0.68F;
    }

    public static void extractRenderState(final ArcaneMob entity, final State state, final float partialTicks) {
        final double verticalSpeed = entity.getDeltaMovement().y;
        state.isSwimming = entity.isInWater();
        state.hopping = !state.isSwimming && (PoseBlend.airborne(entity) || Math.abs(verticalSpeed) > 0.08D);
        state.leaping = state.hopping && verticalSpeed > 0.12D;
        state.hop = HOP.sample(entity, partialTicks, state.hopping);
        state.leap = LEAP.sample(entity, partialTicks, state.leaping);
        state.swim = SWIM.sample(entity, partialTicks, state.isSwimming);
    }

    public static final class State extends FrogRenderState {
        public boolean hopping;
        public boolean leaping;
        public float hop;
        public float leap;
        public float swim;
    }
}
