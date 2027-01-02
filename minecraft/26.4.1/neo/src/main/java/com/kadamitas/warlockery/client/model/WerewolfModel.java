package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.lycan.LycanPackRules.ActionKind;
import com.kadamitas.warlockery.entity.lycan.WerewolfEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.VillagerDataHolderRenderState;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.animal.wolf.WolfVariant;
import net.minecraft.world.entity.animal.wolf.WolfVariants;
import net.minecraft.world.entity.npc.villager.VillagerData;
import org.jspecify.annotations.Nullable;

/** Shared lycan anatomy and upright pose for mob and player werewolves. */
public final class WerewolfModel extends EntityModel<WerewolfModel.State> {
    public static final int TEXTURE_WIDTH = 192;
    public static final int TEXTURE_HEIGHT = 64;

    private static final PoseBlend POUNCE = new PoseBlend(4.0F);
    private static final PoseBlend SNARL = new PoseBlend(5.0F);

    private final ModelPart head;
    private final ModelPart chest;
    private final ModelPart leftArm;
    private final ModelPart rightArm;
    private final ModelPart leftForearm;
    private final ModelPart rightForearm;
    private final ModelPart leftHand;
    private final ModelPart rightHand;
    private final ModelPart leftLeg;
    private final ModelPart rightLeg;
    private final ModelPart leftShin;
    private final ModelPart rightShin;
    private final ModelPart leftFoot;
    private final ModelPart rightFoot;
    private final ModelPart jaw;
    private final ModelPart leftEar;
    private final ModelPart rightEar;
    private final ModelPart tail;
    private final ModelPart tailMid;

    public WerewolfModel(final ModelPart root) {
        super(root);
        chest = root.getChild("chest");
        head = chest.getChild("neck").getChild("head");
        leftArm = root.getChild("left_arm");
        rightArm = root.getChild("right_arm");
        leftForearm = leftArm.getChild("left_forearm");
        rightForearm = rightArm.getChild("right_forearm");
        leftHand = leftForearm.getChild("left_hand");
        rightHand = rightForearm.getChild("right_hand");
        leftLeg = root.getChild("left_leg");
        rightLeg = root.getChild("right_leg");
        leftShin = leftLeg.getChild("left_shin");
        rightShin = rightLeg.getChild("right_shin");
        leftFoot = leftShin.getChild("left_foot");
        rightFoot = rightShin.getChild("right_foot");
        jaw = head.getChild("lower_jaw");
        leftEar = head.getChild("left_ear");
        rightEar = head.getChild("right_ear");
        tail = root.getChild("tail");
        tailMid = tail.getChild("tail_mid");
    }

    /** The lower half of the limb tile carries the coat-specific paw markings. */
    enum Pelt {
        DARK(0, 0), COAT(32, 0), SHADE(64, 0), PAW(64, 16), LIGHT(96, 0), MUZZLE(128, 0), CLAW(160, 0),
        NOSE(0, 32), EYE(32, 32), PUPIL(64, 32), INNER_EAR(96, 32), MOUTH(128, 32), FANG(160, 32);

        private final int u;
        private final int v;

        Pelt(final int u, final int v) {
            this.u = u;
            this.v = v;
        }

        CubeListBuilder box(final float width, final float height, final float depth) {
            return box(0.0F, 0.0F, 0.0F, width, height, depth);
        }

