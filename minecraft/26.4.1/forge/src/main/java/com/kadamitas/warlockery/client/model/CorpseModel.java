package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.undead.CorpseEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;

public final class CorpseModel extends EntityModel<CorpseModel.State> {
    public static final int TEXTURE_WIDTH = 192;
    public static final int TEXTURE_HEIGHT = 64;

    private static final PoseBlend REST = new PoseBlend(11.0F);
    private final ModelPart hips;
    private final ModelPart torso;
    private final ModelPart head;
    private final ModelPart jaw;
    private final ModelPart dragArm;
    private final ModelPart braceArm;
    private final ModelPart looseBinding;
    private final ModelPart stiffLeg;
    private final ModelPart foldedLeg;
    private final ModelPart knee;

    public CorpseModel(final ModelPart root) {
        super(root);
        hips = root.getChild("hips");
        torso = hips.getChild("reknit_torso");
        head = torso.getChild("head");
        jaw = head.getChild("dropped_jaw");
        dragArm = torso.getChild("drag_arm");
        braceArm = torso.getChild("brace_arm");
        looseBinding = dragArm.getChild("loose_binding");
        stiffLeg = hips.getChild("stiff_leg");
        foldedLeg = hips.getChild("folded_leg");
        knee = foldedLeg.getChild("knee");
    }

