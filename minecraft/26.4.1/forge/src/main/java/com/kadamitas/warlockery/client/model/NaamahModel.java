package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.boss.BossPose;
import com.kadamitas.warlockery.entity.court.NaamahCourtRules.Phase;
import com.kadamitas.warlockery.entity.court.NaamahEntity;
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

public final class NaamahModel extends EntityModel<NaamahModel.State> {
    public static final int TEXTURE_WIDTH = 192;
    public static final int TEXTURE_HEIGHT = 128;

    private static final int FIN_WEB = 112;
    private static final int FIN_RIM = 128;
    private static final int PEARL = 144;
    private static final int PALE_GOLD = 160;
    private static final int ORNAMENT_ROW = 80;

    private static final PoseBlend REFUSAL = new PoseBlend(6.0F);
    private static final PoseBlend SEA = new PoseBlend(8.0F);
    private static final PoseBlend MEND = new PoseBlend(4.0F);

    private final ModelPart train;
    private final ModelPart demonQueen;
    private final ModelPart torso;
    private final ModelPart head;
    private final ModelPart rightHorn;
    private final ModelPart leftHorn;
    private final ModelPart rightFin;
    private final ModelPart leftFin;
    private final ModelPart caudalFin;
    private final ModelPart rightFluke;
    private final ModelPart leftFluke;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightForearm;
    private final ModelPart leftForearm;
    private final ModelPart rightSkirt;
    private final ModelPart leftSkirt;
    private final ModelPart hairMantle;
    private final ModelPart tail;
    private final ModelPart tailTip;
    private final ModelPart throatRuby;
    private final ModelPart rightEye;
    private final ModelPart leftEye;