        // Round the UV dimensions to whole texels while keeping the authored center and size.
        CubeListBuilder box(
            final float x, final float y, final float z, final float width, final float height, final float depth
        ) {
            final int w = Math.max(1, Math.round(width));
            final int h = Math.max(1, Math.round(height));
            final int d = Math.max(1, Math.round(depth));
            return CubeListBuilder.create().texOffs(u, v).addBox(x - w * 0.5F, y - h * 0.5F, z - d * 0.5F, w, h, d,
                new CubeDeformation((width - w) * 0.5F, (height - h) * 0.5F, (depth - d) * 0.5F));
        }
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("pelvis", Pelt.SHADE.box(7.5F, 4.3F, 5.2F), PartPose.offset(0.0F, 13.7F, 0.8F));
        final PartDefinition chest = root.addOrReplaceChild("chest", Pelt.COAT.box(9.6F, 8.0F, 6.0F),
            PartPose.offset(0.0F, 7.0F, -0.19F));
        chest.addOrReplaceChild("waist", Pelt.SHADE.box(7.4F, 4.3F, 4.96F), PartPose.offset(0.0F, 5.16F, -0.2F));
        chest.addOrReplaceChild("belly", Pelt.LIGHT.box(4.82F, 5.72F, 1.18F),
            PartPose.offsetAndRotation(0.0F, 3.57F, -2.84F, 0.0F, 0.0F, 0.0F));
        chest.addOrReplaceChild("bib", Pelt.LIGHT.box(5.76F, 6.6F, 1.40F),
            PartPose.offsetAndRotation(0.0F, -0.63F, -2.93F, 0.0F, 0.0F, 0.0F));
        chest.addOrReplaceChild("throat_tuft", Pelt.LIGHT.box(3.98F, 3.8F, 1.18F),
            PartPose.offsetAndRotation(0.0F, -2.49F, -3.53F, 0.13F, 0.0F, 0.0F));
        final PartDefinition neck = chest.addOrReplaceChild("neck", Pelt.SHADE.box(0.0F, -1.2F, 0.0F, 5.65F, 5.62F, 5.3F),
            PartPose.offset(0.0F, -3.42F, -1.21F));
        neck.addOrReplaceChild("throat", Pelt.LIGHT.box(4.56F, 4.04F, 1.74F),
            PartPose.offsetAndRotation(0.0F, -1.24F, -2.5F, 0.06F, 0.0F, 0.0F));
        neck.addOrReplaceChild("hackles", Pelt.COAT.box(7.06F, 6.8F, 4.22F),
            PartPose.offsetAndRotation(0.0F, -0.84F, 1.91F, 0.47F, 0.0F, 0.0F));
        final PartDefinition head = neck.addOrReplaceChild("head", Pelt.COAT.box(0.0F, -3.05F, 0.0F, 8.0F, 7.46F, 6.5F),
            PartPose.offset(0.0F, -3.21F, -1.91F));
        head.addOrReplaceChild("bridge", Pelt.COAT.box(3.94F, 1.93F, 4.66F),
            PartPose.offsetAndRotation(0.0F, -1.56F, -5.03F, 0.03F, 0.0F, 0.0F));
        head.addOrReplaceChild("muzzle", Pelt.MUZZLE.box(4.08F, 1.88F, 4.9F),
            PartPose.offset(0.0F, -0.65F, -5.18F));
        head.addOrReplaceChild("nose", Pelt.NOSE.box(2.26F, 1.85F, 1.37F),
            PartPose.offset(0.0F, -1.60F, -7.18F));
        head.addOrReplaceChild("mouth", Pelt.MOUTH.box(3.94F, 0.6F, 4.51F),
            PartPose.offset(0.0F, 0.36F, -5.21F));
        head.addOrReplaceChild("lower_jaw", Pelt.LIGHT.box(0.0F, 0.4F, -2.26F, 3.95F, 1.11F, 4.92F),
            PartPose.offsetAndRotation(0.0F, 0.45F, -2.63F, 0.03F, 0.0F, 0.0F));

