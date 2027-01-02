package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.spirit.BansheeEntity;
import com.kadamitas.warlockery.entity.spirit.BansheeRules.Mode;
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

/** A mourning spirit with a side-swept fringe and a trailing, articulated fall of hair. */
public final class BansheeModel extends EntityModel<BansheeModel.State> {
    public static final int TEXTURE_WIDTH = 384;
    public static final int TEXTURE_HEIGHT = 96;

    private static final PoseBlend WAIL = new PoseBlend(6.0F);

    private final ModelPart head;
    private final ModelPart mouth;
    private final ModelPart lipColor;
    private final ModelPart hairLeft;
    private final ModelPart hairRight;
    private final ModelPart eyes;
    private final ModelPart shoulderYoke;
    private final ModelPart bodice;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightHand;
    private final ModelPart leftHand;
    private final ModelPart dress;
    private final ModelPart veilLeft;
    private final ModelPart veilRight;
    private final ModelPart bellLowerMass;
    private final Lock rightLock;
    private final Lock leftLock;
    private final Lock hairBack;
    private final ModelPart train;

    public BansheeModel(final ModelPart root) {
        super(root);
        head = root.getChild("face_head");
        final ModelPart face = head.getChild("face");
        eyes = face.getChild("eyes");
        mouth = face.getChild("lips");
        lipColor = face.getChild("lip_color");
        hairLeft = head.getChild("left_fringe");
        hairRight = head.getChild("right_fringe");
        shoulderYoke = root.getChild("shoulder_yoke");
        bodice = shoulderYoke.getChild("bodice");
        rightArm = root.getChild("right_arm");
        leftArm = root.getChild("left_arm");
        rightHand = rightArm.getChild("right_hand");
        leftHand = leftArm.getChild("left_hand");
        dress = root.getChild("layered_dress");
        veilLeft = dress.getChild("veil_left");
        veilRight = dress.getChild("veil_right");
        bellLowerMass = dress.getChild("bell_lower_mass");
        rightLock = Lock.back(head.getChild("right_cascade"));
        leftLock = Lock.back(head.getChild("left_cascade"));
        hairBack = Lock.back(head.getChild("center_cascade"));
        train = bellLowerMass.getChild("spectral_train");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();

        final PartDefinition head = root.addOrReplaceChild(
            "face_head", CubeListBuilder.create(), PartPose.offset(0.0F, -0.45F, 0.0F)
        );
        // Two texels per unit leave room for a fine lash line and a separate iris highlight.
        final PartDefinition face = head.addOrReplaceChild(
            "face", CubeListBuilder.create().texOffs(0, 64).addBox(-8, -16, -7, 16, 16, 14),
            PartPose.ZERO.scaled(0.5F)
        );
        face.addOrReplaceChild("eyes", CubeListBuilder.create().texOffs(64, 64)
            .addBox(-7, -1.5F, -0.5F, 14, 3, 1, new CubeDeformation(0, 0, -0.46F)),
            PartPose.offset(0, -6.5F, -7.015F));
        face.addOrReplaceChild("lips", CubeListBuilder.create().texOffs(96, 64)
            .addBox(-2, -2, -0.5F, 4, 4, 1, new CubeDeformation(0, 0, -0.425F)),
            PartPose.offset(0, -2.6F, -7.025F));

        face.addOrReplaceChild("lip_color", CubeListBuilder.create().texOffs(111, 64)
            .addBox(-2, -0.5F, -0.5F, 4, 1, 1, new CubeDeformation(0, 0, -0.46F)),
            PartPose.offset(0, -2.6F, -7.09F));

        // A high side part, two swept bangs and a small moonstone above the temple.
        head.addOrReplaceChild("crown", CubeListBuilder.create()
            .texOffs(128, 64).addBox(-4.55F, -8.4F, -3.75F, 9, 2, 8)
            .texOffs(128, 75).addBox(-3.85F, -8.95F, -3.2F, 8, 1, 7)
            .texOffs(192, 64).addBox(-4.53F, -7.35F, -2.95F, 2, 6, 7)
            .texOffs(192, 64).mirror().addBox(2.51F, -7.35F, -2.95F, 2, 6, 7)
            .texOffs(192, 78).addBox(-3.99F, -7.65F, 2.54F, 8, 6, 2), PartPose.ZERO);
        head.addOrReplaceChild("sweep", CubeListBuilder.create()
            .texOffs(128, 84).addBox(-5.8F, -0.9F, -1.0F, 6, 2, 2)
            .texOffs(128, 89).addBox(-4.8F, 0.28F, -0.8F, 4, 1, 1),
            PartPose.offsetAndRotation(1.6F, -8.0F, -3.55F, 0, 0, -0.43F));
        head.addOrReplaceChild("temple", CubeListBuilder.create()
            .texOffs(128, 84).mirror().addBox(-0.3F, -1.0F, -1.0F, 4, 2, 2),
            PartPose.offsetAndRotation(1.18F, -7.95F, -3.44F, 0, 0, 0.66F));
        head.addOrReplaceChild("moonstone", CubeListBuilder.create()
            .texOffs(128, 32).addBox(-1, -1, -0.35F, 2, 2, 1, new CubeDeformation(-0.13F))
            .texOffs(192, 32).addBox(-0.5F, -0.5F, -0.48F, 1, 1, 1)
            .texOffs(320, 32).addBox(-0.5F, 0.65F, -0.24F, 1, 1, 1, new CubeDeformation(-0.2F)),
            PartPose.offsetAndRotation(3.91F, -5.81F, -4.14F, 0, 0, 0.78F));

        addFringe(head, "right_fringe", -1);
        addFringe(head, "left_fringe", 1);
        addCascade(head, "right_cascade", -1);
        addCascade(head, "center_cascade", 0);
        addCascade(head, "left_cascade", 1);

        final PartDefinition shoulderYoke = root.addOrReplaceChild(
            "shoulder_yoke",
            CubeListBuilder.create()
                .texOffs(320, 0).addBox(-5.0F, 0.0F, -2.0F, 10.0F, 2.0F, 4.0F)
                .texOffs(0, 16).addBox(-1.5F, -2.0F, -1.5F, 3.0F, 2.0F, 3.0F),
            PartPose.ZERO
        );
        shoulderYoke.addOrReplaceChild(
            "bodice",
            CubeListBuilder.create()
                .texOffs(0, 32).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 7.0F, 4.0F, new CubeDeformation(-0.05F))
                .texOffs(64, 32).addBox(-3.0F, 6.8F, -2.0F, 6.0F, 2.0F, 4.0F)
                .texOffs(128, 32).addBox(-3.0F, 5.85F, -2.0F, 6.0F, 2.0F, 4.0F, new CubeDeformation(0.18F)),
            PartPose.offset(0.0F, 1.6F, 0.0F)
        );

