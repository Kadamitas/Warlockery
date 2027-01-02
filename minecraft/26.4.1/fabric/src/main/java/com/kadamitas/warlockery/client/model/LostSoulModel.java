package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.spirit.LostSoulEntity;
import com.kadamitas.warlockery.entity.spirit.LostSoulRules.Phase;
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

/** Independent vulnerable soul-wisp; the memory facets are not a reused Spirit core. */
public final class LostSoulModel extends EntityModel<LostSoulModel.State> {
    public static final int TEXTURE_WIDTH = 192;
    public static final int TEXTURE_HEIGHT = 64;

    private static final PoseBlend SHELTER = new PoseBlend(7.0F);

    private final ModelPart head;
    private final ModelPart torso;
    private final ModelPart heart;
    private final ModelPart memoryCluster;
    private final ModelPart memoryRose;
    private final ModelPart memoryMoss;
    private final ModelPart memoryBlue;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart tail;
    private final ModelPart curl;
    private final ModelPart nearBead;
    private final ModelPart middleBead;
    private final ModelPart farBead;
    private final ModelPart tailMiddle;
    private final ModelPart tailTip;
    private final ModelPart rightForearm;
    private final ModelPart leftForearm;

    public LostSoulModel(final ModelPart root) {
        super(root);
        head = root.getChild("drooping_head");
        torso = root.getChild("hunched_torso");
        heart = torso.getChild("heart_mote");
        memoryCluster = torso.getChild("memory_mote_cluster");
        memoryRose = memoryCluster.getChild("memory_mote_rose");
        memoryMoss = memoryCluster.getChild("memory_mote_moss");
        memoryBlue = memoryCluster.getChild("memory_mote_blue");
        rightArm = root.getChild("right_sheltering_arm");
        leftArm = root.getChild("left_sheltering_arm");
        tail = root.getChild("ribbon_tail");
        curl = tail.getChild("ribbon_tail_middle").getChild("ribbon_tail_tip").getChild("tail_curl");
        nearBead = root.getChild("soul_bead_near");
        middleBead = root.getChild("soul_bead_middle");
        farBead = root.getChild("soul_bead_far");
        tailMiddle = tail.getChild("ribbon_tail_middle");
        tailTip = tail.getChild("ribbon_tail_middle").getChild("ribbon_tail_tip");
        rightForearm = rightArm.getChild("right_sheltering_forearm");
        leftForearm = leftArm.getChild("left_sheltering_forearm");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition head = root.addOrReplaceChild(
            "drooping_head",
            CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4.0F, -4.0F, -3.0F, 8.0F, 7.0F, 6.0F)
                .texOffs(32, 0).addBox(-3.0F, -2.0F, -3.5F, 6.0F, 4.0F, 1.0F)
                .texOffs(64, 0).addBox(-3.5F, -4.7F, -2.6F, 7.0F, 2.0F, 5.0F),
            PartPose.offsetAndRotation(0.0F, 9.0F, -0.95F, 0.12F, 0.0F, -0.07F)
        );
        final PartDefinition torso = root.addOrReplaceChild(
            "hunched_torso",
            CubeListBuilder.create().texOffs(96, 0).addBox(-3.0F, -2.0F, -2.5F, 6.0F, 7.0F, 5.0F),
            PartPose.offsetAndRotation(0.0F, 12.7F, 0.0F, 0.17F, 0.0F, 0.0F)
        );
        torso.addOrReplaceChild(
            "heart_mote",
            CubeListBuilder.create().texOffs(128, 32).addBox(-1.0F, -1.0F, -0.75F, 2.0F, 2.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, 1.9F, -2.5F, 0.0F, 0.0F, 0.7854F)
        );
        final PartDefinition memory = torso.addOrReplaceChild(
            "memory_mote_cluster",
            CubeListBuilder.create(),
            PartPose.offset(0.0F, 2.0F, -2.98F)
        );
        memory.addOrReplaceChild(
            "memory_mote_rose",
            CubeListBuilder.create().texOffs(160, 32).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(-0.06F)),
            PartPose.offset(-0.68F, -0.55F, -0.45F)
        );
        memory.addOrReplaceChild(
            "memory_mote_moss",
            CubeListBuilder.create().texOffs(128, 32).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(-0.06F)),
            PartPose.offset(0.68F, -0.55F, -0.45F)
        );
        memory.addOrReplaceChild(
            "memory_mote_blue",
            CubeListBuilder.create().texOffs(160, 32).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(-0.06F)),
            PartPose.offset(0.0F, 1.05F, -0.45F)
        );
        final PartDefinition rightArm = root.addOrReplaceChild(
            "right_sheltering_arm",
            CubeListBuilder.create().texOffs(160, 0).addBox(-1.0F, 0.0F, -1.5F, 2.0F, 4.0F, 3.0F),
            PartPose.offsetAndRotation(-2.6F, 12.6F, -0.5F, -0.55F, 0.0F, 0.18F)
        );
        rightArm.addOrReplaceChild(
            "right_sheltering_forearm",
            CubeListBuilder.create()
                .texOffs(96, 0).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F, new CubeDeformation(-0.12F))
                .texOffs(32, 32).addBox(-1.0F, 3.0F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(-0.24F)),
            PartPose.offsetAndRotation(0.0F, 3.35F, 0.0F, -0.54F, -0.28F, -0.59F)
        );
        final PartDefinition leftArm = root.addOrReplaceChild(
            "left_sheltering_arm",
            CubeListBuilder.create().texOffs(160, 0).addBox(-1.0F, 0.0F, -1.5F, 2.0F, 4.0F, 3.0F),
            PartPose.offsetAndRotation(2.6F, 12.6F, -0.5F, -0.55F, 0.0F, -0.18F)
        );
        leftArm.addOrReplaceChild(
            "left_sheltering_forearm",
            CubeListBuilder.create()
                .texOffs(96, 0).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F, new CubeDeformation(-0.12F))
                .texOffs(32, 32).addBox(-1.0F, 3.0F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(-0.24F)),
            PartPose.offsetAndRotation(0.0F, 3.35F, 0.0F, -0.54F, 0.28F, 0.59F)
        );
        final PartDefinition tail = root.addOrReplaceChild(
            "ribbon_tail",
            CubeListBuilder.create().texOffs(128, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 4.0F, 3.0F),
            PartPose.offsetAndRotation(0.0F, 16.1F, 0.0F, 0.4F, 0.0F, 0.4F)
        );
        final PartDefinition tailMiddle = tail.addOrReplaceChild(
            "ribbon_tail_middle",
            CubeListBuilder.create().texOffs(160, 0).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, 3.5F, 0.0F, 0.05F, 0.0F, -1.1F)
        );
        final PartDefinition tailTip = tailMiddle.addOrReplaceChild(
            "ribbon_tail_tip",
            CubeListBuilder.create().texOffs(0, 32).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(-0.13F)),
            PartPose.offsetAndRotation(0.0F, 3.3F, 0.0F, 0.0F, 0.0F, -0.8F)
        );
        tailTip.addOrReplaceChild(
            "tail_curl",
            CubeListBuilder.create().texOffs(32, 32).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 1.4F, 0.0F, 0.0F, 0.0F, -0.8F)
        );
        root.addOrReplaceChild(
            "soul_bead_near",
            CubeListBuilder.create().texOffs(64, 32).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(-0.36F)),
            PartPose.offsetAndRotation(4.0F, 20.0F, 2.0F, 0.0F, 0.0F, 0.7854F)
        );
        root.addOrReplaceChild(
            "soul_bead_middle",
            CubeListBuilder.create().texOffs(96, 32).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(-0.05F)),
            PartPose.offsetAndRotation(5.6F, 18.6F, 2.4F, 0.0F, 0.0F, 0.7854F)
        );
        root.addOrReplaceChild(
            "soul_bead_far",
            CubeListBuilder.create().texOffs(32, 32).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(-0.16F)),
            PartPose.offsetAndRotation(6.0F, 16.5F, 2.8F, 0.0F, 0.0F, 0.7854F)
        );
        head.addOrReplaceChild(
            "left_eye",
            CubeListBuilder.create()
                .texOffs(96, 32).addBox(-0.5F, -1.0F, -0.5F, 1.0F, 2.0F, 1.0F, new CubeDeformation(-0.08F))
                .texOffs(64, 32).addBox(-0.5F, 0.9F, -0.45F, 1.0F, 1.0F, 1.0F, new CubeDeformation(-0.14F)),
            PartPose.offsetAndRotation(1.45F, -0.28F, -3.58F, 0.0F, 0.0F, 0.15F)
        );
        head.addOrReplaceChild(
            "left_hood_fold",
            CubeListBuilder.create().texOffs(160, 0).addBox(-1.0F, -1.0F, -2.0F, 2.0F, 5.0F, 4.0F),
            PartPose.offsetAndRotation(3.4F, -1.2F, -0.28F, 0.21F, 0.0F, -0.17F)
        );
        head.addOrReplaceChild(
            "right_eye",
            CubeListBuilder.create()
                .texOffs(96, 32).addBox(-0.5F, -1.0F, -0.5F, 1.0F, 2.0F, 1.0F, new CubeDeformation(-0.08F))
                .texOffs(64, 32).addBox(-0.5F, 0.9F, -0.45F, 1.0F, 1.0F, 1.0F, new CubeDeformation(-0.14F)),
            PartPose.offsetAndRotation(-1.45F, -0.28F, -3.58F, 0.0F, 0.0F, -0.15F)
        );
        head.addOrReplaceChild(
            "right_hood_fold",
            CubeListBuilder.create().texOffs(160, 0).addBox(-1.0F, -1.0F, -2.0F, 2.0F, 5.0F, 4.0F),
            PartPose.offsetAndRotation(-3.4F, -1.2F, -0.28F, 0.21F, 0.0F, 0.17F)
        );
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float tremble = state.ageInTicks * 0.15F;
        final float cradle = state.actionWeight;
        final float speed = Math.min(state.walkAnimationSpeed, 1.0F);
        root().y += 0.32F * Mth.sin(tremble) - 0.65F;
        head.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD * 0.65F, -0.66F, 0.66F);
        head.xRot += Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.48F, 0.36F) + 0.25F * cradle;
        head.zRot += 0.06F * Mth.cos(tremble * 0.65F);
        torso.zRot += 0.035F * Mth.sin(tremble);
        torso.xRot += 0.08F * cradle;
        final float pulse = Mth.sin(tremble * 1.7F);
        heart.xScale = heart.yScale = 1.0F + 0.08F * pulse + 0.12F * cradle;
        memoryCluster.zRot -= 0.08F * Mth.sin(tremble);
        memoryRose.y += pulse * 0.08F;
        memoryMoss.y += pulse * 0.08F;
        memoryBlue.y -= pulse * 0.08F;

        final float lift = 0.06F * Mth.cos(tremble) + 0.32F * cradle;
        rightArm.xRot -= lift;
        leftArm.xRot -= lift;
        rightForearm.zRot -= 0.34F * cradle;
        leftForearm.zRot += 0.34F * cradle;
        rightForearm.xRot -= 0.7F * cradle;
        leftForearm.xRot -= 0.7F * cradle;
        tail.xRot += 0.46F * speed;
        tail.zRot += 0.09F * Mth.sin(tremble);
        tailMiddle.zRot += 0.14F * Mth.sin(tremble - 0.6F);
        tailTip.zRot += 0.22F * Mth.sin(tremble - 1.2F);
        curl.zRot += 0.28F * Mth.sin(tremble - 1.8F) - 0.3F * cradle;
        nearBead.y += 0.4F * Mth.sin(tremble - 2.2F);
        middleBead.y += 0.47F * Mth.sin(tremble - 2.7F);
        farBead.y += 0.54F * Mth.sin(tremble - 3.2F);
    }

    public static void extractRenderState(final LostSoulEntity entity, final State state, final float partialTicks) {
        state.soulPhase = entity.presentationPhase();
        state.sheltering = state.soulPhase == Phase.PETITION || state.soulPhase == Phase.COOLDOWN;
        state.actionWeight = SHELTER.sample(entity, partialTicks, state.sheltering);
    }

    public static final class State extends LivingEntityRenderState {
        public Phase soulPhase = Phase.WANDER;
        public boolean sheltering;
        public float actionWeight;
    }
}
