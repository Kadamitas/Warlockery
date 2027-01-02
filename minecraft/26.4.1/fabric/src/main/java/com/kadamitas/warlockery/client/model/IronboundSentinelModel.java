package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.boss.BossMove;
import com.kadamitas.warlockery.entity.boss.BossPose;
import com.kadamitas.warlockery.entity.guardian.IronboundSentinelEntity;
import com.kadamitas.warlockery.entity.guardian.IronboundSentinelRules.Phase;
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

public final class IronboundSentinelModel extends EntityModel<IronboundSentinelModel.State> {
    public static final int TEXTURE_WIDTH = 384;
    public static final int TEXTURE_HEIGHT = 256;

    // Each 128 by 64 tile holds one material. Keep a margin around the sampled cube faces.
    private record Tile(int u, int v) {}

    private static final Tile IRON = new Tile(8, 8);
    private static final Tile BLACK_STEEL = new Tile(136, 8);
    private static final Tile STEEL = new Tile(264, 8);
    private static final Tile PALE_STEEL = new Tile(8, 72);
    private static final Tile SILVER = new Tile(136, 72);
    private static final Tile VISOR = new Tile(264, 72);
    private static final Tile LEATHER = new Tile(8, 136);
    private static final Tile HIDE = new Tile(136, 136);
    private static final Tile BRASS = new Tile(264, 136);
    private static final Tile GOLD = new Tile(8, 200);
    private static final Tile TABARD = new Tile(136, 200);
    private static final Tile EYE = new Tile(264, 200);

    private static final PoseBlend REPEL = new PoseBlend(4.0F);
    private static final PoseBlend POWER = new PoseBlend(7.0F);

    private final ModelPart villageGuardian;
    private final ModelPart guardianHead;
    private final ModelPart leatherGuardHelmet;
    private final ModelPart villageBellCore;
    private final ModelPart clapper;
    private final ModelPart chimeRing;
    private final ModelPart masonrySpine;
    private final ModelPart foldedDefenseBow;
    private final ModelPart rightGuardArm;
    private final ModelPart rightHammerClamp;
    private final ModelPart leftGuardArm;
    private final ModelPart leftHammerClamp;
    private final ModelPart rightMasonryLeg;
    private final ModelPart leftMasonryLeg;
    private final ModelPart rightAnchorFoot;
    private final ModelPart leftAnchorFoot;
    private final ModelPart rightLeatherPauldron;
    private final ModelPart leftLeatherPauldron;

