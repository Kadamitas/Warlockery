package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.wildlife.ParasyticLouseEntity;
import com.kadamitas.warlockery.entity.wildlife.ParasyticLouseTenancyRules.Phase;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;

public final class ParasyticLouseModel extends EntityModel<ParasyticLouseModel.State> {
    public static final int TEXTURE_WIDTH = 384;
    public static final int TEXTURE_HEIGHT = 64;

    // Horizontal offsets in the two material rows of the atlas.
    private static final int CARAPACE = 0, DARK_SHELL = 64, RIDGE = 128;
    private static final int THORAX = 192, FACE = 256, EYES = 320;
    private static final int GLOW = 0, PALP = 64, FANG = 128;
    private static final int THIGH = 192, SHIN = 256, HOOK = 320;

    private static final PoseBlend FEED = new PoseBlend(4.0F);

    private final ModelPart head;
    private final ModelPart leftPalp;
    private final ModelPart rightPalp;
    private final ModelPart leftAntenna;
    private final ModelPart rightAntenna;
    private final ModelPart abdomenFront;
    private final ModelPart abdomenMid;
    private final ModelPart abdomenRear;
    private final ModelPart leftFrontLeg;
    private final ModelPart rightFrontLeg;
    private final ModelPart leftMidLeg;
    private final ModelPart rightMidLeg;
    private final ModelPart leftRearLeg;
    private final ModelPart rightRearLeg;