    public NaamahModel(final ModelPart root) {
        super(root);
        demonQueen = root.getChild("demon_queen");
        torso = demonQueen.getChild("torso");
        head = torso.getChild("head");
        rightHorn = head.getChild("right_horn");
        leftHorn = head.getChild("left_horn");
        rightFin = head.getChild("right_fin");
        leftFin = head.getChild("left_fin");
        rightArm = torso.getChild("right_arm");
        leftArm = torso.getChild("left_arm");
        rightForearm = rightArm.getChild("forearm");
        leftForearm = leftArm.getChild("forearm");
        hairMantle = torso.getChild("hair_mantle");
        throatRuby = torso.getChild("throat_ruby");
        final ModelPart face = head.getChild("face");
        rightEye = face.getChild("right_eye");
        leftEye = face.getChild("left_eye");
        final ModelPart gown = demonQueen.getChild("gown");
        train = gown.getChild("royal_front_panel");
        rightSkirt = gown.getChild("right_skirt");
        leftSkirt = gown.getChild("left_skirt");
        tail = demonQueen.getChild("demon_tail");
        tailTip = tail.getChild("tail_tip");
        caudalFin = tailTip.getChild("caudal_fin");
        rightFluke = caudalFin.getChild("right_fluke");
        leftFluke = caudalFin.getChild("left_fluke");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition queen = root.addOrReplaceChild(
            "demon_queen",
            CubeListBuilder.create(),
            PartPose.offset(0.0F, 4.8F, 0.0F)
        );
        final PartDefinition torso = queen.addOrReplaceChild(
            "torso",
            CubeListBuilder.create()
                .texOffs(0, 18).addBox(-3.5F, -5.0F, -2.0F, 7.0F, 10.0F, 4.0F)
                .texOffs(24, 18).addBox(-4.0F, -4.5F, -2.5F, 8.0F, 2.0F, 5.0F),
            PartPose.ZERO
        );
        torso.addOrReplaceChild(
            "throat_ruby",
            CubeListBuilder.create().texOffs(52, 18).addBox(-0.75F, -0.75F, -0.5F, 1.5F, 1.5F, 1.0F),
            PartPose.offsetAndRotation(0.0F, -3.6F, -2.4F, 0.0F, 0.0F, 0.7853982F)
        );

        torso.addOrReplaceChild(
            "sash",
            CubeListBuilder.create()
                .texOffs(24, 18).addBox(-4.0F, -1.0F, -2.5F, 8.0F, 2.0F, 5.0F)
                .texOffs(30, 55).addBox(-1.5F, -1.0F, -2.8F, 3.0F, 2.0F, 1.0F)
                .texOffs(98, 0).addBox(-0.5F, -0.5F, -3.1F, 1.0F, 1.0F, 1.0F),
            PartPose.offset(0.0F, 3.8F, 0.0F)
        );
        final PartDefinition head = torso.addOrReplaceChild(
            "head",
            CubeListBuilder.create().texOffs(0, 0).addBox(-3.5F, -7.0F, -3.0F, 7.0F, 7.0F, 6.0F),
            PartPose.offset(0.0F, -5.0F, 0.0F)
        );
        final PartDefinition face = head.addOrReplaceChild(
            "face",
            CubeListBuilder.create().texOffs(84, 0).addBox(-2.5F, -2.5F, -0.5F, 5.0F, 5.0F, 1.0F),
            PartPose.offset(0.0F, -3.1F, -3.1F)
        );
        face.addOrReplaceChild(
            "right_eye",
            CubeListBuilder.create().texOffs(98, 0).addBox(-0.5F, -0.5F, -0.4F, 1.0F, 1.0F, 0.8F),
            PartPose.offset(-1.25F, -0.7F, -0.7F)
        );
        face.addOrReplaceChild(
            "left_eye",
            CubeListBuilder.create().texOffs(102, 0).mirror().addBox(-0.5F, -0.5F, -0.4F, 1.0F, 1.0F, 0.8F),
            PartPose.offset(1.25F, -0.7F, -0.7F)
        );
        face.addOrReplaceChild(
            "right_brow",
            CubeListBuilder.create().texOffs(108, 0).addBox(-1.0F, -0.5F, -0.25F, 2.0F, 1.0F, 0.5F),
            PartPose.offsetAndRotation(-1.25F, -1.55F, -0.7F, 0.0F, 0.0F, 0.22F)
        );
        face.addOrReplaceChild(
            "left_brow",
            CubeListBuilder.create().texOffs(108, 0).mirror().addBox(-1.0F, -0.5F, -0.25F, 2.0F, 1.0F, 0.5F),
            PartPose.offsetAndRotation(1.25F, -1.55F, -0.7F, 0.0F, 0.0F, -0.22F)
        );
        face.addOrReplaceChild(
            "nose_ridge",
            CubeListBuilder.create().texOffs(116, 0).addBox(-0.5F, -1.0F, -0.25F, 1.0F, 2.0F, 0.5F),
            PartPose.offset(0.0F, 0.25F, -0.72F)
        );
        face.addOrReplaceChild(
            "severe_mouth",
            CubeListBuilder.create().texOffs(122, 0).addBox(-1.0F, -0.5F, -0.25F, 2.0F, 1.0F, 0.5F),
            PartPose.offset(0.0F, 1.5F, -0.72F)
        );
        head.addOrReplaceChild(
            "hair_crown",
            CubeListBuilder.create().texOffs(28, 0).addBox(-4.0F, -7.5F, -3.3F, 8.0F, 4.0F, 7.0F),
            PartPose.ZERO
        );

        head.addOrReplaceChild(
            "diadem",
            CubeListBuilder.create()
                .texOffs(PALE_GOLD, ORNAMENT_ROW).addBox(-3.5F, -0.34F, -0.35F, 7, 1, 1)
                .texOffs(30, 55).addBox(-1.5F, -1.0F, -0.5F, 3, 2, 1)
                .texOffs(PALE_GOLD, ORNAMENT_ROW).addBox(-0.5F, -3.6F, -0.53F, 1, 3, 1)
                .texOffs(98, 0).addBox(-0.5F, -0.35F, -0.8F, 1, 1, 1),
            PartPose.offset(0.0F, -6.9F, -3.4F)
        );
        head.addOrReplaceChild(
            "crown_pearl",
            CubeListBuilder.create().texOffs(PEARL, ORNAMENT_ROW)
                .addBox(-1, -1, -0.5F, 2, 2, 1, new CubeDeformation(-0.19F)),
            PartPose.offsetAndRotation(0.0F, -10.15F, -3.82F, 0.0F, 0.0F, Mth.PI / 4)
        );
        addHorn(head, "right_horn", -3.1F, false);
        addHorn(head, "left_horn", 3.1F, true);

        addDrape(head, torso, "left", 1);
        addDrape(head, torso, "right", -1);

        final PartDefinition rightArm = torso.addOrReplaceChild(
            "right_arm",
            CubeListBuilder.create().texOffs(0, 36).addBox(-2.5F, -1.0F, -1.5F, 3.0F, 6.0F, 3.0F),
            PartPose.offsetAndRotation(-3.8F, -3.5F, 0.0F, 0.0F, 0.0F, 0.08F)
        );
        final PartDefinition rightForearm = rightArm.addOrReplaceChild(
            "forearm",
            CubeListBuilder.create().texOffs(0, 42).addBox(-1.5F, 0, -1.5F, 3, 5, 3),
            PartPose.offset(-1.0F, 5.0F, 0.0F)
        );
        rightForearm.addOrReplaceChild(
            "right_cuff",
            CubeListBuilder.create()
                .texOffs(14, 36).addBox(-2.0F, -1.0F, -2.0F, 4.0F, 3.0F, 4.0F)
                .texOffs(30, 55).addBox(-1.5F, 1.0F, -2.3F, 3.0F, 1.0F, 1.0F)
                .texOffs(0, 0).addBox(-1.0F, 1.5F, -1.5F, 2.0F, 3.0F, 3.0F),
            PartPose.offset(0, 3.8F, 0)
        );
        final PartDefinition leftArm = torso.addOrReplaceChild(
            "left_arm",
            CubeListBuilder.create().texOffs(0, 36).mirror().addBox(-0.5F, -1.0F, -1.5F, 3.0F, 6.0F, 3.0F),
            PartPose.offsetAndRotation(3.8F, -3.5F, 0.0F, 0.0F, 0.0F, -0.08F)
        );
        final PartDefinition leftForearm = leftArm.addOrReplaceChild(
            "forearm",
            CubeListBuilder.create().texOffs(0, 42).mirror().addBox(-1.5F, 0, -1.5F, 3, 5, 3),
            PartPose.offset(1.0F, 5.0F, 0.0F)
        );
        leftForearm.addOrReplaceChild(
            "left_cuff",
            CubeListBuilder.create().mirror()
                .texOffs(14, 36).addBox(-2.0F, -1.0F, -2.0F, 4.0F, 3.0F, 4.0F)
                .texOffs(30, 55).addBox(-1.5F, 1.0F, -2.3F, 3.0F, 1.0F, 1.0F)
                .texOffs(0, 0).addBox(-1.0F, 1.5F, -1.5F, 2.0F, 3.0F, 3.0F),
            PartPose.offset(0, 3.8F, 0)
        );

        torso.addOrReplaceChild(
            "hair_mantle",
            CubeListBuilder.create().texOffs(0, 75).addBox(-4.0F, 0.0F, -1.0F, 8.0F, 14.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, -9.0F, 2.8F, 0.06F, 0.0F, 0.0F)
        );

        final PartDefinition gown = queen.addOrReplaceChild(
            "gown",
            CubeListBuilder.create()
                .texOffs(32, 36).addBox(-3.5F, -0.3F, -2.5F, 7.0F, 5.0F, 5.0F)
                .texOffs(0, 75).addBox(-3.0F, 3.5F, -1.0F, 6.0F, 10.0F, 2.0F),
            PartPose.offset(0.0F, 5.0F, 0.0F)
        );
        gown.addOrReplaceChild(
            "right_skirt",
            CubeListBuilder.create().texOffs(0, 55).addBox(-3.7F, 0.0F, -2.5F, 4.0F, 10.0F, 5.0F),
            PartPose.offsetAndRotation(-0.1F, 4.0F, 0.0F, 0.04F, 0.0F, 0.16F)
        );
        gown.addOrReplaceChild(
            "left_skirt",
            CubeListBuilder.create().texOffs(0, 55).mirror().addBox(-0.3F, 0.0F, -2.5F, 4.0F, 10.0F, 5.0F),
            PartPose.offsetAndRotation(0.1F, 4.0F, 0.0F, -0.04F, 0.0F, -0.16F)
        );
        gown.addOrReplaceChild(
            "royal_front_panel",
            CubeListBuilder.create()
                .texOffs(0, 75).addBox(-2.0F, -3.9F, -0.5F, 4.0F, 13.0F, 1.0F)
                .texOffs(30, 55).addBox(-0.5F, -3.8F, -0.75F, 1.0F, 10.0F, 1.0F)
                .texOffs(30, 55).addBox(-1.5F, 5.0F, -0.8F, 3.0F, 3.0F, 1.0F)
                .texOffs(98, 0).addBox(-0.5F, 6.0F, -1.0F, 1.0F, 1.0F, 1.0F),
            PartPose.offset(0.0F, 4.0F, -2.8F)
        );

        final PartDefinition tail = queen.addOrReplaceChild(
            "demon_tail",
            CubeListBuilder.create().texOffs(58, 55).addBox(-1.5F, -1.0F, -1.5F, 3.0F, 9.0F, 3.0F),
            PartPose.offsetAndRotation(0.0F, 7.0F, 2.2F, 1.13F, 0.0F, 0.0F)
        );
        final PartDefinition tailTip = tail.addOrReplaceChild(
            "tail_tip",
            CubeListBuilder.create().texOffs(72, 55).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 8.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, 7.0F, 0.0F, 0.94F, 0.0F, 0.0F)
        );
        final PartDefinition fin = tailTip.addOrReplaceChild(
            "caudal_fin", CubeListBuilder.create(),
            PartPose.offsetAndRotation(0.0F, 7.7F, 0.0F, 0.0F, 1.26F, 0.0F)
        );
        fin.addOrReplaceChild(
            "spade",
            CubeListBuilder.create().texOffs(82, 55).addBox(-2.0F, -2.0F, -0.5F, 4.0F, 4.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 1.3F, 0.0F, 0.0F, 0.0F, 0.7853982F)
        );
        addFins(head, fin, "right", -1);
        addFins(head, fin, "left", 1);
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void addFins(
        final PartDefinition head, final PartDefinition fin, final String side, final int sign
    ) {
        // Step the web towards the trailing edge, with a single bright ray along the top.
        final boolean mirrored = sign < 0;
        final CubeDeformation membrane = new CubeDeformation(0.0F, 0.0F, -0.15F);
        head.addOrReplaceChild(
            side + "_fin",
            CubeListBuilder.create().mirror(mirrored)
                .texOffs(FIN_WEB, ORNAMENT_ROW).addBox(mirrored ? -3 : 0, -1.25F, -0.5F, 3, 3, 1, membrane)
                .texOffs(FIN_WEB, ORNAMENT_ROW).addBox(mirrored ? -5 : 3, -1.25F, -0.5F, 2, 2, 1, membrane)
                .texOffs(FIN_RIM, ORNAMENT_ROW).addBox(mirrored ? -6 : 0, -1.73F, -0.51F, 6, 1, 1),
            PartPose.offsetAndRotation(sign * 3.6F, -3.2F, -0.25F, 0.0F, -sign * 0.66F, -sign * 0.42F)
        );
        fin.addOrReplaceChild(
            side + "_fluke",
            CubeListBuilder.create().mirror(mirrored)
                .texOffs(FIN_WEB, ORNAMENT_ROW).addBox(-1.5F, -0.5F, -0.5F, 3, 4, 1, membrane)
                .texOffs(FIN_WEB, ORNAMENT_ROW).addBox(mirrored ? -1.5F : -0.5F, 3.5F, -0.5F, 2, 2, 1, membrane)
                .texOffs(FIN_RIM, ORNAMENT_ROW).addBox(sign * 1.1F - 0.5F, -0.6F, -0.51F, 1, 7, 1),
            PartPose.offsetAndRotation(sign * 0.6F, 0.0F, 0.0F, 0.0F, sign * 0.09F, -sign * 0.54F)
        );
    }

