package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.guardian.EldritchWatcherEntity;
import com.kadamitas.warlockery.entity.guardian.EldritchWatcherRules.Mode;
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

public final class EldritchWatcherModel extends EntityModel<EldritchWatcherModel.State> {
    public static final int TEXTURE_WIDTH = 384;
    public static final int TEXTURE_HEIGHT = 128;

    // Two rows of 64-pixel material tiles, in atlas order.
    private enum Tile {
        SHADOW, SHELL, UNDERBELLY, CREST, RIM, PUPIL,
        AMBER, GLOW, GLINT, BRONZE, IRIS, PALE_GOLD;

        final int u = (ordinal() % 6) * 64;
        final int v = (ordinal() / 6) * 64;
    }

    private static final PoseBlend FOCUS = new PoseBlend(5.0F);

    private final ModelPart lensHead;
    private final ModelPart centralEye;
    private final ModelPart thorax;
    private final ModelPart rearFins;
    private final ModelPart frontTendril;
    private final ModelPart leftTendril;
    private final ModelPart rightTendril;
    private final ModelPart rearTendril;
    private final ModelPart upperLid;
    private final ModelPart lowerLid;
    private final ModelPart frontTip;
    private final ModelPart leftTip;
    private final ModelPart rightTip;
    private final ModelPart rearTip;

