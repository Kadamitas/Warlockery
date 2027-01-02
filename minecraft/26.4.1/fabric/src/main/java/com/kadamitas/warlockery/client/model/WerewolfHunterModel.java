package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.lycan.WerewolfHunterEntity;
import com.kadamitas.warlockery.entity.lycan.WerewolfHunterRules;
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

public final class WerewolfHunterModel extends EntityModel<WerewolfHunterModel.State>
    implements ArmedModel<WerewolfHunterModel.State> {
    public static final int TEXTURE_WIDTH = 192;
    public static final int TEXTURE_HEIGHT = 96;

    private static final PoseBlend WARN = new PoseBlend(5.0F);
    private static final PoseBlend AIM = new PoseBlend(5.0F);
    private static final PoseBlend DRAW = new PoseBlend(7.0F);
    private static final PoseBlend TURN = new PoseBlend(4.0F);
    private static final PoseBlend FLEE = new PoseBlend(5.0F);

    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private final ModelPart silverBoltCase;

    public WerewolfHunterModel(final ModelPart root) {
        super(root);
        head = root.getChild("head");
        body = root.getChild("body");
        rightArm = root.getChild("right_arm");
        leftArm = root.getChild("left_arm");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
        silverBoltCase = body.getChild("silver_bolt_case");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        // The lower strip is a fitted player skin. Equipment uses separate leather and metal swatches.
        final PartDefinition head = root.addOrReplaceChild("head",
            CubeListBuilder.create().texOffs(0, 64).addBox(-4, -8, -4, 8, 8, 8),
            PartPose.ZERO);
        final PartDefinition hat = head.addOrReplaceChild("ranger_hat", CubeListBuilder.create()
            .texOffs(0, 81).addBox(-5.5F, -1, -5.5F, 11, 1, 11)
            .texOffs(44, 81).addBox(-4, -3.9F, -4, 8, 3, 8),
            PartPose.offsetAndRotation(0, -6.3F, 0, -0.024F, 0, 0.02F));
        hat.addOrReplaceChild("hat_band", CubeListBuilder.create()
            .texOffs(128, 0).addBox(-4, -0.5F, -4, 8, 1, 8)
            .texOffs(128, 32).addBox(1.5F, -0.5F, -4.26F, 1, 1, 1),
            new PartPose(0, -1.56F, 0, 0, 0, 0, 1.04F, 1, 1.04F));
        final PartDefinition body = root.addOrReplaceChild("body",
            CubeListBuilder.create().texOffs(32, 64).addBox(-4, 0, -2, 8, 12, 4),
            PartPose.ZERO);
        body.addOrReplaceChild("kerchief", CubeListBuilder.create()
            .texOffs(76, 81).addBox(-4, 0, -3, 8, 2, 6),
            PartPose.offset(0, -0.24F, 0.14F));
        body.addOrReplaceChild("waist_belt", CubeListBuilder.create()
            .texOffs(128, 0).addBox(-4, -1, -2.5F, 8, 2, 5)
            .texOffs(160, 32).addBox(-1, -1, -2.85F, 2, 2, 1)
            .texOffs(128, 0).addBox(-0.5F, -0.5F, -2.93F, 1, 1, 1)
            .texOffs(160, 0).addBox(-3.52F, -1.32F, -3, 2, 3, 1)
            .texOffs(0, 32).addBox(-3.52F, -1.3F, -3.25F, 2, 1, 1),
            PartPose.offset(0, 10, 0));
        body.addOrReplaceChild("silver_bolt_case", CubeListBuilder.create()
            .texOffs(160, 0).addBox(-1.5F, -4, -1.5F, 3, 9, 3)
            .texOffs(128, 0).addBox(-2, -4.2F, -2, 4, 1, 4)
            .texOffs(128, 0).addBox(-2, 4.2F, -2, 4, 1, 4)
            .texOffs(128, 32).addBox(-1.2F, -6, -1.0F, 1, 2, 1)
            .texOffs(128, 32).addBox(0.25F, -6.6F, -0.4F, 1, 3, 1)
            .texOffs(64, 32).addBox(-0.85F, -6.1F, 0.35F, 1, 2, 1),
            PartPose.offsetAndRotation(1.3F, 5.0F, 4.1F, -0.04F, 0, 0.46F));
        for (int side : new int[] {-1, 1}) {
            final String prefix = side < 0 ? "right_" : "left_";
            root.addOrReplaceChild(prefix + "arm",
                CubeListBuilder.create().texOffs(56, 64).mirror(side > 0)
                    .addBox(side - 2, -2, -2, 4, 12, 4),
                PartPose.offset(side * 5, 2, 0));
            root.addOrReplaceChild(prefix + "leg",
                CubeListBuilder.create().texOffs(72, 64).mirror(side > 0)
                    .addBox(-2, 0, -2, 4, 12, 4),
                PartPose.offset(2 * side, 12, 0));
        }
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    public static void extractRenderState(
        final WerewolfHunterEntity entity,
        final State state,
        final float partialTicks
    ) {
        state.activity = activityFor(entity.presentationIntent());
        state.chargingCrossbow = entity.isChargingCrossbow();
        state.warn = WARN.sample(entity, partialTicks, state.activity == Activity.WARNING);
        state.aim = AIM.sample(entity, partialTicks, state.activity == Activity.ENGAGING);
        state.draw = DRAW.sample(entity, partialTicks, state.chargingCrossbow);
        state.turn = TURN.sample(entity, partialTicks, state.activity == Activity.REPOSITIONING);
        state.flee = FLEE.sample(entity, partialTicks, state.activity == Activity.RETREATING);
    }

    private static Activity activityFor(final WerewolfHunterRules.Intent intent) {
        return switch (intent) {
            case IDLE -> Activity.IDLE;
            case PATROL -> Activity.PATROLLING;
            case INVESTIGATE -> Activity.INVESTIGATING;
            case WARN -> Activity.WARNING;
            case ENGAGE -> Activity.ENGAGING;
            case REPOSITION -> Activity.REPOSITIONING;
            case RETREAT -> Activity.RETREATING;
            case RESUPPLY -> Activity.RESUPPLYING;
            case RETURN -> Activity.RETURNING;
        };
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float pace = state.walkAnimationPos * 0.6662F;
        final float speed = Math.clamp(state.walkAnimationSpeed, 0.0F, 1.0F);
        final float swing = Mth.cos(pace) * speed;
        final float trail = Mth.cos(pace - 0.32F) * speed;
        final float idle = Mth.sin(state.ageInTicks * 0.105F);
        rightLeg.xRot = swing * 1.24F;
        leftLeg.xRot = -rightLeg.xRot;
        silverBoltCase.zRot += trail * 0.04F + state.flee * 0.08F;

        final float aim = Math.max(state.aim, state.draw);
        final float draw = Math.max(state.draw, Mth.sin(state.swingAnimation * Mth.PI));
        head.yRot = Math.clamp(state.yRot * Mth.DEG_TO_RAD, -1.2F, 1.2F);
        head.xRot = Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.68F, 0.62F) + idle * 0.014F;
        body.yRot = -state.warn * 0.1F + state.turn * 0.16F;
        final float walk = swing * (0.86F + state.flee * 0.14F) + idle * 0.035F;
        final float warn = state.warn * (1.0F - aim);
        rightArm.xRot = Mth.lerp(aim, -walk, -1.34F + head.xRot) - warn;
        rightArm.yRot = -0.38F * warn + aim * (-0.33F + head.yRot * 0.66F);
        leftArm.xRot = Mth.lerp(aim, walk, -1.48F + head.xRot + draw * 0.47F) - warn * 0.28F;
        leftArm.yRot = aim * (0.58F + head.yRot * 0.66F + draw * 0.24F);
        rightArm.zRot = 0.045F + idle * 0.022F + state.turn * 0.14F;
        leftArm.zRot = -rightArm.zRot;
    }

    @Override
    public void translateToHand(final State state, final HumanoidArm arm, final PoseStack poseStack) {
        (arm == HumanoidArm.LEFT ? leftArm : rightArm).translateAndRotate(poseStack);
    }

    public enum Activity {
        IDLE,
        PATROLLING,
        INVESTIGATING,
        WARNING,
        ENGAGING,
        REPOSITIONING,
        RETREATING,
        RESUPPLYING,
        RETURNING
    }

    public static final class State extends ArmedEntityRenderState {
        public float warn, aim, draw, turn, flee;
        public Activity activity = Activity.IDLE;
        public boolean chargingCrossbow;
    }
}
