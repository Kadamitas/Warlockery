package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.spirit.SpiritEntity;
import com.kadamitas.warlockery.entity.spirit.SpiritRules.Phase;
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

public final class SpiritModel extends EntityModel<SpiritModel.State> {
    public static final int TEXTURE_WIDTH = 128;
    public static final int TEXTURE_HEIGHT = 128;

    private static final PoseBlend GUARD = new PoseBlend(6.0F);

    private final ModelPart spirit;
    private final ModelPart head;
    private final ModelPart torso;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart lowerBody;
    private final ModelPart trailingWisp;
    private final ModelPart wispTip;
    private final ModelPart leftWisp;
    private final ModelPart rightWisp;
    private final ModelPart leftWake;
    private final ModelPart rightWake;
    private final ModelPart veil;

    public SpiritModel(final ModelPart root) {
        super(root);
        spirit = root.getChild("spirit");
        head = spirit.getChild("head");
        torso = spirit.getChild("torso");
        rightArm = spirit.getChild("right_arm");
        leftArm = spirit.getChild("left_arm");
        lowerBody = spirit.getChild("lower_body");
        trailingWisp = lowerBody.getChild("trailing_wisp");
        wispTip = trailingWisp.getChild("wisp_tip");
        leftWisp = head.getChild("left_wisp");
        rightWisp = head.getChild("right_wisp");
        leftWake = leftArm.getChild("left_wake");
        rightWake = rightArm.getChild("right_wake");
        veil = head.getChild("veil");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition spirit = root.addOrReplaceChild(
            "spirit",
            CubeListBuilder.create(),
            PartPose.offset(0.0F, 3.0F, 0.0F)
        );
        final PartDefinition head = spirit.addOrReplaceChild(
            "head",
            CubeListBuilder.create().texOffs(0, 0).addBox(-3.0F, -6.0F, -2.5F, 6.0F, 6.0F, 5.0F),
            PartPose.offset(0.0F, -1.0F, 0.0F)
        );
        head.addOrReplaceChild(
            "face_glow",
            CubeListBuilder.create().texOffs(36, 0).addBox(-2.5F, -2.0F, -0.5F, 5.0F, 4.0F, 1.0F),
            PartPose.offset(0.0F, -3.0F, -2.7F)
        );
        head.addOrReplaceChild(
            "right_spectral_eye",
            CubeListBuilder.create().texOffs(32, 16).addBox(-0.5F, -1.0F, -0.5F, 1.0F, 2.0F, 1.0F, new CubeDeformation(-0.08F)),
            PartPose.offset(-1.2F, -3.35F, -3.0F)
        );
        head.addOrReplaceChild(
            "left_spectral_eye",
            CubeListBuilder.create().texOffs(32, 16).addBox(-0.5F, -1.0F, -0.5F, 1.0F, 2.0F, 1.0F, new CubeDeformation(-0.08F)),
            PartPose.offset(1.2F, -3.35F, -3.0F)
        );
        head.addOrReplaceChild(
            "quiet_mouth",
            CubeListBuilder.create().texOffs(38, 34).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(-0.16F)),
            PartPose.offset(0.0F, -1.85F, -3.1F)
        );
        head.addOrReplaceChild(
            "veil",
            CubeListBuilder.create()
                .texOffs(36, 0).addBox(-3.5F, -1.0F, -1.0F, 7.0F, 7.0F, 2.0F)
                .texOffs(22, 34).addBox(-2.0F, 5.0F, -0.5F, 4.0F, 4.0F, 1.0F)
                .texOffs(38, 34).addBox(-1.0F, 8.0F, -0.25F, 2.0F, 3.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, -3.8F, 2.0F, 0.22F, 0.0F, 0.0F)
        );

