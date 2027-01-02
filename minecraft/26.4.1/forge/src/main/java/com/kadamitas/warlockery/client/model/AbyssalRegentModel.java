package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.boss.BossMove;
import com.kadamitas.warlockery.entity.boss.BossPose;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyEntity;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyRules.Intent;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyRules.PhaseState;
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

public final class AbyssalRegentModel extends EntityModel<AbyssalRegentModel.State> {
    public static final int TEXTURE_WIDTH = 384;
    public static final int TEXTURE_HEIGHT = 128;

    // The two rows of the atlas are divided into 64-pixel material tiles.
    private record Tile(int u, int v) {}

    private static final Tile MIDNIGHT = new Tile(6, 6);
    private static final Tile VIOLET = new Tile(134, 6);
    private static final Tile PLUM = new Tile(198, 6);
    private static final Tile INK = new Tile(262, 6);
    private static final Tile GOLD = new Tile(326, 6);
    private static final Tile GILT = new Tile(6, 70);
    private static final Tile BRASS = new Tile(70, 70);
    private static final Tile AMETHYST = new Tile(134, 70);
    private static final Tile AURA = new Tile(198, 70);
    private static final Tile PEARL = new Tile(262, 70);
    private static final Tile DAMASK = new Tile(326, 70);

    private static final PoseBlend COMMAND = new PoseBlend(7.0F);
    private static final PoseBlend PHASE = new PoseBlend(6.0F);

    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart halo;
    private final ModelPart abyssalStar;
    private final ModelPart shroud;
    private final ModelPart train;
    private final Side right;
    private final Side left;

    private static final class Side {
        final ModelPart crownHorn;
        final ModelPart earTuft;
        final ModelPart pennant;
        final ModelPart arm;
        final ModelPart forearm;
        final ModelPart shard;
        final ModelPart upperWing;
        final ModelPart wingTip;
        final ModelPart lowerWing;
        final ModelPart tail;

        Side(final ModelPart body, final ModelPart head, final ModelPart shroud, final String prefix) {
            crownHorn = head.getChild(prefix + "crown_horn");
            earTuft = head.getChild(prefix + "ear_tuft");
            arm = body.getChild(prefix + "arm");
            forearm = arm.getChild("forearm");
            shard = forearm.getChild("bracer_stone");
            upperWing = body.getChild(prefix + "upper_wing");
            wingTip = upperWing.getChild("tip");
            lowerWing = body.getChild(prefix + "lower_wing");
            pennant = lowerWing.getChild("pennant");
            tail = shroud.getChild(prefix + "streamer");
        }
    }