        final PartDefinition rightArm = root.addOrReplaceChild(
            "right_arm",
            CubeListBuilder.create()
                .texOffs(0, 32).addBox(-2.0F, 0.0F, -1.5F, 3.0F, 4.0F, 3.0F)
                .texOffs(0, 16).addBox(-1.5F, 4.0F, -1.0F, 2.0F, 6.0F, 2.0F),
            PartPose.offsetAndRotation(-5.0F, 1.0F, 0.0F, -0.04F, 0.0F, 0.08F)
        );
        rightArm.addOrReplaceChild(
            "right_hand",
            CubeListBuilder.create().texOffs(192, 0)
                .addBox(-1.5F, 0.0F, -1.0F, 2.0F, 3.0F, 2.0F),
            PartPose.offset(0.0F, 9.7F, 0.0F)
        );
        final PartDefinition leftArm = root.addOrReplaceChild(
            "left_arm",
            CubeListBuilder.create()
                .texOffs(0, 32).mirror().addBox(-1.0F, 0.0F, -1.5F, 3.0F, 4.0F, 3.0F)
                .texOffs(0, 16).mirror().addBox(-0.5F, 4.0F, -1.0F, 2.0F, 6.0F, 2.0F),
            PartPose.offsetAndRotation(5.0F, 1.0F, 0.0F, 0.04F, 0.0F, -0.08F)
        );
        leftArm.addOrReplaceChild(
            "left_hand",
            CubeListBuilder.create().texOffs(192, 0).mirror()
                .addBox(-0.5F, 0.0F, -1.0F, 2.0F, 3.0F, 2.0F),
            PartPose.offset(0.0F, 9.7F, 0.0F)
        );