        spirit.addOrReplaceChild(
            "torso",
            CubeListBuilder.create()
                .texOffs(0, 16).addBox(-3.0F, -3.0F, -2.0F, 6.0F, 9.0F, 4.0F)
                .texOffs(0, 34).addBox(-3.0F, -3.0F, -2.0F, 6.0F, 2.0F, 4.0F, new CubeDeformation(0.3F))
                .texOffs(22, 34).addBox(-2.0F, -2.0F, -2.44F, 4.0F, 3.0F, 2.0F)
                .texOffs(38, 34).addBox(-1.0F, 1.0F, -2.2F, 2.0F, 3.0F, 1.0F),
            PartPose.offset(0.0F, 2.0F, 0.0F)
        );
        final PartDefinition rightArm = spirit.addOrReplaceChild(
            "right_arm",
            CubeListBuilder.create().texOffs(22, 16).addBox(-1.5F, -1.0F, -1.0F, 2.0F, 9.0F, 2.0F),
            PartPose.offsetAndRotation(-3.0F, 0.0F, 0.0F, -0.12F, 0.0F, 0.12F)
        );
        rightArm.addOrReplaceChild(
            "right_hand",
            CubeListBuilder.create()
                .texOffs(32, 16).addBox(-1.0F, 0.08F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(-0.14F))
                .texOffs(22, 34).addBox(-1.0F, -0.7F, -1.0F, 2.0F, 1.0F, 2.0F, new CubeDeformation(0.1F)),
            PartPose.offset(-0.5F, 7.7F, 0.0F)
        );
        final PartDefinition leftArm = spirit.addOrReplaceChild(
            "left_arm",
            CubeListBuilder.create().texOffs(22, 16).mirror().addBox(-0.5F, -1.0F, -1.0F, 2.0F, 9.0F, 2.0F),
            PartPose.offsetAndRotation(3.0F, 0.0F, 0.0F, -0.12F, 0.0F, -0.12F)
        );
        leftArm.addOrReplaceChild(
            "left_hand",
            CubeListBuilder.create()
                .texOffs(32, 16).addBox(-1.0F, 0.08F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(-0.14F))
                .texOffs(22, 34).addBox(-1.0F, -0.7F, -1.0F, 2.0F, 1.0F, 2.0F, new CubeDeformation(0.1F)),
            PartPose.offset(0.5F, 7.7F, 0.0F)
        );