    private static void addDrape(
        final PartDefinition head, final PartDefinition torso, final String side, final int sign
    ) {
        head.addOrReplaceChild(
            side + "_temple",
            CubeListBuilder.create()
                .texOffs(28, 0).addBox(-1.0F, 0.0F, -1.5F, 2.0F, 6.0F, 3.0F)
                .texOffs(30, 55).addBox(-0.5F, 3.0F, -1.9F, 1.0F, 2.0F, 1.0F)
                .texOffs(PEARL, ORNAMENT_ROW).addBox(-0.5F, 4.6F, -2.08F, 1, 1, 1),
            PartPose.offsetAndRotation(3.25F * sign, -5.5F, -1.3F, 0.18F, 0.0F, -sign * 0.08F)
        );
        torso.addOrReplaceChild(
            side + "_mantle",
            CubeListBuilder.create()
                .texOffs(24, 18).addBox(-2.0F, -1.0F, -2.5F, 4.0F, 2.0F, 5.0F)
                .texOffs(30, 55).addBox(-1.5F, 0.1F, -2.8F, 3.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(sign * 4.4F, -4.0F, 0.0F, 0.0F, 0.0F, sign * 0.25F)
        );
        torso.addOrReplaceChild(
            side + "_lapel",
            CubeListBuilder.create().texOffs(24, 18).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 7.0F, 1.0F),
            PartPose.offsetAndRotation(sign * 2.8F, -3.2F, -2.1F, 0.0F, 0.0F, sign * 0.32F)
        );
    }