        for (final int side : new int[] {-1, 1}) {
            final String prefix = side > 0 ? "left_" : "right_";
            face(head, side, prefix);
            chest.addOrReplaceChild(prefix + "ruff", Pelt.LIGHT.box(2.38F, 4.42F, 1.52F),
                PartPose.offsetAndRotation(side * 2.27F, -2.23F, -3.12F, 0.10F, -side * 0.19F, side * 0.4F));
            neck.addOrReplaceChild(prefix + "mane", Pelt.COAT.box(3.65F, 4.96F, 5.62F),
                PartPose.offsetAndRotation(side * 3.17F, 0.12F, 0.77F, 0.22F, -side * 0.16F, -side * 0.52F));
            limbs(root, side, prefix);
        }
        final PartDefinition tail = root.addOrReplaceChild("tail", Pelt.SHADE.box(0.0F, 0.0F, 2.0F, 2.58F, 2.74F, 5.0F),
            PartPose.offsetAndRotation(0.0F, 12.91F, 2.8F, -0.64F, 0.0F, 0.0F));
        final PartDefinition mid = tail.addOrReplaceChild("tail_mid", Pelt.COAT.box(0.0F, 0.0F, 2.3F, 3.43F, 3.86F, 5.42F),
            PartPose.offsetAndRotation(0.0F, 0.0F, 3.36F, -0.09F, 0.21F, 0.0F));
        mid.addOrReplaceChild("tip", Pelt.LIGHT.box(0.0F, 0.0F, 1.3F, 2.26F, 2.44F, 3.6F),
            PartPose.offsetAndRotation(0.0F, 0.0F, 4.46F, 0.49F, -0.18F, 0.0F));
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void face(final PartDefinition head, final int side, final String prefix) {
        final PartDefinition ear = head.addOrReplaceChild(prefix + "ear", Pelt.SHADE.box(0.0F, -0.83F, 0.0F, 2.68F, 2.48F, 1.72F),
            PartPose.offsetAndRotation(side * 2.64F, -6.42F, 0.36F, -0.06F, -side * 0.08F, side * 0.06F));
        ear.addOrReplaceChild("point", Pelt.DARK.box(2.64F, 0.82F, 1.68F),
            PartPose.offset(0.0F, -2.42F, 0.0F));
        ear.addOrReplaceChild("inner_ear", Pelt.INNER_EAR.box(1.62F, 1.39F, 0.31F),
            PartPose.offset(0.0F, -1.04F, -0.82F));
        head.addOrReplaceChild(prefix + "brow", Pelt.SHADE.box(2.64F, 0.81F, 0.61F),
            PartPose.offsetAndRotation(side * 2.52F, -4.77F, -3.21F, 0.0F, 0.0F, -side * 0.12F));
        final PartDefinition eye = head.addOrReplaceChild(prefix + "eye", Pelt.EYE.box(2.31F, 1.38F, 0.44F),
            PartPose.offset(side * 2.51F, -3.53F, -3.22F));
        eye.addOrReplaceChild("pupil", Pelt.PUPIL.box(1.21F, 1.38F, 0.32F),
            PartPose.offset(-side * 0.45F, 0.0F, -0.15F));
        head.addOrReplaceChild(prefix + "cheek", Pelt.LIGHT.box(2.12F, 2.89F, 2.05F),
            PartPose.offsetAndRotation(side * 2.96F, -1.32F, -2.32F, 0.0F, 0.0F, -side * 0.04F));
        head.addOrReplaceChild(prefix + "whisker_tuft", Pelt.LIGHT.box(2.31F, 3.32F, 2.53F),
            PartPose.offsetAndRotation(side * 3.12F, -1.15F, -0.64F, 0.21F, -side * 0.075F, -side * 0.12F));
        head.addOrReplaceChild(prefix + "fang", Pelt.FANG.box(0.61F, 1.44F, 0.81F),
            PartPose.offsetAndRotation(side * 1.72F, 0.54F, -6.84F, 0.08F, 0.0F, side * 0.1F));
    }