        final PartDefinition lower = spirit.addOrReplaceChild(
            "lower_body",
            CubeListBuilder.create()
                .texOffs(0, 34).addBox(-3.0F, 0.0F, -2.0F, 6.0F, 6.0F, 4.0F)
                .texOffs(22, 34).addBox(-3.0F, -0.5F, -2.0F, 6.0F, 1.0F, 4.0F, new CubeDeformation(0.22F)),
            PartPose.offset(0.0F, 7.5F, 0.0F)
        );
        final PartDefinition trailingWisp = lower.addOrReplaceChild(
            "trailing_wisp",
            CubeListBuilder.create().texOffs(22, 34).addBox(-2.0F, 0.0F, -1.5F, 4.0F, 7.0F, 3.0F),
            PartPose.offsetAndRotation(0.0F, 4.9F, 0.5F, 0.89F, 0.0F, 0.0F)
        );
        trailingWisp.addOrReplaceChild(
            "wisp_tip",
            CubeListBuilder.create().texOffs(38, 34).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, 6.0F, 0.4F, 0.73F, 0.0F, 0.0F)
        );
        head.addOrReplaceChild(
            "right_wisp",
            CubeListBuilder.create()
                .texOffs(22, 34).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 3.0F, 2.0F)
                .texOffs(32, 16).addBox(-0.5F, -4.0F, -0.5F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(-2.3F, -4.2F, 0.0F, 0.3F, 0.0F, -0.34F)
        );
        head.addOrReplaceChild(
            "left_wisp",
            CubeListBuilder.create()
                .texOffs(22, 34).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 3.0F, 2.0F)
                .texOffs(32, 16).addBox(-0.5F, -4.0F, -0.5F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(2.3F, -4.2F, 0.0F, 0.3F, 0.0F, 0.34F)
        );
        spirit.addOrReplaceChild(
            "soul_light",
            CubeListBuilder.create().texOffs(32, 16).addBox(-1.0F, -1.0F, -0.5F, 2.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 1.15F, -2.5F, 0.0F, 0.0F, 0.7854F)
        );
        lower.addOrReplaceChild(
            "streamer_left",
            CubeListBuilder.create().texOffs(22, 34).addBox(-0.5F, 0.0F, -1.0F, 1.0F, 6.0F, 2.0F),
            PartPose.offsetAndRotation(-2.45F, 4.0F, 0.6F, 0.7F, 0.0F, 0.31F)
        );
        lower.addOrReplaceChild(
            "streamer_right",
            CubeListBuilder.create().texOffs(22, 34).addBox(-0.5F, 0.0F, -1.0F, 1.0F, 6.0F, 2.0F),
            PartPose.offsetAndRotation(2.45F, 4.0F, 0.6F, 0.7F, 0.0F, -0.31F)
        );
        rightArm.addOrReplaceChild(
            "right_wake",
            CubeListBuilder.create()
                .texOffs(22, 34).addBox(-1.0F, 0.0F, -0.5F, 2.0F, 7.0F, 2.0F)
                .texOffs(38, 34).addBox(-0.5F, 6.0F, 0.1F, 1.0F, 4.0F, 1.0F),
            PartPose.offsetAndRotation(-0.54F, 2.3F, 0.7F, 0.72F, 0.0F, 0.28F)
        );
        lower.addOrReplaceChild(
            "right_vapor",
            CubeListBuilder.create()
                .texOffs(22, 34).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 5.0F, 1.0F)
                .texOffs(38, 34).addBox(-0.5F, 4.75F, -0.58F, 1.0F, 3.0F, 1.0F),
            PartPose.offsetAndRotation(-2.12F, 1.8F, -1.7F, -0.12F, 0.0F, -0.18F)
        );
        leftArm.addOrReplaceChild(
            "left_wake",
            CubeListBuilder.create()
                .texOffs(22, 34).addBox(-1.0F, 0.0F, -0.5F, 2.0F, 7.0F, 2.0F)
                .texOffs(38, 34).addBox(-0.5F, 6.0F, 0.1F, 1.0F, 4.0F, 1.0F),
            PartPose.offsetAndRotation(0.54F, 2.3F, 0.7F, 0.72F, 0.0F, -0.28F)
        );
        lower.addOrReplaceChild(
            "left_vapor",
            CubeListBuilder.create()
                .texOffs(22, 34).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 5.0F, 1.0F)
                .texOffs(38, 34).addBox(-0.5F, 4.75F, -0.58F, 1.0F, 3.0F, 1.0F),
            PartPose.offsetAndRotation(2.12F, 1.8F, -1.7F, -0.12F, 0.0F, 0.18F)
        );
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float pulse = state.ageInTicks * 0.106F;
        final float guard = state.actionWeight;
        final float flight = Math.min(state.walkAnimationSpeed, 1.0F);
        final float sweep = Mth.cos(state.walkAnimationPos * 0.55F) * flight;
        head.yRot = Math.clamp(state.yRot * Mth.DEG_TO_RAD, -0.88F, 0.88F);
        head.xRot = Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.5F, 0.6F);
        veil.xRot += 0.13F * Mth.sin(pulse - 0.6F) + flight * 0.35F - head.xRot * 0.68F;
        leftWisp.zRot += 0.13F * Mth.sin(pulse - 0.45F);
        rightWisp.zRot -= 0.13F * Mth.sin(pulse + 0.12F);
        leftWake.xRot += 0.19F * Mth.sin(pulse - 0.75F) + 0.76F * guard;
        rightWake.xRot += 0.19F * Mth.sin(pulse - 0.32F) + 0.76F * guard;
        spirit.y += Mth.sin(pulse) * 0.45F - guard * 0.35F;
        spirit.xRot += flight * 0.14F;
        torso.yRot += 0.045F * Mth.sin(pulse * 0.5F);
        lowerBody.xRot += 0.07F * Mth.sin(pulse - 0.6F);
        trailingWisp.xRot += 0.16F * Mth.sin(pulse - 1.2F) + flight * 0.25F;
        trailingWisp.zRot += 0.22F * Mth.cos(pulse * 0.7F);
        wispTip.xRot += 0.24F * Mth.sin(pulse - 1.9F);
        wispTip.zRot += 0.23F * Mth.cos(pulse * 0.7F - 0.65F);
        final float lift = guard * 1.18F + 0.1F * Mth.cos(pulse);
        rightArm.xRot -= lift + sweep * 0.22F;
        leftArm.xRot -= lift - sweep * 0.22F;
        rightArm.yRot += guard * 0.32F;
        leftArm.yRot -= guard * 0.32F;
        rightArm.zRot += 0.12F + 0.07F * Mth.sin(pulse);
        leftArm.zRot -= 0.12F + 0.07F * Mth.sin(pulse);
    }

    public static void extractRenderState(final SpiritEntity entity, final State state, final float partialTicks) {
        state.guardianPhase = entity.presentationPhase();
        state.shielding = state.guardianPhase == Phase.WARN || state.guardianPhase == Phase.DEFEND;
        state.actionWeight = GUARD.sample(entity, partialTicks, state.shielding);
    }

    public static final class State extends LivingEntityRenderState {
        public Phase guardianPhase = Phase.WANDER;
        public boolean shielding;
        public float actionWeight;
    }
}
