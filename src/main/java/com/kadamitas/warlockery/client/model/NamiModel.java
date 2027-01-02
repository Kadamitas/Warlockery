package com.kadamitas.warlockery.client.model;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;

/** Nami retains the slim skin layout, with a fan comb and a two-joint fall of hair. */
public final class NamiModel extends HumanoidModel<NamiModel.State> {
    private final ModelPart hair;
    private final ModelPart tips;
    private final ModelPart leftPanel;
    private final ModelPart rightPanel;

    public NamiModel(final ModelPart root) {
        super(root);
        hair = head.getChild("hair");
        tips = hair.getChild("tips");
        leftPanel = body.getChild("left_panel");
        rightPanel = body.getChild("right_panel");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = PlayerModel.createMesh(CubeDeformation.NONE, true);
        final PartDefinition head = mesh.getRoot().getChild("head");
        final PartDefinition body = mesh.getRoot().getChild("body");
        final PartDefinition hair = head.addOrReplaceChild("hair",
            CubeListBuilder.create().texOffs(8, 0).addBox(-3.4F, 0, -0.65F, 4, 6, 1)
                .texOffs(9, 0).addBox(0.45F, 0, -0.55F, 3, 7, 1)
                .texOffs(26, 8).addBox(-1, 0.3F, -0.25F, 2, 5, 1),
            PartPose.offsetAndRotation(0, -2.25F, 4.02F, 0.14F, 0, 0));
        hair.addOrReplaceChild("tips",
            CubeListBuilder.create().texOffs(8, 0).addBox(-2.6F, -0.35F, -0.5F, 3, 7, 1)
                .texOffs(26, 8).addBox(0.3F, 0, -0.35F, 2, 5, 1)
                .texOffs(27, 8).addBox(-1, 5.2F, -0.6F, 1, 4, 1),
            PartPose.offsetAndRotation(0, 5.8F, 0, 0.08F, 0, 0.06F));
        for (int side : new int[]{-1, 1}) {
            final String prefix = side > 0 ? "left_" : "right_";
            head.addOrReplaceChild(prefix + "fin",
                CubeListBuilder.create().texOffs(26, 8).addBox(-1, -2, 0, 2, 3, 1)
                    .texOffs(27, 8).addBox(-0.5F, -3.5F, 0.1F, 1, 4, 1)
                    .texOffs(18, 6).addBox(-0.5F, -0.5F, -0.45F, 1, 1, 1),
                PartPose.offsetAndRotation(side * 4.15F, -2.35F, -0.9F, -0.7F, -side * 0.45F, side * 0.62F));
            body.addOrReplaceChild(prefix + "panel",
                CubeListBuilder.create().texOffs(36, 52).addBox(-2, 0, -0.5F, 4, 3, 1)
                    .texOffs(39, 52).addBox(-1, 2.5F, -0.4F, 2, 2, 1)
                    .texOffs(26, 8).addBox(-1, 0.4F, -0.18F, 2, 5, 1),
                PartPose.offsetAndRotation(side * 2.1F, 10.25F, 2.25F, 0.25F, 0, -side * 0.14F));
        }
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float water = state.water;
        final float pace = state.walkAnimationPos * 0.6662F;
        final float step = Math.min(state.walkAnimationSpeed, 1.0F) * Mth.cos(pace);
        final float current = state.ageInTicks * 0.17F;
        // Let the lower locks trail a turn without cutting through the shoulders.
        hair.yRot -= head.yRot * 0.68F;
        hair.xRot += Math.max(0, -head.xRot) + 0.65F * water + 0.05F * Mth.sin(current);
        tips.xRot += 0.11F * Mth.sin(current - 0.85F) + Math.abs(step) * 0.16F;
        tips.zRot += step * 0.12F + 0.08F * Mth.sin(current - 1.4F);
        leftPanel.xRot += Math.max(0, leftLeg.xRot) + 0.46F * water;
        rightPanel.xRot += Math.max(0, rightLeg.xRot) + 0.46F * water;
        final float paddle = Mth.sin(current) * 0.22F;
        leftArm.zRot -= water * (0.58F + paddle);
        rightArm.zRot += water * (0.58F + paddle);
        leftLeg.xRot += water * paddle;
        rightLeg.xRot -= water * paddle;
    }

    public static final class State extends HumanoidRenderState {
        public float water;
    }
}
