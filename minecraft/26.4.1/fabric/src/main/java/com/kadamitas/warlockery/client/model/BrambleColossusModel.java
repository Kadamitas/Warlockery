package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.boss.BossMove;
import com.kadamitas.warlockery.entity.boss.BossPose;
import com.kadamitas.warlockery.entity.guardian.BrambleColossusEntity;
import com.kadamitas.warlockery.entity.guardian.BrambleColossusRules;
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

public final class BrambleColossusModel extends EntityModel<BrambleColossusModel.State> {
    public static final int TEXTURE_WIDTH = 384;
    public static final int TEXTURE_HEIGHT = 256;

    // Each 128 by 64 tile holds one material. Keep a margin around the sampled cube faces.
    private record Tile(int u, int v) {}

    private static final Tile BARK = new Tile(8, 8);
    private static final Tile DARK_BARK = new Tile(136, 8);
    private static final Tile WARM_BARK = new Tile(264, 8);
    private static final Tile MOSS = new Tile(8, 72);
    private static final Tile DEEP_MOSS = new Tile(136, 72);
    private static final Tile LEAF = new Tile(264, 72);
    private static final Tile THORN = new Tile(8, 136);
    private static final Tile IVORY = new Tile(136, 136);
    private static final Tile BLOOM = new Tile(264, 136);
    private static final Tile PETAL = new Tile(8, 200);
    private static final Tile SAP = new Tile(136, 200);
    private static final Tile EYE = new Tile(264, 200);

    private static final PoseBlend DISPLAY = new PoseBlend(7.0F);
    private static final PoseBlend GUARD = new PoseBlend(6.0F);

    private final ModelPart siegeBody;
    private final ModelPart vaultedCarapace;
    private final ModelPart highBloomBulb;
    private final ModelPart lowBloomBulb;
    private final ModelPart[] sepals = new ModelPart[5];
    private final ModelPart[] petals = new ModelPart[5];
    private final ModelPart[] leftThorns = new ModelPart[3];
    private final ModelPart[] rightThorns = new ModelPart[3];
    private final ModelPart wedgeHead;
    private final ModelPart leftMandible;
    private final ModelPart rightMandible;
    private final ModelPart leftThornOutrigger;
    private final ModelPart rightThornOutrigger;
    private final ModelPart leftForePost;
    private final ModelPart leftSweepHook;
    private final ModelPart rightForePost;
    private final ModelPart rightSweepHook;
    private final ModelPart leftMidStabilizer;
    private final ModelPart leftMidToe;
    private final ModelPart rightMidStabilizer;
    private final ModelPart rightMidToe;
    private final ModelPart leftRearHaunch;
    private final ModelPart leftDragFoot;
    private final ModelPart rightRearHaunch;
    private final ModelPart rightDragFoot;
    private final ModelPart leftVineRib;
    private final ModelPart rightVineRib;

