package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.infernal.HellhoundEntity;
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

/** Amphibious Seawolf. Wild and cured animals share one skeleton and keep the old save ID. */
public final class HellhoundModel extends EntityModel<HellhoundModel.State> {
    public static final int TEXTURE_WIDTH = 128;
    public static final int TEXTURE_HEIGHT = 96;

    private static final PoseBlend WARN = new PoseBlend(5.0F);
    private static final PoseBlend BITE = new PoseBlend(2.0F);
    private static final PoseBlend RETREAT = new PoseBlend(6.0F);
    private static final PoseBlend SWIM = new PoseBlend(9.0F);
    private static final PoseBlend SIT = new PoseBlend(7.0F);

    private final ModelPart torso, head, jaw, collar, dorsal;
    private final ModelPart leftEar, rightEar, leftGill, rightGill;
    private final ModelPart tail, brush, stem, fluke;
    private final Leg leftFore, rightFore, leftHind, rightHind;

    public HellhoundModel(final ModelPart root) {
        super(root);
        torso = root.getChild("torso");
        head = torso.getChild("head");
        jaw = head.getChild("jaw");
        leftEar = head.getChild("left_ear");
        rightEar = head.getChild("right_ear");
        leftGill = head.getChild("left_gill");
        rightGill = head.getChild("right_gill");
        collar = torso.getChild("collar");
        dorsal = torso.getChild("dorsal");
        tail = torso.getChild("tail");
        brush = tail.getChild("brush");
        stem = brush.getChild("stem");
        fluke = stem.getChild("fluke");
        leftFore = new Leg(root.getChild("left_fore"));
        rightFore = new Leg(root.getChild("right_fore"));
        leftHind = new Leg(root.getChild("left_hind"));
        rightHind = new Leg(root.getChild("right_hind"));
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        // Rotate around the shoulder so the rump can lower without sliding the front paws.
        final PartDefinition torso = root.addOrReplaceChild("torso", CubeListBuilder.create()
            .texOffs(0, 20).addBox(-4, -4, -3, 8, 8, 10)
            .texOffs(38, 20).addBox(-3, -3, 4, 6, 6, 10)
            .texOffs(72, 20).addBox(-4, -3.5F, -4.2F, 8, 7, 4, new CubeDeformation(0.16F)),
            PartPose.offset(0, 12.6F, -5));
        final PartDefinition collar = torso.addOrReplaceChild("collar", CubeListBuilder.create()
            .texOffs(98, 20).addBox(-4, -3.5F, -1, 8, 7, 2, new CubeDeformation(0.24F)),
            PartPose.offset(0, 0, -3.06F));
        collar.addOrReplaceChild("tag", CubeListBuilder.create().texOffs(98, 30).addBox(-1, -1, -0.58F, 2, 2, 1),
            PartPose.offsetAndRotation(0, 3.9F, -1.42F, 0, 0, Mth.PI * 0.25F));
        torso.addOrReplaceChild("dorsal", CubeListBuilder.create()
            .texOffs(56, 42).addBox(-0.5F, -3.34F, -0.8F, 1, 4, 6)
            .texOffs(72, 42).addBox(-0.5F, -4.4F, 3.06F, 1, 2, 3, new CubeDeformation(-0.06F)),
            PartPose.offsetAndRotation(0, -2.79F, 5.8F, -0.41F, 0, 0));

        final PartDefinition head = torso.addOrReplaceChild("head", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-4, -3, -4, 8, 7, 7)
            .texOffs(32, 0).addBox(-2, 0, -8, 4, 2, 4), PartPose.offset(0, -3.26F, -4.49F));
        head.addOrReplaceChild("jaw", CubeListBuilder.create()
            .texOffs(50, 0).addBox(-2, 0, -4, 4, 1, 4, new CubeDeformation(-0.025F)),
            PartPose.offset(0, 1.96F, -4));
        for (final int side : new int[]{-1, 1}) {
            final String prefix = side < 0 ? "right_" : "left_";
            head.addOrReplaceChild(prefix + "ear", CubeListBuilder.create()
                .texOffs(68, 0).addBox(-1, -3, -1, 2, 3, 2),
                PartPose.offsetAndRotation(side * 3, -2.91F, 0, -0.13F, 0, side * 0.09F));
            head.addOrReplaceChild(prefix + "gill", CubeListBuilder.create()
                .texOffs(78, 0).addBox(-0.5F, -1.5F, 0, 1, 3, 5),
                PartPose.offsetAndRotation(side * 4, 1.5F, -2, 0.15F, side * 0.314F, 0));
            addLeg(root, prefix + "fore", side, true);
            addLeg(root, prefix + "hind", side, false);
        }
        final PartDefinition tail = torso.addOrReplaceChild("tail", CubeListBuilder.create()
            .texOffs(0, 56).addBox(-2, -2, -0.9F, 4, 4, 5), PartPose.offset(0, -0.6F, 13.27F));
        final PartDefinition brush = tail.addOrReplaceChild("brush", CubeListBuilder.create()
            .texOffs(20, 56).addBox(-1.5F, -1.5F, -0.82F, 3, 3, 5), PartPose.offset(0, 0, 3.7F));
        final PartDefinition stem = brush.addOrReplaceChild("stem", CubeListBuilder.create()
            .texOffs(38, 56).addBox(-1, -1, -0.71F, 2, 2, 4), PartPose.offset(0, 0, 3.84F));
        final var fluke = stem.addOrReplaceChild("fluke", CubeListBuilder.create(), PartPose.offset(0, 0, 2.66F));
        for (final int side : new int[]{-1, 1}) {
            fluke.addOrReplaceChild(side < 0 ? "upper" : "lower", CubeListBuilder.create()
                .texOffs(52, 56).addBox(-0.5F, -1.5F, -0.85F, 1, 3, 5, new CubeDeformation(side * 0.04F, 0, 0))
                .texOffs(66, 56).addBox(-0.5F, side * 0.54F - 1, 3.51F, 1, 2, 3, new CubeDeformation(-0.08F)),
                PartPose.offsetAndRotation(0, side * 0.4F, 0, -side * 0.54F, 0, 0));
        }
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void addLeg(final PartDefinition root, final String name, final int side, final boolean front) {
        final var upper = root.addOrReplaceChild(name, CubeListBuilder.create()
            .texOffs(front ? 0 : 14, 42).addBox(-1.5F, -0.25F, front ? -1.5F : -2, 3, 5, front ? 3 : 4),
            PartPose.offset(side * 2.33F, 13.54F, front ? -5.7F : 5.68F));
        final var lower = upper.addOrReplaceChild("wrist", CubeListBuilder.create()
            .texOffs(30, 42).addBox(-1, -0.55F, -1, 2, 5, 2),
            PartPose.offset(0, 4.42F, 0));
        lower.addOrReplaceChild("paw", CubeListBuilder.create()
            .texOffs(40, 42).addBox(-1.5F, 0, -2.62F, 3, 2, 4),
            PartPose.offset(0, 4.25F, 0));
        if (front) {
            upper.addOrReplaceChild("fin", CubeListBuilder.create()
                .texOffs(82, 42).addBox(-0.5F, -1.5F, 0, 1, 3, 4),
                PartPose.offsetAndRotation(1.17F * side, 2.93F, 0.35F, -0.23F, side * 0.46F, 0));
        }
    }

