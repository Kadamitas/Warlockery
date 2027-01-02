package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.spirit.EchoShadeEntity;
import com.kadamitas.warlockery.entity.spirit.EchoShadeRules.Phase;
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

public final class EchoShadeModel extends EntityModel<EchoShadeModel.State> {
    public static final int TEXTURE_WIDTH = 192;
    public static final int TEXTURE_HEIGHT = 64;

    // Two rows of 32-pixel material tiles, in atlas order.
    private enum Tile {
        COAT, PANELS, BOOTS, SCARF, PORCELAIN, SOCKET,
        FIRST_ECHO, SECOND_ECHO, GLINT, SILVER, LEATHER, GLOVES;

        final int u = (ordinal() % 6) * 32;
        final int v = (ordinal() / 6) * 32;
    }

    private static final PoseBlend REPLAY = new PoseBlend(5.0F);

    private final ModelPart mask;
    private final ModelPart torso;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private final ModelPart scarf;
    private final ModelPart leftCoat;
    private final ModelPart rightCoat;
    private final ModelPart firstEcho;
    private final ModelPart secondEcho;
    private final ModelPart rightFoot;
    private final ModelPart leftFoot;
    private final ModelPart rightShin;
    private final ModelPart leftShin;
    private final ModelPart scarfTip;