    private static void addHorn(
        final PartDefinition head,
        final String name,
        final float x,
        final boolean mirror
    ) {
        final float direction = mirror ? 1.0F : -1.0F;
        final PartDefinition horn = head.addOrReplaceChild(
            name,
            CubeListBuilder.create().mirror(mirror)
                .texOffs(60, 0).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                .texOffs(30, 55).addBox(-1.1F, -3.4F, -1.1F, 2.2F, 1.0F, 2.2F),
            PartPose.offsetAndRotation(x, -5.8F, 0.2F, -0.20F, 0.0F, direction * 0.93F)
        );
        final PartDefinition middle = horn.addOrReplaceChild(
            "middle",
            CubeListBuilder.create().texOffs(70, 0).mirror(mirror)
                .addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, -4.5F, 0.0F, 0.05F, 0.0F, -direction * 0.62F)
        );
        // The inner fork stays attached as the horn moves.
        final PartDefinition prong = middle.addOrReplaceChild(
            "coral_fork",
            CubeListBuilder.create().texOffs(PALE_GOLD, ORNAMENT_ROW).mirror(mirror)
                .addBox(-0.5F, -3.55F, -0.5F, 1, 4, 1),
            PartPose.offsetAndRotation(-direction * 0.58F, -0.9F, -0.24F, 0.0F, 0.0F, -direction * 0.96F)
        );
        prong.addOrReplaceChild(
            "bud",
            CubeListBuilder.create().texOffs(FIN_RIM, ORNAMENT_ROW).mirror(mirror)
                .addBox(-0.5F, -1.85F, -0.5F, 1, 2, 1, new CubeDeformation(-0.08F)),
            PartPose.offsetAndRotation(0.0F, -3.2F, 0.0F, 0.0F, 0.0F, direction * 0.72F)
        );
        middle.addOrReplaceChild(
            "tip",
            CubeListBuilder.create().texOffs(80, 0).mirror(mirror)
                .addBox(-0.5F, -4.0F, -0.5F, 1.0F, 4.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, -4.5F, 0.0F, 0.08F, 0.0F, -direction * 0.72F)
        );
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        head.yRot = Math.clamp(state.yRot * Mth.DEG_TO_RAD * 0.82F, -1.1F, 1.1F);
        head.xRot = Math.clamp(state.xRot * Mth.DEG_TO_RAD * 0.88F, -0.58F, 0.62F);
        final float time = state.ageInTicks;
        final float poise = Mth.sin(time * 0.07F);
        demonQueen.y += poise * 0.10F;
        hairMantle.xRot += poise * 0.035F;
        tail.yRot += Mth.sin(time * 0.09F) * 0.18F;
        tailTip.zRot += Mth.sin(time * 0.09F - 0.7F) * 0.24F;
        tailTip.xRot += Mth.sin(time * 0.07F - 0.8F) * 0.12F;
        rightHorn.zRot -= poise * 0.012F;
        leftHorn.zRot += poise * 0.012F;