    private record Leg(ModelPart upper, ModelPart wrist, ModelPart paw) {
        private Leg(final ModelPart upper) {
            this(upper, upper.getChild("wrist"), upper.getChild("wrist").getChild("paw"));
        }

        private void pose(final boolean front, final float stride, final float phase, final float drive,
            final float swim, final float sit) {
            StridePose.step(upper, wrist, paw, stride, drive * 2.6F, 2, !front);
            final float stroke = (0.12F + drive * 0.45F) * Mth.sin(phase);
            final float follow = (0.12F + drive * 0.32F) * Mth.sin(phase - 0.81F);
            upper.y -= 1.9F * swim * (1 - swim);
            upper.xRot = Mth.lerp(swim, upper.xRot, front ? 0.21F + stroke : 1.14F + stroke * 0.51F);
            wrist.xRot = Mth.lerp(swim, wrist.xRot, front ? 0.76F - follow : 0.22F + follow * 0.54F);
            paw.xRot = Mth.lerp(swim, paw.xRot, front ? 0.25F + follow : 0.17F);
            if (!front) {
                upper.y += 6.32F * sit;
                upper.z -= 0.65F * sit;
                upper.xRot = Mth.lerp(sit, upper.xRot, -1.23F);
                wrist.xRot = Mth.lerp(sit, wrist.xRot, 2.63F);
                paw.xRot = Mth.lerp(sit, paw.xRot, -1.40F);
            }
        }
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float swim = state.swim;
        final float sit = state.sit * (1 - swim);
        final float drive = Math.clamp(state.walkAnimationSpeed, 0, 1) * (1 - state.sit);
        final float stride = state.walkAnimationPos * 0.79F;
        final float time = state.ageInTicks * 0.135F;
        final float phase = time + stride * 0.68F;
        final float breath = Mth.sin(time);
        final float warning = state.warn;
        final float bite = state.bite;
        root().y -= swim * (1.1F + 0.24F * breath);
        leftFore.pose(true, stride, phase, drive, swim, sit);
        rightFore.pose(true, stride + Mth.PI, phase + Mth.PI, drive, swim, sit);
        leftHind.pose(false, stride + Mth.PI, phase + Mth.PI, drive, swim, sit);
        rightHind.pose(false, stride, phase, drive, swim, sit);
        collar.visible = state.tame;
        torso.y += 0.09F * breath + Mth.cos(stride * 2) * drive * 0.13F * (1 - swim) + 1.27F * sit;
        torso.xRot = -0.48F * sit + swim * 0.04F * Mth.sin(phase) + 0.067F * warning;
        torso.zRot = swim * 0.064F * Mth.sin(phase - 0.5F);
        head.yRot = Math.clamp(state.yRot * Mth.DEG_TO_RAD, -0.95F, 0.95F);
        head.xRot = Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.49F, 0.61F) - torso.xRot
            + 0.029F * breath + 0.12F * warning - 0.15F * bite;
        head.zRot = state.sit * 0.09F * Mth.sin(time * 0.49F);
        head.y += 0.38F * warning + 0.37F * bite + 0.53F * swim;
        head.z -= 1.24F * bite + 0.24F * swim;
        jaw.xRot = 0.012F * (1 + breath) + 0.21F * warning + 0.45F * bite + drive * 0.08F;
        final float ear = 0.16F * warning - 0.66F * state.retreat - 0.27F * bite - 0.51F * swim;
        leftEar.xRot += ear + 0.066F * Mth.sin(time * 1.74F);
        rightEar.xRot += ear + 0.066F * Mth.sin(time * 1.74F - 1.17F);
        final float flare = warning * 0.32F - state.retreat * 0.16F + 0.073F * Mth.sin(phase - 1);
        leftGill.yRot += flare;
        rightGill.yRot -= flare;
        dorsal.zRot += 0.12F * swim * Mth.sin(phase - 0.6F);

