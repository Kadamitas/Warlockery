package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.boss.BossPose;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class DemonModel extends EntityModel<DemonModel.State> {
    public static final int TEXTURE_WIDTH = 160;
    public static final int TEXTURE_HEIGHT = 80;

    private static final PoseBlend GUARD = new PoseBlend(5.0F);

    // The third atlas row holds the shared fin, horn and claw materials.
    private static final int INK = 0;
    private static final int INDIGO = 16;
    private static final int REEF = 32;
    private static final int JADE = 48;
    private static final int FOAM = 64;
    private static final int PEARL = 80;
    private static final int GOLD = 96;
    private static final int MOUTH = 112;
    private static final int CHIN = 128;

    private final ModelPart torso;
    private final ModelPart head;
    private final ModelPart jaw;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private final ModelPart rightWing;
    private final ModelPart leftWing;
    private final ModelPart sash;

    public DemonModel(final ModelPart root) {
        super(root);
        torso = root.getChild("torso");
        head = torso.getChild("head");
        jaw = head.getChild("jaw");
        rightArm = torso.getChild("right_arm");
        leftArm = torso.getChild("left_arm");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
        rightWing = torso.getChild("right_wing");
        leftWing = torso.getChild("left_wing");
        sash = torso.getChild("sash");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition torso = root.addOrReplaceChild(
            "torso",
            CubeListBuilder.create()
                .texOffs(32, 0).addBox(-5.5F, -4.5F, -3.5F, 11, 5, 7)
                .texOffs(70, 0).addBox(-4, -1, -3, 8, 7, 6)
                .texOffs(96, 16).addBox(-4.5F, 4, -3.5F, 9, 2, 7)
                .texOffs(GOLD, 32).addBox(-1.5F, 4, -4, 3, 2, 1),
            PartPose.offsetAndRotation(0, 8, 0, 0.08F, 0, 0)
        );
        torso.addOrReplaceChild(
            "sash",
            CubeListBuilder.create().texOffs(128, 16).addBox(-2, 0, -0.5F, 4, 5, 1),
            PartPose.offsetAndRotation(0, 5.8F, -3.5F, -0.16F, 0, 0)
        );
        final PartDefinition head = torso.addOrReplaceChild(
            "head",
            CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4, -6, -4, 8, 6, 7)
                .texOffs(INK, 32).addBox(-1, -3, -4.5F, 2, 2, 1)
                .texOffs(MOUTH, 32).addBox(-3, -1.5F, -4.3F, 6, 2, 3),
            PartPose.offset(0, -4.6F, -1.1F)
        );
        head.addOrReplaceChild(
            "jaw",
            CubeListBuilder.create()
                .texOffs(100, 0).addBox(-3, 0, -3.5F, 6, 2, 4)
                .texOffs(CHIN, 32).addBox(-1.5F, 1.5F, -3, 3, 1, 2),
            PartPose.offset(0, -0.5F, -1)
        );
        torso.addOrReplaceChild(
            "dorsal_fin",
            CubeListBuilder.create().texOffs(72, 48).addBox(0, -4, 0, 0, 9, 6),
            PartPose.offset(0, 0, 3)
        );
        addSide(root, torso, head, "right", -1);
        addSide(root, torso, head, "left", 1);
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void addSide(
        final PartDefinition root, final PartDefinition torso, final PartDefinition head,
        final String side, final int sign
    ) {
        final boolean mirror = sign < 0;
        head.addOrReplaceChild(
            side + "_brow",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(INDIGO, 32).addBox(-1.8F, -0.55F, -0.6F, 3.6F, 1, 1)
                .texOffs(FOAM, 32).addBox(-1.15F, 0.42F, -0.41F, 2.3F, 0.95F, 1),
            PartPose.offsetAndRotation(sign * 2, -3.85F, -4.1F, 0, 0, -sign * 0.26F)
        );
        head.addOrReplaceChild(
            side + "_fang",
            CubeListBuilder.create().texOffs(PEARL, 32).addBox(-0.5F, 0, -0.5F, 1, 1.85F, 1),
            PartPose.offsetAndRotation(sign * 2.35F, -1.6F, -4.4F, 0, 0, sign * 0.18F)
        );
        final PartDefinition horn = head.addOrReplaceChild(
            side + "_reef_horn",
            CubeListBuilder.create()
                .texOffs(INDIGO, 32).addBox(-1.5F, -2, -1.5F, 3, 2.5F, 3)
                .texOffs(REEF, 32).addBox(-1.15F, -5.2F, -1.15F, 2.3F, 3.4F, 2.3F)
                .texOffs(GOLD, 32).addBox(-1.26F, -2.55F, -1.26F, 2.52F, 0.65F, 2.52F),
            PartPose.offsetAndRotation(sign * 2.9F, -5, -0.5F, -0.45F, 0, sign * 0.83F)
        );
        horn.addOrReplaceChild(
            "hook",
            CubeListBuilder.create()
                .texOffs(JADE, 32).addBox(-0.9F, -3.2F, -0.9F, 1.8F, 3.6F, 1.8F)
                .texOffs(FOAM, 32).addBox(-0.5F, -5, -0.5F, 1, 2, 1),
            PartPose.offsetAndRotation(0, -4.75F, 0, 0.24F, 0, -sign * 1.15F)
        );
        head.addOrReplaceChild(
            side + "_gill",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(48, 48).addBox(mirror ? -5 : 0, -3, 0, 5, 6, 0),
            PartPose.offsetAndRotation(sign * 3.7F, -2.6F, -1, 0, -sign * 0.68F, 0)
        );
        final PartDefinition arm = torso.addOrReplaceChild(
            side + "_arm",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(48, 16).addBox(-2.5F, -1.8F, -2.5F, 5, 7, 5),
            PartPose.offsetAndRotation(sign * 7, -2.6F, 0, 0, 0, -sign * 0.12F)
        );
        final PartDefinition forearm = arm.addOrReplaceChild(
            "forearm",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(72, 16).addBox(-2.5F, -0.5F, -2.5F, 5, 6, 5)
                .texOffs(INDIGO, 32).addBox(-2, 5, -2.1F, 4, 2, 4)
                .texOffs(60, 48).addBox(mirror ? -5.5F : 1.5F, -2, 0, 4, 7, 0),
            PartPose.offsetAndRotation(0, 5, 0, -0.25F, 0, sign * 0.07F)
        );
        for (int digit = -1; digit <= 1; digit++) {
            forearm.addOrReplaceChild(
                "claw_" + (digit + 1),
                CubeListBuilder.create()
                    .texOffs(INK, 32).addBox(-0.55F, 0, -0.5F, 1.1F, 1.55F, 1)
                    .texOffs(FOAM, 32).addBox(-0.45F, 1.45F, -0.38F, 0.9F, 1, 0.8F),
                PartPose.offsetAndRotation(digit * 1.45F, 6.5F, -1.3F, 0.3F, 0, sign * 0.12F)
            );
        }
        final PartDefinition leg = root.addOrReplaceChild(
            side + "_leg",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(0, 16).addBox(-2.5F, -1, -2.5F, 5, 9, 5),
            PartPose.offsetAndRotation(sign * 2.6F, 14, 0, 0, 0, -sign * 0.06F)
        );
        leg.addOrReplaceChild(
            "foot",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(24, 16).addBox(-2.5F, -1, -4, 5, 3, 6),
            PartPose.offsetAndRotation(0, 8, 0, 0, -sign * 0.12F, sign * 0.06F)
        );
        // Both sides of the membrane share a continuous pattern across the folding joint.
        final PartDefinition wing = torso.addOrReplaceChild(
            side + "_wing",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(0, 48).addBox(mirror ? -12 : 0, -10, 0, 12, 20, 0)
                .texOffs(INDIGO, 32).addBox(mirror ? -3 : 0, -1, -1, 3, 6, 2),
            PartPose.offsetAndRotation(sign * 2, -1, 3.3F, 0, -sign * 0.53F, sign * 0.11F)
                .scaled(1.12F, 1, 1)
        );
        wing.addOrReplaceChild(
            "tip",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(24, 48).addBox(mirror ? -12 : 0, -10, 0, 12, 20, 0),
            PartPose.offsetAndRotation(sign * 12, 0, 0, 0, -sign * 0.32F, 0)
        );
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float time = state.ageInTicks;
        final float pace = state.walkAnimationPos * 0.6662F;
        // Drive off the right foot, then catch the five-tick rush with the left.
        final var push = BossFootwork.step(state.pose, -15, -8, -1, 7);
        final var catchStep = BossFootwork.step(state.pose, -5, 5, 12, 21);
        final var jab = BossFootwork.step(state.swing, 0, 0.38F, 0.62F, 1);
        final float committed = Math.max(state.pose.weight(), Math.max(push.plant(), catchStep.plant()));
        final float strikeStep = (1 - committed) * jab.plant();
        final float stride = Math.clamp(state.walkAnimationSpeed, 0, 1) * (1 - committed) * (1 - strikeStep);
        final float step = Mth.cos(pace) * stride;
        final float breath = Mth.sin(time * 0.1F);
        final float strike = Math.clamp(state.attackProgress, 0, 1) * (1 - committed);
        final float guard = state.guard * (1 - state.pose.weight());

        head.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD, -1.05F, 1.05F);
        head.xRot += Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.6F, 0.6F) - 0.08F;
        jaw.xRot += strike * 0.38F + guard * 0.09F + breath * 0.035F;
        final float flare = 0.2F * guard + 0.22F * strike + 0.06F * breath;
        head.getChild("left_gill").yRot += flare;
        head.getChild("right_gill").yRot -= flare;
        torso.yRot += step * 0.09F - strike * 0.16F;
        torso.xRot += strike * 0.12F + guard * 0.06F + breath * 0.02F;
        sash.xRot -= Math.abs(step) * 0.56F + guard * 0.08F;
        final float swing = Mth.sin(pace) * stride;
        final float liftRight = 1.8F * push.lift() + 1.5F * Math.max(0, swing);
        final float liftLeft = 2.15F * catchStep.lift() + jab.lift() * (1 - committed)
            + 1.5F * Math.max(0, -swing);
        placeFoot(rightLeg, step * 0.82F + 0.42F * push.plant(), liftRight,
            0.2F * step + 0.08F * push.lift());
        placeFoot(leftLeg, -step * 0.82F - 0.54F * catchStep.plant() - 0.26F * strikeStep, liftLeft,
            -0.2F * step - 0.11F * catchStep.lift());
        torso.x += 0.66F * push.lift() - 0.56F * catchStep.lift() + 0.33F * strikeStep;
        torso.z -= 0.9F * strikeStep;
        rightArm.xRot -= step * 0.48F + strike * 1.14F + guard * 0.39F + breath * 0.04F;
        leftArm.xRot += step * 0.48F - strike * 0.58F - guard * 0.39F - breath * 0.04F;
        rightArm.yRot -= strike * 0.4F;
        leftArm.yRot += strike * 0.35F;
        final float bend = Mth.sin(pace) * stride * 0.1F;
        rightArm.getChild("forearm").xRot -= strike * 0.18F + guard * 0.18F + bend;
        leftArm.getChild("forearm").xRot -= strike * 0.26F + guard * 0.18F - bend;

        final float spread = 0.22F * guard + 0.15F * strike;
        final float wave = time * 0.13F;
        final float sweep = spread + 0.07F * Mth.sin(wave);
        final float curl = 0.6F * spread + 0.15F * Mth.sin(wave - 1.2F);
        leftWing.yRot += sweep;
        rightWing.yRot -= sweep;
        leftWing.getChild("tip").yRot += curl;
        rightWing.getChild("tip").yRot -= curl;
        leftWing.zRot -= flare * 0.55F;
        rightWing.zRot += flare * 0.55F;
        if (state.pose.active()) rush(state.pose);
    }

    // A rigid eight-unit leg. Compensate for the arc at the hip, keeping the sole at the
    // intended height even when the leg is splayed and the toes point out.
    private static void placeFoot(final ModelPart leg, final float angle, final float lift, final float toe) {
        final ModelPart foot = leg.getChild("foot");
        final float shorten = 8 * (1 - Mth.cos(angle));
        leg.x -= shorten * Mth.sin(leg.zRot);
        leg.y += shorten * Mth.cos(leg.zRot) - lift;
        leg.xRot = angle;
        final var orientation = new Quaternionf().rotationX(-angle).rotateZ(foot.zRot)
            .rotateY(foot.yRot).rotateX(toe).getEulerAnglesZYX(new Vector3f());
        foot.setRotation(orientation.x, orientation.y, orientation.z);
    }

    private void rush(final BossPose pose) {
        final float crouch = TideMotion.gather(pose);
        final float launch = TideMotion.impact(pose);
        final float brake = TideMotion.settle(pose);
        // Load the trailing shoulder, snap one talon past the face, then plant the other foot.
        torso.y += 1.2F * crouch + 0.7F * brake;
        torso.z -= 0.42F * crouch + 3.15F * launch + 2.15F * brake;
        torso.x += 0.74F * brake - 0.64F * crouch;
        torso.xRot += 0.28F * crouch + 0.46F * launch + 0.22F * brake;
        torso.yRot += 0.41F * crouch - 0.36F * launch - 0.18F * brake;
        head.yRot -= 0.34F * crouch - 0.31F * launch - 0.16F * brake;
        head.xRot -= 0.22F * crouch + 0.44F * launch;
        jaw.xRot += 0.22F * crouch + 0.63F * launch + 0.16F * brake;
        head.getChild("right_gill").yRot -= 0.38F * pose.weight();
        head.getChild("left_gill").yRot += 0.38F * pose.weight();
        rightArm.xRot += 0.58F * crouch - 1.83F * launch - 0.92F * brake;
        leftArm.xRot -= 1.28F * crouch + 0.28F * launch - 0.42F * brake;
        rightArm.zRot += 0.42F * crouch + 0.20F * brake;
        leftArm.zRot -= 0.52F * launch;
        rightArm.getChild("forearm").xRot -= 0.85F * crouch - 0.14F * launch;
        leftArm.getChild("forearm").xRot -= 0.30F * crouch + 0.28F * brake;
        final float fan = 0.53F * crouch - 0.61F * launch - 0.22F * brake;
        leftWing.yRot += fan;
        rightWing.yRot -= fan;
        leftWing.getChild("tip").yRot += 0.29F * crouch - 0.24F * brake;
        rightWing.getChild("tip").yRot -= 0.29F * crouch - 0.24F * brake;
        sash.xRot += 0.74F * launch + 0.24F * brake;
    }

    public static void extractRenderState(
        final InfernalHierarchyEntity entity,
        final State state,
        final float partialTicks
    ) {
        state.pose = entity.bossAction().pose(partialTicks);
        state.aggressive = entity.isAggressive();
        state.guard = GUARD.sample(entity, partialTicks, state.aggressive);
        state.swing = entity.getSwingAnimation(partialTicks);
        state.attackProgress = Mth.sin(state.swing * Mth.PI);
    }

    public static final class State extends LivingEntityRenderState {
        public BossPose pose = BossPose.IDLE;
        public float guard;
        public float swing;
        public float attackProgress;
        public boolean aggressive;
    }
}
