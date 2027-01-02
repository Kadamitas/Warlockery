package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.spirit.SpectreEntity;
import com.kadamitas.warlockery.entity.spirit.SpectreRules.Phase;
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

/** Independent near-invisible dread manifestation; its reach is a warning pose, never an attack. */
public final class SpectreModel extends EntityModel<SpectreModel.State> {
    public static final int TEXTURE_WIDTH = 192;
    public static final int TEXTURE_HEIGHT = 64;

    // Two rows of 32-pixel material tiles, in atlas order.
    private enum Tile {
        COWL, MANTLE, ROBE, SHROUD, VOID, EYES,
        EDGING, HOOKS, CLAWS, GLOVES, SMOKE, SHADOW;

        final int u = (ordinal() % 6) * 32;
        final int v = (ordinal() / 6) * 32;
    }

    private static final PoseBlend MANIFEST = new PoseBlend(8.0F);

    private final ModelPart cowl;
    private final ModelPart innerFace;
    private final ModelPart mantle;
    private final ModelPart shroud;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightForearm;
    private final ModelPart leftForearm;
    private final ModelPart rightTip;
    private final ModelPart leftTip;
    private final ModelPart leftTail;
    private final ModelPart rightTail;
    private final ModelPart backFold;

    public SpectreModel(final ModelPart root) {
        super(root);
        cowl = root.getChild("empty_cowl");
        innerFace = cowl.getChild("obscured_inner_face");
        mantle = root.getChild("hooked_mantle");
        shroud = root.getChild("manifestation_shroud");
        rightArm = root.getChild("right_reaching_arm");
        leftArm = root.getChild("left_reaching_arm");
        rightForearm = rightArm.getChild("right_reaching_forearm");
        leftForearm = leftArm.getChild("left_reaching_forearm");
        rightTip = rightForearm.getChild("right_cold_touch_tip");
        leftTip = leftForearm.getChild("left_cold_touch_tip");
        leftTail = root.getChild("fork_tail_left");
        rightTail = root.getChild("fork_tail_right");
        backFold = mantle.getChild("mantle_back_layer");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition cowl = root.addOrReplaceChild(
            "empty_cowl",
            CubeListBuilder.create()
                .texOffs(Tile.COWL.u, Tile.COWL.v).addBox(-4.0F, -6.0F, -4.0F, 8.0F, 8.0F, 8.0F)
                .texOffs(Tile.COWL.u, Tile.COWL.v).addBox(-5.0F, -4.25F, -4.5F, 10.0F, 4.0F, 6.0F)
                .texOffs(Tile.COWL.u, Tile.COWL.v)
                    .addBox(-4.0F, -6.2F, -5.25F, 8.0F, 2.0F, 6.0F, new CubeDeformation(0.05F))
                .texOffs(Tile.SHADOW.u, Tile.SHADOW.v).addBox(-2.5F, -4.6F, -4.75F, 5.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 3.25F, -1.45F, 0.07F, 0.0F, 0.0F)
        );
        cowl.addOrReplaceChild(
            "obscured_inner_face",
            CubeListBuilder.create()
                .texOffs(Tile.VOID.u, Tile.VOID.v).addBox(-2.5F, -2.0F, -0.5F, 5.0F, 4.0F, 1.0F)
                .texOffs(Tile.EYES.u, Tile.EYES.v).addBox(-1.85F, -0.55F, -0.84F, 1.0F, 1.0F, 1.0F)
                .texOffs(Tile.EYES.u, Tile.EYES.v).addBox(0.85F, -0.55F, -0.84F, 1.0F, 1.0F, 1.0F),
            PartPose.offset(0.0F, -1.5F, -4.66F)
        );
        final PartDefinition mantle = root.addOrReplaceChild(
            "hooked_mantle",
            CubeListBuilder.create()
                .texOffs(Tile.MANTLE.u, Tile.MANTLE.v)
                    .addBox(-5.0F, -2.0F, -3.0F, 10.0F, 5.0F, 6.0F, new CubeDeformation(2.0F, 0.0F, 0.0F))
                .texOffs(Tile.ROBE.u, Tile.ROBE.v).addBox(-5.0F, 0.5F, -3.25F, 10.0F, 3.0F, 4.0F),
            PartPose.offsetAndRotation(0.0F, 6.2F, 0.0F, 0.14F, 0.0F, 0.0F)
        );
        mantle.addOrReplaceChild(
            "clasp",
            CubeListBuilder.create()
                .texOffs(Tile.EDGING.u, Tile.EDGING.v).addBox(-1.0F, -1.0F, -0.5F, 2.0F, 2.0F, 1.0F)
                .texOffs(Tile.VOID.u, Tile.VOID.v).addBox(-0.5F, -0.5F, -0.7F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 2.5F, -3.7F, 0.0F, 0.0F, Mth.PI * 0.25F)
        );
        mantle.addOrReplaceChild(
            "mantle_left_hook",
            CubeListBuilder.create()
                .texOffs(Tile.HOOKS.u, Tile.HOOKS.v).addBox(-1.5F, -3.0F, -1.5F, 3.0F, 5.0F, 3.0F)
                .texOffs(Tile.CLAWS.u, Tile.CLAWS.v).addBox(-0.5F, -5.0F, -1.0F, 1.0F, 3.0F, 2.0F),
            PartPose.offsetAndRotation(-6.0F, -0.6F, 0.0F, 0.02F, 0.0F, -0.52F)
        );
        mantle.addOrReplaceChild(
            "mantle_right_hook",
            CubeListBuilder.create()
                .texOffs(Tile.HOOKS.u, Tile.HOOKS.v).addBox(-1.5F, -3.0F, -1.5F, 3.0F, 5.0F, 3.0F)
                .texOffs(Tile.CLAWS.u, Tile.CLAWS.v).addBox(-0.5F, -5.0F, -1.0F, 1.0F, 3.0F, 2.0F),
            PartPose.offsetAndRotation(6.0F, -0.6F, 0.0F, 0.02F, 0.0F, 0.52F)
        );
        final PartDefinition back = mantle.addOrReplaceChild(
            "mantle_back_layer",
            CubeListBuilder.create()
                .texOffs(Tile.MANTLE.u, Tile.MANTLE.v)
                    .addBox(-6.0F, -0.5F, -1.0F, 12.0F, 3.0F, 4.0F, new CubeDeformation(2.0F, 0.0F, 0.0F))
                .texOffs(Tile.ROBE.u, Tile.ROBE.v).addBox(-5.0F, 2.0F, -0.2F, 10.0F, 7.0F, 3.0F)
                .texOffs(Tile.SHROUD.u, Tile.SHROUD.v).addBox(-2.0F, 8.0F, -0.25F, 4.0F, 8.0F, 4.0F)
                .texOffs(Tile.SMOKE.u, Tile.SMOKE.v).addBox(-1.0F, 15.0F, 1.0F, 2.0F, 4.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, -0.85F, 1.25F, 0.28F, 0.0F, 0.0F)
        );
        root.addOrReplaceChild(
            "manifestation_shroud",
            CubeListBuilder.create()
                .texOffs(Tile.SHROUD.u, Tile.SHROUD.v).addBox(-4.0F, -1.0F, -1.5F, 8.0F, 6.0F, 6.0F)
                .texOffs(Tile.ROBE.u, Tile.ROBE.v).addBox(-3.0F, 0.0F, -2.18F, 2.0F, 7.0F, 2.0F)
                .texOffs(Tile.ROBE.u, Tile.ROBE.v).addBox(1.0F, 0.0F, -2.18F, 2.0F, 6.0F, 2.0F)
                .texOffs(Tile.SHADOW.u, Tile.SHADOW.v).addBox(-1.0F, 2.0F, -2.0F, 2.0F, 5.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, 7.6F, -1.25F, 0.14F, 0.0F, 0.0F)
        );

        final PartDefinition right = root.addOrReplaceChild(
            "right_reaching_arm",
            CubeListBuilder.create()
                .texOffs(Tile.ROBE.u, Tile.ROBE.v).addBox(-1.5F, -0.65F, -2.0F, 3.0F, 10.0F, 4.0F),
            PartPose.offsetAndRotation(-6.0F, 6.55F, 0.0F, -0.22F, 0.0F, 0.22F)
        );
        final PartDefinition rightForearm = right.addOrReplaceChild(
            "right_reaching_forearm",
            CubeListBuilder.create()
                .texOffs(Tile.GLOVES.u, Tile.GLOVES.v)
                    .addBox(-1.5F, 0.0F, -1.5F, 3.0F, 4.0F, 3.0F, new CubeDeformation(-0.16F)),
            PartPose.offsetAndRotation(0.0F, 8.2F, 0.0F, -0.48F, 0.0F, -0.08F)
        );
        rightForearm.addOrReplaceChild(
            "right_cold_touch_tip",
            CubeListBuilder.create()
                .texOffs(Tile.GLOVES.u, Tile.GLOVES.v).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 3.0F, 2.0F)
                .texOffs(Tile.CLAWS.u, Tile.CLAWS.v).addBox(-0.45F, 2.0F, -0.85F, 1.0F, 4.0F, 1.0F)
                .texOffs(Tile.CLAWS.u, Tile.CLAWS.v)
                    .addBox(-1.0F, 2.0F, 0.05F, 1.0F, 3.0F, 1.0F, new CubeDeformation(-0.1F))
                .texOffs(Tile.CLAWS.u, Tile.CLAWS.v).addBox(0.65F, 0.9F, -1.15F, 1.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 3.5F, 0.0F, -0.36F, 0.0F, -0.14F)
        );
        final PartDefinition left = root.addOrReplaceChild(
            "left_reaching_arm",
            CubeListBuilder.create()
                .texOffs(Tile.ROBE.u, Tile.ROBE.v).addBox(-1.5F, -0.65F, -2.0F, 3.0F, 10.0F, 4.0F),
            PartPose.offsetAndRotation(6.0F, 6.55F, 0.0F, -0.22F, 0.0F, -0.22F)
        );
        final PartDefinition leftForearm = left.addOrReplaceChild(
            "left_reaching_forearm",
            CubeListBuilder.create()
                .texOffs(Tile.GLOVES.u, Tile.GLOVES.v)
                    .addBox(-1.5F, 0.0F, -1.5F, 3.0F, 4.0F, 3.0F, new CubeDeformation(-0.16F)),
            PartPose.offsetAndRotation(0.0F, 8.2F, 0.0F, -0.48F, 0.0F, 0.08F)
        );
        leftForearm.addOrReplaceChild(
            "left_cold_touch_tip",
            CubeListBuilder.create()
                .texOffs(Tile.GLOVES.u, Tile.GLOVES.v).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 3.0F, 2.0F)
                .texOffs(Tile.CLAWS.u, Tile.CLAWS.v).addBox(-0.45F, 2.0F, -0.85F, 1.0F, 4.0F, 1.0F)
                .texOffs(Tile.CLAWS.u, Tile.CLAWS.v)
                    .addBox(0.2F, 2.0F, 0.05F, 1.0F, 3.0F, 1.0F, new CubeDeformation(-0.1F))
                .texOffs(Tile.CLAWS.u, Tile.CLAWS.v).addBox(-1.65F, 0.9F, -1.15F, 1.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 3.5F, 0.0F, -0.36F, 0.0F, 0.14F)
        );
        root.addOrReplaceChild(
            "fork_tail_left",
            CubeListBuilder.create()
                .texOffs(Tile.SHROUD.u, Tile.SHROUD.v).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 8.0F, 4.0F)
                .texOffs(Tile.SMOKE.u, Tile.SMOKE.v).addBox(-1.0F, 6.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                .texOffs(Tile.EDGING.u, Tile.EDGING.v).addBox(-0.5F, 10.0F, -0.5F, 1.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(-1.8F, 11.8F, 0.0F, 0.36F, 0.0F, 0.21F)
        );
        root.addOrReplaceChild(
            "fork_tail_right",
            CubeListBuilder.create()
                .texOffs(Tile.SHROUD.u, Tile.SHROUD.v).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 8.0F, 4.0F)
                .texOffs(Tile.SMOKE.u, Tile.SMOKE.v).addBox(-1.0F, 6.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                .texOffs(Tile.EDGING.u, Tile.EDGING.v).addBox(-0.5F, 10.0F, -0.5F, 1.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(1.8F, 11.8F, 0.0F, 0.36F, 0.0F, -0.21F)
        );
        cowl.addOrReplaceChild(
            "left_hood_rim",
            CubeListBuilder.create()
                .texOffs(Tile.MANTLE.u, Tile.MANTLE.v).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 7.0F, 2.0F)
                .texOffs(Tile.EDGING.u, Tile.EDGING.v).addBox(-0.5F, 6.0F, -0.5F, 1.0F, 3.0F, 1.0F),
            PartPose.offsetAndRotation(-3.49F, -4.9F, -4.55F, -0.03F, 0.0F, 0.09F)
        );
        cowl.addOrReplaceChild(
            "right_hood_rim",
            CubeListBuilder.create()
                .texOffs(Tile.MANTLE.u, Tile.MANTLE.v).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 7.0F, 2.0F)
                .texOffs(Tile.EDGING.u, Tile.EDGING.v).addBox(-0.5F, 6.0F, -0.5F, 1.0F, 3.0F, 1.0F),
            PartPose.offsetAndRotation(3.49F, -4.9F, -4.55F, -0.03F, 0.0F, -0.09F)
        );
        cowl.addOrReplaceChild(
            "hood_peak",
            CubeListBuilder.create()
                .texOffs(Tile.COWL.u, Tile.COWL.v).addBox(-3.0F, -2.0F, -2.0F, 6.0F, 3.0F, 4.0F)
                .texOffs(Tile.COWL.u, Tile.COWL.v).addBox(-2.0F, -3.0F, 0.7F, 4.0F, 3.0F, 5.0F)
                .texOffs(Tile.COWL.u, Tile.COWL.v).addBox(-1.0F, -3.75F, 3.25F, 2.0F, 2.0F, 4.0F),
            PartPose.offsetAndRotation(0.0F, -5.02F, 1.12F, 0.23F, 0.0F, 0.0F)
        );
        back.addOrReplaceChild(
            "left_shred",
            CubeListBuilder.create()
                .texOffs(Tile.ROBE.u, Tile.ROBE.v).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 7.0F, 2.0F)
                .texOffs(Tile.SMOKE.u, Tile.SMOKE.v).addBox(-0.5F, 6.0F, -0.5F, 1.0F, 4.0F, 1.0F),
            PartPose.offsetAndRotation(-4.0F, 5.1F, 2.22F, 0.17F, 0.0F, 0.12F)
        );
        back.addOrReplaceChild(
            "right_shred",
            CubeListBuilder.create()
                .texOffs(Tile.ROBE.u, Tile.ROBE.v).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 7.0F, 2.0F)
                .texOffs(Tile.SMOKE.u, Tile.SMOKE.v).addBox(-0.5F, 6.0F, -0.5F, 1.0F, 4.0F, 1.0F),
            PartPose.offsetAndRotation(4.0F, 5.1F, 2.22F, 0.17F, 0.0F, -0.12F)
        );
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float pulse = state.ageInTicks * 0.1F;
        final float reach = state.actionWeight;
        final float drift = Math.min(state.walkAnimationSpeed, 1.0F);
        root().y += 0.42F * Mth.sin(pulse) - 0.8F - reach * 0.55F;
        cowl.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD, -0.75F, 0.75F);
        cowl.xRot += Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.4F, 0.4F) - 0.16F * reach;
        cowl.zRot += 0.09F * Mth.cos(pulse * 0.54F);
        innerFace.z -= 0.24F * reach;
        mantle.zRot += 0.035F * Mth.sin(pulse);
        mantle.xRot += 0.12F * reach;
        shroud.yRot += 0.08F * Mth.sin(pulse);
        backFold.xRot += 0.13F * Mth.sin(pulse - 1.1F) + 0.3F * drift;
        leftTail.zRot += 0.1F * Mth.cos(pulse - 1.2F) + reach * 0.21F;
        rightTail.zRot += 0.1F * Mth.cos(pulse - 1.7F) - reach * 0.21F;
        leftTail.xRot += 0.39F * drift;
        rightTail.xRot += 0.46F * drift;
        final float swing = 0.21F * drift * Mth.cos(state.walkAnimationPos * 0.55F);
        rightArm.xRot += swing - 0.72F * reach;
        leftArm.xRot -= swing + 0.66F * reach;
        rightArm.zRot += 0.23F * reach;
        leftArm.zRot -= 0.23F * reach;
        rightForearm.xRot += 0.11F * Mth.sin(pulse - 0.65F) - 0.14F * reach;
        leftForearm.xRot -= 0.11F * Mth.sin(pulse - 1.2F) + 0.18F * reach;
        rightTip.xRot += 0.12F * Mth.cos(pulse - 1.15F) + 0.28F * reach;
        leftTip.xRot -= 0.12F * Mth.cos(pulse - 1.7F) - 0.26F * reach;
    }

    public static void extractRenderState(final SpectreEntity entity, final State state, final float partialTicks) {
        state.huntPhase = entity.presentationPhase();
        state.manifesting = state.huntPhase == Phase.MANIFEST || state.huntPhase == Phase.DREAD;
        state.actionWeight = MANIFEST.sample(entity, partialTicks, state.manifesting);
    }

    public static final class State extends LivingEntityRenderState {
        public Phase huntPhase = Phase.DRIFT;
        public boolean manifesting;
        public float actionWeight;
    }
}