    public BrambleColossusModel(final ModelPart root) {
        super(root);
        siegeBody = root.getChild("siege_body");
        vaultedCarapace = siegeBody.getChild("vaulted_carapace");
        highBloomBulb = vaultedCarapace.getChild("high_bloom_bulb");
        lowBloomBulb = vaultedCarapace.getChild("low_bloom_bulb");
        for (int i = 0; i < sepals.length; i++) {
            sepals[i] = highBloomBulb.getChild("sepal_" + i);
            petals[i] = highBloomBulb.getChild("petal_" + i);
        }
        for (int i = 0; i < leftThorns.length; i++) {
            leftThorns[i] = vaultedCarapace.getChild("left_bramble_" + i);
            rightThorns[i] = vaultedCarapace.getChild("right_bramble_" + i);
        }
        wedgeHead = siegeBody.getChild("wedge_head");
        leftMandible = wedgeHead.getChild("left_mandible");
        rightMandible = wedgeHead.getChild("right_mandible");
        leftThornOutrigger = siegeBody.getChild("left_thorn_outrigger");
        rightThornOutrigger = siegeBody.getChild("right_thorn_outrigger");
        leftVineRib = siegeBody.getChild("left_vine_rib");
        rightVineRib = siegeBody.getChild("right_vine_rib");
        leftForePost = root.getChild("left_fore_post");
        leftSweepHook = leftForePost.getChild("left_sweep_hook");
        rightForePost = root.getChild("right_fore_post");
        rightSweepHook = rightForePost.getChild("right_sweep_hook");
        leftMidStabilizer = root.getChild("left_mid_stabilizer");
        leftMidToe = leftMidStabilizer.getChild("left_mid_toe");
        rightMidStabilizer = root.getChild("right_mid_stabilizer");
        rightMidToe = rightMidStabilizer.getChild("right_mid_toe");
        leftRearHaunch = root.getChild("left_rear_haunch");
        leftDragFoot = leftRearHaunch.getChild("left_drag_foot");
        rightRearHaunch = root.getChild("right_rear_haunch");
        rightDragFoot = rightRearHaunch.getChild("right_drag_foot");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition body = root.addOrReplaceChild(
            "siege_body",
            CubeListBuilder.create().texOffs(DARK_BARK.u, DARK_BARK.v)
                .addBox(-10.0F, -5.0F, -12.0F, 20.0F, 10.0F, 24.0F),
            PartPose.offsetAndRotation(0.0F, 8.7F, 1.5F, 0.02F, 0.0F, 0.0F)
        );
        final PartDefinition carapace = body.addOrReplaceChild(
            "vaulted_carapace",
            CubeListBuilder.create().texOffs(MOSS.u, MOSS.v)
                .addBox(-12.0F, -5.0F, -13.0F, 24.0F, 7.0F, 26.0F),
            PartPose.offsetAndRotation(0.0F, -4.5F, 1.5F, 0.05F, 0.0F, 0.0F)
        );
        carapace.addOrReplaceChild(
            "front_crown_thorn",
            CubeListBuilder.create().texOffs(WARM_BARK.u, WARM_BARK.v)
                .addBox(-2.0F, -8.0F, -2.0F, 4.0F, 8.0F, 4.0F)
                .texOffs(THORN.u, THORN.v).addBox(-1.0F, -11.0F, -1.0F, 2.0F, 3.0F, 2.0F)
                .texOffs(IVORY.u, IVORY.v).addBox(-0.5F, -13.0F, -0.5F, 1.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, -4.0F, -9.0F, 0.42F, 0.0F, 0.0F)
        );
        carapace.addOrReplaceChild(
            "left_crown_thorn",
            CubeListBuilder.create().texOffs(THORN.u, THORN.v)
                .addBox(-1.5F, -7.0F, -1.5F, 3.0F, 7.0F, 3.0F),
            PartPose.offsetAndRotation(6.0F, -4.0F, 9.0F, -0.61F, 0.0F, 0.24F)
        );
        carapace.addOrReplaceChild(
            "right_crown_thorn",
            CubeListBuilder.create().texOffs(THORN.u, THORN.v)
                .addBox(-1.5F, -6.0F, -1.5F, 3.0F, 6.0F, 3.0F),
            PartPose.offsetAndRotation(-6.0F, -4.0F, 9.0F, -0.57F, 0.0F, -0.36F)
        );
        final PartDefinition bloom = carapace.addOrReplaceChild(
            "high_bloom_bulb",
            CubeListBuilder.create()
                .texOffs(BLOOM.u, BLOOM.v).addBox(-4.0F, -10.0F, -4.0F, 8.0F, 10.0F, 8.0F)
                .texOffs(BLOOM.u + 48, BLOOM.v + 3).addBox(-5.0F, -7.0F, -3.5F, 8.0F, 10.0F, 8.0F)
                .texOffs(PETAL.u, PETAL.v).addBox(-3.0F, -12.0F, -3.0F, 6.0F, 3.0F, 6.0F)
                .texOffs(SAP.u, SAP.v).addBox(-2.0F, -13.0F, -2.0F, 4.0F, 1.0F, 4.0F),
            PartPose.offsetAndRotation(3.25F, -4.6F, 3.0F, -0.22F, 0.2F, 0.11F)
        );
        for (int i = 0; i < 5; i++) {
            final float angle = i * Mth.TWO_PI / 5.0F;
            bloom.addOrReplaceChild(
                "sepal_" + i,
                CubeListBuilder.create()
                    .texOffs(DEEP_MOSS.u, DEEP_MOSS.v).addBox(-2.0F, -7.0F, -1.0F, 4.0F, 8.0F, 2.0F)
                    .texOffs(LEAF.u, LEAF.v).addBox(-1, -7.5F, -1.22F, 2, 6, 1)
                    .texOffs(MOSS.u, MOSS.v).addBox(-1.0F, -9.0F, -1.0F, 2.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(-3.6F * Mth.sin(angle), -1.8F, -3.6F * Mth.cos(angle),
                    0.31F, angle, -0.1F)
            );
            final float petal = angle + Mth.PI / 5.0F;
            bloom.addOrReplaceChild(
                "petal_" + i,
                CubeListBuilder.create()
                    .texOffs(PETAL.u, PETAL.v).addBox(-1.5F, -4.0F, -0.55F, 3, 5, 1)
                    .texOffs(SAP.u, SAP.v).addBox(-0.5F, -5.0F, -0.65F, 1, 4, 1),
                PartPose.offsetAndRotation(-3.0F * Mth.sin(petal), -7.65F, -3.0F * Mth.cos(petal),
                    0.20F, petal, 0)
            );
        }
        carapace.addOrReplaceChild(
            "low_bloom_bulb",
            CubeListBuilder.create()
                .texOffs(BLOOM.u + 58, BLOOM.v + 16).addBox(-3.0F, -7.0F, -3.0F, 6.0F, 7.0F, 6.0F)
                .texOffs(BLOOM.u + 8, BLOOM.v + 20).addBox(-2.5F, -5.5F, -4.0F, 6.0F, 7.0F, 6.0F)
                .texOffs(PETAL.u + 20, PETAL.v + 3).addBox(-2.0F, -8.6F, -2.0F, 4.0F, 2.0F, 4.0F)
                .texOffs(SAP.u, SAP.v).addBox(-1.0F, -9.2F, -1.0F, 2.0F, 1.0F, 2.0F),
            PartPose.offsetAndRotation(-5.5F, -4.5F, -2.0F, 0.11F, -0.22F, -0.28F)
        );
        final PartDefinition head = body.addOrReplaceChild(
            "wedge_head",
            CubeListBuilder.create().texOffs(BARK.u, BARK.v)
                .addBox(-6.0F, -4.0F, -9.0F, 12.0F, 8.0F, 14.0F),
            PartPose.offsetAndRotation(0.0F, 0.8F, -13.7F, 0.08F, 0.0F, 0.0F)
        );
        head.addOrReplaceChild(
            "pale_sap_seam",
            CubeListBuilder.create().texOffs(WARM_BARK.u, WARM_BARK.v)
                .addBox(-2.0F, -3.0F, -1.0F, 4.0F, 6.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, -0.65F, -8.22F, 0.0F, 0.0F, 0.04F)
        );
        for (int side = -1; side <= 1; side += 2) {
            final String prefix = side < 0 ? "right_" : "left_";
            head.addOrReplaceChild(
                prefix + "sap_eye",
                CubeListBuilder.create()
                    .texOffs(SAP.u, SAP.v).addBox(-1.5F, -1.0F, -0.5F, 3.0F, 2.0F, 1.0F)
                    .texOffs(EYE.u, EYE.v).addBox(-0.5F, -1.0F, -0.74F, 1.0F, 2.0F, 1.0F)
                    .texOffs(DEEP_MOSS.u, DEEP_MOSS.v).addBox(-2.5F, -2.75F, -1.0F, 5.0F, 2.0F, 3.0F),
                PartPose.offsetAndRotation(side * 3.8F, -0.6F, -9.22F, 0.0F, 0.0F, -0.29F * side)
            );
            head.addOrReplaceChild(
                prefix + "mandible",
                CubeListBuilder.create()
                    .texOffs(DARK_BARK.u, DARK_BARK.v).addBox(-1.5F, -1.5F, -5.0F, 3.0F, 4.0F, 8.0F)
                    .texOffs(WARM_BARK.u, WARM_BARK.v).addBox(-1.0F, -2.0F, -6.8F, 2.0F, 3.0F, 3.0F)
                    .texOffs(THORN.u, THORN.v).addBox(-0.5F, -3.4F, -7.2F, 1.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(side * 5.2F, 3.4F, -6.8F, -0.12F, 0.36F * side, 0.0F)
            );
            head.addOrReplaceChild(
                prefix + "bark_ridge",
                CubeListBuilder.create()
                    .texOffs(WARM_BARK.u, WARM_BARK.v).addBox(-1, -4, -0.5F, 2, 4, 1)
                    .texOffs(THORN.u, THORN.v).addBox(-0.5F, -5.5F, -0.47F, 1, 2, 1),
                PartPose.offsetAndRotation(side * 4.4F, -1.4F, -8.75F, -0.73F, 0, side * 0.34F)
            );
            for (int row = 0; row < 3; row++) {
                // Stagger the pale hooks along the rim so the shell reads against the dark limbs.
                carapace.addOrReplaceChild(
                    prefix + "rim_hook_" + row,
                    CubeListBuilder.create()
                        .texOffs(DEEP_MOSS.u, DEEP_MOSS.v).addBox(-1, -4, -0.5F, 2, 4, 1)
                        .texOffs(LEAF.u, LEAF.v).addBox(-2, -5, -0.48F, 4, 2, 1)
                        .texOffs(IVORY.u, IVORY.v).addBox(-0.5F, -6.8F, -0.5F, 1, 2, 1),
                    PartPose.offsetAndRotation(side * 11.95F, 1.4F, row * 8.0F - 8.5F,
                        -0.34F, Mth.HALF_PI * side, 0.12F)
                );
                carapace.addOrReplaceChild(
                    prefix + "bramble_" + row,
                    CubeListBuilder.create()
                        .texOffs(BARK.u, BARK.v).addBox(-2.0F, -5.0F, -2.0F, 4.0F, 6.0F, 4.0F)
                        .texOffs(THORN.u, THORN.v).addBox(-1.0F, -8.0F, -1.0F, 2.0F, 3.0F, 2.0F)
                        .texOffs(IVORY.u, IVORY.v).addBox(-0.5F, -10.0F, -0.5F, 1.0F, 2.0F, 1.0F),
                    PartPose.offsetAndRotation(side * 10.5F, -3.7F, row * 8.0F - 8.0F,
                        0.42F - 0.36F * row, 0.0F, side * (0.55F + row * 0.17F))
                );
            }
        }
        body.addOrReplaceChild(
            "underslung_sap_core",
            CubeListBuilder.create().texOffs(SAP.u, SAP.v)
                .addBox(-2.0F, -3.0F, -1.0F, 4.0F, 6.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, 4.65F, -1.0F, 0.1F, 0.0F, -0.08F)
        );
        final PartDefinition leftOutrigger = body.addOrReplaceChild(
            "left_thorn_outrigger",
            CubeListBuilder.create().texOffs(DEEP_MOSS.u, DEEP_MOSS.v)
                .addBox(-1.5F, -2.0F, -2.0F, 3.0F, 4.0F, 14.0F),
            PartPose.offsetAndRotation(11.5F, -1.0F, -1.0F, 0.18F, 0.88F, 0.78F)
        );
        leftOutrigger.addOrReplaceChild(
            "left_outrigger_hook",
            CubeListBuilder.create().texOffs(WARM_BARK.u, WARM_BARK.v)
                .addBox(-1.5F, -1.0F, -1.5F, 3.0F, 9.0F, 3.0F),
            PartPose.offsetAndRotation(0.0F, 0.0F, 11.0F, 0.55F, 0.0F, -0.64F)
        );
        final PartDefinition rightOutrigger = body.addOrReplaceChild(
            "right_thorn_outrigger",
            CubeListBuilder.create().texOffs(DEEP_MOSS.u, DEEP_MOSS.v)
                .addBox(-1.5F, -2.0F, -2.0F, 3.0F, 4.0F, 14.0F),
            PartPose.offsetAndRotation(-11.5F, -1.0F, -1.0F, 0.18F, -0.84F, -0.76F)
        );
        rightOutrigger.addOrReplaceChild(
            "right_outrigger_hook",
            CubeListBuilder.create().texOffs(WARM_BARK.u, WARM_BARK.v)
                .addBox(-1.5F, -1.0F, -1.5F, 3.0F, 8.0F, 3.0F),
            PartPose.offsetAndRotation(0.0F, 0.0F, 11.0F, 0.5F, 0.0F, 0.66F)
        );
        body.addOrReplaceChild(
            "left_vine_rib",
            CubeListBuilder.create().texOffs(DEEP_MOSS.u, DEEP_MOSS.v)
                .addBox(-2.0F, -2.0F, -10.0F, 4.0F, 4.0F, 20.0F),
            PartPose.offsetAndRotation(10.5F, -2.0F, 1.0F, 0.0F, 0.0F, 0.34F)
        );
        body.addOrReplaceChild(
            "right_vine_rib",
            CubeListBuilder.create().texOffs(DEEP_MOSS.u, DEEP_MOSS.v)
                .addBox(-2.0F, -2.0F, -10.0F, 4.0F, 4.0F, 20.0F),
            PartPose.offsetAndRotation(-10.5F, -2.0F, 1.0F, 0.0F, 0.0F, -0.34F)
        );

        final PartDefinition leftFore = root.addOrReplaceChild(
            "left_fore_post",
            CubeListBuilder.create().texOffs(BARK.u, BARK.v)
                .addBox(-3.5F, 0.0F, -4.0F, 7.0F, 9.0F, 8.0F)
                .texOffs(MOSS.u + 12, MOSS.v + 19).addBox(-3.4F, -4.0F, -3.7F, 7.0F, 6.0F, 7.0F),
            PartPose.offsetAndRotation(9.5F, 12.0F, -8.5F, -0.08F, 0.0F, -0.14F)
        );
        final PartDefinition leftHook = leftFore.addOrReplaceChild(
            "left_sweep_hook",
            CubeListBuilder.create().texOffs(DARK_BARK.u + 24, DARK_BARK.v + 3)
                .addBox(-3.0F, 0.0F, -7.0F, 6.0F, 4.0F, 12.0F),
            PartPose.offsetAndRotation(0.0F, 8.0F, -1.0F, 0.08F, 0.08F, 0.14F)
        );
        leftHook.addOrReplaceChild(
            "left_fore_thorn",
            CubeListBuilder.create().texOffs(THORN.u, THORN.v)
                .addBox(-1.5F, -5.0F, -1.5F, 3.0F, 5.0F, 3.0F),
            PartPose.offsetAndRotation(2.0F, 1.0F, -3.0F, -0.3F, 0.0F, 0.45F)
        );
        final PartDefinition rightFore = root.addOrReplaceChild(
            "right_fore_post",
            CubeListBuilder.create().texOffs(BARK.u, BARK.v)
                .addBox(-3.5F, 0.0F, -4.0F, 7.0F, 9.0F, 8.0F)
                .texOffs(MOSS.u + 12, MOSS.v + 19).addBox(-3.4F, -4.0F, -3.7F, 7.0F, 6.0F, 7.0F),
            PartPose.offsetAndRotation(-9.5F, 12.0F, -8.5F, -0.08F, 0.0F, 0.14F)
        );
        final PartDefinition rightHook = rightFore.addOrReplaceChild(
            "right_sweep_hook",
            CubeListBuilder.create().texOffs(DARK_BARK.u + 24, DARK_BARK.v + 3)
                .addBox(-3.0F, 0.0F, -7.0F, 6.0F, 4.0F, 12.0F),
            PartPose.offsetAndRotation(0.0F, 8.0F, -1.0F, 0.08F, -0.08F, -0.14F)
        );
        rightHook.addOrReplaceChild(
            "right_fore_thorn",
            CubeListBuilder.create().texOffs(THORN.u, THORN.v)
                .addBox(-1.5F, -5.0F, -1.5F, 3.0F, 5.0F, 3.0F),
            PartPose.offsetAndRotation(-2.0F, 1.0F, -3.0F, -0.3F, 0.0F, -0.45F)
        );

        final PartDefinition leftMid = root.addOrReplaceChild(
            "left_mid_stabilizer",
            CubeListBuilder.create().texOffs(WARM_BARK.u + 8, WARM_BARK.v + 8)
                .addBox(-2.0F, 0.0F, -2.5F, 4.0F, 7.0F, 5.0F)
                .texOffs(DEEP_MOSS.u + 16, DEEP_MOSS.v + 8).addBox(-3.5F, -5.0F, -3.5F, 7.0F, 7.0F, 7.0F),
            PartPose.offsetAndRotation(11.0F, 14.35F, 1.55F, 0.11F, 0.0F, -0.31F)
        );
        leftMid.addOrReplaceChild(
            "left_mid_toe",
            CubeListBuilder.create().texOffs(DARK_BARK.u + 6, DARK_BARK.v + 13)
                .addBox(-2.0F, 0.0F, -4.0F, 4.0F, 3.0F, 7.0F),
            PartPose.offsetAndRotation(0.0F, 7.0F, -0.5F, -0.11F, 0.1F, 0.31F)
        );
        final PartDefinition rightMid = root.addOrReplaceChild(
            "right_mid_stabilizer",
            CubeListBuilder.create().texOffs(WARM_BARK.u + 8, WARM_BARK.v + 8)
                .addBox(-2.0F, 0.0F, -2.5F, 4.0F, 7.0F, 5.0F)
                .texOffs(DEEP_MOSS.u + 16, DEEP_MOSS.v + 8).addBox(-3.5F, -5.0F, -3.5F, 7.0F, 7.0F, 7.0F),
            PartPose.offsetAndRotation(-11.0F, 14.35F, 1.55F, 0.11F, 0.0F, 0.31F)
        );
        rightMid.addOrReplaceChild(
            "right_mid_toe",
            CubeListBuilder.create().texOffs(DARK_BARK.u + 6, DARK_BARK.v + 13)
                .addBox(-2.0F, 0.0F, -4.0F, 4.0F, 3.0F, 7.0F),
            PartPose.offsetAndRotation(0.0F, 7.0F, -0.5F, -0.11F, -0.1F, -0.31F)
        );

        final PartDefinition leftRear = root.addOrReplaceChild(
            "left_rear_haunch",
            CubeListBuilder.create().texOffs(BARK.u + 52, BARK.v + 2)
                .addBox(-4.0F, 0.0F, -4.5F, 8.0F, 8.0F, 9.0F)
                .texOffs(MOSS.u + 38, MOSS.v + 11).addBox(-3.5F, -4.0F, -3.5F, 7.0F, 6.0F, 7.0F),
            PartPose.offsetAndRotation(7.5F, 13.0F, 10.5F, 0.12F, 0.0F, -0.1F)
        );
        leftRear.addOrReplaceChild(
            "left_drag_foot",
            CubeListBuilder.create().texOffs(DARK_BARK.u + 42, DARK_BARK.v + 10)
                .addBox(-3.5F, 0.0F, -6.0F, 7.0F, 3.0F, 10.0F),
            PartPose.offsetAndRotation(0.0F, 8.0F, 1.0F, -0.12F, 0.12F, 0.1F)
        );
        final PartDefinition rightRear = root.addOrReplaceChild(
            "right_rear_haunch",
            CubeListBuilder.create().texOffs(BARK.u + 52, BARK.v + 2)
                .addBox(-4.0F, 0.0F, -4.5F, 8.0F, 8.0F, 9.0F)
                .texOffs(MOSS.u + 38, MOSS.v + 11).addBox(-3.5F, -4.0F, -3.5F, 7.0F, 6.0F, 7.0F),
            PartPose.offsetAndRotation(-7.5F, 13.0F, 10.5F, 0.12F, 0.0F, 0.1F)
        );
        rightRear.addOrReplaceChild(
            "right_drag_foot",
            CubeListBuilder.create().texOffs(DARK_BARK.u + 42, DARK_BARK.v + 10)
                .addBox(-3.5F, 0.0F, -6.0F, 7.0F, 3.0F, 10.0F),
            PartPose.offsetAndRotation(0.0F, 8.0F, 1.0F, -0.12F, -0.12F, -0.1F)
        );
        for (int side : new int[]{-1, 1}) {
            final PartDefinition fore = side < 0 ? rightFore : leftFore;
            fore.addOrReplaceChild("vine",
                CubeListBuilder.create()
                    .texOffs(LEAF.u, LEAF.v).addBox(-1, -3, -0.45F, 2, 6, 1)
                    .texOffs(MOSS.u, MOSS.v).addBox(0.75F, -2.7F, -0.4F, 1, 4, 1),
                PartPose.offsetAndRotation(0, 3, -4, 0, 0, side * 0.78F));
            final PartDefinition hook = side < 0 ? rightHook : leftHook;
            hook.addOrReplaceChild("claws",
                CubeListBuilder.create()
                    .texOffs(IVORY.u, IVORY.v).addBox(-2.5F, -1.5F, -0.5F, 2, 3, 1)
                    .texOffs(IVORY.u, IVORY.v).addBox(0.5F, -1.5F, -0.5F, 2, 3, 1),
                PartPose.offsetAndRotation(0, 2.15F, -7, -0.27F, 0, 0));
        }
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        wedgeHead.yRot += state.yRot * Mth.DEG_TO_RAD * 0.42F;
        wedgeHead.xRot += state.xRot * Mth.DEG_TO_RAD * 0.38F;
        final float pace = state.walkAnimationPos * 0.48F;
        // Settle the last walking tripod before the other one starts its brace.
        final float stance = state.pose.active() ? BossFootwork.step(state.pose,
            -state.pose.move().windup(), 3 - state.pose.move().windup(),
            state.pose.move().strike() + state.pose.move().recovery() - 3,
            state.pose.move().strike() + state.pose.move().recovery()).plant() : 0;
        final float display = state.display * (1 - stance);
        final float swingTime = state.displaying ? 0 : state.actionProgress;
        final float ordinary = BossFootwork.step(swingTime, 0, 0.15F, 0.85F, 1).plant();
        final float strikeTime = Math.clamp((swingTime - 0.15F) / 0.7F, 0F, 1F);
        final float stride = Math.clamp(state.walkAnimationSpeed, 0F, 1F)
            * (1 - stance) * (1 - ordinary) * (1 - Math.min(1, display * 3));
        final float drive = Mth.cos(pace) * stride;
        final float swing = Mth.sin(pace) * stride;
        final float leftLift = swing > 0 ? swing * swing * 1.78F : 0;
        final float rightLift = swing < 0 ? swing * swing * 1.78F : 0;
        final boolean roots = state.pose.move() == BossMove.BRAMBLE_ROOTS;
        // A front claw, the opposite stabilizer and the rear haunch form one tripod.
        // Walk the supports out before lifting the claws, then unwind in reverse order.
        final var brace = roots ? BossFootwork.step(state.pose, -25, -19, 19, 25)
            : BossFootwork.step(state.pose, -14, -10, 13, 22);
        final var trail = roots ? BossFootwork.step(state.pose, -19, -13, 13, 19)
            : BossFootwork.step(strikeTime, 0, 0.34F, 0.66F, 1);
        final var stamp = roots ? BossFootwork.step(state.pose, -13, 0, 6, 13)
            : BossFootwork.step(state.pose, -10, -5, 6, 13);
        final float load = brace.plant();
        final float rear = trail.plant();
        final float guard = 0.10F * state.guard;
        final float falter = 1 - Math.clamp(state.nerve / 100F, 0F, 1F);
        final float heel = 1.86F;
        final float claw = -1.82F;
        final float rake = 0.8F;

        // The stabilizers and rear legs dig outwards. During a hook sweep,
        // the right claw steps forward to support the crossing left shoulder.
        anchor(leftRearHaunch, leftDragFoot, 3, leftLift + 1.98F * trail.lift(),
            rake + 1.45F * rear, heel + 2.46F * drive + 1.52F * rear, 0.12F + guard + 0.23F * rear);
        anchor(rightRearHaunch, rightDragFoot, 3, rightLift + 1.98F * brace.lift(),
            -rake - 1.45F * load, heel - 2.46F * drive + 1.52F * load, -0.12F - guard - 0.23F * load);
        anchor(leftMidStabilizer, leftMidToe, 3, rightLift + 1.7F * brace.lift(),
            2.1F + 1.85F * load, 0.25F - 2.15F * drive - 0.62F * load, 0.1F + 0.28F * load);
        anchor(rightMidStabilizer, rightMidToe, 3, leftLift + 1.7F * trail.lift(),
            -2.1F - 1.85F * rear, 0.25F + 2.15F * drive - 0.62F * rear, -0.1F - 0.28F * rear);
        final float plant = roots ? stamp.plant() : load;
        anchor(rightForePost, rightSweepHook, 4, rightLift + (roots ? stamp.lift() : brace.lift()) * 2.55F,
            -1.1F - 1.64F * plant, claw - 2.95F * drive - 2.28F * plant, -0.08F - guard - 0.2F * plant);
        anchor(leftForePost, leftSweepHook, 4, leftLift + stamp.lift() * 2.55F,
            1.1F + 1.64F * stamp.plant(), claw + 2.95F * drive - 2.28F * stamp.plant(),
            0.08F + guard + 0.2F * stamp.plant());
        siegeBody.x += 0.62F * (brace.lift() - trail.lift()) - (roots ? 0 : 0.78F * stamp.plant());
        siegeBody.y += falter * 1.2F * (1 - state.pose.weight()) + 0.23F * swing * swing;
        siegeBody.zRot += Mth.sin(state.ageInTicks * 0.035F) * 0.018F;
        vaultedCarapace.y += Mth.sin(state.ageInTicks * 0.045F) * 0.12F;
        leftThornOutrigger.zRot += Mth.sin(state.ageInTicks * 0.04F) * 0.04F;
        rightThornOutrigger.zRot -= Mth.sin(state.ageInTicks * 0.04F + 0.6F) * 0.04F;
        highBloomBulb.yRot += Mth.sin(state.ageInTicks * 0.025F) * 0.025F;
        lowBloomBulb.yRot -= Mth.sin(state.ageInTicks * 0.027F + 0.6F) * 0.022F;
        final float strike = Mth.sin(Mth.PI * strikeTime) * (1 - stance);
        final float sweep = Math.max(Math.max(0, 1.5F * display - 0.5F), strike);
        final float gape = 0.035F * Mth.sin(state.ageInTicks * 0.11F) + 0.48F * sweep;
        leftMandible.yRot -= gape;
        rightMandible.yRot += gape;
        siegeBody.xRot += 0.11F * state.display;
        vaultedCarapace.y -= 0.5F * state.display;
        leftForePost.y -= (6.1F - 1.7F * sweep) * sweep;
        leftForePost.xRot -= 0.82F * sweep;
        leftForePost.yRot -= 0.72F * sweep;
        leftSweepHook.xRot -= 0.38F * sweep;
        leftSweepHook.yRot -= 0.52F * sweep;
        leftSweepHook.zRot -= 0.44F * sweep;
        leftVineRib.zRot -= 0.12F * sweep;
        rightVineRib.zRot += 0.12F * sweep;
        highBloomBulb.xRot -= 0.16F * sweep;
        highBloomBulb.y -= 0.45F * sweep;
        lowBloomBulb.zRot -= 0.12F * sweep;
        animateSpecial(state.pose);
    }

    /** Solve a splayed post from the desired footprint. The foot cancels the
     * post's roll and pitch before turning, keeping the whole pad level. */
    private static void anchor(final ModelPart post, final ModelPart foot, final float sole,
                               final float lift, final float spread, final float reach, final float turn) {
        final float length = foot.y;
        final float pitch = (float) Math.atan2(reach, length);
        final float roll = (float) Math.atan2(-spread, length);
        final float projection = length * (float) Math.cos(pitch);
        post.setRotation(pitch, 0, roll);
        post.x += spread + (float) Math.sin(roll) * projection;
        post.y = 24 - sole - lift - (float) Math.cos(roll) * projection;
        post.z += reach - length * (float) Math.sin(pitch);
        foot.z = 0;
        final var angles = new Quaternionf().rotationX(-pitch).rotateZ(-roll).rotateY(turn)
            .getEulerAnglesZYX(new Vector3f());
        foot.setRotation(angles.x, angles.y, angles.z);
    }

    private void animateSpecial(final BossPose pose) {
        if (!pose.active()) return;
        final float cut = Math.clamp((pose.windup() - 0.68F) / 0.32F, 0, 1);
        final float load = Math.min(1, pose.windup() * 1.8F) * (1 - cut);
        final float contact = cut * (1 - pose.strike());
        final float spent = pose.strike() * (1 - pose.recovery());
        final float gape = 0.69F * load + 0.31F * contact;
        leftMandible.yRot -= gape;
        rightMandible.yRot += gape;

        // The two rows of thorns fold flat when it is safe to counterattack.
        for (int i = 0; i < leftThorns.length; i++) {
            leftThorns[i].zRot += 0.92F * spent - 0.21F * load;
            rightThorns[i].zRot -= 0.92F * spent - 0.21F * load;
        }
        leftThornOutrigger.yRot -= 0.78F * spent;
        rightThornOutrigger.yRot += 0.78F * spent;
        leftVineRib.zRot -= 0.38F * load;
        rightVineRib.zRot += 0.38F * load;

        if (pose.move() == BossMove.BRAMBLE_ROOTS) {
            // The sepals peel back before the inner petals. Both claws plant at release.
            final float bloom = Math.min(1, pose.windup() * 1.25F) * (1 - 0.85F * pose.strike() - 0.15F * pose.recovery());
            for (int i = 0; i < petals.length; i++) {
                sepals[i].xRot += 0.91F * bloom;
                petals[i].xRot += 1.04F * bloom * bloom;
                petals[i].xScale += 0.8F * bloom;
                petals[i].yScale += 0.8F * bloom;
            }
            highBloomBulb.y -= 3.0F * bloom;
            highBloomBulb.xRot += 0.54F * bloom;
            highBloomBulb.zRot -= 0.16F * bloom;
            highBloomBulb.yRot += 0.48F * bloom;
            lowBloomBulb.xRot -= 0.55F * load;
            lowBloomBulb.zRot -= 0.29F * contact;
            siegeBody.xRot += -0.26F * load + 0.23F * contact + 0.11F * spent;
            siegeBody.y += -1.0F * load + 1.18F * contact + 0.8F * spent;
            wedgeHead.xRot += -0.17F * load + 0.09F * contact;
            final float raise = BossFootwork.step(pose, -13, -8, 1, 6).plant() * load;
            leftForePost.y -= 3.2F * raise;
            rightForePost.y -= 3.2F * raise;
            leftForePost.xRot -= 0.82F * raise;
            rightForePost.xRot -= 0.82F * raise;
            leftForePost.yRot -= 0.4F * raise;
            rightForePost.yRot += 0.4F * raise;
            leftSweepHook.xRot += 0.32F * raise;
            rightSweepHook.xRot += 0.32F * raise;
        } else {
            // A single planted tripod carries the weight as the shoulder crosses the chest.
            final float twist = -0.36F * load + 0.32F * contact + 0.55F * spent;
            siegeBody.yRot += twist;
            siegeBody.zRot += -0.14F * load + 0.13F * spent;
            wedgeHead.yRot -= twist * 0.72F;
            wedgeHead.xRot -= 0.14F * contact + 0.18F * spent;
            highBloomBulb.zRot -= 0.28F * contact;
            final float swipe = BossFootwork.step(pose, -10, -5, 6, 13).plant();
            leftForePost.x += swipe * (2.8F * load - 3.9F * contact - 5.8F * spent);
            leftForePost.z += swipe * (3.25F * load - 4.3F * contact - 4.2F * spent);
            leftForePost.y -= swipe * (3.6F * load + 1.65F * spent + 0.69F * contact);
            leftForePost.xRot -= swipe * (1.05F * load + 1.12F * contact + 0.58F * spent);
            leftForePost.yRot += swipe * (-0.84F * load + 0.36F * contact + 1.10F * spent);
            leftSweepHook.xRot += swipe * (0.58F * load + 1.06F * contact + 0.42F * spent);
            leftSweepHook.yRot += swipe * (0.36F * contact + 0.55F * spent);
            leftSweepHook.zRot -= swipe * (0.48F * load + 0.27F * contact);
            rightThornOutrigger.zRot += 0.36F * load;
        }
    }

    public static void extractRenderState(
        final BrambleColossusEntity entity,
        final State state,
        final float partialTicks
    ) {
        state.pose = entity.bossAction().pose(partialTicks);
        state.posted = entity.presentationPosted();
        state.nerve = entity.presentationNerve();
        state.leg = entity.presentationLeg();
        final BrambleColossusRules.Phase phase = entity.presentationPhase();
        state.displaying = phase == BrambleColossusRules.Phase.DISPLAY;
        state.actionProgress = state.displaying ? 1.0F : entity.getSwingAnimation(partialTicks);
        state.display = DISPLAY.sample(entity, partialTicks, state.displaying);
        state.guard = GUARD.sample(entity, partialTicks, state.posted);
    }

    public static final class State extends LivingEntityRenderState {
        public BossPose pose = BossPose.IDLE;
        public int nerve = 100;
        public int leg;
        public float actionProgress;
        public boolean posted;
        public boolean displaying;
        public float display;
        public float guard;
    }
}