    public EchoShadeModel(final ModelPart root) {
        super(root);
        mask = root.getChild("asymmetric_mask");
        torso = root.getChild("runner_torso");
        rightArm = root.getChild("leading_right_arm");
        leftArm = root.getChild("leading_left_arm");
        rightLeg = root.getChild("leading_right_leg");
        leftLeg = root.getChild("leading_left_leg");
        scarf = root.getChild("scarf_ribbon");
        leftCoat = root.getChild("coat_tail_left");
        rightCoat = root.getChild("coat_tail_right");
        firstEcho = root.getChild("first_afterimage");
        secondEcho = root.getChild("second_afterimage");
        rightFoot = rightLeg.getChild("leading_right_shin").getChild("foot");
        leftFoot = leftLeg.getChild("leading_left_shin").getChild("foot");
        rightShin = rightLeg.getChild("leading_right_shin");
        leftShin = leftLeg.getChild("leading_left_shin");
        scarfTip = scarf.getChild("ribbon_tip");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild(
            "asymmetric_mask",
            CubeListBuilder.create()
                .texOffs(Tile.COAT.u, Tile.COAT.v).addBox(-3.0F, -5.0F, -3.0F, 6.0F, 6.0F, 6.0F)
                .texOffs(Tile.PORCELAIN.u, Tile.PORCELAIN.v).addBox(-2.5F, -4.6F, -3.6F, 5.0F, 5.0F, 1.0F)
                .texOffs(Tile.SOCKET.u, Tile.SOCKET.v).addBox(-2.0F, -3.5F, -3.9F, 1.0F, 2.0F, 1.0F)
                .texOffs(Tile.SOCKET.u, Tile.SOCKET.v).addBox(1.0F, -3.5F, -3.9F, 1.0F, 2.0F, 1.0F)
                .texOffs(Tile.COAT.u, Tile.COAT.v).addBox(-3.5F, -5.6F, -3.5F, 7.0F, 2.0F, 6.0F)
                .texOffs(Tile.PANELS.u, Tile.PANELS.v).addBox(-3.25F, -3.6F, -3.3F, 1.0F, 4.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 2.75F, -1.0F, 0.0F, 0.0F, -0.07F)
        );
        root.addOrReplaceChild(
            "runner_torso",
            CubeListBuilder.create()
                .texOffs(Tile.COAT.u, Tile.COAT.v).addBox(-3.5F, -1.0F, -2.5F, 7.0F, 11.0F, 5.0F)
                .texOffs(Tile.PANELS.u, Tile.PANELS.v).addBox(-4.0F, -1.0F, -3.0F, 8.0F, 3.0F, 6.0F)
                .texOffs(Tile.LEATHER.u, Tile.LEATHER.v)
                    .addBox(-3.5F, 7.3F, -2.5F, 7.0F, 2.0F, 5.0F, new CubeDeformation(0.12F))
                .texOffs(Tile.SILVER.u, Tile.SILVER.v).addBox(-1.0F, 7.3F, -2.8F, 2.0F, 2.0F, 1.0F)
                .texOffs(Tile.PANELS.u, Tile.PANELS.v).addBox(-0.5F, 1.9F, -2.58F, 1.0F, 6.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 4.4F, 0.0F, 0.09F, 0.0F, 0.0F)
        );
        final PartDefinition scarf = root.addOrReplaceChild(
            "scarf_ribbon",
            CubeListBuilder.create()
                .texOffs(Tile.SCARF.u, Tile.SCARF.v).addBox(-1.5F, -0.5F, 0.0F, 3.0F, 2.0F, 6.0F),
            PartPose.offsetAndRotation(0.0F, 3.5F, 1.3F, 0.05F, 0.42F, 0.0F)
        );
        scarf.addOrReplaceChild(
            "ribbon_tip",
            CubeListBuilder.create()
                .texOffs(Tile.SCARF.u, Tile.SCARF.v).addBox(-1.5F, -0.5F, 0.0F, 3.0F, 1.0F, 5.0F)
                .texOffs(Tile.SCARF.u, Tile.SCARF.v).addBox(-1.5F, -0.48F, 4.0F, 1.0F, 1.0F, 3.0F),
            PartPose.offsetAndRotation(0.0F, 0.0F, 5.5F, -0.15F, 0.12F, 0.0F)
        );
        root.addOrReplaceChild(
            "coat_tail_left",
            CubeListBuilder.create()
                .texOffs(Tile.COAT.u, Tile.COAT.v).addBox(-1.5F, 0.0F, -0.5F, 3.0F, 8.0F, 1.0F),
            PartPose.offsetAndRotation(-1.65F, 12.5F, 1.55F, 0.34F, 0.0F, 0.13F)
        );
        root.addOrReplaceChild(
            "coat_tail_right",
            CubeListBuilder.create()
                .texOffs(Tile.COAT.u, Tile.COAT.v).addBox(-1.5F, 0.0F, -0.5F, 3.0F, 7.0F, 1.0F),
            PartPose.offsetAndRotation(1.65F, 12.5F, 1.55F, 0.34F, 0.0F, -0.13F)
        );
        final PartDefinition rightArm = root.addOrReplaceChild(
            "leading_right_arm",
            CubeListBuilder.create()
                .texOffs(Tile.PANELS.u, Tile.PANELS.v).addBox(-1.5F, -0.8F, -2.0F, 3.0F, 6.0F, 4.0F),
            PartPose.offsetAndRotation(-4.15F, 5.1F, 0.0F, -0.05F, 0.0F, 0.14F)
        );
        rightArm.addOrReplaceChild(
            "leading_right_forearm",
            CubeListBuilder.create()
                .texOffs(Tile.COAT.u, Tile.COAT.v)
                    .addBox(-1.5F, 0.0F, -2.0F, 3.0F, 5.0F, 4.0F, new CubeDeformation(-0.18F))
                .texOffs(Tile.PANELS.u, Tile.PANELS.v).addBox(-1.5F, 3.5F, -2.0F, 3.0F, 1.0F, 4.0F)
                .texOffs(Tile.GLOVES.u, Tile.GLOVES.v).addBox(-1.0F, 4.1F, -1.5F, 2.0F, 2.0F, 3.0F),
            PartPose.offsetAndRotation(0.0F, 4.6F, 0.0F, -0.35F, 0.0F, 0.0F)
        );
        final PartDefinition rightLeg = root.addOrReplaceChild(
            "leading_right_leg",
            CubeListBuilder.create()
                .texOffs(Tile.COAT.u, Tile.COAT.v)
                    .addBox(-1.5F, -0.6F, -2.0F, 3.0F, 5.0F, 4.0F, new CubeDeformation(0.0F, 0.26F, 0.0F)),
            PartPose.offsetAndRotation(-1.85F, 13.42F, 0.0F, -0.12F, 0.0F, 0.0F)
        );
        final PartDefinition rightShin = rightLeg.addOrReplaceChild(
            "leading_right_shin",
            CubeListBuilder.create()
                .texOffs(Tile.BOOTS.u, Tile.BOOTS.v)
                    .addBox(-1.5F, -0.3F, -2.0F, 3.0F, 5.0F, 4.0F, new CubeDeformation(-0.1F, -0.3F, -0.1F)),
            PartPose.offsetAndRotation(0.0F, 4.5F, 0.0F, 0.28F, 0.0F, 0.0F)
        );
        rightShin.addOrReplaceChild(
            "foot",
            CubeListBuilder.create()
                .texOffs(Tile.BOOTS.u, Tile.BOOTS.v).addBox(-1.5F, -1.0F, -3.0F, 3.0F, 2.0F, 5.0F),
            PartPose.offset(0.0F, 4.6F, 0.0F)
        );
        final PartDefinition leftArm = root.addOrReplaceChild(
            "leading_left_arm",
            CubeListBuilder.create()
                .texOffs(Tile.PANELS.u, Tile.PANELS.v).addBox(-1.5F, -0.8F, -2.0F, 3.0F, 6.0F, 4.0F),
            PartPose.offsetAndRotation(4.15F, 5.1F, 0.0F, -0.05F, 0.0F, -0.14F)
        );
        leftArm.addOrReplaceChild(
            "leading_left_forearm",
            CubeListBuilder.create()
                .texOffs(Tile.COAT.u, Tile.COAT.v)
                    .addBox(-1.5F, 0.0F, -2.0F, 3.0F, 5.0F, 4.0F, new CubeDeformation(-0.18F))
                .texOffs(Tile.PANELS.u, Tile.PANELS.v).addBox(-1.5F, 3.5F, -2.0F, 3.0F, 1.0F, 4.0F)
                .texOffs(Tile.GLOVES.u, Tile.GLOVES.v).addBox(-1.0F, 4.1F, -1.5F, 2.0F, 2.0F, 3.0F),
            PartPose.offsetAndRotation(0.0F, 4.6F, 0.0F, -0.35F, 0.0F, 0.0F)
        );
        final PartDefinition leftLeg = root.addOrReplaceChild(
            "leading_left_leg",
            CubeListBuilder.create()
                .texOffs(Tile.COAT.u, Tile.COAT.v)
                    .addBox(-1.5F, -0.6F, -2.0F, 3.0F, 5.0F, 4.0F, new CubeDeformation(0.0F, 0.26F, 0.0F)),
            PartPose.offsetAndRotation(1.85F, 13.42F, 0.0F, -0.12F, 0.0F, 0.0F)
        );
        final PartDefinition leftShin = leftLeg.addOrReplaceChild(
            "leading_left_shin",
            CubeListBuilder.create()
                .texOffs(Tile.BOOTS.u, Tile.BOOTS.v)
                    .addBox(-1.5F, -0.3F, -2.0F, 3.0F, 5.0F, 4.0F, new CubeDeformation(-0.1F, -0.3F, -0.1F)),
            PartPose.offsetAndRotation(0.0F, 4.5F, 0.0F, 0.28F, 0.0F, 0.0F)
        );
        leftShin.addOrReplaceChild(
            "foot",
            CubeListBuilder.create()
                .texOffs(Tile.BOOTS.u, Tile.BOOTS.v).addBox(-1.5F, -1.0F, -3.0F, 3.0F, 2.0F, 5.0F),
            PartPose.offset(0.0F, 4.6F, 0.0F)
        );

        addEcho(root, "first_afterimage", Tile.FIRST_ECHO, -7.25F, 5.75F);
        addEcho(root, "second_afterimage", Tile.SECOND_ECHO, 7.25F, 7.25F);
        root.addOrReplaceChild(
            "scarf_knot",
            CubeListBuilder.create()
                .texOffs(Tile.SCARF.u, Tile.SCARF.v).addBox(-3.5F, -1.0F, -2.8F, 7.0F, 2.0F, 6.0F)
                .texOffs(Tile.SILVER.u, Tile.SILVER.v).addBox(-2.4F, 0.5F, -3.0F, 2.0F, 2.0F, 1.0F),
            PartPose.offset(0.0F, 3.9F, -0.8F)
        );
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void addEcho(
        final PartDefinition root, final String name, final Tile tone, final float x, final float z
    ) {
        final PartDefinition echo = root.addOrReplaceChild(
            name, CubeListBuilder.create(), PartPose.offset(x, 11.0F, z)
        );
        echo.addOrReplaceChild(
            "mask",
            CubeListBuilder.create()
                .texOffs(tone.u, tone.v).addBox(-2.0F, -2.0F, -1.0F, 4.0F, 4.0F, 2.0F)
                .texOffs(Tile.GLINT.u, Tile.GLINT.v).addBox(-1.5F, -0.5F, -1.25F, 1.0F, 1.0F, 1.0F)
                .texOffs(Tile.GLINT.u, Tile.GLINT.v).addBox(0.5F, -0.5F, -1.25F, 1.0F, 1.0F, 1.0F),
            PartPose.offset(0.0F, -7.5F, 0.0F)
        );
        echo.addOrReplaceChild(
            "body",
            CubeListBuilder.create()
                .texOffs(tone.u, tone.v).addBox(-2.0F, -3.0F, -1.0F, 4.0F, 6.0F, 2.0F),
            PartPose.offset(0.0F, -2.5F, 0.0F)
        );
        for (int sign : new int[] {-1, 1}) {
            final String side = sign < 0 ? "right" : "left";
            echo.addOrReplaceChild(
                side + "_arm",
                CubeListBuilder.create()
                    .texOffs(tone.u, tone.v).addBox(-1.0F, -0.5F, -1.0F, 2.0F, 5.0F, 2.0F),
                PartPose.offsetAndRotation(sign * 2.4F, -4.5F, 0.0F, 0.0F, 0.0F, -sign * 0.12F)
            );
            echo.addOrReplaceChild(
                side + "_leg",
                CubeListBuilder.create()
                    .texOffs(tone.u, tone.v).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 6.0F, 2.0F),
                PartPose.offsetAndRotation(sign, 0.5F, 0.0F, 0.0F, 0.0F, -sign * 0.15F)
            );
        }
    }