    private static void limbs(final PartDefinition root, final int side, final String prefix) {
        final PartDefinition arm = root.addOrReplaceChild(prefix + "arm", Pelt.COAT.box(side * 1.4F, 1.8F, 0.0F, 3.64F, 6.7F, 4.1F),
            PartPose.offsetAndRotation(side * 4.45F, 5.12F, -0.63F, 0.0F, -side * 0.13F, -side * 0.16F));
        final PartDefinition forearm = arm.addOrReplaceChild(prefix + "forearm", Pelt.SHADE.box(0.0F, 2.29F, 0.0F, 3.18F, 5.28F, 3.52F),
            PartPose.offsetAndRotation(side * 1.38F, 4.55F, 0.0F, 0.0F, side * 0.19F, side * 0.21F));
        final PartDefinition hand = forearm.addOrReplaceChild(prefix + "hand", Pelt.PAW.box(0.0F, 1.0F, 0.0F, 3.3F, 2.83F, 2.73F),
            PartPose.offsetAndRotation(0.0F, 4.53F, 0.0F, 0.25F, side * 0.43F, 0.0F));
        hand.addOrReplaceChild("thumb", Pelt.PAW.box(1.13F, 1.92F, 1.58F),
            PartPose.offsetAndRotation(-side * 1.52F, 1.07F, -0.64F, -0.42F, 0.0F, side * 0.24F));
        final PartDefinition thigh = root.addOrReplaceChild(prefix + "leg",
            Pelt.COAT.box(side * 0.9F, 2.01F, 0.0F, 3.91F, 6.45F, 4.6F), PartPose.offset(side * 2.2F, 14.65F, 0.6F));
        final PartDefinition shin = thigh.addOrReplaceChild(prefix + "shin",
            Pelt.SHADE.box(side * 0.78F, 1.57F, 0.0F, 2.84F, 3.98F, 3.36F), PartPose.offset(side * 0.2F, 5.0F, 0.0F));
        final PartDefinition foot = shin.addOrReplaceChild(prefix + "foot", Pelt.PAW.box(side * 0.78F, 0.85F, -0.84F, 3.9F, 2.3F, 5.2F),
            PartPose.offset(0.0F, 3.0F, 0.0F));
        for (int i = -1; i <= 1; ++i) {
            hand.addOrReplaceChild("claw_" + i, Pelt.CLAW.box(0.68F, i == 0 ? 1.58F : 1.23F, 0.78F),
                PartPose.offsetAndRotation(i * 1.08F, 2.65F, -0.94F, -0.52F, 0.0F, 0.0F));
            foot.addOrReplaceChild("claw_" + i, Pelt.CLAW.box(0.8F, 0.8F, i == 0 ? 1.46F : 1.12F),
                PartPose.offset(side * 0.78F + i * 1.21F, 1.42F, -3.47F));
        }
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        poseUpperBody(state, chest, head, leftArm, rightArm, leftForearm, rightForearm);
        poseLegs(state, leftLeg, leftShin, leftFoot, rightLeg, rightShin, rightFoot);
        jaw.xRot += state.snarl * 0.23F + state.pounce * 0.15F;
        final float listen = Mth.sin(state.ageInTicks * 0.15F) * 0.045F;
        leftEar.zRot += listen + state.snarl * 0.23F;
        rightEar.zRot += listen - state.snarl * 0.23F;
        leftHand.zRot -= state.snarl * 0.18F;
        rightHand.zRot += state.snarl * 0.18F;
        final float swish = state.ageInTicks * 0.14F;
        tail.yRot += Mth.sin(swish) * 0.12F;
        tailMid.yRot += Mth.sin(swish - 0.62F) * 0.11F;
        tail.xRot += state.pounce * 0.48F + state.snarl * 0.16F;
    }