    public ParasyticLouseModel(final ModelPart root) {
        super(root);
        head = root.getChild("head");
        leftPalp = head.getChild("left_palp");
        rightPalp = head.getChild("right_palp");
        leftAntenna = head.getChild("left_antenna");
        rightAntenna = head.getChild("right_antenna");
        abdomenFront = root.getChild("abdomen_front");
        abdomenMid = abdomenFront.getChild("abdomen_mid");
        abdomenRear = abdomenMid.getChild("abdomen_rear");
        leftFrontLeg = root.getChild("left_front_leg");
        rightFrontLeg = root.getChild("right_front_leg");
        leftMidLeg = root.getChild("left_mid_leg");
        rightMidLeg = root.getChild("right_mid_leg");
        leftRearLeg = root.getChild("left_rear_leg");
        rightRearLeg = root.getChild("right_rear_leg");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition head = root.addOrReplaceChild(
            "head",
            CubeListBuilder.create()
                .texOffs(FACE, 0).addBox(-3.5F, -1.5F, -4.0F, 7.0F, 3.0F, 6.0F)
                .texOffs(PALP, 32).addBox(-1.5F, 0.5F, -4.5F, 3.0F, 2.0F, 3.0F),
            PartPose.offset(0.0F, 18.5F, -5.0F)
        );
        root.addOrReplaceChild(
            "thorax",
            CubeListBuilder.create().texOffs(THORAX, 0).addBox(-4.5F, -2.0F, -4.0F, 9.0F, 4.0F, 8.0F),
            PartPose.offset(0.0F, 18.0F, -1.2F)
        );
        final PartDefinition abdomenFront = root.addOrReplaceChild(
            "abdomen_front",
            CubeListBuilder.create()
                .texOffs(CARAPACE, 0).addBox(-5.5F, -2.0F, -2.0F, 11.0F, 4.0F, 10.0F)
                .texOffs(RIDGE, 0).addBox(-4.0F, -2.8F, -1.0F, 8.0F, 1.0F, 4.0F),
            PartPose.offset(0.0F, 17.5F, 1.8F)
        );
        final PartDefinition abdomenMid = abdomenFront.addOrReplaceChild(
            "abdomen_mid",
            CubeListBuilder.create()
                .texOffs(DARK_SHELL, 0).addBox(-5.0F, -2.0F, -2.0F, 10.0F, 4.0F, 9.0F)
                .texOffs(RIDGE, 0).addBox(-3.5F, -3.0F, -1.5F, 7.0F, 1.0F, 4.0F),
            PartPose.offset(0.0F, 0.55F, 5.0F)
        );
        abdomenMid.addOrReplaceChild(
            "abdomen_rear",
            CubeListBuilder.create()
                .texOffs(CARAPACE, 0).addBox(-4.5F, -1.5F, -3.0F, 9.0F, 3.0F, 8.0F)
                .texOffs(RIDGE, 0).addBox(-3.0F, -3.0F, -2.0F, 6.0F, 2.0F, 5.0F),
            PartPose.offset(0.0F, 0.55F, 4.5F)
        );
        addSide(root, head, "left", 1);
        addSide(root, head, "right", -1);
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void addSide(final PartDefinition root, final PartDefinition head, final String side, final int sign) {
        final boolean mirror = sign < 0;
        head.addOrReplaceChild(
            side + "_eye",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(EYES, 0).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                .texOffs(GLOW, 32).addBox(-0.5F, -0.5F, -1.25F, 1.0F, 1.0F, 1.0F),
            PartPose.offset(sign * 2.58F, -0.75F, -3.6F)
        );
        head.addOrReplaceChild(
            side + "_palp",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(PALP, 32).addBox(-1.0F, -0.5F, -3.0F, 2.0F, 1.0F, 4.0F)
                .texOffs(FANG, 32).addBox(-sign - 0.5F, -0.5F, -3.75F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(sign * 2.0F, 1.0F, -3.0F, 0.2F, -sign * 0.16F, sign * 0.12F)
        );
        head.addOrReplaceChild(
            side + "_antenna",
            CubeListBuilder.create()
                .texOffs(SHIN, 32).addBox(-0.5F, -0.5F, -4.0F, 1.0F, 1.0F, 5.0F)
                .texOffs(GLOW, 32).addBox(-0.5F, -0.5F, -5.0F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(sign * 2.25F, -1.1F, -1.75F, -0.63F, -sign * 0.48F, 0.0F)
        );
        addLeg(root, side + "_front", sign, 3.3F, -4.0F, 0.64F);
        addLeg(root, side + "_mid", sign, 4.25F, 0.9F, 0.0F);
        addLeg(root, side + "_rear", sign, 4.7F, 5.75F, -0.58F);
    }

    private static void addLeg(
        final PartDefinition root, final String name, final int sign, final float x, final float z,
        final float spread
    ) {
        final PartDefinition leg = root.addOrReplaceChild(
            name + "_leg",
            CubeListBuilder.create().texOffs(THIGH, 32).mirror(sign < 0)
                .addBox(sign < 0 ? -5.0F : 0.0F, -1.0F, -1.5F, 5.0F, 2.0F, 3.0F),
            PartPose.offsetAndRotation(sign * x, 18.75F, z, 0.0F, sign * spread, 0.0F)
        );
        final PartDefinition shin = leg.addOrReplaceChild(
            name + "_shin",
            CubeListBuilder.create().texOffs(SHIN, 32).addBox(-1.0F, -0.25F, -1.0F, 2.0F, 4.0F, 2.0F),
            PartPose.offsetAndRotation(sign * 4.25F, 0.0F, 0.0F, 0.0F, 0.0F, -sign * 0.29F)
        );
        shin.addOrReplaceChild(
            name + "_hook",
            CubeListBuilder.create().texOffs(HOOK, 32).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 3.4F, 0.0F, 0.0F, 0.0F, sign * 0.63F)
        );
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float feed = state.feed;
        final float phase = state.walkAnimationPos * 1.04F;
        final float stride = state.walkAnimationSpeed * (1.0F - feed);
        final float swing = Mth.sin(phase) * 0.32F * stride;
        final float lift = Mth.cos(phase) * 0.22F * stride;
        // The two tripods alternate support. Only lift feet on the return half of the stroke.
        moveLeg(leftFrontLeg, 1, swing, lift);
        moveLeg(rightMidLeg, -1, swing, lift);
        moveLeg(leftRearLeg, 1, swing, lift);
        moveLeg(rightFrontLeg, -1, -swing, -lift);
        moveLeg(leftMidLeg, 1, -swing, -lift);
        moveLeg(rightRearLeg, -1, -swing, -lift);

        final float pulse = Mth.sin(state.ageInTicks * 0.19F);
        final float bite = Mth.sin(state.ageInTicks * 0.72F);
        head.yRot = Math.clamp(state.yRot * Mth.DEG_TO_RAD, -0.55F, 0.55F) * (1.0F - feed);
        head.xRot = Mth.lerp(feed, Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.4F, 0.45F), 0.47F);
        head.y += (0.78F + bite * 0.16F) * feed;
        leftAntenna.yRot += 0.15F * pulse;
        rightAntenna.yRot -= 0.15F * Mth.sin(state.ageInTicks * 0.19F - 1.4F);
        leftPalp.yRot += feed * (0.18F + 0.22F * bite);
        rightPalp.yRot -= feed * (0.18F + 0.22F * bite);
        abdomenFront.y += pulse * 0.12F;
        abdomenFront.xRot += (0.12F + Math.min(state.nourishment, 4) * 0.025F) * feed;
        abdomenMid.yRot += pulse * 0.045F;
        abdomenRear.yRot += Mth.sin(state.ageInTicks * 0.19F - 0.9F) * 0.07F;
    }

    private static void moveLeg(final ModelPart leg, final int side, final float swing, final float lift) {
        leg.yRot += side * swing;
        leg.zRot -= side * Math.max(0.0F, lift);
    }

    public static void extractRenderState(final ParasyticLouseEntity entity, final State state, final float partialTicks) {
        state.phase = entity.presentationPhase();
        state.feeding = state.phase == Phase.FEED;
        state.nourishment = entity.presentationNourishment();
        state.feed = FEED.sample(entity, partialTicks, state.feeding);
    }

    public static final class State extends LivingEntityRenderState {
        public Phase phase = Phase.FREE;
        public boolean feeding;
        public int nourishment;
        public float feed;
    }
}