    public AbyssalRegentModel(final ModelPart root) {
        super(root);
        body = root.getChild("body");
        head = body.getChild("head");
        halo = body.getChild("eclipse_ring");
        abyssalStar = body.getChild("breastplate").getChild("abyssal_star");
        shroud = body.getChild("shroud");
        train = shroud.getChild("train");
        right = new Side(body, head, shroud, "right_");
        left = new Side(body, head, shroud, "left_");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition body = mesh.getRoot().addOrReplaceChild(
            "body",
            CubeListBuilder.create()
                .texOffs(MIDNIGHT.u, MIDNIGHT.v).addBox(-4.5F, -5.5F, -3.0F, 9, 10, 6)
                .texOffs(VIOLET.u, VIOLET.v).addBox(-3.5F, 3.5F, -2.5F, 7, 4, 5)
                .texOffs(GOLD.u, GOLD.v).addBox(-4.0F, 5.1F, -3.0F, 8, 1, 6)
                .texOffs(DAMASK.u, DAMASK.v).addBox(-5.0F, -6.2F, -3.25F, 10, 2, 7),
            PartPose.ZERO
        );
        body.addOrReplaceChild(
            "mantle",
            CubeListBuilder.create()
                .texOffs(DAMASK.u, DAMASK.v).addBox(-3.5F, -4.0F, 0, 7, 11, 2)
                .texOffs(BRASS.u, BRASS.v).addBox(-1.5F, -1.0F, 1.7F, 3, 3, 1)
                .texOffs(AMETHYST.u, AMETHYST.v).addBox(-0.5F, 0, 1.9F, 1, 1, 1),
            PartPose.offset(0, -1.0F, 2.3F)
        );
        addHead(body);
        addHeart(body);
        addShroud(body);
        for (int side = -1; side <= 1; side += 2) {
            final String prefix = side < 0 ? "right_" : "left_";
            body.addOrReplaceChild(
                prefix + "cape_yoke",
                CubeListBuilder.create().texOffs(GOLD.u, GOLD.v).addBox(-3, -0.5F, -0.5F, 6, 1, 1),
                PartPose.offsetAndRotation(side * 2.5F, -3.4F, 4.36F, 0, 0, -side * 0.42F)
            );
            addArm(body, side, prefix);
            addWings(body, side, prefix);
        }
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void addHead(final PartDefinition body) {
        final PartDefinition head = body.addOrReplaceChild(
            "head",
            CubeListBuilder.create()
                .texOffs(MIDNIGHT.u + 6, MIDNIGHT.v + 16).addBox(-4, -7, -3.5F, 8, 7, 7)
                .texOffs(INK.u, INK.v).addBox(-3.5F, -5.8F, -3.8F, 7, 5, 1)
                .texOffs(VIOLET.u, VIOLET.v).addBox(-2.5F, -1.6F, -4.0F, 5, 2, 2)
                .texOffs(GOLD.u, GOLD.v).addBox(-4.5F, -7.6F, -4.0F, 9, 2, 8)
                .texOffs(GILT.u, GILT.v).addBox(-1.5F, -9.9F, -4.18F, 3, 4, 2)
                .texOffs(GILT.u, GILT.v).addBox(-0.5F, -12.5F, -3.9F, 1, 3, 1)
                .texOffs(AMETHYST.u, AMETHYST.v).addBox(-0.5F, -8.65F, -4.73F, 1, 2, 1),
            PartPose.offset(0, -5.8F, -0.75F)
        );
        head.addOrReplaceChild(
            "crown_pearl",
            CubeListBuilder.create().texOffs(PEARL.u, PEARL.v).addBox(-1, -1, -0.5F, 2, 2, 1),
            PartPose.offsetAndRotation(0, -12.5F, -3.6F, 0, 0, Mth.PI * 0.25F)
        );
        for (int side = -1; side <= 1; side += 2) {
            final String prefix = side < 0 ? "right_" : "left_";
            head.addOrReplaceChild(
                prefix + "gaze",
                CubeListBuilder.create()
                    .texOffs(GILT.u, GILT.v).addBox(-1.5F, -0.5F, -0.97F, 3, 1, 1)
                    .texOffs(BRASS.u, BRASS.v).addBox(-1.5F, -1.55F, -0.86F, 3, 1, 1),
                PartPose.offsetAndRotation(side * 1.98F, -3.47F, -3.64F, 0, 0, -side * 0.23F)
            );
            head.addOrReplaceChild(
                prefix + "cheek_guard",
                CubeListBuilder.create()
                    .texOffs(VIOLET.u, VIOLET.v).addBox(-0.5F, -3, -0.5F, 1, 6, 3)
                    .texOffs(PEARL.u, PEARL.v).addBox(-0.5F, 1.7F, -0.8F, 1, 3, 1),
                PartPose.offsetAndRotation(side * 3.82F, -3.0F, -3.38F, 0, 0, side * 0.14F)
            );
            final PartDefinition horn = head.addOrReplaceChild(
                prefix + "crown_horn",
                CubeListBuilder.create()
                    .texOffs(GOLD.u, GOLD.v).addBox(-1, -4.45F, -1, 2, 5, 2)
                    .texOffs(GILT.u, GILT.v).addBox(-1, -3.3F, -1.13F, 2, 1, 1, new CubeDeformation(0.06F)),
                PartPose.offsetAndRotation(side * 3.2F, -6.8F, -1.78F, -0.23F, 0, side * 0.65F)
            );
            horn.addOrReplaceChild(
                "tine",
                CubeListBuilder.create()
                    .texOffs(PLUM.u, PLUM.v).addBox(-1, -3.67F, -1, 2, 4, 2)
                    .texOffs(AURA.u, AURA.v).addBox(-0.5F, -5.44F, -0.5F, 1, 2, 1),
                PartPose.offsetAndRotation(0, -3.9F, 0, 0.13F, 0, -side * 0.89F)
            );
            head.addOrReplaceChild(
                prefix + "ear_tuft",
                CubeListBuilder.create().mirror(side < 0)
                    .texOffs(PLUM.u, PLUM.v).addBox(side < 0 ? -3 : 0, -1.2F, -0.5F, 3, 3, 1)
                    .texOffs(AMETHYST.u, AMETHYST.v).addBox(side < 0 ? -5 : 3, -1.2F, -0.46F, 2, 2, 1)
                    .texOffs(GOLD.u, GOLD.v).addBox(side < 0 ? -6 : 0, -1.81F, -0.56F, 6, 1, 1),
                PartPose.offsetAndRotation(side * 3.91F, -3.15F, -1.0F, 0, -side * 0.63F, -side * 0.37F)
            );
        }
        final PartDefinition halo = body.addOrReplaceChild(
            "eclipse_ring", CubeListBuilder.create(), PartPose.offset(0, -11.8F, 3.8F)
        );
        for (int i = 0; i < 12; i++) {
            final float angle = i * Mth.PI / 6.0F;
            final float radius = 11.1F;
            final CubeListBuilder arc = CubeListBuilder.create().texOffs(BRASS.u, BRASS.v)
                .addBox(-2.5F, -0.5F, -0.5F, 5, 1, 1);
            if (i % 3 == 0) {
                arc.texOffs(GILT.u, GILT.v).addBox(-1, -1, -0.86F, 2, 2, 2);
            }
            halo.addOrReplaceChild(
                "arc_" + i, arc,
                PartPose.offsetAndRotation(radius * Mth.sin(angle), -radius * Mth.cos(angle), 0, 0, 0, angle)
            );
        }
    }

    private static void addHeart(final PartDefinition body) {
        final PartDefinition breastplate = body.addOrReplaceChild(
            "breastplate",
            CubeListBuilder.create()
                .texOffs(GOLD.u, GOLD.v).addBox(-3, -3, -0.66F, 6, 6, 2)
                .texOffs(INK.u, INK.v).addBox(-2.5F, -2.5F, -0.82F, 5, 5, 1),
            PartPose.offsetAndRotation(0, 0.16F, -3.22F, 0, 0, Mth.PI * 0.25F)
        );
        for (int ray = 0; ray < 4; ray++) {
            breastplate.addOrReplaceChild(
                "star_point_" + ray,
                CubeListBuilder.create().texOffs(GILT.u, GILT.v).addBox(-0.5F, -4.65F, -0.5F, 1, 3, 1),
                PartPose.offsetAndRotation(0, 0, -0.45F, 0, 0, (ray + 0.5F) * Mth.HALF_PI)
            );
        }
        breastplate.addOrReplaceChild(
            "abyssal_star",
            CubeListBuilder.create()
                .texOffs(AMETHYST.u, AMETHYST.v).addBox(-2, -2, -0.5F, 4, 4, 1)
                .texOffs(AURA.u, AURA.v).addBox(-1.5F, -1.5F, -0.7F, 3, 3, 1)
                .texOffs(INK.u, INK.v).addBox(-1, -1, -0.92F, 2, 2, 1)
                .texOffs(GILT.u, GILT.v).addBox(-0.5F, -0.5F, -1.04F, 1, 1, 1),
            PartPose.offset(0, 0, -1)
        );
    }

    private static void addArm(final PartDefinition body, final int side, final String prefix) {
        final PartDefinition arm = body.addOrReplaceChild(
            prefix + "arm",
            CubeListBuilder.create()
                .texOffs(MIDNIGHT.u, MIDNIGHT.v).addBox(-1.5F, 0, -1.5F, 3, 7, 3)
                .texOffs(134, 34).addBox(-2.5F, -1.8F, -2.5F, 5, 4, 5)
                .texOffs(GOLD.u, GOLD.v).addBox(-2.5F, 2.2F, -2.5F, 5, 1, 5)
                .texOffs(DAMASK.u, DAMASK.v).addBox(-1.5F, -2.7F, -1.8F, 3, 1, 4),
            PartPose.offsetAndRotation(side * 5.8F, -4.0F, -0.4F, -0.16F, 0, -side * 0.29F)
        );
        final PartDefinition forearm = arm.addOrReplaceChild(
            "forearm",
            CubeListBuilder.create()
                .texOffs(148, 34).addBox(-1.5F, -1, -2, 3, 6, 4)
                .texOffs(GOLD.u, GOLD.v).addBox(-2, 4.4F, -2.5F, 4, 1, 5)
                .texOffs(INK.u, INK.v).addBox(-1.5F, 5.2F, -1.5F, 3, 2, 3)
                .texOffs(PEARL.u, PEARL.v).addBox(-1.5F, 7.2F, -1.5F, 1, 2, 1)
                .texOffs(PEARL.u, PEARL.v).addBox(0.5F, 7.2F, -1.5F, 1, 2, 1),
            PartPose.offsetAndRotation(0, 6, 0, -0.35F, 0, side * 0.24F)
        );
        forearm.addOrReplaceChild(
            "bracer_stone",
            CubeListBuilder.create().texOffs(AMETHYST.u, AMETHYST.v).addBox(-1, -1, -0.5F, 2, 2, 1)
                .texOffs(AURA.u, AURA.v).addBox(-0.5F, -0.5F, -0.61F, 1, 1, 1),
            PartPose.offsetAndRotation(0, 2, -2.18F, 0, 0, Mth.PI * 0.25F)
        );
    }

    private static void addShroud(final PartDefinition body) {
        final PartDefinition shroud = body.addOrReplaceChild(
            "shroud",
            CubeListBuilder.create()
                .texOffs(MIDNIGHT.u, MIDNIGHT.v).addBox(-4, 0, -3, 8, 9, 6)
                .texOffs(VIOLET.u, VIOLET.v).addBox(-5, 7.5F, -3.4F, 10, 5, 7)
                .texOffs(332, 88).addBox(-2.5F, 0, -3.7F, 5, 12, 1)
                .texOffs(GOLD.u, GOLD.v).addBox(-2.5F, 11.5F, -3.8F, 5, 1, 1)
                .texOffs(DAMASK.u, DAMASK.v).addBox(-1.5F, 12.5F, -3.04F, 3, 2, 1),
            PartPose.offset(0, 6, 0)
        );
        for (int side = -1; side <= 1; side += 2) {
            shroud.addOrReplaceChild(
                side < 0 ? "right_braid" : "left_braid",
                CubeListBuilder.create().texOffs(GOLD.u, GOLD.v)
                    .addBox(-0.5F, -2.5F, -0.5F, 1, 5, 1),
                PartPose.offsetAndRotation(side * 1.13F, 3.3F, -3.44F, 0, 0, side * 0.47F)
            );
            shroud.addOrReplaceChild(
                side < 0 ? "right_streamer" : "left_streamer",
                CubeListBuilder.create()
                    .texOffs(VIOLET.u, VIOLET.v).addBox(-1.5F, -1, -2.5F, 3, 12, 5)
                    .texOffs(PLUM.u, PLUM.v).addBox(-1.0F, 10, -2, 2, 5, 4)
                    .texOffs(GOLD.u, GOLD.v).addBox(-0.5F, 14.5F, -1.5F, 1, 2, 3),
                PartPose.offsetAndRotation(side * 3.25F, 1.25F, 0.1F, 0.14F, 0, -side * 0.2F)
            );
        }
        shroud.addOrReplaceChild(
            "train",
            CubeListBuilder.create()
                .texOffs(352, 88).addBox(-4.5F, -1, -0.75F, 9, 15, 2)
                .texOffs(GOLD.u, GOLD.v).addBox(-4.5F, 14, -0.75F, 9, 1, 2),
            PartPose.offsetAndRotation(0, 0.2F, 2.95F, 0.18F, 0, 0)
        );
    }

    // The outer feathers and inner vanes share a banded pattern across the two hinges.
    // Overlap the joints in depth so they stay closed even at the apex of a stroke.
    private static void addWings(final PartDefinition body, final int side, final String prefix) {
        final boolean right = side < 0;
        final PartDefinition wing = body.addOrReplaceChild(
            prefix + "upper_wing",
            CubeListBuilder.create().mirror(right)
                .texOffs(65, 1).addBox(right ? -5 : -1, 0, -1, 6, 14, 2)
                .texOffs(83, 1).addBox(right ? -12 : 5, 0, -1, 7, 12, 2)
                .texOffs(VIOLET.u, VIOLET.v).addBox(right ? -12 : -1, -1.45F, -1.55F, 13, 3, 3)
                .texOffs(GOLD.u, GOLD.v).addBox(right ? -11 : 1, -1.83F, -1.62F, 10, 1, 3),
            PartPose.offsetAndRotation(side * 3.2F, -5.38F, 3.45F, -0.05F, -side * 0.22F, -side * 0.66F)
        );
        wing.addOrReplaceChild(
            "tip",
            CubeListBuilder.create().mirror(right)
                .texOffs(65, 20).addBox(right ? -4 : -2, 0, -0.5F, 6, 10, 1)
                .texOffs(81, 20).addBox(right ? -8 : 4, 0, -0.5F, 4, 8, 1)
                .texOffs(93, 20).addBox(right ? -12 : 8, 0, -0.5F, 4, 6, 1)
                .texOffs(105, 20).addBox(right ? -15 : 12, 0, -0.5F, 3, 4, 1)
                .texOffs(115, 20).addBox(right ? -18 : 15, 0, -0.5F, 3, 2, 1)
                .texOffs(PLUM.u, PLUM.v).addBox(right ? -14 : -2, -1.15F, -0.96F, 16, 2, 2)
                .texOffs(AURA.u, AURA.v).addBox(right ? -19 : 9, -0.98F, -1.07F, 10, 1, 2),
            PartPose.offsetAndRotation(side * 11.5F, 0, 0.23F, 0, -side * 0.09F, -side * 0.06F)
        );
        final PartDefinition vane = body.addOrReplaceChild(
            prefix + "lower_wing",
            CubeListBuilder.create().mirror(right)
                .texOffs(65, 34).addBox(right ? -5 : -1, 0, -1, 6, 11, 2)
                .texOffs(83, 34).addBox(right ? -10 : 5, 0, -1, 5, 9, 2)
                .texOffs(DAMASK.u, DAMASK.v).addBox(right ? -10 : -1, -0.9F, -1.2F, 11, 2, 2)
                .texOffs(PLUM.u, PLUM.v).addBox(right ? -10 : 1, -0.81F, -1.37F, 9, 1, 2),
            PartPose.offsetAndRotation(side * 3.25F, 2.6F, 4.31F, 0.18F, -side * 0.31F, side * 0.32F)
        );
        vane.addOrReplaceChild(
            "pennant",
            CubeListBuilder.create().mirror(right)
                .texOffs(65, 49).addBox(right ? -4 : -2, 0, -0.5F, 6, 7, 1)
                .texOffs(81, 49).addBox(right ? -8 : 4, 0, -0.5F, 4, 5, 1)
                .texOffs(93, 49).addBox(right ? -12 : 8, 0, -0.5F, 4, 3, 1)
                .texOffs(AMETHYST.u, AMETHYST.v).addBox(right ? -13 : -2, -0.64F, -0.63F, 15, 1, 1),
            PartPose.offsetAndRotation(side * 9.5F, 0, 0.25F, 0, -side * 0.12F, -side * 0.29F)
        );
    }

    private static void animateSide(
        final Side rig, final int side, final float phase, final float glide, final float command, final float pulse
    ) {
        final float beat = side * (0.084F + 0.076F * glide);
        rig.upperWing.zRot += Mth.sin(phase) * beat - side * command * 0.17F;
        rig.upperWing.yRot -= Mth.cos(phase) * beat * 1.35F;
        rig.wingTip.zRot += Mth.sin(phase - 0.82F) * beat * 1.42F;
        rig.wingTip.yRot -= Mth.cos(phase - 0.82F) * beat * 0.65F;
        rig.lowerWing.zRot += Mth.sin(phase - 1.1F) * beat + side * command * 0.17F;
        rig.lowerWing.yRot -= Mth.cos(phase - 1.1F) * beat;
        rig.pennant.zRot += Mth.sin(phase - 1.95F) * beat * 1.64F;
        rig.earTuft.yRot -= side * (glide * 0.21F + Mth.sin(phase - 0.37F) * 0.06F - command * 0.17F);
        rig.crownHorn.zRot += side * pulse * 0.065F;
        rig.arm.zRot -= side * (command * 0.39F + Mth.sin(phase) * 0.042F);
        rig.arm.xRot -= command * 0.57F;
        rig.forearm.xRot -= command * 0.73F + Mth.sin(phase - 0.76F) * 0.1F;
        rig.forearm.yRot += command * side * 0.28F;
        rig.shard.zRot += side * phase * 0.22F;
        rig.shard.z -= pulse * 0.55F;
        rig.tail.xRot += glide * 0.36F + Mth.sin(phase - 1.1F + side * 0.42F) * 0.11F;
        rig.tail.zRot -= side * (Mth.cos(phase - 1.4F) * 0.04F + command * 0.09F);
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float phase = state.ageInTicks * 0.085F;
        final float glide = Math.clamp(state.walkAnimationSpeed, 0.0F, 1.0F) * (1 - state.pose.weight());
        final float command = Math.clamp(state.commandProgress, 0.0F, 1.0F) * (1 - state.pose.weight());
        final float pulse = Math.clamp(state.pulse, 0.0F, 1.0F);
        body.y += Mth.sin(phase) * 0.48F - command * 0.62F;
        body.xRot += glide * 0.11F;
        head.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD * 0.72F, -0.85F, 0.85F);
        head.xRot += Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.34F, 0.46F) - glide * 0.08F;
        halo.zRot += state.ageInTicks * 0.014F;
        halo.xRot += pulse * 0.16F;
        abyssalStar.z -= Mth.sin(state.ageInTicks * 0.18F) * 0.1F + command * 0.35F;
        abyssalStar.yScale = abyssalStar.xScale = 1.0F + pulse * 0.12F;
        shroud.xRot += glide * 0.12F;
        train.xRot += glide * 0.31F + Mth.sin(phase - 1.48F) * 0.085F;
        animateSide(right, -1, phase, glide, command, pulse);
        animateSide(left, 1, phase, glide, command, pulse);
        if (state.pose.active()) vortex(state.pose);
    }

    private void vortex(final BossPose pose) {
        final float charge = TideMotion.gather(pose);
        final float hit = TideMotion.impact(pose);
        final float fall = TideMotion.settle(pose);
        final boolean outward = pose.move() == BossMove.REGENT_UNDERTOW;
        // A closed mantle opens for the repulse. Spread wings fold inward for the pull.
        final float spread = outward ? hit + 0.46F * fall : charge;
        final float fold = outward ? charge : hit + 0.52F * fall;
        body.y -= 2.8F * charge + 1.4F * hit;
        body.xRot += 0.17F * hit + 0.11F * fall - 0.14F * charge;
        head.xRot += 0.21F * charge - 0.13F * hit;
        halo.zRot += (outward ? -1 : 1) * Mth.TWO_PI * pose.windup();
        halo.xRot += 0.32F * charge - 0.17F * hit;
        abyssalStar.z -= 0.8F * charge + 1.42F * hit;
        abyssalStar.xScale += 0.22F * charge + 0.35F * hit;
        abyssalStar.yScale = abyssalStar.xScale;
        if (outward) {
            // The repulse kicks the floating body back. The hem fans out after the shoulders.
            final var kick = BossFootwork.step(pose, -5, 1, 5, 18);
            final var flare = BossFootwork.step(pose, -2, 6, 11, 29);
            body.z += 1.74F * kick.plant() - 0.87F * charge;
            body.y -= 0.85F * kick.lift();
            shroud.xRot -= 0.29F * kick.plant() - 0.17F * charge;
            train.xRot += 0.27F * charge + 0.61F * flare.plant();
            final float sweep = 0.33F * flare.plant() - 0.16F * charge;
            right.tail.zRot += sweep;
            left.tail.zRot -= sweep;
            right.tail.xRot -= 0.26F * flare.lift();
            left.tail.xRot -= 0.26F * flare.lift();
        } else {
            // Wind the lower mantle against the shoulders, then pull the trailing silk into the vortex.
            final var turn = BossFootwork.step(pose, -10, 1, 8, 23);
            final var trail = BossFootwork.step(pose, -4, 7, 14, 32);
            final float twist = 0.32F * charge - 0.39F * turn.plant();
            body.yRot += twist;
            head.yRot -= 0.78F * twist;
            body.z += 1.14F * turn.plant() - 0.64F * charge;
            body.y -= 0.24F * trail.plant();
            shroud.yRot += 0.66F * turn.plant() - 0.54F * trail.plant() - 0.43F * charge;
            shroud.xRot -= 0.2F * turn.plant();
            train.xRot += 0.23F * charge + 0.44F * trail.plant();
            train.zRot += 0.24F * charge - 0.36F * trail.plant();
            right.tail.xRot += 0.43F * charge - 0.41F * turn.plant();
            left.tail.xRot += 0.35F * trail.plant() - 0.23F * charge;
        }
        vortexSide(right, -1, spread, fold, hit, fall);
        vortexSide(left, 1, spread, fold, hit, fall);
    }

    private static void vortexSide(final Side rig, final int sign, final float spread, final float fold,
                                  final float hit, final float fall) {
        rig.arm.xRot -= 0.43F * fold + 0.28F * spread + 0.34F * hit;
        rig.arm.zRot += sign * (0.31F * fold - 1.05F * spread);
        rig.arm.yRot += sign * (0.26F * fold - 0.93F * spread);
        rig.forearm.xRot -= 0.51F * fold + 0.17F * spread - 0.18F * fall;
        rig.forearm.yRot += sign * (0.22F * fold - 0.28F * spread);
        rig.shard.z -= 0.42F * spread + 0.72F * hit;
        rig.upperWing.yRot -= sign * (0.75F * fold - 0.16F * spread);
        rig.upperWing.zRot -= sign * (0.34F * spread - 0.22F * fold);
        rig.wingTip.zRot += sign * (0.27F * fold - 0.12F * spread + 0.22F * fall);
        rig.lowerWing.zRot += sign * (0.21F * spread - 0.29F * fold);
        rig.lowerWing.yRot -= sign * 0.47F * fold;
        rig.pennant.yRot -= sign * (0.45F * fold - 0.18F * fall);
        rig.tail.zRot -= sign * (0.52F * spread + 0.27F * hit);
    }

    public static void extractRenderState(
        final InfernalHierarchyEntity entity,
        final State state,
        final float partialTicks
    ) {
        state.pose = entity.bossAction().pose(partialTicks);
        final Intent intent = entity.presentationIntent();
        state.commandProgress = COMMAND.sample(entity, partialTicks, switch (intent) {
            case COMMAND, FEAR_PULSE, PHASE_TELEGRAPH, PHASE_COMMIT -> true;
            default -> false;
        });
        state.phasePulse = entity.presentationPhaseState() != PhaseState.NONE;
        state.pulse = PHASE.sample(entity, partialTicks, state.phasePulse);
    }

    public static final class State extends LivingEntityRenderState {
        public BossPose pose = BossPose.IDLE;
        public float commandProgress;
        public boolean phasePulse;
        public float pulse;
    }
}
