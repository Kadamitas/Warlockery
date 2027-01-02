package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.vampire.VampireCourtEntity;
import com.kadamitas.warlockery.entity.vampire.VampireCourtRules.AssaultRole;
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

public final class BloodThrallModel extends EntityModel<BloodThrallModel.State> {
    public static final int TEXTURE_WIDTH = 192;
    public static final int TEXTURE_HEIGHT = 64;

    private static final PoseBlend GUARD = new PoseBlend(5.0F);
    private static final PoseBlend WAVER = new PoseBlend(5.0F);
    private static final PoseBlend REACH = new PoseBlend(4.0F);

    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart leftFin;
    private final ModelPart rightFin;
    private final ModelPart arms;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;

    public BloodThrallModel(final ModelPart root) {
        super(root);
        body = root.getChild("body");
        head = body.getChild("head");
        leftFin = head.getChild("left_fin");
        rightFin = head.getChild("right_fin");
        arms = body.getChild("arms");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        // Bow the villager from the lower robe so the hem stays over both feet.
        final PartDefinition body = root.addOrReplaceChild(
            "body",
            CubeListBuilder.create()
                .texOffs(0, 32).addBox(-4.0F, -18.0F, -3.0F, 8.0F, 20.0F, 6.0F, new CubeDeformation(0.5F))
                .texOffs(160, 32).addBox(-4.0F, -18.0F, -3.0F, 8.0F, 1.0F, 6.0F, new CubeDeformation(0.65F))
                .texOffs(128, 32).addBox(-1.0F, -17.0F, -4.0F, 2.0F, 1.0F, 1.0F),
            PartPose.offset(0.0F, 18.0F, 0.0F)
        );
        final PartDefinition head = body.addOrReplaceChild(
            "head",
            CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -10.0F, -4.0F, 8.0F, 10.0F, 8.0F),
            PartPose.offset(0.0F, -18.0F, 0.0F)
        );
        head.addOrReplaceChild(
            "nose",
            CubeListBuilder.create().texOffs(32, 0).addBox(-1.0F, -1.0F, -6.0F, 2.0F, 4.0F, 2.0F),
            PartPose.offset(0.0F, -2.0F, 0.0F)
        );
        addFin(head, "right_fin", -1);
        addFin(head, "left_fin", 1);
        body.addOrReplaceChild(
            "arms",
            CubeListBuilder.create()
                .texOffs(32, 32).addBox(-8.0F, -2.0F, -2.0F, 4.0F, 8.0F, 4.0F)
                .texOffs(32, 32).mirror().addBox(4.0F, -2.0F, -2.0F, 4.0F, 8.0F, 4.0F)
                .texOffs(0, 19).mirror(false).addBox(-4.0F, 2.0F, -2.0F, 8.0F, 4.0F, 4.0F),
            PartPose.offsetAndRotation(0.0F, -15.0F, -1.0F, -0.75F, 0.0F, 0.0F)
        );
        addLeg(root, "right_leg", -2.0F);
        addLeg(root, "left_leg", 2.0F);
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void addFin(final PartDefinition head, final String name, final int side) {
        // Short webbing and a single brass stud echo the court's longer ear fins.
        head.addOrReplaceChild(name, CubeListBuilder.create()
                .texOffs(48, 0).addBox(-0.5F, -1, -0.75F, 1, 3, 4, new CubeDeformation(-0.05F))
                .texOffs(60, 0).addBox(-0.5F, -1.75F, -0.75F, 1, 1, 5, new CubeDeformation(-0.06F))
                .texOffs(74, 0).addBox(-0.5F, 0.0F, 2.95F, 1, 1, 1, new CubeDeformation(-0.08F))
                .texOffs(80, 0).addBox(-0.5F, 1, -0.82F, 1, 1, 1, new CubeDeformation(0.04F)),
            PartPose.offsetAndRotation(side * 4.05F, -3.65F, -0.12F, 0.39F, side * 0.54F, 0));
    }