        final float pace = state.walkAnimationPos * 0.58F;
        final float stride = Math.min(state.walkAnimationSpeed, 1.0F) * 0.34F * (1 - state.pose.weight());
        rightArm.xRot += Mth.cos(pace + Mth.PI) * stride * 0.45F;
        leftArm.xRot += Mth.cos(pace) * stride * 0.45F;
        rightSkirt.xRot += Mth.cos(pace + Mth.PI) * stride * 0.24F;
        leftSkirt.xRot += Mth.cos(pace) * stride * 0.24F;

        train.xRot -= stride * 0.32F;
        train.zRot += Mth.sin(pace - 0.42F) * stride * 0.12F;
        hairMantle.xRot += stride * 0.38F;
        rightArm.xRot -= 0.13F + poise * 0.045F;
        leftArm.xRot -= 0.13F + poise * 0.045F;

        rightForearm.xRot -= 0.12F + poise * 0.04F;
        leftForearm.xRot -= 0.12F - poise * 0.04F;
        if (state.pose.active()) cast(state.pose);
        head.xRot -= state.refusal * 0.12F;
        rightArm.zRot += state.refusal * 0.18F;
        leftArm.zRot -= state.refusal * 0.18F;
        demonQueen.y -= state.buoyancy * (0.3F + poise * 0.16F);
        tail.xRot += state.buoyancy * 0.18F;
        final float current = time * 0.18F;
        final float fold = state.buoyancy * (0.13F + 0.08F * Mth.sin(current));
        rightFin.yRot += fold;
        leftFin.yRot -= fold;
        final float fan = state.buoyancy * 0.14F * Mth.sin(current - 1.1F);
        rightFluke.zRot += fan;
        leftFluke.zRot -= fan;
        caudalFin.yRot += (0.10F + 0.14F * state.buoyancy) * Mth.sin(current - 1.6F);
        tailTip.xRot += state.buoyancy * 0.15F * Mth.sin(current - 0.64F);
        final float pulse = state.mending * (0.25F + Mth.sin(time * 0.24F) * 0.10F);
        throatRuby.z -= pulse;
        rightEye.z -= pulse * 0.35F;
        leftEye.z -= pulse * 0.35F;
    }

    private void cast(final BossPose pose) {
        final float gather = TideMotion.gather(pose);
        final float hit = TideMotion.impact(pose);
        final float drift = TideMotion.settle(pose);
        throatRuby.z -= 0.42F * gather + 0.73F * hit;
        hairMantle.xRot += 0.16F * gather + 0.33F * hit + 0.23F * drift;
        rightFin.yRot -= 0.25F * pose.weight();
        leftFin.yRot += 0.25F * pose.weight();
        switch (pose.move()) {
            case NAAMAH_TIDE -> {
                // Gather the current between the palms and fan it out.
                torso.xRot += 0.27F * hit + 0.11F * drift - 0.11F * gather;
                head.xRot -= 0.15F * hit;
                final float raise = 0.59F * gather + 1.55F * hit + 0.66F * drift;
                final float open = 1.1F * hit + 0.84F * drift - 0.11F * gather;
                rightArm.xRot -= raise;
                leftArm.xRot -= raise;
                rightArm.yRot += open;
                leftArm.yRot -= open;
                rightForearm.xRot -= 0.84F * gather + 0.18F * drift;
                leftForearm.xRot -= 0.84F * gather + 0.18F * drift;
                rightForearm.yRot -= 0.46F * gather;
                leftForearm.yRot += 0.46F * gather;
                tail.yRot += 0.58F * gather - 0.43F * hit - 0.28F * drift;
                tailTip.yRot -= 0.46F * gather - 0.45F * drift;
                // A lateral tail beat propels the torso. The skirt and flukes follow through the wake.
                final var beat = BossFootwork.step(pose, -8, 2, 7, 20);
                final var wake = BossFootwork.step(pose, -4, 6, 11, 28);
                demonQueen.y -= 1.18F * gather + 0.86F * beat.plant() + 0.25F * wake.lift();
                demonQueen.z += 1.12F * gather - 1.56F * beat.plant();
                rightSkirt.xRot += 0.28F * beat.plant() - 0.19F * wake.plant();
                leftSkirt.xRot += 0.13F * beat.plant() + 0.17F * wake.lift();
                train.xRot -= 0.32F * gather + 0.19F * wake.lift();
                caudalFin.yRot += 0.32F * gather - 0.7F * wake.plant();
                fanFlukes(0.36F * wake.plant() - 0.13F * gather);
            }
            case NAAMAH_BIND -> {
                // Point at one spot, then haul the marked target up with the left hand.
                torso.yRot -= 0.47F * gather - 0.26F * hit - 0.13F * drift;
                head.yRot += 0.4F * gather - 0.2F * hit;
                rightArm.xRot += 0.27F * gather - 0.59F * hit;
                rightArm.zRot += 0.61F * gather;
                rightForearm.xRot -= 1.05F * gather + 0.78F * hit;
                leftArm.xRot -= 1.05F * gather + 1.86F * hit + 0.9F * drift;
                leftForearm.xRot -= 0.94F * hit + 0.62F * drift;
                leftArm.yRot -= 0.36F * gather + 0.59F * hit;
                leftArm.zRot += 0.38F * hit;
                tail.xRot += 0.53F * gather + 0.37F * hit;
                tailTip.xRot += 0.42F * gather - 0.22F * drift;
                tail.yRot -= 0.91F * gather + 0.59F * hit;
                tailTip.zRot += 0.68F * gather + 0.33F * drift;
                // Brace against the coiled tail, then draw the marked hand up and across.
                final var haul = BossFootwork.step(pose, -6, 2, 6, 19);
                final var unfurl = BossFootwork.step(pose, 0, 8, 12, 27);
                demonQueen.x += 1.04F * gather - 1.26F * haul.plant();
                demonQueen.y -= 0.52F * gather + 1.69F * haul.plant();
                demonQueen.z -= 0.84F * gather - 0.79F * haul.plant();
                rightSkirt.zRot += 0.24F * gather - 0.09F * unfurl.plant();
                leftSkirt.zRot -= 0.29F * haul.plant();
                train.zRot -= 0.21F * gather - 0.27F * unfurl.plant();
                caudalFin.yRot -= 0.52F * gather - 0.56F * unfurl.plant();
                fanFlukes(0.29F * gather + 0.14F * unfurl.lift());
            }
            case NAAMAH_SURGE -> {
                // Rise with the water column. Both arms drive down as the deluge lands.
                demonQueen.y -= 2.7F * gather + 0.35F * drift;
                torso.xRot -= 0.13F * gather - 0.46F * hit - 0.23F * drift;
                head.xRot += 0.13F * gather - 0.22F * hit;
                final float raise = 2.31F * gather + 1.18F * hit + 0.48F * drift;
                rightArm.xRot -= raise;
                leftArm.xRot -= raise;
                rightArm.yRot += 0.81F * gather + 0.23F * hit;
                leftArm.yRot -= 0.81F * gather + 0.23F * hit;
                rightArm.zRot -= 0.82F * gather;
                leftArm.zRot += 0.82F * gather;
                rightForearm.xRot -= 0.43F * gather + 0.32F * drift;
                leftForearm.xRot -= 0.43F * gather + 0.32F * drift;
                tail.xRot -= 0.43F * gather - 0.26F * hit;
                final var downstroke = BossFootwork.step(pose, -8, 0, 4, 14);
                final var wash = BossFootwork.step(pose, -3, 6, 10, 29);
                demonQueen.z -= 1.08F * downstroke.plant();
                demonQueen.y -= 0.88F * wash.lift();
                tailTip.xRot += 0.32F * gather - 0.4F * wash.plant();
                caudalFin.xRot -= 0.51F * wash.plant();
                fanFlukes(0.41F * downstroke.plant() - 0.2F * gather);
                train.xRot -= 0.14F * gather + 0.46F * wash.plant();
                final float bell = 0.22F * gather + 0.38F * wash.plant();
                rightSkirt.zRot += bell;
                leftSkirt.zRot -= bell;
            }
            default -> {}
        }
    }

    private void fanFlukes(final float angle) {
        rightFluke.zRot += angle;
        leftFluke.zRot -= angle;
    }

    public static void extractRenderState(
        final NaamahEntity entity,
        final State state,
        final float partialTicks
    ) {
        state.pose = entity.bossAction().pose(partialTicks);
        final Phase phase = entity.presentationPhase();
        state.sovereignRefusal = phase == Phase.SOVEREIGN_REFUSAL;
        state.seaBorne = entity.isInWater();
        state.gazeMending = entity.presentationGazeMending();
        state.refusal = REFUSAL.sample(entity, partialTicks, state.sovereignRefusal);
        state.buoyancy = SEA.sample(entity, partialTicks, state.seaBorne);
        state.mending = MEND.sample(entity, partialTicks, state.gazeMending);
    }

    public static final class State extends LivingEntityRenderState {
        public BossPose pose = BossPose.IDLE;
        public float refusal;
        public float buoyancy;
        public float mending;
        public boolean sovereignRefusal;
        public boolean seaBorne;
        public boolean gazeMending;
    }
}