    public EldritchWatcherModel(final ModelPart root) {
        super(root);
        lensHead = root.getChild("lens_head");
        centralEye = lensHead.getChild("central_eye");
        thorax = root.getChild("suspended_thorax");
        rearFins = lensHead.getChild("rear_fins");
        frontTendril = root.getChild("tendril_front");
        leftTendril = root.getChild("tendril_left");
        rightTendril = root.getChild("tendril_right");
        rearTendril = root.getChild("tendril_rear");
        upperLid = lensHead.getChild("upper_lid");
        lowerLid = lensHead.getChild("lower_lid");
        frontTip = frontTendril.getChild("tendril_front_lower");
        leftTip = leftTendril.getChild("tendril_left_lower");
        rightTip = rightTendril.getChild("tendril_right_lower");
        rearTip = rearTendril.getChild("tendril_rear_lower");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition lens = root.addOrReplaceChild(
            "lens_head",
            CubeListBuilder.create()
                .texOffs(Tile.SHELL.u, Tile.SHELL.v).addBox(-7.0F, -2.5F, -3.0F, 14.0F, 5.0F, 6.0F)
                .texOffs(Tile.SHELL.u, Tile.SHELL.v).addBox(-5.0F, -5.0F, -2.5F, 10.0F, 10.0F, 5.0F),
            PartPose.offset(0.0F, 6.6F, 0.0F)
        );
        lens.addOrReplaceChild(
            "central_eye",
            CubeListBuilder.create()
                .texOffs(Tile.BRONZE.u, Tile.BRONZE.v)
                    .addBox(-3.0F, -3.0F, -1.0F, 6.0F, 6.0F, 2.0F, new CubeDeformation(0.2F))
                .texOffs(Tile.IRIS.u, Tile.IRIS.v).addBox(-2.5F, -2.5F, -1.35F, 5.0F, 5.0F, 1.0F)
                .texOffs(Tile.PUPIL.u, Tile.PUPIL.v).addBox(-1.0F, -2.0F, -1.49F, 2.0F, 4.0F, 1.0F)
                .texOffs(Tile.GLINT.u, Tile.GLINT.v).addBox(-1.36F, -1.74F, -1.64F, 1.0F, 1.0F, 1.0F),
            PartPose.offset(0.0F, 0.0F, -3.22F)
        );
        lens.addOrReplaceChild(
            "left_eye_cluster",
            CubeListBuilder.create()
                .texOffs(Tile.IRIS.u, Tile.IRIS.v)
                    .addBox(-1.5F, -1.5F, -0.5F, 3.0F, 3.0F, 1.0F, new CubeDeformation(0.0F, 0.0F, 0.5F))
                .texOffs(Tile.PUPIL.u, Tile.PUPIL.v).addBox(-0.5F, -1.0F, -1.31F, 1.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(-6.25F, -0.8F, -3.15F, 0.0F, -0.08F, -0.58F)
        );
        lens.addOrReplaceChild(
            "right_eye_cluster",
            CubeListBuilder.create()
                .texOffs(Tile.IRIS.u, Tile.IRIS.v)
                    .addBox(-1.5F, -1.5F, -0.5F, 3.0F, 3.0F, 1.0F, new CubeDeformation(0.0F, 0.0F, 0.5F))
                .texOffs(Tile.PUPIL.u, Tile.PUPIL.v).addBox(-0.5F, -1.0F, -1.31F, 1.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(6.25F, -0.8F, -3.15F, 0.0F, 0.08F, 0.58F)
        );
        root.addOrReplaceChild(
            "suspended_thorax",
            CubeListBuilder.create()
                .texOffs(Tile.UNDERBELLY.u, Tile.UNDERBELLY.v).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 7.0F, 5.0F)
                .texOffs(Tile.SHELL.u, Tile.SHELL.v).addBox(-3.5F, 1.0F, -1.5F, 7.0F, 3.0F, 3.0F)
                .texOffs(Tile.CREST.u, Tile.CREST.v).addBox(-2.0F, 3.5F, -3.0F, 4.0F, 2.0F, 2.0F),
            PartPose.offset(0.0F, 10.0F, 0.15F)
        );

        final PartDefinition fins = lens.addOrReplaceChild(
            "rear_fins",
            CubeListBuilder.create(),
            PartPose.offset(0.0F, 0.0F, 2.2F)
        );
        fins.addOrReplaceChild(
            "rear_fin_upper",
            CubeListBuilder.create()
                .texOffs(Tile.CREST.u, Tile.CREST.v)
                    .addBox(-7.0F, -1.0F, 0.0F, 14.0F, 2.0F, 5.0F, new CubeDeformation(-0.12F, 0.0F, 0.0F)),
            PartPose.offsetAndRotation(0.0F, -1.8F, 0.0F, -0.33F, 0.0F, 0.0F)
        );
        fins.addOrReplaceChild(
            "rear_fin_center",
            CubeListBuilder.create()
                .texOffs(Tile.SHELL.u, Tile.SHELL.v)
                    .addBox(-5.0F, -3.0F, 0.0F, 10.0F, 6.0F, 2.0F, new CubeDeformation(-0.12F, 0.0F, 0.0F))
                .texOffs(Tile.UNDERBELLY.u, Tile.UNDERBELLY.v).addBox(-2.5F, -2.5F, 1.0F, 5.0F, 5.0F, 5.0F),
            PartPose.offset(0.0F, 0.0F, 0.0F)
        );
        fins.addOrReplaceChild(
            "rear_fin_lower",
            CubeListBuilder.create()
                .texOffs(Tile.CREST.u, Tile.CREST.v)
                    .addBox(-7.0F, -1.0F, 0.0F, 14.0F, 2.0F, 5.0F, new CubeDeformation(-0.12F, 0.0F, 0.0F)),
            PartPose.offsetAndRotation(0.0F, 1.8F, 0.0F, 0.33F, 0.0F, 0.0F)
        );

        lens.addOrReplaceChild(
            "upper_lid",
            CubeListBuilder.create()
                .texOffs(Tile.RIM.u, Tile.RIM.v).addBox(-4.0F, -1.0F, -1.35F, 8.0F, 2.0F, 3.0F)
                .texOffs(Tile.SHELL.u, Tile.SHELL.v).addBox(-2.0F, -2.0F, -0.8F, 4.0F, 2.0F, 2.0F),
            PartPose.offset(0.0F, -3.65F, -3.45F)
        );
        lens.addOrReplaceChild(
            "lower_lid",
            CubeListBuilder.create()
                .texOffs(Tile.RIM.u, Tile.RIM.v).addBox(-4.0F, -1.0F, -1.35F, 8.0F, 2.0F, 3.0F)
                .texOffs(Tile.SHELL.u, Tile.SHELL.v).addBox(-2.0F, 0.0F, -0.8F, 4.0F, 2.0F, 2.0F),
            PartPose.offset(0.0F, 3.65F, -3.45F)
        );
        lens.addOrReplaceChild(
            "left_crest",
            CubeListBuilder.create()
                .texOffs(Tile.CREST.u, Tile.CREST.v).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                .texOffs(Tile.BRONZE.u, Tile.BRONZE.v).addBox(-0.5F, -6.7F, -0.5F, 1.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(-4.0F, -1.8F, 0.0F, -0.34F, 0.0F, -0.98F)
        );
        lens.addOrReplaceChild(
            "right_crest",
            CubeListBuilder.create()
                .texOffs(Tile.CREST.u, Tile.CREST.v).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                .texOffs(Tile.BRONZE.u, Tile.BRONZE.v).addBox(-0.5F, -6.7F, -0.5F, 1.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(4.0F, -1.8F, 0.0F, -0.34F, 0.0F, 0.98F)
        );

        addTendril(root, "tendril_front", 0.0F, -2.0F, -0.52F, 0.0F);
        addTendril(root, "tendril_rear", 0.0F, 2.0F, 0.62F, 0.0F);
        addTendril(root, "tendril_left", -2.0F, 0.0F, 0.0F, 0.84F);
        addTendril(root, "tendril_right", 2.0F, 0.0F, 0.0F, -0.84F);
        lens.addOrReplaceChild(
            "right_barb",
            CubeListBuilder.create()
                .texOffs(Tile.CREST.u, Tile.CREST.v).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                .texOffs(Tile.BRONZE.u, Tile.BRONZE.v).addBox(-0.5F, 3.5F, -0.5F, 1.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(-5.6F, 1.6F, -0.25F, -0.16F, 0.0F, 0.77F)
        );
        lens.addOrReplaceChild(
            "left_barb",
            CubeListBuilder.create()
                .texOffs(Tile.CREST.u, Tile.CREST.v).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                .texOffs(Tile.BRONZE.u, Tile.BRONZE.v).addBox(-0.5F, 3.5F, -0.5F, 1.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(5.6F, 1.6F, -0.25F, -0.16F, 0.0F, -0.77F)
        );
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void addTendril(
        final PartDefinition root, final String name,
        final float x, final float z, final float pitch, final float roll
    ) {
        final PartDefinition base = root.addOrReplaceChild(
            name,
            CubeListBuilder.create()
                .texOffs(Tile.SHELL.u, Tile.SHELL.v).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F),
            PartPose.offsetAndRotation(x, 12.6F, z, pitch, 0.0F, roll)
        );
        final PartDefinition tip = base.addOrReplaceChild(
            name + "_lower",
            CubeListBuilder.create()
                .texOffs(Tile.CREST.u, Tile.CREST.v)
                .addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F, new CubeDeformation(-0.15F)),
            PartPose.offsetAndRotation(0.0F, 4.4F, 0.0F, -pitch * 0.7F, 0.0F, -roll * 0.8F)
        );
        tip.addOrReplaceChild(
            name + "_terminal",
            CubeListBuilder.create()
                .texOffs(Tile.IRIS.u, Tile.IRIS.v)
                    .addBox(-1.5F, -1.5F, -0.5F, 3.0F, 3.0F, 1.0F, new CubeDeformation(0.0F, 0.0F, 0.5F))
                .texOffs(Tile.PUPIL.u, Tile.PUPIL.v).addBox(-0.5F, -0.5F, -1.25F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 4.1F, 0.0F, -pitch * 0.32F, 0.0F, Mth.PI * 0.25F - roll * 0.32F)
        );
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float age = state.ageInTicks;
        final float focus = state.actionWeight;
        final float wave = age * 0.12F;
        root().y += 0.38F * Mth.sin(wave);
        lensHead.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD, -0.86F, 0.86F);
        lensHead.xRot += Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.46F, 0.46F);
        rearFins.xRot += 0.12F * Mth.sin(wave - 0.8F);
        centralEye.x += (1.0F - focus) * 0.24F * Mth.sin(age * 0.085F);
        final float blink = Math.max(0.0F, 1.0F - Math.abs((age % 94.0F) - 47.0F) / 3.5F);
        final float lid = (1.0F - focus) * (0.55F + blink * 1.32F) - focus * 0.18F;
        upperLid.y += lid;
        lowerLid.y -= lid;
        centralEye.yScale = 1.0F - blink * (1.0F - focus) * 0.7F;
        centralEye.zScale = 1.0F + focus * 0.22F;

        // The arms stream behind the bell. Their ends follow the stroke with a delay.
        thorax.y += Mth.sin(wave - 0.45F) * 0.18F;
        frontTendril.xRot += 0.17F * Mth.sin(wave) - focus * 0.64F;
        rearTendril.xRot -= 0.16F * Mth.sin(wave - 0.6F) - focus * 0.45F;
        leftTendril.zRot += 0.14F * Mth.cos(wave) + focus * 0.21F;
        rightTendril.zRot -= 0.14F * Mth.cos(wave - 0.35F) + focus * 0.21F;
        frontTip.xRot += 0.23F * Mth.sin(wave - 1.2F);
        rearTip.xRot -= 0.21F * Mth.sin(wave - 1.8F);
        leftTip.zRot += 0.19F * Mth.cos(wave - 1.2F);
        rightTip.zRot -= 0.19F * Mth.cos(wave - 1.55F);
    }

    public static void extractRenderState(final EldritchWatcherEntity entity, final State state, final float partialTicks) {
        state.observationMode = entity.presentationMode();
        state.focusing = state.observationMode == Mode.FOCUS_INSPECTION || state.observationMode == Mode.INTERCEPTING;
        state.actionWeight = FOCUS.sample(entity, partialTicks, state.focusing);
    }

    public static final class State extends LivingEntityRenderState {
        public Mode observationMode = Mode.QUIET_VIGIL;
        public boolean focusing;
        public float actionWeight;
    }
}