    private static void addLeg(final PartDefinition root, final String name, final float x) {
        root.addOrReplaceChild(
            name,
            CubeListBuilder.create().mirror(x > 0.0F)
                .texOffs(64, 32).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 3.0F, 4.0F)
                .texOffs(96, 32).addBox(-2.0F, 3.0F, -2.0F, 4.0F, 3.0F, 4.0F),
            PartPose.offset(x, 18.0F, 0.0F)
        );
    }

    public static void extractRenderState(
        final VampireCourtEntity entity,
        final State state,
        final float partialTicks
    ) {
        state.activity = activityFor(entity.presentationIntent(), entity.presentationAssaultRole());
        state.guard = GUARD.sample(entity, partialTicks, state.activity == Activity.BOUND_GUARD);
        state.waver = WAVER.sample(entity, partialTicks, state.activity == Activity.WAVERING);
        state.reach = REACH.sample(entity, partialTicks, state.activity == Activity.ATTACKING);
        state.attack = Mth.sin(entity.getSwingAnimation(partialTicks) * Mth.PI);
    }

    private static Activity activityFor(
        final com.kadamitas.warlockery.entity.vampire.VampireCourtRules.Intent intent,
        final AssaultRole role
    ) {
        if (role == AssaultRole.BOUND_GUARD) {
            if (intent == com.kadamitas.warlockery.entity.vampire.VampireCourtRules.Intent.WAVERING) {
                return Activity.WAVERING;
            }
            if (intent == com.kadamitas.warlockery.entity.vampire.VampireCourtRules.Intent.STALK
                || intent == com.kadamitas.warlockery.entity.vampire.VampireCourtRules.Intent.FEED
                || intent == com.kadamitas.warlockery.entity.vampire.VampireCourtRules.Intent.ASSAULT_LEAD) {
                return Activity.ATTACKING;
            }
            return Activity.BOUND_GUARD;
        }
        return switch (intent) {
            case THRESHOLD_GUARD, INTERCEPT -> Activity.BOUND_GUARD;
            case WAVERING -> Activity.WAVERING;
            case STALK, FEED, ASSAULT_LEAD -> Activity.ATTACKING;
            default -> Activity.UNBOUND;
        };
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float pace = state.walkAnimationPos * 0.6662F;
        final float stride = Math.clamp(state.walkAnimationSpeed, 0.0F, 1.0F);
        final float step = Mth.cos(pace) * stride;
        final float breath = Mth.sin(state.ageInTicks * 0.11F);
        final float shiver = Mth.sin(state.ageInTicks * 0.36F) * state.waver;
        rightLeg.xRot = step * 0.54F;
        leftLeg.xRot = -rightLeg.xRot;
        final float foot = 6.0F * Mth.cos(rightLeg.xRot) + 2.0F * Math.abs(Mth.sin(rightLeg.xRot));
        final float passing = Mth.sin(pace);
        final float lift = passing * passing * stride * 0.85F;
        rightLeg.y -= Math.max(0.0F, foot - 6.0F) + (passing > 0.0F ? lift : 0.0F);
        leftLeg.y -= Math.max(0.0F, foot - 6.0F) + (passing < 0.0F ? lift : 0.0F);

        body.xRot = 0.035F + breath * 0.012F + state.reach * 0.06F + state.attack * 0.13F;
        body.yRot = step * 0.065F;
        body.zRot = shiver * 0.055F + passing * stride * 0.02F;
        head.xRot = Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.75F, 0.50F)
            - body.xRot + state.guard * 0.12F + state.waver * 0.16F - state.attack * 0.10F;
        head.yRot = Math.clamp(state.yRot * Mth.DEG_TO_RAD, -1.2F, 1.2F) - body.yRot;
        head.zRot = shiver * 0.15F;
        final float flare = Mth.sin(state.ageInTicks * 0.15F) * 0.045F + state.reach * 0.14F
            + state.attack * 0.12F - state.guard * 0.04F;
        leftFin.yRot += flare - shiver * 0.08F;
        rightFin.yRot -= flare + shiver * 0.08F;
        // Preserve the crossed hands, bracing them against the chest before a forward shove.
        arms.xRot -= state.guard * 0.16F + state.reach * 0.22F + state.attack * 0.32F;
        arms.y += breath * 0.12F + shiver * 0.20F;
        arms.z -= state.attack * 1.1F;
    }

    public enum Activity {
        UNBOUND,
        BOUND_GUARD,
        WAVERING,
        ATTACKING
    }

    public static final class State extends LivingEntityRenderState {
        public Activity activity = Activity.UNBOUND;
        public float guard;
        public float waver;
        public float reach;
        public float attack;
    }
}