    // Both the body and the optional villager clothing use the same animated joints.
    static void poseUpperBody(
        final State state, final ModelPart chest, final ModelPart head,
        final ModelPart leftArm, final ModelPart rightArm, final ModelPart leftForearm, final ModelPart rightForearm
    ) {
        final float phase = state.walkAnimationPos * 0.68F;
        final float stride = Math.clamp(state.walkAnimationSpeed, 0.0F, 1.0F) * (1.0F - state.pounce);
        final float swing = Mth.cos(phase) * stride;
        final float follow = Mth.cos(phase - 0.54F) * stride;
        final float breath = Mth.sin(state.ageInTicks * 0.11F);
        chest.xRot += 0.27F + 0.22F * state.pounce + breath * 0.017F;
        chest.yRot += swing * 0.07F;
        chest.xScale += breath * 0.016F;
        head.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD, -1.0F, 1.0F) - chest.yRot;
        head.xRot += Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.75F, 0.68F) - chest.xRot - state.snarl * 0.11F;
        leftArm.zRot -= 0.018F * breath + 0.11F * state.snarl;
        rightArm.zRot += 0.018F * breath + 0.11F * state.snarl;
        leftArm.xRot += swing * 0.64F + 0.16F - state.pounce;
        rightArm.xRot -= swing * 0.64F - 0.16F + state.pounce;
        leftForearm.xRot += follow * 0.2F - 0.72F - state.snarl * 0.16F;
        rightForearm.xRot -= follow * 0.2F + 0.72F + state.snarl * 0.16F;
    }

    static void poseLegs(
        final State state, final ModelPart leftLeg, final ModelPart leftShin, final ModelPart leftFoot,
        final ModelPart rightLeg, final ModelPart rightShin, final ModelPart rightFoot
    ) {
        final float stride = state.walkAnimationPos * 0.68F;
        final float reach = Math.clamp(state.walkAnimationSpeed, 0.0F, 1.0F) * 2.98F * (1.0F - state.pounce);
        StridePose.step(leftLeg, leftShin, leftFoot, stride + Mth.PI, reach, 2.0F, true);
        StridePose.step(rightLeg, rightShin, rightFoot, stride, reach, 2.0F, true);
        leftLeg.xRot += state.pounce * 0.62F;
        rightLeg.xRot += state.pounce * 0.73F;
        leftFoot.xRot -= state.pounce * 0.5F;
        rightFoot.xRot -= state.pounce * 0.58F;
    }

    /** Anchor a fresh first-person pose at the elbow so the shoulder stays outside the camera. */
    public ModelPart firstPersonArm(final HumanoidArm arm) {
        final ModelPart part = arm == HumanoidArm.RIGHT ? rightForearm : leftForearm;
        for (final ModelPart segment : part.getAllParts()) {
            segment.resetPose();
        }
        part.setPos(0.0F, 0.0F, 0.0F);
        part.xRot = part.yRot = part.zRot = 0.0F;
        // Curl the wrist so the tips of the claws are visible beyond the knuckles.
        final ModelPart paw = arm == HumanoidArm.RIGHT ? rightHand : leftHand;
        paw.xRot = 0.62F;
        return part;
    }

    public static void extractRenderState(final WerewolfEntity entity, final State state, final float partialTicks) {
        state.hunger = entity.presentationHunger();
        state.fear = entity.presentationFear();
        state.pouncing = entity.presentationAction() == ActionKind.POUNCE;
        state.aggressive = entity.isAggressive();
        state.airborne = !entity.onGround();
        state.villagerData = entity.transformedVillagerData().orElse(null);
        state.wolfVariant = entity.wolfVariant().unwrapKey().orElse(WolfVariants.DEFAULT);
        extractPose(entity, state, partialTicks);
    }

    /** The player form and the mob follow the same pose transition timing. */
    public static void extractPose(final Entity entity, final State state, final float partialTicks) {
        state.pounce = POUNCE.sample(entity, partialTicks, state.pouncing);
        state.snarl = SNARL.sample(entity, partialTicks, state.aggressive);
    }

    public static class State extends LivingEntityRenderState
        implements VillagerDataHolderRenderState {
        public float pounce;
        public float snarl;
        public int hunger;
        public int fear;
        public boolean pouncing;
        public boolean aggressive;
        public boolean airborne;
        public @Nullable VillagerData villagerData;
        public ResourceKey<WolfVariant> wolfVariant = WolfVariants.DEFAULT;

        @Override
        public @Nullable VillagerData getVillagerData() {
            return villagerData;
        }
    }
}