    public static LayerDefinition createBodyLayer() {
        // Atlas rows: skin, ash, sockets, eye, bone, wound / tunic, sleeve, lining, trousers, boots, binding.
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition hips = mesh.getRoot().addOrReplaceChild("hips",
            CubeListBuilder.create().texOffs(64, 32).addBox(-3.5F, -2, -2.5F, 7, 3, 5),
            PartPose.offset(0, 13, 0));
        final PartDefinition torso = hips.addOrReplaceChild("reknit_torso",
            CubeListBuilder.create().texOffs(0, 32).addBox(-3.5F, -10, -2.5F, 7, 10, 5)
                .texOffs(64, 32).addBox(-4, -10.25F, -2.65F, 4, 7, 5)
                .texOffs(32, 32).addBox(0, -9.75F, -2.6F, 4, 7, 5)
                .texOffs(160, 32).addBox(-0.5F, -9, 2.2F, 1, 9, 1),
            PartPose.rotation(0.22F, 0, -0.045F));
        torso.addOrReplaceChild("split_seam",
            CubeListBuilder.create().texOffs(64, 0).addBox(-1.7F, -3.4F, -0.18F, 3, 7, 1)
                .texOffs(160, 0).addBox(-0.95F, -2.5F, -0.32F, 1, 5, 1),
            PartPose.offsetAndRotation(-0.9F, -6.0F, -2.6F, 0, 0, 0.16F));
        torso.addOrReplaceChild("stitch_bridge",
            CubeListBuilder.create().texOffs(128, 0).addBox(-2, -2.7F, -0.5F, 4, 1, 1)
                .texOffs(128, 0).addBox(-1.5F, -0.65F, -0.5F, 3, 1, 1)
                .texOffs(128, 0).addBox(-1, 1.35F, -0.5F, 2, 1, 1),
            PartPose.offsetAndRotation(-1, -5.9F, -2.65F, 0, 0, 0.16F));

        torso.addOrReplaceChild("torn_hem",
            CubeListBuilder.create().texOffs(0, 32).addBox(0.6F, -1, -2.8F, 3, 4, 1)
                .texOffs(32, 32).addBox(-3.6F, -1, -2.78F, 2, 3, 1)
                .texOffs(160, 32).addBox(-4, -2.4F, -2.85F, 8, 1, 6)
                .texOffs(128, 32).addBox(1, -2.9F, -3.05F, 2, 2, 1),
            PartPose.rotation(0, 0, -0.05F));

        final PartDefinition head = torso.addOrReplaceChild("head",
            CubeListBuilder.create().texOffs(0, 0).addBox(-3, -5, -3, 6, 5, 6)
                .texOffs(32, 0).addBox(-3.08F, -5.08F, -3.08F, 2, 2, 3)
                .texOffs(160, 0).addBox(-2.1F, -4.7F, -3.2F, 1, 2, 1)
                .texOffs(64, 0).addBox(-2.6F, -2.6F, -3.14F, 2, 2, 1)
                .texOffs(64, 0).addBox(0.6F, -2.6F, -3.14F, 2, 2, 1)
                .texOffs(96, 0).addBox(0.85F, -2.25F, -3.28F, 1, 1, 1)
                .texOffs(64, 0).addBox(-2, -0.48F, -3.06F, 4, 1, 1)
                .texOffs(128, 0).addBox(-1.6F, -0.4F, -3.23F, 1, 1, 1)
                .texOffs(128, 0).addBox(0.5F, -0.4F, -3.23F, 1, 1, 1),
            PartPose.offsetAndRotation(-0.45F, -10.75F, -0.9F, -0.24F, 0.08F, -0.18F));
        head.addOrReplaceChild("dropped_jaw",
            CubeListBuilder.create().texOffs(32, 0).addBox(-2.5F, 0, -4.5F, 5, 1, 5)
                .texOffs(128, 0).addBox(-2, -0.55F, -4.57F, 1, 1, 1),
            PartPose.offsetAndRotation(0.16F, -0.2F, 1.65F, 0.3F, 0.0F, 0.05F));

        final PartDefinition drag = torso.addOrReplaceChild("drag_arm",
            CubeListBuilder.create().texOffs(32, 32).addBox(-1.5F, -1, -1.5F, 3, 7, 3)
                .texOffs(32, 0).addBox(-1.55F, 5.6F, -1.65F, 3, 7, 3)
                .texOffs(160, 32).addBox(-2.0F, 8.1F, -2.0F, 4, 2, 4)
                .texOffs(0, 0).addBox(-1.45F, 12.2F, -1.5F, 1, 2, 1)
                .texOffs(0, 0).addBox(0.35F, 12.2F, -1.5F, 1, 2, 1),
            PartPose.offsetAndRotation(-5, -8.5F, 0, -0.31F, 0, 0.14F));
        drag.addOrReplaceChild("loose_binding",
            CubeListBuilder.create().texOffs(160, 32).addBox(-0.5F, 0, -0.5F, 1, 4, 1),
            PartPose.offsetAndRotation(-1.36F, 9, 1.15F, 0.4F, 0, 0.24F));
        final PartDefinition brace = torso.addOrReplaceChild("brace_arm",
            CubeListBuilder.create().texOffs(0, 32).addBox(-1.5F, -1, -1.5F, 3, 7, 3),
            PartPose.offsetAndRotation(5, -8.5F, 0, -0.47F, 0, -0.12F));
        brace.addOrReplaceChild("brace_forearm",
            CubeListBuilder.create().texOffs(0, 0).addBox(-1.5F, -0.35F, -1.5F, 3, 6, 3)
                .texOffs(160, 32).addBox(-2, 0.5F, -2, 4, 1, 4)
                .texOffs(160, 0).addBox(0.4F, 1.45F, -1.6F, 1, 2, 1),
            PartPose.offsetAndRotation(0, 5.4F, 0, -0.81F, -0.24F, 0));
        hips.addOrReplaceChild("stiff_leg",
            CubeListBuilder.create().texOffs(96, 32).addBox(-1.5F, 0, -2, 3, 7, 4)
                .texOffs(128, 32).addBox(-1.49F, 6, -1.75F, 3, 5, 3)
                .texOffs(128, 32).addBox(-1.48F, 8.95F, -3.5F, 3, 2, 2),
            PartPose.offset(-1.85F, 0, 0));
        final PartDefinition leg = hips.addOrReplaceChild("folded_leg",
            CubeListBuilder.create().texOffs(96, 32).addBox(-2, 0, -2, 4, 6, 4),
            PartPose.offsetAndRotation(1.95F, 0, 0, -0.25F, 0.12F, 0));
        leg.addOrReplaceChild("knee",
            CubeListBuilder.create().texOffs(32, 0).addBox(-1.5F, -0.4F, -1.5F, 3, 5.6F, 3)
                .texOffs(128, 32).addBox(-1.55F, 3.6F, -3.35F, 3, 2, 2)
                .texOffs(128, 32).addBox(-1.65F, 2.58F, -1.65F, 3.3F, 3, 3.3F)
                .texOffs(160, 32).addBox(-2.08F, 0.3F, -2.08F, 4.16F, 1, 4.16F),
            PartPose.offsetAndRotation(0, 4.87F, 0, 0.52F, 0, 0));
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    public static void extractRenderState(final CorpseEntity entity, final State state, final float partialTicks) {
        state.rest = REST.sample(entity, partialTicks, entity.isDormant());
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float rest = state.rest;
        final float awake = 1.0F - rest;
        final float pace = state.walkAnimationPos * 0.58F;
        final float stride = Math.min(state.walkAnimationSpeed, 1.0F) * awake;
        final float step = Mth.cos(pace) * stride;
        final float swing = Mth.sin(pace) * stride;
        final float breath = Mth.sin(state.ageInTicks * 0.095F) * awake;

        // Rotate the whole rig about the pelvis as it falls. Lower it only as the feet clear the floor.
        hips.xRot = -Mth.HALF_PI * rest;
        hips.y += (1.0F - Mth.cos(hips.xRot)) * 7.65F;
        torso.xRot += 0.025F * breath - 0.22F * rest;
        torso.zRot += 0.055F * step;
        head.yRot += awake * Math.clamp(state.yRot * Mth.DEG_TO_RAD, -1.0F, 1.0F) + rest * 0.46F;
        head.xRot += awake * Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.6F, 0.6F) + rest * 0.22F;
        head.zRot += 0.065F * swing;
        jaw.xRot += 0.09F * breath + 0.08F * Math.abs(swing) + 0.18F * rest;
        stiffLeg.xRot += 0.58F * step;
        foldedLeg.xRot -= 0.49F * step + 0.27F * rest;
        knee.xRot += Math.max(0, swing) * 0.44F + rest * 0.4F;
        dragArm.xRot -= 0.24F * step;
        dragArm.zRot += 0.55F * rest;
        braceArm.xRot += 0.44F * step + 0.045F * breath;
        braceArm.zRot -= 0.38F * rest;
        looseBinding.xRot += 0.25F * swing + 0.09F * breath - 0.58F * rest;
    }

    public static final class State extends LivingEntityRenderState {
        public float rest;
    }
}
