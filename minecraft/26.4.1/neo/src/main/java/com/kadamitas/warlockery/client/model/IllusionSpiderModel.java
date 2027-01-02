package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.illusion.MimicEntity;
import com.kadamitas.warlockery.entity.illusion.MimicryRules.Phase;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;

public final class IllusionSpiderModel extends EntityModel<IllusionSpiderModel.State> {
    public static final int TEXTURE_WIDTH = 384;
    public static final int TEXTURE_HEIGHT = 64;

    private static final PoseBlend SNARE = new PoseBlend(4.0F);
    private static final String[] LEG_NAMES = {"front", "middle_front", "middle_rear", "rear"};
    private final ModelPart head;
    private final ModelPart abdomen;
    private final ModelPart leftFang;
    private final ModelPart rightFang;
    private final ModelPart leftThread;
    private final ModelPart rightThread;
    private final Leg[] legs = new Leg[8];

    public IllusionSpiderModel(final ModelPart root) {
        super(root);
        head = root.getChild("shield_cephalothorax");
        abdomen = root.getChild("split_wedge_abdomen");
        leftFang = head.getChild("left_mandible");
        rightFang = head.getChild("right_mandible");
        leftThread = head.getChild("left_snare_strand");
        rightThread = head.getChild("right_snare_strand");
        for (int i = 0; i < legs.length; i++) {
            final ModelPart hip = root.getChild(LEG_NAMES[i / 2] + (i % 2 == 0 ? "_left_leg" : "_right_leg"));
            final ModelPart upper = hip.getChild("upper");
            final ModelPart lower = upper.getChild("lower");
            legs[i] = new Leg(hip, upper, lower, lower.getChild("hook"));
        }
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition head = root.addOrReplaceChild(
            "shield_cephalothorax",
            CubeListBuilder.create().texOffs(0, 0).addBox(-5, -2, -4, 10, 4, 8)
                .texOffs(64, 0).addBox(-3, -3.2F, -3.25F, 6, 3, 5)
                .texOffs(192, 0).addBox(-5, -2.6F, -4.35F, 10, 2, 3)
                .texOffs(64, 32).addBox(-3, -1, -4.22F, 6, 2, 1),
            PartPose.offset(0, 14.45F, -4.85F)
        );
        final PartDefinition abdomen = root.addOrReplaceChild(
            "split_wedge_abdomen",
            CubeListBuilder.create().texOffs(256, 32).addBox(-3, -1, -3, 6, 3, 5)
                .texOffs(0, 0).addBox(-2.5F, -4, 0, 5, 4, 8)
                .texOffs(64, 16).addBox(-5, -4.5F, 0.35F, 10, 4, 8)
                .texOffs(192, 0).addBox(-3, -5.9F, 2, 6, 3, 5)
                .texOffs(320, 32).addBox(-1, -6.14F, 3.4F, 2, 1, 2)
                .texOffs(128, 0).addBox(-3, -1.15F, -4.6F, 6, 3, 5),
            PartPose.offsetAndRotation(0, 15, 2, 0.21F, 0, 0)
        );
        for (int side : new int[]{-1, 1}) {
            final String prefix = side > 0 ? "left_" : "right_";
            head.addOrReplaceChild(prefix + "eyes",
                CubeListBuilder.create().texOffs(0, 32).addBox(-1, -1, -0.5F, 2, 2, 1)
                    .texOffs(320, 0).addBox(side * 1.7F - 0.5F, -1.35F, -0.4F, 1, 1, 1),
                PartPose.offset(side * 1.45F, 0.15F, -4.25F));
            head.addOrReplaceChild(prefix + "mandible",
                CubeListBuilder.create().texOffs(192, 0).addBox(-1, -1, -3, 2, 2, 4)
                    .texOffs(192, 32).addBox(-0.5F, 0.7F, -2.9F, 1, 2, 1),
                PartPose.offsetAndRotation(side * 2.45F, 1.55F, -3.45F, 0.24F, side * 0.24F, 0));
            head.addOrReplaceChild(prefix + "snare_strand",
                CubeListBuilder.create().texOffs(320, 0).addBox(0, -0.5F, -0.5F, 14, 1, 1),
                PartPose.offsetAndRotation(side * 1.65F, 2.4F, -5.4F, 0, side > 0 ? 0.95F : Mth.PI - 0.95F, 0.33F));
            abdomen.addOrReplaceChild(prefix + "abdomen_wedge",
                CubeListBuilder.create().texOffs(0, 0).mirror(side < 0)
                    .addBox(side > 0 ? 0 : -5, -2, -1, 5, 4, 8)
                    .texOffs(256, 0).addBox(side * 2.8F - 1, -2.28F, 1, 2, 1, 4),
                PartPose.offsetAndRotation(side * 0.1F, 0, 0, 0, side * 0.08F, side * 0.12F));
            for (int i = 0; i < LEG_NAMES.length; i++) {
                addLeg(root, i, side);
            }
        }
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    // Yaw at the hip keeps the bend of each knee in its own vertical plane.
    private static void addLeg(final PartDefinition root, final int index, final int side) {
        final float yaw = (1.47F - index) * 0.57F;
        final PartDefinition hip = root.addOrReplaceChild(LEG_NAMES[index] + (side > 0 ? "_left_leg" : "_right_leg"),
            CubeListBuilder.create(), PartPose.offsetAndRotation(side * 2.95F, 14.9F, -3.85F + 2.95F * index,
                0, side > 0 ? yaw : Mth.PI - yaw, 0));
        final PartDefinition upper = hip.addOrReplaceChild("upper",
            CubeListBuilder.create().texOffs(64, 0).addBox(0, -1, -1, 7, 2, 2),
            PartPose.rotation(0, 0, -0.28F));
        final PartDefinition lower = upper.addOrReplaceChild("lower",
            CubeListBuilder.create().texOffs(0, 0).addBox(-0.4F, -1, -0.96F, 7, 2, 2),
            PartPose.offsetAndRotation(6.7F, 0, 0, 0, 0, 1.43F));
        lower.addOrReplaceChild("hook",
            CubeListBuilder.create().texOffs(128, 0).addBox(-1, -0.5F, -1.04F, 2, 5, 2)
                .texOffs(320, 0).addBox(-0.75F, 4.4F, -0.5F, 1, 1, 1),
            PartPose.offsetAndRotation(6.1F, 0, 0, 0, 0, -1.03F));
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float snare = state.snare;
        final float pulse = Mth.sin(state.ageInTicks * 0.11F);
        head.yRot = Math.clamp(state.yRot * Mth.DEG_TO_RAD * 0.32F, -0.36F, 0.36F);
        head.xRot = Math.clamp(state.xRot * Mth.DEG_TO_RAD * 0.28F, -0.22F, 0.22F) - snare * 0.11F;
        final float bite = 0.06F * Mth.sin(state.ageInTicks * 0.22F) - 0.42F * snare;
        leftFang.yRot += bite;
        rightFang.yRot -= bite;
        abdomen.xRot += pulse * 0.035F - snare * 0.13F;
        for (int i = 0; i < legs.length; i++) {
            final int row = i / 2;
            final int side = i % 2 == 0 ? 1 : -1;
            final float phase = state.walkAnimationPos * 0.88F + row * 2.83F + (side < 0 ? Mth.PI : 0);
            final float speed = Math.min(state.walkAnimationSpeed, 1.0F) * (1.0F - snare * 0.7F);
            final float lift = Math.max(0, Mth.sin(phase)) * speed;
            final Leg leg = legs[i];
            leg.hip.yRot += side * (Mth.cos(phase) * 0.20F * speed + (1.5F - row) * snare * 0.15F);
            leg.upper.zRot -= lift * 0.32F;
            leg.lower.zRot += lift * 0.48F;
            leg.hook.zRot -= lift * 0.35F;
        }
        leftThread.visible = rightThread.visible = snare > 0.01F;
        leftThread.xScale = rightThread.xScale = Math.max(0.01F, snare);
    }

    public static void extractRenderState(final MimicEntity entity, final State state, final float partialTicks) {
        final Phase phase = entity.presentationPhase();
        state.snare = SNARE.sample(entity, partialTicks,
            phase == Phase.RESOLVE || phase == Phase.SNARE || phase == Phase.BREAK);
    }

    private record Leg(ModelPart hip, ModelPart upper, ModelPart lower, ModelPart hook) {}

    public static final class State extends LivingEntityRenderState {
        public float snare;
    }
}