    public IronboundSentinelModel(final ModelPart root) {
        super(root);
        villageGuardian = root.getChild("village_guardian");
        guardianHead = villageGuardian.getChild("guardian_head");
        leatherGuardHelmet = guardianHead.getChild("leather_guard_helmet");
        villageBellCore = villageGuardian.getChild("village_bell_core");
        clapper = villageBellCore.getChild("village_bell_clapper");
        chimeRing = villageBellCore.getChild("chime_ring");
        masonrySpine = root.getChild("masonry_spine");
        foldedDefenseBow = villageGuardian.getChild("folded_defense_bow");
        rightGuardArm = root.getChild("right_guard_arm");
        rightHammerClamp = rightGuardArm.getChild("right_hammer_clamp");
        leftGuardArm = root.getChild("left_guard_arm");
        leftHammerClamp = leftGuardArm.getChild("left_hammer_clamp");
        rightMasonryLeg = root.getChild("right_masonry_leg");
        rightAnchorFoot = rightMasonryLeg.getChild("right_anchor_foot");
        leftMasonryLeg = root.getChild("left_masonry_leg");
        leftAnchorFoot = leftMasonryLeg.getChild("left_anchor_foot");
        rightLeatherPauldron = villageGuardian.getChild("right_leather_pauldron");
        leftLeatherPauldron = villageGuardian.getChild("left_leather_pauldron");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition guardian = root.addOrReplaceChild(
            "village_guardian",
            CubeListBuilder.create()
                .texOffs(IRON.u, IRON.v).addBox(-6.5F, -5.0F, -4.0F, 13.0F, 11.0F, 8.0F)
                .texOffs(BLACK_STEEL.u, BLACK_STEEL.v).addBox(-5.0F, 5.0F, -3.0F, 10.0F, 4.0F, 6.0F, new CubeDeformation(-0.1F)),
            PartPose.offset(0.0F, 8.0F, 0.0F)
        );
        final PartDefinition head = guardian.addOrReplaceChild(
            "guardian_head",
            CubeListBuilder.create()
                .texOffs(IRON.u + 36, IRON.v + 6).addBox(-4.5F, -4.0F, -3.5F, 9.0F, 5.0F, 7.0F)
                .texOffs(VISOR.u, VISOR.v).addBox(-4.0F, -2.0F, -4.25F, 8.0F, 2.0F, 1.0F)
                .texOffs(EYE.u, EYE.v).addBox(-3.0F, -1.65F, -4.5F, 2.0F, 1.0F, 1.0F)
                .texOffs(EYE.u, EYE.v).addBox(1.0F, -1.65F, -4.5F, 2.0F, 1.0F, 1.0F),
            PartPose.offset(0.0F, -6.0F, -1.25F)
        );
        final PartDefinition helmet = head.addOrReplaceChild(
            "leather_guard_helmet",
            CubeListBuilder.create()
                .texOffs(STEEL.u, STEEL.v).addBox(-5.0F, -5.8F, -4.0F, 10.0F, 3.0F, 8.0F)
                .texOffs(PALE_STEEL.u, PALE_STEEL.v).addBox(-5.5F, -3.0F, -4.6F, 11.0F, 1.0F, 9.0F),
            PartPose.ZERO
        );
        helmet.addOrReplaceChild(
            "iron_brow",
            CubeListBuilder.create()
                .texOffs(PALE_STEEL.u, PALE_STEEL.v).addBox(-4.0F, -1.0F, -1.0F, 8.0F, 1.0F, 2.0F)
                .texOffs(SILVER.u, SILVER.v).addBox(-0.5F, -2.0F, -1.2F, 1.0F, 4.0F, 1.0F)
                .texOffs(IRON.u, IRON.v).addBox(-5.0F, -0.5F, 0.2F, 1.0F, 4.0F, 5.0F)
                .texOffs(IRON.u, IRON.v).mirror().addBox(4.0F, -0.5F, 0.2F, 1.0F, 4.0F, 5.0F),
            PartPose.offset(0.0F, -2.0F, -4.1F)
        );
        guardian.addOrReplaceChild(
            "leather_harness",
            CubeListBuilder.create()
                .texOffs(LEATHER.u, LEATHER.v).addBox(-6.8F, -4.8F, -4.3F, 2.0F, 11.0F, 1.0F)
                .texOffs(LEATHER.u, LEATHER.v).addBox(4.6F, -4.8F, -4.3F, 2.0F, 11.0F, 1.0F)
                .texOffs(HIDE.u, HIDE.v).addBox(-5.0F, -1.0F, -4.5F, 10.0F, 2.0F, 1.0F),
            PartPose.ZERO
        );
        guardian.addOrReplaceChild(
            "blue_tabard",
            CubeListBuilder.create()
                .texOffs(TABARD.u, TABARD.v).addBox(-3.5F, -1.0F, -1.0F, 7.0F, 9.0F, 2.0F)
                .texOffs(TABARD.u + 12, TABARD.v + 16).addBox(-3.0F, 7.0F, -0.6F, 3.0F, 4.0F, 1.0F)
                .texOffs(TABARD.u + 18, TABARD.v + 16).addBox(0.0F, 7.0F, -0.6F, 3.0F, 4.0F, 1.0F),
            PartPose.offset(0.0F, 1.0F, -4.1F)
        );
        final PartDefinition bellCore = guardian.addOrReplaceChild(
            "village_bell_core",
            CubeListBuilder.create()
                .texOffs(BRASS.u, BRASS.v).addBox(-2.5F, -2.0F, -2.0F, 5.0F, 5.0F, 4.0F)
                .texOffs(GOLD.u, GOLD.v).addBox(-3.0F, 2.5F, -2.5F, 6.0F, 1.0F, 5.0F)
                .texOffs(GOLD.u + 20, GOLD.v + 8).addBox(-2.0F, -2.75F, -1.5F, 4.0F, 3.0F, 3.0F),
            PartPose.offset(0.0F, 0.1F, -6.1F)
        );
        bellCore.addOrReplaceChild(
            "village_bell_clapper",
            CubeListBuilder.create()
                .texOffs(BLACK_STEEL.u, BLACK_STEEL.v).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 3.0F, 1.0F)
                .texOffs(GOLD.u, GOLD.v).addBox(-1.0F, 2.0F, -1.0F, 2.0F, 2.0F, 2.0F),
            PartPose.offset(0.0F, 3.0F, -0.75F)
        );
        final PartDefinition ring = bellCore.addOrReplaceChild(
            "chime_ring", CubeListBuilder.create(), PartPose.offset(0, 0.5F, -3.3F)
        );
        for (int i = 0; i < 12; i++) {
            ring.addOrReplaceChild("chime_mark_" + i,
                CubeListBuilder.create().texOffs(GOLD.u, GOLD.v).addBox(-1, 4.5F, -0.5F, 2, 1, 1)
                    .texOffs(EYE.u, EYE.v).addBox(-0.5F, 5.5F, -0.5F, 1, i % 3 == 0 ? 2 : 1, 1),
                PartPose.offsetAndRotation(0, 0, 0, 0, 0, i * Mth.TWO_PI / 12));
        }
        final PartDefinition bow = guardian.addOrReplaceChild(
            "folded_defense_bow",
            CubeListBuilder.create()
                .texOffs(LEATHER.u, LEATHER.v).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 10.0F, 2.0F)
                .texOffs(BRASS.u, BRASS.v).addBox(-4.0F, -0.7F, -0.7F, 8.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(4.85F, 0.6F, 4.33F, 0.0F, 0.18F, 0.12F)
        );
        bow.addOrReplaceChild(
            "upper_bow_limb",
            CubeListBuilder.create().texOffs(HIDE.u, HIDE.v)
                .addBox(-0.8F, -6.0F, -0.8F, 2.0F, 6.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, -4.0F, 0.0F, 0.0F, 0.0F, 0.35F)
        );
        bow.addOrReplaceChild(
            "lower_bow_limb",
            CubeListBuilder.create().texOffs(HIDE.u, HIDE.v)
                .addBox(-0.8F, 0.0F, -0.8F, 2.0F, 6.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, 4.0F, 0.0F, 0.0F, 0.0F, -0.35F)
        );
        guardian.addOrReplaceChild(
            "right_leather_pauldron",
            CubeListBuilder.create().texOffs(PALE_STEEL.u + 22, PALE_STEEL.v + 12)
                .addBox(-6.0F, -2.0F, -3.5F, 7.0F, 4.0F, 7.0F)
                .texOffs(GOLD.u, GOLD.v).addBox(-3.6F, -0.95F, -3.8F, 2.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(-6.2F, -3.27F, 0.0F, 0.0F, 0.0F, -0.1F)
        );
        guardian.addOrReplaceChild(
            "left_leather_pauldron",
            CubeListBuilder.create().texOffs(PALE_STEEL.u + 22, PALE_STEEL.v + 12).mirror()
                .addBox(-1.0F, -2.0F, -3.5F, 7.0F, 4.0F, 7.0F)
                .texOffs(GOLD.u, GOLD.v).addBox(1.6F, -0.95F, -3.8F, 2.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(6.2F, -3.27F, 0.0F, 0.0F, 0.0F, 0.1F)
        );
        guardian.addOrReplaceChild(
            "moss_patch",
            CubeListBuilder.create().texOffs(HIDE.u, HIDE.v)
                .addBox(-2.2F, -2.0F, -0.5F, 4.4F, 4.0F, 1.0F),
            PartPose.offsetAndRotation(-3.8F, 3.3F, -4.2F, 0.0F, 0.0F, -0.12F)
        );

        final PartDefinition rightArm = root.addOrReplaceChild(
            "right_guard_arm",
            CubeListBuilder.create()
                .texOffs(STEEL.u + 18, STEEL.v + 7).addBox(-4.0F, -2.0F, -3.0F, 5.0F, 10.0F, 6.0F),
            PartPose.offsetAndRotation(-8.6F, 7.0F, 0.0F, 0.02F, 0.0F, 0.08F)
        );
        rightArm.addOrReplaceChild(
            "right_forged_forearm",
            CubeListBuilder.create().texOffs(IRON.u + 12, IRON.v + 8)
                .addBox(-3.0F, -1.0F, -2.5F, 3.0F, 6.0F, 5.0F),
            PartPose.offsetAndRotation(-2.0F, 5.0F, 0.0F, 0.0F, 0.0F, 0.08F)
        );
        final PartDefinition rightClamp = rightArm.addOrReplaceChild(
            "right_hammer_clamp",
            CubeListBuilder.create()
                .texOffs(BLACK_STEEL.u + 14, BLACK_STEEL.v + 10).addBox(-4.5F, -1.0F, -4.0F, 7.0F, 6.0F, 8.0F)
                .texOffs(IRON.u, IRON.v).addBox(-5.8F, 0.0F, -3.0F, 2.0F, 5.0F, 2.0F)
                .texOffs(IRON.u, IRON.v).addBox(-5.8F, 0.0F, 1.0F, 2.0F, 5.0F, 2.0F)
                .texOffs(STEEL.u, STEEL.v).addBox(-3.0F, 4.75F, -2.0F, 4.0F, 1.0F, 4.0F)
                .texOffs(SILVER.u, SILVER.v).addBox(-2.0F, 5.12F, -1.0F, 2.0F, 1.0F, 2.0F),
            PartPose.offset(-1.0F, 8.0F, 0.0F)
        );
        rightClamp.addOrReplaceChild(
            "right_inner_clamp_digit",
            CubeListBuilder.create().texOffs(PALE_STEEL.u, PALE_STEEL.v)
                .addBox(-1.0F, -2.5F, -1.0F, 2.0F, 5.0F, 2.0F),
            PartPose.offsetAndRotation(-0.42F, 3.65F, -3.56F, -0.16F, 0.0F, 0.0F)
        );
        rightClamp.addOrReplaceChild(
            "right_outer_clamp_digit",
            CubeListBuilder.create().texOffs(PALE_STEEL.u, PALE_STEEL.v)
                .addBox(-1.0F, -2.5F, -1.0F, 2.0F, 5.0F, 2.0F),
            PartPose.offsetAndRotation(-2.83F, 3.65F, -3.56F, -0.16F, 0.0F, 0.0F)
        );
        final PartDefinition leftArm = root.addOrReplaceChild(
            "left_guard_arm",
            CubeListBuilder.create().texOffs(STEEL.u + 18, STEEL.v + 7).mirror()
                .addBox(-1.0F, -2.0F, -3.0F, 5.0F, 10.0F, 6.0F),
            PartPose.offsetAndRotation(8.6F, 7.0F, 0.0F, 0.02F, 0.0F, -0.08F)
        );
        leftArm.addOrReplaceChild(
            "left_forged_forearm",
            CubeListBuilder.create().texOffs(IRON.u + 12, IRON.v + 8).mirror()
                .addBox(0.0F, -1.0F, -2.5F, 3.0F, 6.0F, 5.0F),
            PartPose.offsetAndRotation(2.0F, 5.0F, 0.0F, 0.0F, 0.0F, -0.08F)
        );
        final PartDefinition leftClamp = leftArm.addOrReplaceChild(
            "left_hammer_clamp",
            CubeListBuilder.create().texOffs(BLACK_STEEL.u + 14, BLACK_STEEL.v + 10).mirror()
                .addBox(-2.5F, -1.0F, -4.0F, 7.0F, 6.0F, 8.0F)
                .texOffs(IRON.u, IRON.v).addBox(3.8F, 0.0F, -3.0F, 2.0F, 5.0F, 2.0F)
                .texOffs(IRON.u, IRON.v).addBox(3.8F, 0.0F, 1.0F, 2.0F, 5.0F, 2.0F)
                .texOffs(STEEL.u, STEEL.v).addBox(-1.0F, 4.75F, -2.0F, 4.0F, 1.0F, 4.0F)
                .texOffs(SILVER.u, SILVER.v).addBox(0.0F, 5.12F, -1.0F, 2.0F, 1.0F, 2.0F),
            PartPose.offset(1.0F, 8.0F, 0.0F)
        );
        leftClamp.addOrReplaceChild(
            "left_inner_clamp_digit",
            CubeListBuilder.create().texOffs(PALE_STEEL.u, PALE_STEEL.v).mirror()
                .addBox(-1.0F, -2.5F, -1.0F, 2.0F, 5.0F, 2.0F),
            PartPose.offsetAndRotation(0.42F, 3.65F, -3.56F, -0.16F, 0.0F, 0.0F)
        );
        leftClamp.addOrReplaceChild(
            "left_outer_clamp_digit",
            CubeListBuilder.create().texOffs(PALE_STEEL.u, PALE_STEEL.v).mirror()
                .addBox(-1.0F, -2.5F, -1.0F, 2.0F, 5.0F, 2.0F),
            PartPose.offsetAndRotation(2.83F, 3.65F, -3.56F, -0.16F, 0.0F, 0.0F)
        );

        final PartDefinition rightLeg = root.addOrReplaceChild(
            "right_masonry_leg",
            CubeListBuilder.create()
                .texOffs(IRON.u + 6, IRON.v + 16).addBox(-3.0F, 0.0F, -3.0F, 5.0F, 7.0F, 6.0F)
                .texOffs(BLACK_STEEL.u, BLACK_STEEL.v).addBox(-2.0F, 6.0F, -2.0F, 3.0F, 3.0F, 4.0F),
            PartPose.offset(-4.3F, 14.0F, 0.0F)
        );
        final PartDefinition rightFoot = rightLeg.addOrReplaceChild(
            "right_anchor_foot",
            CubeListBuilder.create().texOffs(BLACK_STEEL.u + 12, BLACK_STEEL.v + 28)
                .addBox(-4.0F, 0.0F, -5.0F, 7.0F, 3.0F, 8.0F),
            PartPose.offset(0.0F, 7.0F, 0.0F)
        );
        rightFoot.addOrReplaceChild(
            "right_inner_anchor_toe",
            CubeListBuilder.create().texOffs(STEEL.u, STEEL.v)
                .addBox(-1.0F, -2.5F, -1.0F, 2.0F, 5.0F, 2.0F),
            PartPose.offsetAndRotation(-1.0F, 1.09F, -3.8F, -1.18F, 0.0F, 0.0F)
        );
        rightFoot.addOrReplaceChild(
            "right_outer_anchor_toe",
            CubeListBuilder.create().texOffs(STEEL.u, STEEL.v)
                .addBox(-1.0F, -2.5F, -1.0F, 2.0F, 5.0F, 2.0F),
            PartPose.offsetAndRotation(-3.1F, 1.09F, -3.4F, -1.18F, 0.16F, 0.0F)
        );
        final PartDefinition leftLeg = root.addOrReplaceChild(
            "left_masonry_leg",
            CubeListBuilder.create().texOffs(IRON.u + 6, IRON.v + 16).mirror()
                .addBox(-2.0F, 0.0F, -3.0F, 5.0F, 7.0F, 6.0F)
                .texOffs(BLACK_STEEL.u, BLACK_STEEL.v).addBox(-1.0F, 6.0F, -2.0F, 3.0F, 3.0F, 4.0F),
            PartPose.offset(4.3F, 14.0F, 0.0F)
        );
        final PartDefinition leftFoot = leftLeg.addOrReplaceChild(
            "left_anchor_foot",
            CubeListBuilder.create().texOffs(BLACK_STEEL.u + 12, BLACK_STEEL.v + 28).mirror()
                .addBox(-3.0F, 0.0F, -5.0F, 7.0F, 3.0F, 8.0F),
            PartPose.offset(0.0F, 7.0F, 0.0F)
        );
        leftFoot.addOrReplaceChild(
            "left_inner_anchor_toe",
            CubeListBuilder.create().texOffs(STEEL.u, STEEL.v).mirror()
                .addBox(-1.0F, -2.5F, -1.0F, 2.0F, 5.0F, 2.0F),
            PartPose.offsetAndRotation(1.0F, 1.09F, -3.8F, -1.18F, 0.0F, 0.0F)
        );
        leftFoot.addOrReplaceChild(
            "left_outer_anchor_toe",
            CubeListBuilder.create().texOffs(STEEL.u, STEEL.v).mirror()
                .addBox(-1.0F, -2.5F, -1.0F, 2.0F, 5.0F, 2.0F),
            PartPose.offsetAndRotation(3.1F, 1.09F, -3.4F, -1.18F, -0.16F, 0.0F)
        );
        final PartDefinition spine = root.addOrReplaceChild(
            "masonry_spine",
            CubeListBuilder.create()
                .texOffs(STEEL.u + 17, STEEL.v + 12).addBox(-3.0F, -8.0F, -2.0F, 6.0F, 8.0F, 4.0F)
                .texOffs(IRON.u, IRON.v).addBox(-2.0F, -11.0F, -1.5F, 4.0F, 3.0F, 3.0F),
            PartPose.offset(0.0F, 8.0F, 4.5F)
        );
        spine.addOrReplaceChild(
            "back_bell_bracket",
            CubeListBuilder.create().texOffs(BRASS.u, BRASS.v)
                .addBox(-4.0F, -1.0F, -1.5F, 8.0F, 2.0F, 3.0F, new CubeDeformation(0.0F, 0.0F, 0.1F)),
            PartPose.offset(0.0F, -9.5F, 0.0F)
        );
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        guardianHead.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD, -0.95F, 0.95F);
        guardianHead.xRot += state.xRot * Mth.DEG_TO_RAD * 0.45F;
        final float pace = state.walkAnimationPos * 0.42F;
        // Finish walking before the supporting foot has to take the full weight.
        final float stance = state.pose.active() ? BossFootwork.step(state.pose,
            -state.pose.move().windup(), 3 - state.pose.move().windup(),
            state.pose.move().strike() + state.pose.move().recovery() - 3,
            state.pose.move().strike() + state.pose.move().recovery()).plant() : 0;
        final float repel = Math.clamp(state.repelProgress, 0.0F, 1.0F) * (1 - stance);
        final float stride = Math.clamp(state.walkAnimationSpeed, 0F, 1F)
            * (1 - stance) * (1 - Math.min(1, 3 * repel));
        final float step = Mth.cos(pace) * stride;
        final float transfer = Mth.sin(pace) * stride;
        final float press = Math.max(0, 1.5F * repel - 0.5F);
        final boolean slam = state.pose.move() == BossMove.SENTINEL_SLAM;
        // Set the back foot before stepping into the blow. For the bell, plant
        // a wide stance in two beats and release the weight one side at a time.
        final var right = slam ? BossFootwork.step(state.pose, -13, -2, 8, 18)
            : BossFootwork.step(state.pose, -25, -15, 13, 21);
        final var left = slam ? BossFootwork.step(state.pose, -19, -14, 18, 24)
            : BossFootwork.step(state.pose, -14, -5, 5, 13);
        final float rightLift = Math.max(0, transfer) * Math.max(0, transfer) * 1.65F + 2.72F * right.lift();
        final float leftLift = Math.min(0, transfer) * Math.min(0, transfer) * 1.65F
            + 2.28F * left.lift() + 5.6F * press * (1 - press);
        anchor(rightMasonryLeg, rightAnchorFoot, -1, rightLift,
            3.7F * step + (slam ? -4.55F : 1.35F) * right.plant(),
            (slam ? 1.05F : 2.28F) * right.plant());
        anchor(leftMasonryLeg, leftAnchorFoot, 1, leftLift,
            -3.7F * step + (slam ? 2.65F : -1.35F) * left.plant() - 2.6F * press,
            (slam ? 1.28F : 2.28F) * left.plant() + 0.85F * press);
        final float weight = 0.42F * (rightLift - leftLift) - (slam ? 0.54F * right.plant() : 0);
        villageGuardian.x += weight;
        masonrySpine.x += weight;
        rightGuardArm.x += weight;
        leftGuardArm.x += weight;
        final float rest = (1 - state.power) * (1 - state.pose.weight());
        villageGuardian.y += 0.48F * rest + 0.36F * transfer * transfer;
        villageGuardian.zRot += 0.036F * transfer;
        rightGuardArm.xRot += 0.2F * rest - 0.26F * step - repel * 1.2F;
        rightGuardArm.yRot -= repel * 0.55F;
        leftGuardArm.xRot += 0.2F * rest + 0.26F * step - repel * 0.55F;
        leftGuardArm.yRot += repel * 0.25F;
        rightHammerClamp.xRot -= repel * 0.25F;
        leftHammerClamp.xRot -= repel * 0.12F;
        animateSpecial(state.pose);
        rightLeatherPauldron.xRot += rightGuardArm.xRot * 0.28F;
        leftLeatherPauldron.xRot += leftGuardArm.xRot * 0.28F;
        foldedDefenseBow.zRot += repel * 0.16F;
        leatherGuardHelmet.xRot -= 0.025F * state.power;
        // A suspended bell should rock on its bracket, with the clapper trailing behind.
        final float ring = Mth.sin(state.ageInTicks * 0.32F);
        villageBellCore.zRot += 0.08F * transfer + ring * (0.035F * state.power + 0.14F * repel);
        clapper.zRot += 0.15F * step + Mth.sin(state.ageInTicks * 0.32F - 0.8F) * (0.08F * state.power + 0.28F * repel);
    }