    private static void trail(final ModelPart echo, final float phase, final float stride) {
        final float step = Mth.cos(phase) * stride;
        echo.getChild("right_arm").xRot -= step;
        echo.getChild("left_arm").xRot += step;
        echo.getChild("right_leg").xRot += step;
        echo.getChild("left_leg").xRot -= step;
        echo.y += 0.46F * Mth.sin(phase);
    }

    private static void step(
        final ModelPart leg, final ModelPart shin, final ModelPart foot,
        final float pitch, final float lift
    ) {
        leg.xRot += pitch - lift * 0.32F;
        shin.xRot += lift * 0.58F;
        final float ankle = leg.xRot + shin.xRot;
        foot.xRot = -ankle - lift * 0.16F;
        final float reach = shin.y * Mth.cos(leg.xRot) + foot.y * Mth.cos(ankle);
        leg.y = Math.min(14.75F, 24.0F - 1.0F - reach) - lift * 0.9F;
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float age = state.ageInTicks;
        final float replay = state.actionWeight;
        final float phase = state.walkAnimationPos * 0.6662F;
        final float speed = Math.min(state.walkAnimationSpeed, 1.0F);
        final float swing = Mth.cos(phase) * speed * 0.78F;
        final float flutter = age * 0.15F;
        mask.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD, -0.97F, 0.97F);
        mask.xRot += Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.54F, 0.63F);
        torso.yRot += 0.16F * swing - 0.25F * replay;
        rightArm.xRot -= swing + replay * 0.94F;
        leftArm.xRot += swing + replay * 0.46F;
        final float pitch = swing * 0.68F - 0.12F * replay;
        final float lift = speed * Mth.sin(phase);
        step(rightLeg, rightShin, rightFoot, pitch, Math.max(0.0F, lift));
        step(leftLeg, leftShin, leftFoot, -pitch, Math.max(0.0F, -lift));
        scarf.yRot += 0.19F * Mth.sin(flutter) + replay * 0.26F;
        scarf.xRot += 0.1F * speed;
        scarfTip.xRot += 0.22F * Mth.cos(flutter - 0.86F);
        scarfTip.yRot += 0.16F * Mth.sin(flutter - 0.86F);
        leftCoat.xRot += 0.45F * speed + 0.12F * Mth.sin(flutter);
        rightCoat.xRot += 0.45F * speed + 0.12F * Mth.sin(flutter - 0.72F);

        // The fading silhouettes replay the stride out of step with the runner.
        final float echoPhase = phase + 0.45F * Mth.sin(flutter * 0.63F);
        final float stride = 0.16F + speed * 0.52F + replay * 0.24F;
        firstEcho.x -= replay * 2.35F;
        secondEcho.x += replay * 2.35F;
        firstEcho.zRot -= 0.19F + replay * 0.1F;
        secondEcho.zRot += 0.19F + replay * 0.1F;
        secondEcho.xScale = secondEcho.yScale = secondEcho.zScale = 0.86F;
        trail(firstEcho, echoPhase - 0.68F, stride);
        trail(secondEcho, echoPhase - 1.36F, stride);
    }

    public static void extractRenderState(final EchoShadeEntity entity, final State state, final float partialTicks) {
        state.echoPhase = entity.presentationPhase();
        state.replaying = state.echoPhase == Phase.ANSWER || state.echoPhase == Phase.STRIKE;
        state.actionWeight = REPLAY.sample(entity, partialTicks, state.replaying);
    }

    public static final class State extends LivingEntityRenderState {
        public Phase echoPhase = Phase.WATCH;
        public boolean replaying;
        public float actionWeight;
    }
}