        final PartDefinition dress = root.addOrReplaceChild(
            "layered_dress",
            CubeListBuilder.create().texOffs(128, 32).addBox(-3.0F, 0.0F, -2.0F, 6.0F, 2.0F, 4.0F, new CubeDeformation(0.2F)),
            PartPose.offset(0.0F, 8.8F, 0.0F)
        );
        dress.addOrReplaceChild(
            "upper_skirt",
            CubeListBuilder.create().texOffs(0, 32).addBox(-4.0F, 0.0F, -2.5F, 8.0F, 5.0F, 5.0F),
            PartPose.offset(0.0F, 1.5F, 0.0F)
        );
        dress.addOrReplaceChild(
            "veil_left",
            CubeListBuilder.create().texOffs(192, 32)
                .addBox(-1.0F, 0.0F, -1.0F, 1.0F, 10.0F, 2.0F),
            PartPose.offsetAndRotation(-3.48F, 1.45F, 1.45F, 0.19F, 0.0F, 0.24F)
        );
        dress.addOrReplaceChild(
            "veil_right",
            CubeListBuilder.create().texOffs(192, 32).mirror()
                .addBox(0.0F, 0.0F, -1.0F, 1.0F, 10.0F, 2.0F),
            PartPose.offsetAndRotation(3.48F, 1.45F, 1.45F, 0.19F, 0.0F, -0.24F)
        );
        final PartDefinition bellLowerMass = dress.addOrReplaceChild(
            "bell_lower_mass",
            CubeListBuilder.create().texOffs(64, 32).addBox(-5.0F, 0.0F, -3.0F, 10.0F, 5.0F, 6.0F),
            PartPose.offset(0.0F, 5.8F, 0.0F)
        );
        bellLowerMass.addOrReplaceChild(
            "spectral_train",
            CubeListBuilder.create()
                .texOffs(320, 0).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 5.0F, 4.0F)
                .texOffs(0, 32).addBox(-4.75F, 0.0F, -1.5F, 2.0F, 3.0F, 3.0F)
                .texOffs(0, 32).addBox(2.75F, 0.0F, -1.5F, 2.0F, 3.0F, 3.0F),
            PartPose.offsetAndRotation(0.0F, 4.0F, 0.5F, 0.65F, 0.0F, 0.0F)
        );
        rightArm.addOrReplaceChild(
            "right_cuff",
            CubeListBuilder.create().texOffs(192, 32).addBox(-1.5F, -0.5F, -1.5F, 3.0F, 1.0F, 3.0F, new CubeDeformation(-0.12F)),
            PartPose.offset(-0.5F, 8.8F, 0.0F)
        );
        dress.addOrReplaceChild(
            "right_fold",
            CubeListBuilder.create()
                .texOffs(256, 0).addBox(-1.0F, 0.0F, -0.5F, 2.0F, 4.0F, 1.0F)
                .texOffs(192, 0).addBox(-0.5F, 3.7F, -0.55F, 1.0F, 4.0F, 1.0F),
            PartPose.offsetAndRotation(-2.6F, 1.4F, -2.38F, -0.15F, 0.0F, 0.15F)
        );
        bellLowerMass.addOrReplaceChild(
            "right_shred",
            CubeListBuilder.create()
                .texOffs(256, 0).addBox(-1.0F, 0.0F, -1.5F, 2.0F, 4.0F, 3.0F)
                .texOffs(192, 0).addBox(-0.5F, 3.65F, -0.5F, 1.0F, 3.0F, 1.0F),
            PartPose.offsetAndRotation(-4.4F, 2.2F, 0.4F, 0.46F, 0.0F, 0.32F)
        );
        leftArm.addOrReplaceChild(
            "left_cuff",
            CubeListBuilder.create().texOffs(192, 32).addBox(-1.5F, -0.5F, -1.5F, 3.0F, 1.0F, 3.0F, new CubeDeformation(-0.12F)),
            PartPose.offset(0.5F, 8.8F, 0.0F)
        );
        dress.addOrReplaceChild(
            "left_fold",
            CubeListBuilder.create()
                .texOffs(256, 0).addBox(-1.0F, 0.0F, -0.5F, 2.0F, 4.0F, 1.0F)
                .texOffs(192, 0).addBox(-0.5F, 3.7F, -0.55F, 1.0F, 4.0F, 1.0F),
            PartPose.offsetAndRotation(2.6F, 1.4F, -2.38F, -0.15F, 0.0F, -0.15F)
        );
        bellLowerMass.addOrReplaceChild(
            "left_shred",
            CubeListBuilder.create()
                .texOffs(256, 0).addBox(-1.0F, 0.0F, -1.5F, 2.0F, 4.0F, 3.0F)
                .texOffs(192, 0).addBox(-0.5F, 3.65F, -0.5F, 1.0F, 3.0F, 1.0F),
            PartPose.offsetAndRotation(4.4F, 2.2F, 0.4F, 0.46F, 0.0F, -0.32F)
        );
        shoulderYoke.addOrReplaceChild(
            "mourning_brooch",
            CubeListBuilder.create().texOffs(256, 32).addBox(-1.0F, -1.0F, -0.5F, 2.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 2.6F, -2.18F, 0.0F, 0.0F, 0.7854F)
        );
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    // Each length overlaps the next pivot so the wave remains continuous at full extension.
    private static void addFringe(final PartDefinition head, final String name, final int side) {
        final boolean longSide = side < 0;
        final PartDefinition root = head.addOrReplaceChild(name, CubeListBuilder.create()
            .texOffs(128, 64).addBox(-1, -0.75F, -1, 2, 6, 2, new CubeDeformation(-0.07F)),
            PartPose.offsetAndRotation(side * 3.93F, -5.93F, -3.18F, -0.255F, 0, -side * 0.15F));
        final PartDefinition curl = root.addOrReplaceChild("curl", CubeListBuilder.create()
            .texOffs(256, 64).addBox(-1, -0.4F, -1, 2, longSide ? 6 : 5, 2, new CubeDeformation(-0.16F)),
            PartPose.offsetAndRotation(0, 4.85F, 0, 0.24F, 0, side * (longSide ? 0.45F : 0.33F)));
        final float length = longSide ? 5.05F : 4.05F;
        curl.addOrReplaceChild("tip", CubeListBuilder.create()
            .texOffs(320, 64).addBox(-1, -0.6F, -1, 2, longSide ? 5 : 4, 2, new CubeDeformation(-0.38F))
            .texOffs(320, 76).addBox(-0.5F, longSide ? 3.64F : 2.64F, -0.48F, 1, 2, 1, new CubeDeformation(-0.16F)),
            PartPose.offsetAndRotation(0, length, 0, 0.055F, 0, -side * 0.71F));
    }

    private static void addCascade(final PartDefinition head, final String name, final int side) {
        final boolean center = side == 0;
        final int width = center ? 5 : 4;
        final PartDefinition root = head.addOrReplaceChild(name, CubeListBuilder.create()
            .texOffs(center ? 192 : 128, 64).addBox(-width * 0.5F, -1.4F, -1.5F, width, 7, 3),
            PartPose.offsetAndRotation(3.08F * side, -4.15F, center ? 3.92F : 2.63F,
                center ? 0.25F : 0.44F, 0, -side * 0.58F));
        final PartDefinition wave = root.addOrReplaceChild("wave", CubeListBuilder.create()
            .texOffs(256, 64).addBox(-width * 0.5F, -0.54F, -1.5F, width, 6, 3, new CubeDeformation(-0.06F)),
            PartPose.offsetAndRotation(0, 5.02F, 0, center ? 0.36F : 0.18F, 0, side * 0.42F));
        final PartDefinition curl = wave.addOrReplaceChild("curl", CubeListBuilder.create()
            .texOffs(256, 77).addBox(-width * 0.5F, -0.78F, -1.0F, width, 5, 2, new CubeDeformation(-0.10F))
            .texOffs(256, 77).addBox(-width * 0.5F + 0.53F, 3.82F, -0.87F, width - 1, 2, 2),
            PartPose.offsetAndRotation(0, 4.88F, 0, -0.63F, 0, side * 0.43F));
        if (!center) {
            final PartDefinition wisp = root.addOrReplaceChild("wisp", CubeListBuilder.create()
                .texOffs(128, 64).addBox(-1, -0.95F, -1, 2, 7, 2, new CubeDeformation(-0.12F)),
                PartPose.offsetAndRotation(side * 1.34F, 3.24F, 0.03F, 0.29F, 0, side * 0.16F));
            wisp.addOrReplaceChild("tail", CubeListBuilder.create()
                .texOffs(256, 64).addBox(-0.5F, -0.55F, -1, 1, 5, 2)
                .texOffs(320, 64).addBox(-0.48F, 4.05F, -0.55F, 1, 3, 1),
                PartPose.offsetAndRotation(0, 5.36F, 0, -0.25F, 0, side * 0.46F));
        }
        final int length = center ? 6 : (side > 0 ? 4 : 3);
        curl.addOrReplaceChild("tip", CubeListBuilder.create()
            .texOffs(320, 64).addBox(-1.5F, -0.56F, -1, 3, length, 2, new CubeDeformation(-0.24F))
            .texOffs(320, 76).addBox(-1, length - 1.0F, -0.52F, 2, 2, 1)
            .texOffs(320, 76).addBox(-0.63F, length + 0.67F, -0.55F, 1, 2, 1),
            PartPose.offsetAndRotation(0, 5.21F, 0, 0.46F, 0, -side * 0.71F));
    }

    private record Lock(ModelPart root, ModelPart wave, ModelPart curl, ModelPart tip) {
        private static Lock back(final ModelPart root) {
            final ModelPart wave = root.getChild("wave");
            final ModelPart curl = wave.getChild("curl");
            return new Lock(root, wave, curl, curl.getChild("tip"));
        }

        private void flow(final int side, final float time, final float lift, final float wail, final float pitch) {
            final float phase = time + side * 0.55F;
            root.xRot += lift + 0.063F * Mth.sin(phase) - pitch * 0.86F;
            root.zRot += 0.11F * Mth.cos(phase) - side * 0.27F * wail;
            if (side != 0) {
                final ModelPart wisp = root.getChild("wisp");
                wisp.zRot += 0.14F * Mth.cos(phase - 1.0F) - side * 0.19F * wail;
                wisp.getChild("tail").zRot += 0.24F * Mth.cos(phase - 1.85F);
                wisp.getChild("tail").xRot += 0.25F * Mth.sin(phase - 1.85F);
            }
            wave.xRot += 0.13F * Mth.sin(phase - 0.82F) + lift * 0.28F;
            wave.zRot += 0.13F * Mth.cos(phase - 0.82F) + side * 0.08F * wail;
            curl.xRot += 0.16F * Mth.sin(phase - 1.64F);
            curl.zRot += 0.14F * Mth.cos(phase - 1.64F);
            tip.xRot += 0.23F * Mth.sin(phase - 2.46F);
            tip.zRot += 0.19F * Mth.cos(phase - 2.46F);
        }
    }

    private static void swayFringe(final ModelPart strand, final int side, final float phase,
                                   final float pitch, final float wail) {
        strand.xRot -= pitch * 0.76F;
        strand.zRot += 0.064F * Mth.sin(phase) - side * 0.10F * wail;
        final ModelPart curl = strand.getChild("curl");
        curl.xRot += 0.07F * Mth.sin(phase - 0.6F);
        curl.zRot += 0.13F * Mth.sin(phase - 0.9F) - side * 0.10F * wail;
        final ModelPart tip = curl.getChild("tip");
        tip.xRot += 0.12F * Mth.cos(phase - 1.8F) + wail * 0.28F;
        tip.zRot += 0.19F * Mth.sin(phase - 1.8F);
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float age = state.ageInTicks;
        final float wail = state.actionWeight;
        final float drift = age * 0.12F;
        final float speed = Math.min(state.walkAnimationSpeed, 1.0F);
        root().y -= 0.56F + 0.42F * Mth.sin(drift) + wail * 0.44F;
        head.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD, -0.74F, 0.74F);
        head.xRot += Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.42F, 0.5F) - 0.24F * wail;
        final float gust = speed * 0.24F + 0.18F * wail;
        final float lift = speed * 0.29F + 0.38F * wail;
        final float time = age * 0.104F;
        rightLock.flow(-1, time, lift, wail, head.xRot);
        hairBack.flow(0, time, lift, wail, head.xRot);
        leftLock.flow(1, time, lift, wail, head.xRot);
        swayFringe(hairLeft, 1, time, head.xRot, wail);
        swayFringe(hairRight, -1, time - 0.92F, head.xRot, wail);

        // Briefly lower the upper lashes. Keep the face still and the eyes open during a cry.
        final float blink = (1.0F - wail) * Math.max(0.0F, 1.0F - Math.abs(age % 83.0F - 28.0F) * 0.56F);
        eyes.yScale = 1.0F - 0.86F * blink;
        eyes.y += 1.05F * blink;
        lipColor.xScale = 0.85F;
        lipColor.yScale = Math.max(0.01F, 0.88F - 3.5F * wail);
        lipColor.visible = wail < 0.25F;
        mouth.xScale = 0.81F + 0.17F * wail;
        mouth.yScale = 0.19F + wail * (0.78F + 0.05F * Mth.sin(age * 0.56F));
        mouth.y -= 0.27F * wail;

        shoulderYoke.zRot += 0.025F * Mth.sin(drift);
        bodice.zRot -= 0.015F * Mth.sin(drift);
        dress.zRot -= 0.045F * Mth.sin(drift - 0.5F);
        dress.xRot += speed * 0.16F;
        veilLeft.zRot += gust + 0.08F * Mth.sin(drift - 1.0F);
        veilRight.zRot -= gust + 0.08F * Mth.sin(drift - 1.4F);
        bellLowerMass.xRot += 0.035F * Mth.cos(drift - 1.1F);
        train.xRot += 0.15F * Mth.sin(drift - 1.6F) + gust;
        train.zRot += 0.08F * Mth.cos(drift);

        final float sweep = Mth.cos(state.walkAnimationPos * 0.45F) * speed * 0.18F;
        final float reach = wail * 0.83F + 0.16F + 0.06F * Mth.sin(drift);
        rightArm.zRot += reach + wail * 0.22F;
        leftArm.zRot -= reach;
        rightArm.xRot += sweep - wail * 0.86F;
        leftArm.xRot -= sweep + wail * 0.67F;
        rightHand.xRot -= wail * 0.44F;
        rightHand.zRot -= wail * 0.26F + 0.12F;
        leftHand.zRot += wail * 0.36F + 0.12F;
    }

    public static void extractRenderState(final BansheeEntity entity, final State state, final float partialTicks) {
        state.activity = entity.presentationActivity();
        state.pulseSequence = entity.presentationPulseSequence();
        state.wailing = state.activity == Mode.LAMENT || state.activity == Mode.WARNING;
        state.actionWeight = WAIL.sample(entity, partialTicks, state.wailing);
    }

    public static final class State extends LivingEntityRenderState {
        public Mode activity = Mode.VIGIL;
        public int pulseSequence;
        public boolean wailing;
        public float actionWeight;
    }
}
