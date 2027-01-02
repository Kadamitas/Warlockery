package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.boss.BossMove;
import com.kadamitas.warlockery.entity.boss.BossPose;
import com.kadamitas.warlockery.entity.undead.DeathEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

public final class DeathModel extends EntityModel<DeathModel.State> implements ArmedModel<DeathModel.State> {
    public static final int TEXTURE_WIDTH = 128;
    public static final int TEXTURE_HEIGHT = 128;

    private final ModelPart reaper;
    private final ModelPart hood;
    private final ModelPart jaw;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart scythe;
    private final ModelPart blade;
    private final ModelPart mantle;
    private final ModelPart robe;
    private final ModelPart rightRobeTail;
    private final ModelPart leftRobeTail;

    public DeathModel(final ModelPart root) {
        super(root);
        reaper = root.getChild("reaper");
        hood = reaper.getChild("hood");
        jaw = hood.getChild("jaw");
        rightArm = reaper.getChild("right_arm");
        leftArm = reaper.getChild("left_arm");
        scythe = rightArm.getChild("scythe");
        blade = scythe.getChild("blade");
        mantle = reaper.getChild("mantle");
        robe = reaper.getChild("split_robe");
        rightRobeTail = robe.getChild("right_robe_tail");
        leftRobeTail = robe.getChild("left_robe_tail");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition reaper = root.addOrReplaceChild(
            "reaper",
            CubeListBuilder.create().texOffs(0, 0).addBox(-3.0F, -2.0F, -2.0F, 6.0F, 10.0F, 4.0F),
            PartPose.offset(0.0F, 1.0F, 0.0F)
        );

        reaper.addOrReplaceChild(
            "mantle",
            CubeListBuilder.create()
                .texOffs(72, 50).addBox(-4.5F, -2.0F, -0.5F, 9.0F, 8.0F, 1.0F)
                .texOffs(22, 0).addBox(-3.5F, 5.5F, -0.4F, 7.0F, 12.0F, 0.8F)
                .texOffs(0, 50).addBox(-2.0F, 17.0F, -0.3F, 4.0F, 4.0F, 0.6F),
            PartPose.offsetAndRotation(0.0F, -0.6F, 2.3F, 0.19F, 0.0F, 0.0F)
        );
        reaper.addOrReplaceChild(
            "cowl",
            CubeListBuilder.create()
                .texOffs(72, 50).addBox(-4.5F, -1.0F, -3.5F, 9.0F, 2.0F, 7.0F)
                .texOffs(22, 0).addBox(-3.5F, 0.6F, -3.0F, 7.0F, 1.0F, 6.0F)
                .texOffs(32, 18).addBox(-3.5F, 6.0F, -2.5F, 7.0F, 1.0F, 3.0F),
            PartPose.offset(0.0F, -0.6F, 0.0F)
        );
        reaper.addOrReplaceChild(
            "soul_clasp",
            CubeListBuilder.create()
                .texOffs(30, 18).addBox(-1.0F, -1.0F, -0.5F, 2.0F, 2.0F, 1.0F)
                .texOffs(64, 0).addBox(-0.5F, -0.5F, -0.9F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 0.6F, -3.6F, 0.0F, 0.0F, Mth.PI * 0.25F)
        );
        final PartDefinition hood = reaper.addOrReplaceChild(
            "hood",
            CubeListBuilder.create()
                .texOffs(22, 0).addBox(-3.5F, -7.0F, -3.0F, 7.0F, 7.0F, 6.0F)
                .texOffs(22, 0).addBox(-3.5F, -7.2F, -4.6F, 7.0F, 1.0F, 3.0F)
                .texOffs(0, 0).addBox(-3.65F, -6.4F, -4.5F, 1.0F, 6.0F, 2.0F)
                .texOffs(0, 0).addBox(2.65F, -6.4F, -4.5F, 1.0F, 6.0F, 2.0F),
            PartPose.offset(0.0F, -1.5F, -0.2F)
        );
        hood.addOrReplaceChild(
            "hood_peak",
            CubeListBuilder.create()
                .texOffs(0, 0).addBox(-2.5F, -1.5F, -3.0F, 5.0F, 2.0F, 5.0F)
                .texOffs(0, 0).addBox(-1.5F, -1.35F, 1.5F, 3.0F, 2.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, -6.8F, 1.8F, -0.22F, 0.0F, 0.0F)
        );
        hood.addOrReplaceChild(
            "skull",
            CubeListBuilder.create().texOffs(50, 0).addBox(-2.5F, -2.5F, -0.5F, 5.0F, 4.0F, 1.0F),
            PartPose.offset(0.0F, -3.1F, -3.2F)
        );
        final PartDefinition jaw = hood.addOrReplaceChild(
            "jaw",
            CubeListBuilder.create().texOffs(72, 0).addBox(-1.5F, -0.5F, -0.5F, 3.0F, 2.0F, 1.0F),
            PartPose.offset(0.0F, -1.1F, -3.05F)
        );
        jaw.addOrReplaceChild(
            "teeth",
            CubeListBuilder.create()
                .texOffs(51, 0).addBox(-1.5F, -0.4F, -0.25F, 0.8F, 1.0F, 0.5F)
                .texOffs(53, 0).addBox(-0.4F, -0.4F, -0.25F, 0.8F, 1.0F, 0.5F)
                .texOffs(55, 0).addBox(0.7F, -0.4F, -0.25F, 0.8F, 1.0F, 0.5F),
            PartPose.offset(0.0F, 0.0F, -0.65F)
        );
        final PartDefinition rightSocket = hood.addOrReplaceChild(
            "right_eye",
            CubeListBuilder.create().texOffs(88, 0).addBox(-1.0F, -1.0F, -0.25F, 2.0F, 2.0F, 0.5F),
            PartPose.offset(-1.25F, -3.5F, -3.8F)
        );
        rightSocket.addOrReplaceChild(
            "pupil",
            CubeListBuilder.create().texOffs(64, 0).addBox(-0.5F, -0.5F, -0.25F, 1.0F, 1.0F, 0.5F),
            PartPose.offset(0.0F, 0.0F, -0.30F)
        );
        final PartDefinition leftSocket = hood.addOrReplaceChild(
            "left_eye",
            CubeListBuilder.create().texOffs(88, 0).mirror().addBox(-1.0F, -1.0F, -0.25F, 2.0F, 2.0F, 0.5F),
            PartPose.offset(1.25F, -3.5F, -3.8F)
        );
        leftSocket.addOrReplaceChild(
            "pupil",
            CubeListBuilder.create().texOffs(64, 0).mirror().addBox(-0.5F, -0.5F, -0.25F, 1.0F, 1.0F, 0.5F),
            PartPose.offset(0.0F, 0.0F, -0.30F)
        );
        hood.addOrReplaceChild(
            "nasal_cavity",
            CubeListBuilder.create().texOffs(102, 0).addBox(-0.5F, -0.5F, -0.25F, 1.0F, 1.0F, 0.5F),
            PartPose.offset(0.0F, -2.1F, -3.85F)
        );

        final PartDefinition rightArm = reaper.addOrReplaceChild(
            "right_arm",
            CubeListBuilder.create()
                .texOffs(0, 18).addBox(-2.5F, -1.0F, -1.5F, 3.0F, 10.0F, 3.0F)
                .texOffs(0, 0).addBox(-3.0F, 5.5F, -2.0F, 4.0F, 3.0F, 4.0F),
            PartPose.offsetAndRotation(-3.5F, -0.5F, 0.0F, -0.68F, 0.0F, 0.16F)
        );
        rightArm.addOrReplaceChild(
            "skeletal_hand",
            CubeListBuilder.create().texOffs(14, 18).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F),
            PartPose.offset(-1.0F, 9.35F, 0.0F)
        );
        final PartDefinition scythe = rightArm.addOrReplaceChild(
            "scythe",
            CubeListBuilder.create()
                .texOffs(24, 18).addBox(-0.5F, -18.0F, -0.5F, 1.0F, 26.0F, 1.0F)
                .texOffs(30, 18).addBox(-1.0F, -18.5F, -1.0F, 2.0F, 2.0F, 2.0F)
                .texOffs(30, 18).addBox(-0.8F, -16.0F, -0.8F, 1.6F, 1.0F, 1.6F)
                .texOffs(30, 18).addBox(-0.8F, 7.3F, -0.8F, 1.6F, 1.0F, 1.6F)
                .texOffs(64, 0).addBox(-0.5F, -18.0F, -1.3F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(-1.2F, 9.4F, -0.35F, 0.62F, 0.0F, -0.20F)
        );
        final PartDefinition blade = scythe.addOrReplaceChild(
            "blade",
            CubeListBuilder.create()
                .texOffs(30, 18).addBox(-8.0F, -1.0F, -0.5F, 8.0F, 2.0F, 1.0F)
                .texOffs(30, 18).addBox(-6.0F, 0.8F, -0.35F, 6.0F, 0.8F, 0.7F),
            PartPose.offsetAndRotation(0.0F, -17.5F, 0.0F, 0.0F, 0.0F, 0.09F)
        );
        final PartDefinition bend = blade.addOrReplaceChild(
            "blade_curve",
            CubeListBuilder.create().texOffs(30, 18).addBox(-4.0F, -1.0F, -0.45F, 4.0F, 2.0F, 0.9F),
            PartPose.offsetAndRotation(-7.5F, 0.0F, 0.0F, 0.0F, 0.0F, -0.55F)
        );
        bend.addOrReplaceChild(
            "blade_tip",
            CubeListBuilder.create().texOffs(54, 18).addBox(-4.0F, -0.5F, -0.35F, 4.0F, 1.0F, 0.7F),
            PartPose.offsetAndRotation(-3.8F, -0.25F, 0.0F, 0.0F, 0.0F, -0.45F)
        );

        final PartDefinition leftArm = reaper.addOrReplaceChild(
            "left_arm",
            CubeListBuilder.create().mirror()
                .texOffs(0, 18).addBox(-0.5F, -1.0F, -1.5F, 3.0F, 10.0F, 3.0F)
                .texOffs(0, 0).addBox(-1.0F, 5.5F, -2.0F, 4.0F, 3.0F, 4.0F),
            PartPose.offsetAndRotation(3.5F, -0.5F, 0.0F, -0.12F, 0.0F, -0.10F)
        );
        leftArm.addOrReplaceChild(
            "skeletal_hand",
            CubeListBuilder.create().texOffs(14, 18).mirror().addBox(-1.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F),
            PartPose.offset(1.0F, 9.35F, 0.0F)
        );

        final PartDefinition robe = reaper.addOrReplaceChild(
            "split_robe",
            CubeListBuilder.create()
                .texOffs(22, 0).addBox(-3.5F, -1.0F, -2.5F, 7.0F, 6.0F, 5.0F)
                .texOffs(22, 0).addBox(-2.0F, 3.0F, -1.5F, 4.0F, 10.0F, 3.0F),
            PartPose.offset(0.0F, 8.0F, 0.0F)
        );
        robe.addOrReplaceChild(
            "right_robe_tail",
            CubeListBuilder.create().texOffs(26, 50).addBox(-3.2F, 0.0F, -2.0F, 3.0F, 10.0F, 4.0F),
            PartPose.offsetAndRotation(-0.15F, 4.0F, 0.0F, 0.06F, 0.0F, 0.17F)
        );
        robe.addOrReplaceChild(
            "left_robe_tail",
            CubeListBuilder.create().texOffs(26, 50).mirror().addBox(0.2F, 0.0F, -2.0F, 3.0F, 10.0F, 4.0F),
            PartPose.offsetAndRotation(0.15F, 4.0F, 0.0F, -0.06F, 0.0F, -0.17F)
        );
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float pace = state.walkAnimationPos * 0.52F;
        final float glide = Math.clamp(state.walkAnimationSpeed, 0.0F, 1.0F);
        final float drift = Mth.sin(state.ageInTicks * 0.08F);
        final float ripple = Mth.sin(state.ageInTicks * 0.11F + 0.7F);
        final float wake = 0.16F * Mth.cos(pace) * glide + 0.07F * ripple;
        reaper.y += drift * 0.32F;
        rightRobeTail.xRot += glide * 0.32F + wake;
        leftRobeTail.xRot += glide * 0.32F - wake;
        mantle.xRot += glide * 0.4F + ripple * 0.05F;
        leftArm.xRot += wake * 0.8F;

        rightArm.xRot -= wake * 0.45F;
        hood.xRot = Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.7F, 0.65F);
        final BossPose pose = state.pose;
        if (pose.active()) {
            // Draw the weapon out, then accelerate through the final part of the warning.
            final float lift = (float) Mth.smoothstep(Math.min(1.0F, pose.windup() / 0.82F));
            final float release = Math.clamp((pose.windup() - 0.89F) / 0.11F, 0.0F, 1.0F);
            final float drop = release * release;
            final float load = lift * (1.0F - drop);
            final float hit = drop * (1.0F - pose.recovery());
            final float follow = pose.strike() * hit;
            if (pose.move() == BossMove.DEATH_KNELL) {
                // The butt of the shaft slides through the fist and strikes the ground.
                reaper.y += -4.6F * load + 0.74F * hit;
                hood.xRot += -0.44F * load + 0.31F * hit;
                jaw.y += 0.49F * (load + hit - follow);
                jaw.xRot += 0.26F * load;
                leftArm.xRot -= 2.52F * load + 1.36F * hit - 0.98F * follow;
                leftArm.zRot += 0.88F * load - 0.49F * hit;
                leftArm.yRot -= 0.46F * load + 0.33F * hit;
                rightArm.xRot += -1.21F * load + 0.47F * hit;
                rightArm.yRot += 0.48F * load;
                rightArm.zRot += 0.14F * hit;
                scythe.xRot += 1.27F * load - 0.41F * hit;
                scythe.zRot += 0.06F * load - 0.15F * hit;
                scythe.y += 5.88F * hit;
                mantle.xRot += 0.37F * load + 0.61F * (hit - follow);
                // Gather the hem on the ascent. The shock travels out through the cloth
                // after the shaft lands, with the back of the mantle settling last.
                final var gather = BossFootwork.step(pose, -29, -15, -7, 1);
                final var flare = BossFootwork.step(pose, -3, 4, 9, 23);
                final var trail = BossFootwork.step(pose, 0, 8, 13, 29);
                robe.xRot += 0.19F * gather.plant() - 0.1F * flare.plant();
                robe.y -= 0.62F * flare.plant();
                final float spread = 0.52F * flare.plant() - 0.09F * gather.plant();
                rightRobeTail.zRot += spread;
                leftRobeTail.zRot -= spread;
                rightRobeTail.xRot += 0.26F * gather.lift() - 0.24F * flare.lift();
                leftRobeTail.xRot += 0.21F * gather.lift() - 0.32F * flare.lift();
                mantle.xRot += 0.39F * trail.plant();
            } else {
                // A wide lateral cut. The hood keeps sight of the target while the robe trails the hips.
                reaper.yRot += 0.59F * load - 0.27F * hit - 0.55F * follow;
                reaper.xRot += -0.11F * load + 0.18F * hit;
                hood.xRot += -0.14F * load + 0.1F * hit;
                leftArm.xRot -= 0.81F * load + 0.17F * hit;
                leftArm.zRot -= 0.23F * load + 0.79F * hit;
                rightArm.xRot -= 0.58F * load + 0.25F * hit;
                rightArm.yRot += 0.44F * load - 0.2F * hit - 0.34F * follow;
                scythe.xRot += 1.51F * load + 1.83F * hit + 0.16F * follow;
                scythe.zRot += -0.49F * load + 0.27F * hit;
                blade.xRot -= 0.54F * hit;
                mantle.yRot += -0.22F * load + 0.55F * hit - 0.48F * follow;
                mantle.xRot += 0.48F * (hit - follow);
                // Wind the split hem against the shoulders. Each panel catches up
                // separately, carrying the turn past the blade's stopping point.
                final var coil = BossFootwork.step(pose, -35, -20, -9, 3);
                final var sweep = BossFootwork.step(pose, -5, 5, 10, 25);
                final var trail = BossFootwork.step(pose, -1, 9, 15, 30);
                robe.yRot += -0.33F * coil.plant() + 0.47F * sweep.plant();
                robe.zRot += 0.09F * coil.plant() - 0.14F * sweep.plant();
                rightRobeTail.zRot += 0.32F * coil.plant() + 0.19F * sweep.lift();
                rightRobeTail.xRot += 0.33F * coil.plant() - 0.47F * sweep.plant();
                leftRobeTail.zRot -= 0.36F * trail.plant();
                leftRobeTail.xRot += -0.24F * coil.plant() + 0.48F * trail.plant();
                mantle.zRot -= 0.14F * trail.plant();
            }
        }
        hood.yRot = Math.clamp(state.yRot * Mth.DEG_TO_RAD, -1.1F, 1.1F) - reaper.yRot;
    }

    @Override
    public void translateToHand(final State state, final HumanoidArm arm, final PoseStack poseStack) {
        reaper.translateAndRotate(poseStack);
        (arm == HumanoidArm.LEFT ? leftArm : rightArm).translateAndRotate(poseStack);
    }

    public static void extractRenderState(final DeathEntity entity, final State state, final float partialTicks) {
        state.pose = entity.bossAction().pose(partialTicks);
    }

    public static final class State extends ArmedEntityRenderState {
        public BossPose pose = BossPose.IDLE;
    }
}
