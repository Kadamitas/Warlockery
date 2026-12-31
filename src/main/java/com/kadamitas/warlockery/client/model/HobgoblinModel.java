package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.goblin.HobgoblinEntity;
import com.kadamitas.warlockery.entity.goblin.HobgoblinJourneyRules.Mode;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

/** A stout caravan penguin whose hood, packs, and broad paddles convey a seasoned traveler. */
public final class HobgoblinModel extends EntityModel<HobgoblinModel.State>
    implements ArmedModel<HobgoblinModel.State> {
    public static final int TEXTURE_WIDTH = 192;
    public static final int TEXTURE_HEIGHT = 256;

    private static final PoseBlend DEFEND = new PoseBlend(4.0F);
    private static final PoseBlend WORK = new PoseBlend(4.0F);
    private static final PoseBlend PLAY = new PoseBlend(5.0F);

    private final ModelPart torso;
    private final ModelPart head;
    private final GoblinWorkwear clothes;
    private final ModelPart hoodCrown;
    private final ModelPart hoodCape;
    private final ModelPart tailWedge;
    private final ModelPart travelPack;
    private final ModelPart campRoll;
    private final ModelPart lantern;
    private final ModelPart prospectingTool;
    private final ModelPart rightFlipper;
    private final ModelPart rightFlipperTip;
    private final ModelPart leftFlipper;
    private final ModelPart leftFlipperTip;
    private final ModelPart rightLeg;
    private final ModelPart rightFoot;
    private final ModelPart leftLeg;
    private final ModelPart leftFoot;

    public HobgoblinModel(final ModelPart root) {
        super(root);
        torso = root.getChild("torso");
        head = torso.getChild("head");
        clothes = new GoblinWorkwear(root, torso);
        hoodCrown = head.getChild("hood_crown");
        hoodCape = torso.getChild("hood_cape");
        tailWedge = torso.getChild("tail_wedge");
        travelPack = torso.getChild("travel_pack");
        campRoll = travelPack.getChild("camp_roll");
        lantern = torso.getChild("side_pack").getChild("lantern");
        prospectingTool = travelPack.getChild("tool_holster").getChild("prospecting_tool");
        rightFlipper = root.getChild("right_flipper");
        rightFlipperTip = rightFlipper.getChild("right_flipper_tip");
        leftFlipper = root.getChild("left_flipper");
        leftFlipperTip = leftFlipper.getChild("left_flipper_tip");
        rightLeg = root.getChild("right_leg");
        rightFoot = rightLeg.getChild("right_webbed_foot");
        leftLeg = root.getChild("left_leg");
        leftFoot = leftLeg.getChild("left_webbed_foot");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition torso = root.addOrReplaceChild(
            "torso",
            CubeListBuilder.create().texOffs(0, 0)
                .addBox(-4.5F, -4.0F, -3.5F, 9.0F, 11.0F, 8.0F)
                .texOffs(0, 8).addBox(-4.0F, 5.9F, -3.2F, 8.0F, 3.0F, 6.0F),
            PartPose.offsetAndRotation(0.0F, 11.4F, 0.3F, 0.08F, 0.0F, 0.0F)
        );
        final PartDefinition head = torso.addOrReplaceChild(
            "head",
            CubeListBuilder.create().texOffs(36, 0)
                .addBox(-4.5F, -4.5F, -3.5F, 9.0F, 7.0F, 7.0F)
                .texOffs(145, 2).addBox(-4.45F, -2.65F, -3.65F, 3.0F, 4.0F, 1.0F)
                .texOffs(145, 2).addBox(1.45F, -2.65F, -3.65F, 3.0F, 4.0F, 1.0F)
                .texOffs(18, 2).addBox(-3.0F, -2.1F, -3.86F, 1.0F, 2.0F, 1.0F)
                .texOffs(18, 2).addBox(2.0F, -2.1F, -3.86F, 1.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, -3.55F, -1.52F, -0.08F, 0.0F, 0.0F)
        );
        head.addOrReplaceChild(
            "beak",
            CubeListBuilder.create().texOffs(69, 1)
                .addBox(-2.5F, -1.0F, -3.0F, 5.0F, 2.0F, 3.0F)
                .texOffs(71, 3).addBox(-1.5F, -0.92F, -3.95F, 3.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 0.53F, -3.39F, 0.068F, 0.0F, 0.0F)
        );
        head.addOrReplaceChild(
            "hood_crown",
            CubeListBuilder.create().texOffs(92, 0)
                .addBox(-5.0F, -2.0F, -4.0F, 10.0F, 4.0F, 8.0F)
                .texOffs(1, 23).addBox(-5.3F, 1.0F, -3.1F, 1.0F, 5.0F, 5.0F)
                .texOffs(1, 23).addBox(4.3F, 1.0F, -3.1F, 1.0F, 5.0F, 5.0F)
                .texOffs(1, 23).addBox(-4.5F, 1.0F, 3.35F, 9.0F, 5.0F, 1.0F)
                .texOffs(1, 23).addBox(-3.0F, -2.8F, -3.42F, 6.0F, 1.0F, 5.0F)
                .texOffs(1, 23).addBox(-4.6F, 1.16F, -4.25F, 9.0F, 1.0F, 1.0F)
                .texOffs(2, 82).addBox(2.2F, -1.7F, -4.28F, 2.0F, 3.0F, 1.0F)
                .texOffs(42, 82).addBox(1.71F, -1.22F, -4.45F, 3.0F, 2.0F, 1.0F)
                .texOffs(82, 82).addBox(2.65F, -0.78F, -4.64F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(-0.25F, -5.0F, -0.04F, -0.035F, 0.04F, -0.065F)
        );
        torso.addOrReplaceChild(
            "scarf",
            CubeListBuilder.create()
                .texOffs(0, 22).addBox(-5.0F, -1.0F, -1.0F, 10.0F, 2.0F, 2.0F)
                .texOffs(1, 23).addBox(-4.0F, 0.0F, -1.4F, 3.0F, 5.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, -1.0F, -4.1F, -0.04F, 0.0F, 0.06F)
        );
        torso.addOrReplaceChild(
            "scarf_clasp",
            CubeListBuilder.create().texOffs(2, 82)
                .addBox(-1.5F, -1.5F, -1.0F, 3.0F, 3.0F, 2.0F)
                .texOffs(42, 82).addBox(-1.0F, -1.0F, -1.32F, 2.0F, 2.0F, 1.0F)
                .texOffs(82, 82).addBox(-0.5F, -0.5F, -1.56F, 1.0F, 1.0F, 1.0F)
                .texOffs(42, 82).addBox(1.25F, 0.5F, -0.31F, 2.0F, 1.0F, 1.0F)
                .texOffs(82, 82).addBox(3.0F, 0.1F, -0.26F, 1.0F, 1.0F, 1.0F)
                .texOffs(42, 82).addBox(3.83F, -0.6F, -0.24F, 2.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(-2.0F, -0.6F, -5.25F, -0.08F, 0.02F, -0.05F)
        );
        torso.addOrReplaceChild(
            "belly_shield",
            CubeListBuilder.create().texOffs(144, 0)
                .addBox(-3.5F, -5.0F, -1.0F, 7.0F, 10.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 1.4F, -3.7F, -0.05F, 0.0F, 0.0F)
        );
        torso.addOrReplaceChild(
            "hood_cape",
            CubeListBuilder.create().texOffs(0, 22)
                .addBox(-5.0F, -4.0F, -1.0F, 10.0F, 9.0F, 2.0F),
            PartPose.offsetAndRotation(-0.65F, -0.7F, 4.35F, 0.22F, 0.08F, -0.07F)
        );
        torso.addOrReplaceChild(
            "tail_wedge",
            CubeListBuilder.create().texOffs(26, 22)
                .addBox(-3.0F, 0.0F, -0.5F, 6.0F, 4.0F, 5.0F),
            PartPose.offsetAndRotation(0.0F, 4.9F, 4.25F, 0.78F, 0.0F, 0.0F)
        );
        final PartDefinition travelPack = torso.addOrReplaceChild(
            "travel_pack",
            CubeListBuilder.create().texOffs(48, 22)
                .addBox(-4.0F, -4.5F, -1.0F, 8.0F, 9.0F, 4.0F),
            PartPose.offsetAndRotation(0.5F, 1.0F, 5.52F, 0.02F, -0.07F, 0.05F)
        );
        travelPack.addOrReplaceChild(
            "camp_roll",
            CubeListBuilder.create().texOffs(74, 22)
                .addBox(-4.5F, -1.5F, -1.5F, 9.0F, 3.0F, 3.0F)
                .texOffs(102, 23).addBox(-3.0F, -1.65F, -1.65F, 1.0F, 3.0F, 3.0F)
                .texOffs(102, 23).addBox(2.0F, -1.65F, -1.65F, 1.0F, 3.0F, 3.0F),
            PartPose.offsetAndRotation(-0.45F, -4.8F, 2.7F, 0.0F, 3.08F, 0.08F)
        );
        travelPack.addOrReplaceChild(
            "pack_frame",
            CubeListBuilder.create().texOffs(100, 22)
                .addBox(-5.0F, -3.5F, -0.5F, 10.0F, 7.0F, 1.0F)
                .texOffs(51, 25).addBox(-2.5F, -3.5F, -0.69F, 5.0F, 7.0F, 1.0F)
                .texOffs(144, 24).addBox(-1.0F, -1.0F, -1.15F, 2.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 0.2F, 3.15F, 0.0F, 3.14159F, 0.0F)
        );
        final PartDefinition sidePack = torso.addOrReplaceChild(
            "side_pack",
            CubeListBuilder.create().texOffs(124, 22)
                .addBox(0.0F, -2.5F, -2.0F, 4.0F, 5.0F, 4.0F),
            PartPose.offsetAndRotation(4.36F, 3.05F, 1.05F, 0.0F, -0.08F, -0.06F)
        );
        sidePack.addOrReplaceChild(
            "lantern",
            CubeListBuilder.create().texOffs(142, 22)
                .addBox(-1.5F, -1.0F, -1.5F, 3.0F, 4.0F, 3.0F)
                .texOffs(101, 23).addBox(-1.55F, -1.5F, -1.8F, 3.0F, 1.0F, 3.0F)
                .texOffs(101, 23).addBox(-1.55F, 2.6F, -1.8F, 3.0F, 1.0F, 3.0F),
            PartPose.offsetAndRotation(1.8F, 0.5F, -2.85F, 0.03F, 0.0F, 0.09F)
        );
        final PartDefinition toolHolster = travelPack.addOrReplaceChild(
            "tool_holster",
            CubeListBuilder.create().texOffs(158, 22)
                .addBox(-2.0F, -3.0F, -1.0F, 3.0F, 6.0F, 2.0F),
            PartPose.offsetAndRotation(-1.55F, 1.41F, 4.35F, 0, 1.57F, 0.58F)
        );
        toolHolster.addOrReplaceChild(
            "prospecting_tool",
            CubeListBuilder.create().texOffs(172, 22)
                .addBox(-1.0F, -4.0F, -1.0F, 2.0F, 8.0F, 2.0F)
                .texOffs(42, 82).addBox(-1.25F, -4.65F, -3.5F, 2.5F, 2.0F, 7.0F)
                .texOffs(82, 82).addBox(-0.94F, -2.7F, -3.98F, 2.0F, 1.0F, 1.5F)
                .texOffs(82, 82).addBox(-0.94F, -2.7F, 2.48F, 2.0F, 1.0F, 1.5F),
            PartPose.offsetAndRotation(-0.6F, 0, 0, 0.0F, 0.0F, 0.0F)
        );

        final PartDefinition rightFlipper = root.addOrReplaceChild(
            "right_flipper",
            CubeListBuilder.create().texOffs(0, 42)
                .addBox(-2.5F, -1.5F, -1.5F, 3.0F, 9.0F, 3.0F)
                .texOffs(18, 1).addBox(-2.0F, 1.1F, 1.23F, 2.0F, 5.0F, 1.0F),
            PartPose.offsetAndRotation(-4.5F, 10.4F, -0.72F, -0.18F, 0.1F, 0.33F)
        );
        final PartDefinition rightTip = rightFlipper.addOrReplaceChild(
            "right_flipper_tip",
            CubeListBuilder.create().texOffs(18, 42)
                .addBox(-1.5F, 0.0F, -1.5F, 2.0F, 5.0F, 3.0F)
                .texOffs(18, 2).addBox(-1.0F, 4.94F, -0.92F, 1.0F, 1.0F, 2.0F),
            PartPose.offsetAndRotation(-0.8F, 6.0F, 0.3F, 0.08F, 0.0F, 0.18F)
        );
        final PartDefinition leftFlipper = root.addOrReplaceChild(
            "left_flipper",
            CubeListBuilder.create().texOffs(36, 42)
                .addBox(-0.5F, -1.5F, -1.5F, 3.0F, 9.0F, 3.0F)
                .texOffs(18, 1).addBox(0.0F, 1.1F, 1.23F, 2.0F, 5.0F, 1.0F),
            PartPose.offsetAndRotation(4.5F, 10.4F, -0.72F, -0.19F, -0.1F, -0.47F)
        );
        final PartDefinition leftTip = leftFlipper.addOrReplaceChild(
            "left_flipper_tip",
            CubeListBuilder.create().texOffs(54, 42)
                .addBox(-0.5F, 0.0F, -1.5F, 2.0F, 5.0F, 3.0F)
                .texOffs(18, 2).addBox(0.0F, 4.94F, -0.92F, 1.0F, 1.0F, 2.0F),
            PartPose.offsetAndRotation(0.8F, 6.0F, 0.3F, 0.08F, 0.0F, -0.18F)
        );
        leftFlipper.addOrReplaceChild(
            "goblinite_bracer",
            CubeListBuilder.create().texOffs(2, 82).addBox(-1.7F, -1.5F, -1.76F, 3.4F, 3.0F, 3.52F)
                .texOffs(42, 82).addBox(-1.83F, -1.0F, -1.9F, 3.66F, 2.0F, 3.8F)
                .texOffs(82, 82).addBox(-1.35F, -0.55F, -2.15F, 2.7F, 1.0F, 1.0F),
            PartPose.offset(1.0F, 5.4F, 0.0F)
        );
        final PartDefinition rightLeg = root.addOrReplaceChild(
            "right_leg",
            CubeListBuilder.create().texOffs(72, 42)
                .addBox(-2.0F, 0.0F, -2.0F, 4.0F, 5.0F, 4.0F),
            PartPose.offsetAndRotation(-3.0F, 17.45F, 0.8F, -0.05F, 0.0F, 0.04F)
        );
        rightLeg.addOrReplaceChild(
            "right_webbed_foot",
            CubeListBuilder.create().texOffs(88, 42)
                .addBox(-2.75F, 0.0F, -4.5F, 5.5F, 2.0F, 6.0F)
                .texOffs(94, 45).addBox(-2.0F, 0.89F, -5.6F, 4.0F, 1.0F, 2.0F)
                .texOffs(94, 45).addBox(-1.0F, 0.8F, -6.44F, 2.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 4.55F, -0.6F, 0.05F, 0.14F, -0.04F)
        );
        final PartDefinition leftLeg = root.addOrReplaceChild(
            "left_leg",
            CubeListBuilder.create().texOffs(114, 42)
                .addBox(-2.0F, 0.0F, -2.0F, 4.0F, 5.0F, 4.0F),
            PartPose.offsetAndRotation(3.0F, 17.45F, 0.8F, -0.05F, 0.0F, -0.04F)
        );
        leftLeg.addOrReplaceChild(
            "left_webbed_foot",
            CubeListBuilder.create().texOffs(130, 42)
                .addBox(-2.75F, 0.0F, -4.5F, 5.5F, 2.0F, 6.0F)
                .texOffs(94, 45).addBox(-2.0F, 0.89F, -5.6F, 4.0F, 1.0F, 2.0F)
                .texOffs(94, 45).addBox(-1.0F, 0.8F, -6.44F, 2.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 4.55F, -0.6F, 0.05F, -0.14F, 0.04F)
        );
        GoblinWorkwear.add(torso, head, rightTip, leftTip, true);
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        head.yRot += Mth.clamp(state.yRot * Mth.DEG_TO_RAD, -1.12F, 1.12F);
        head.xRot += Mth.clamp(state.xRot * Mth.DEG_TO_RAD, -0.55F, 0.46F);
        final float pace = state.walkAnimationPos * 0.68F;
        final float stride = Math.min(state.walkAnimationSpeed, 1.0F);
        final float waddle = Mth.sin(pace) * stride;
        final float step = Mth.cos(pace) * stride;
        final float breath = Mth.sin(state.ageInTicks * 0.094F);
        final float bob = -0.31F * step * step - 0.08F * breath;
        torso.y += bob;
        torso.zRot += waddle * 0.145F;
        head.zRot -= waddle * 0.08F;
        head.xRot += 0.022F * breath;
        rightLeg.xRot += step * 0.66F;
        leftLeg.xRot -= step * 0.66F;
        // Lift the advancing foot and keep the supporting web flat.
        final float rightLift = Math.max(0.0F, waddle);
        final float leftLift = Math.max(0.0F, -waddle);
        rightLeg.y -= 0.85F * rightLift;
        leftLeg.y -= 0.85F * leftLift;
        rightFoot.xRot -= step * 0.59F + 0.14F * rightLift;
        leftFoot.xRot += step * 0.59F - 0.14F * leftLift;
        rightFlipper.y += bob;
        leftFlipper.y += bob;
        rightFlipper.xRot -= step * 0.32F;
        leftFlipper.xRot += step * 0.32F;
        rightFlipper.zRot += 0.026F * breath;
        leftFlipper.zRot -= 0.026F * breath;
        rightFlipperTip.zRot += waddle * 0.06F;
        leftFlipperTip.zRot -= waddle * 0.06F;
        tailWedge.yRot += Mth.sin(state.ageInTicks * 0.12F) * 0.09F;
        travelPack.zRot -= waddle * 0.045F;
        campRoll.yRot += waddle * 0.025F;
        lantern.zRot += Mth.sin(state.ageInTicks * 0.18F) * 0.08F - waddle * 0.15F;
        prospectingTool.zRot -= waddle * 0.035F;
        torso.xRot += 0.12F * state.defend + 0.2F * state.work;
        head.xRot += 0.16F * state.work - 0.13F * state.defend;
        rightFlipper.xRot = Mth.lerp(state.defend, rightFlipper.xRot, -1.15F);
        rightFlipper.yRot = Mth.lerp(state.defend, rightFlipper.yRot, -0.42F);
        rightFlipper.zRot += 0.3F * state.defend + 0.38F * state.play;
        leftFlipper.xRot = Mth.lerp(state.defend, leftFlipper.xRot, -0.55F);
        leftFlipper.yRot = Mth.lerp(state.defend, leftFlipper.yRot, 0.28F);
        leftFlipper.zRot -= 0.42F * state.defend + 0.38F * state.play;
        hoodCrown.xRot -= 0.08F * state.defend;
        hoodCape.xRot += 0.16F * state.defend;
        rightFlipper.xRot = Mth.lerp(state.work, rightFlipper.xRot, -1.3F);
        leftFlipper.xRot = Mth.lerp(state.work, leftFlipper.xRot, 0.45F);
        head.zRot += Mth.sin(state.ageInTicks * 0.3F) * 0.12F * state.play;
        hoodCrown.visible = state.miner() || state.isBaby;
        hoodCape.visible = state.miner() || state.isBaby;
        torso.getChild("scarf").visible = state.miner() || state.isBaby;
        torso.getChild("scarf_clasp").visible = state.miner() && !state.collared;
        travelPack.visible = state.miner() || state.surveyor();
        torso.getChild("side_pack").visible = state.miner();
        travelPack.getChild("tool_holster").visible = state.miner() && state.emptyMain;
        state.mining.animate(torso, head, rightFlipper, rightFlipperTip, leftFlipper, leftFlipperTip, 1 - state.defend);
        clothes.animate(state, 1 - Math.max(state.defend, state.work));
    }

    @Override
    public void translateToHand(final State state, final HumanoidArm arm, final PoseStack poseStack) {
        final ModelPart flipper = arm == HumanoidArm.LEFT ? leftFlipper : rightFlipper;
        final ModelPart tip = arm == HumanoidArm.LEFT ? leftFlipperTip : rightFlipperTip;
        flipper.translateAndRotate(poseStack);
        tip.translateAndRotate(poseStack);
        state.mining.grip(poseStack, arm, state.isBaby);
    }

    public static void extractRenderState(
        final HobgoblinEntity entity,
        final State state,
        final float partialTicks
    ) {
        state.mode = entity.presentationMode();
        state.defend = DEFEND.sample(entity, partialTicks, state.mode == Mode.DEFEND);
        state.extractWorkwear(entity, partialTicks);
        state.work = WORK.sample(entity, partialTicks, state.mode == Mode.WORK_COMMIT && entity.miningAge(partialTicks) < 0);
        state.play = PLAY.sample(entity, partialTicks, state.mode == Mode.CHILD_PLAY);
    }

    public static final class State extends GoblinWorkwear.State {
        public Mode mode = Mode.IDLE;
        public float defend;
        public float work;
        public float play;
    }
}