    /** A rigid seven-unit post leans into the step. Keep the ankle on its
     * footprint and counter-rotate the anchor so all four sole corners land together. */
    private static void anchor(final ModelPart post, final ModelPart foot, final int side,
                               final float lift, final float reach, final float spread) {
        final float turn = -side * 0.14F * spread;
        final float angle = (float) Math.asin(reach / foot.y);
        post.setRotation(angle, turn, 0);
        post.x += side * spread - reach * (float) Math.sin(turn);
        post.y = 21 - lift - foot.y * (float) Math.cos(angle);
        post.z = reach * (1 - (float) Math.cos(turn));
        foot.xRot = -angle;
    }

    private void animateSpecial(final BossPose pose) {
        chimeRing.visible = false;
        if (!pose.active()) return;
        // Reach the impact pose exactly at release. Let the mass settle after the hit.
        final float fall = Math.clamp((pose.windup() - 0.73F) / 0.27F, 0, 1);
        final float load = Math.min(1, pose.windup() * 1.65F) * (1 - fall);
        final float contact = fall * (1 - pose.strike());
        final float settle = pose.strike() * (1 - pose.recovery());
        if (pose.move() == BossMove.SENTINEL_SLAM) {
            final float drop = -1.35F * load + 3.01F * contact + 2.7F * settle;
            final float arm = -2.67F * load - 0.30F * contact - 0.17F * settle;
            final float wrist = -0.28F * load + 0.31F * contact + 0.17F * settle;
            villageGuardian.y += drop;
            masonrySpine.y += drop;
            villageGuardian.xRot += -0.20F * load + 0.38F * contact + 0.24F * settle;
            guardianHead.xRot += 0.33F * load - 0.17F * contact;
            rightGuardArm.y += drop;
            leftGuardArm.y += drop;
            rightGuardArm.xRot += arm;
            leftGuardArm.xRot += arm;
            rightGuardArm.yRot += 0.38F * load;
            leftGuardArm.yRot -= 0.38F * load;
            rightHammerClamp.xRot += wrist;
            leftHammerClamp.xRot += wrist;
            villageBellCore.xRot += 0.28F * load - 0.48F * contact;
            clapper.xRot += 0.67F * contact - 0.47F * settle;
            return;
        }

        // Uncover the bell, then throw the sound forward as both fists recoil.
        final float spread = 0.88F * load + 0.52F * contact + 0.25F * settle;
        final float lift = 0.56F * load + 1.36F * contact + 0.42F * settle;
        rightGuardArm.xRot -= lift;
        leftGuardArm.xRot -= lift;
        rightGuardArm.zRot += spread;
        leftGuardArm.zRot -= spread;
        rightGuardArm.yRot += 0.44F * contact;
        leftGuardArm.yRot -= 0.44F * contact;
        rightHammerClamp.zRot -= 0.58F * load;
        leftHammerClamp.zRot += 0.58F * load;
        villageGuardian.xRot += -0.17F * load + 0.17F * contact;
        guardianHead.xRot += 0.21F * load - 0.18F * contact;
        villageBellCore.z -= 1.45F * load + 2.25F * contact;
        villageBellCore.zRot += 0.16F * load - 0.36F * contact + 0.21F * settle;
        clapper.zRot += 0.75F * load - 1.10F * contact + 0.82F * settle;
        final float pulse = (load + contact + pose.strike()) * Math.max(0, 1 - 3 * pose.recovery());
        chimeRing.visible = pulse > 0.01F;
        chimeRing.xScale = chimeRing.yScale = pulse * (1.02F + 0.78F * pose.strike());
        chimeRing.zRot += 1.7F * pose.windup() + 1.25F * pose.strike();
        chimeRing.z -= 14.0F * pose.strike();
    }

    public static void extractRenderState(
        final IronboundSentinelEntity entity,
        final State state,
        final float partialTicks
    ) {
        state.charged = entity.presentationCharged();
        final Phase phase = entity.presentationPhase();
        state.pose = entity.bossAction().pose(partialTicks);
        state.repelProgress = REPEL.sample(entity, partialTicks,
            !state.pose.active() && (phase == Phase.REPEL || phase == Phase.SEIZE));
        state.power = POWER.sample(entity, partialTicks, state.charged);
    }

    public static final class State extends LivingEntityRenderState {
        public BossPose pose = BossPose.IDLE;
        public float repelProgress;
        public boolean charged;
        public float power;
    }
}