        // Let the brush curl upward on land, then flatten into a travelling lateral stroke.
        final float swing = 0.13F + 0.13F * swim + drive * 0.14F + 0.06F * state.retreat;
        final float wag = state.tame ? (0.29F - 0.17F * sit) * Mth.sin(time * 2.41F) * (1 - swim) : 0;
        tail.yRot = 0.6F * swing * Mth.sin(phase) + wag + sit * 0.79F;
        brush.yRot = 0.84F * swing * Mth.sin(phase - 0.87F) + wag * 0.43F + sit * 0.53F;
        stem.yRot = swing * Mth.sin(phase - 1.74F) + sit * 0.39F;
        fluke.yRot = 1.17F * swing * Mth.sin(phase - 2.63F);
        tail.xRot = (0.42F + 0.24F * warning) * (1 - swim) + 0.052F * Mth.cos(phase) - sit * 0.34F;
        brush.xRot = -0.38F * (1 - swim) + 0.105F * Mth.cos(phase - 0.96F) + sit * 0.69F;
        stem.xRot = -0.35F * (1 - swim) + 0.109F * Mth.cos(phase - 1.83F) + sit * 0.57F;
        fluke.xRot = 0.16F * Mth.cos(phase - 2.78F);
        fluke.zRot = 0.21F * Mth.sin(phase - 2.3F) + 1.31F * sit;
    }

    public static void extractRenderState(final HellhoundEntity entity, final State state, final float partialTicks) {
        state.swim = SWIM.sample(entity, partialTicks, entity.isInWater());
        state.tame = entity.isTameSeawolf();
        state.sit = SIT.sample(entity, partialTicks, entity.isSeawolfSitting());
        state.warn = WARN.sample(entity, partialTicks, entity.presentationWarning());
        state.bite = BITE.sample(entity, partialTicks, entity.presentationBiting());
        state.retreat = RETREAT.sample(entity, partialTicks, entity.presentationRetreating());
    }

    public static final class State extends LivingEntityRenderState {
        public boolean tame;
        public float sit;
        public float swim;
        public float warn;
        public float bite;
        public float retreat;
    }
}
