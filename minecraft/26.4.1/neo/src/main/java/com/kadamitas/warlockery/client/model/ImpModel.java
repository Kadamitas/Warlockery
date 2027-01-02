package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.infernal.ImpEntity;
import com.kadamitas.warlockery.entity.infernal.ImpLifeRules.Action;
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

/** The Nymph keeps the original imp entity and contract animations. */
public final class ImpModel extends EntityModel<ImpModel.State> implements ArmedModel<ImpModel.State> {
    public static final int TEXTURE_WIDTH = 128;
    public static final int TEXTURE_HEIGHT = 96;
    private static final PoseBlend FLIGHT = new PoseBlend(5.0F);
    private static final PoseBlend WINDUP = new PoseBlend(4.0F);
    private static final PoseBlend INSPECT = new PoseBlend(6.0F);
    private static final PoseBlend PERCH = new PoseBlend(6.0F);
    private static final PoseBlend SWIM = new PoseBlend(7.0F);

    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart hair;
    private final ModelPart plume;
    private final ModelPart skirt;
    private final Side left;
    private final Side right;

    public ImpModel(final ModelPart root) {
        super(root);
        body = root.getChild("body");
        head = body.getChild("head");
        hair = head.getChild("hair");
        plume = hair.getChild("plume");
        skirt = body.getChild("skirt");
        left = new Side(body, head, "left", 1);
        right = new Side(body, head, "right", -1);
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition body = mesh.getRoot().addOrReplaceChild("body",
            CubeListBuilder.create()
                .texOffs(0, 32).addBox(-3, -3, -2, 6, 7, 4)
                .texOffs(22, 32).addBox(-3.1F, 2, -2.1F, 6.2F, 1, 4.2F),
            PartPose.offset(0, 12, 0));
        body.addOrReplaceChild("pendant", CubeListBuilder.create().texOffs(48, 32)
            .addBox(-0.8F, -0.8F, -0.5F, 1.6F, 1.6F, 1), PartPose.offsetAndRotation(0, -0.7F, -2, 0, 0, Mth.PI * 0.25F));
        body.addOrReplaceChild("skirt", CubeListBuilder.create()
            .texOffs(0, 48).addBox(-3.5F, 0, -2.5F, 7, 3, 5)
            .texOffs(26, 48).addBox(-4, 2, -3, 8, 2, 6),
            PartPose.offset(0, 3, 0));
        final PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-4, -7, -3.5F, 8, 8, 7)
            .texOffs(32, 0).addBox(-4.5F, -7.5F, -4, 9, 2, 8)
            .texOffs(68, 0).addBox(-4.5F, -5.5F, -3, 1, 6, 7)
            .texOffs(84, 0).addBox(3.5F, -5.5F, -3, 1, 6, 7)
            .texOffs(100, 0).addBox(-4.5F, -5.5F, -3.95F, 3, 1, 2)
            .texOffs(100, 4).addBox(-4.5F, -4.5F, -3.92F, 2, 1, 2)
            .texOffs(110, 0).addBox(2.5F, -5.5F, -3.95F, 2, 1, 2),
            PartPose.offset(0, -3.25F, -0.35F));
        // A little gold starfish clips the swept fringe at one temple.
        head.addOrReplaceChild("starfish", CubeListBuilder.create()
            .texOffs(96, 32).addBox(-1.5F, -1.5F, -0.45F, 3, 3, 1)
            .texOffs(56, 32).addBox(-0.5F, -0.5F, -0.65F, 1, 1, 1),
            PartPose.offsetAndRotation(3.3F, -5.85F, -4, 0, 0, 0.21F));
        final PartDefinition hair = head.addOrReplaceChild("hair",
            CubeListBuilder.create().texOffs(0, 16).addBox(-3.5F, -1, -1, 7, 9, 3),
            PartPose.offsetAndRotation(0, -5.1F, 3.2F, 0.13F, 0, 0));
        hair.addOrReplaceChild("plume", CubeListBuilder.create()
            .texOffs(22, 16).addBox(-3, -0.4F, -0.9F, 6, 5, 2)
            .texOffs(40, 16).addBox(-2, 4.4F, -0.45F, 4, 2, 1),
            PartPose.offsetAndRotation(0, 7.65F, 0.5F, 0.15F, 0, 0));
        addSide(body, head, "left", 1);
        addSide(body, head, "right", -1);
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void addSide(final PartDefinition body, final PartDefinition head, final String name, final int sign) {
        final boolean left = sign > 0;
        head.addOrReplaceChild(name + "_gill", CubeListBuilder.create().mirror(left)
            .texOffs(56, 16).addBox(left ? 0 : -4, -1, -0.5F, 4, 3, 1)
            .texOffs(68, 16).addBox(left ? 0 : -3, 1.9F, -0.45F, 3, 1, 1)
            .texOffs(78, 16).addBox(left ? 3.9F : -5.9F, -1, -0.5F, 2, 1, 1),
            PartPose.offsetAndRotation(sign * 4.05F, -3.15F, 0.2F, 0, -sign * 0.56F, -sign * 0.43F));
        head.addOrReplaceChild(name + "_curl", CubeListBuilder.create()
            .texOffs(90, 16).addBox(-0.72F, 0, -0.65F, 1.44F, left ? 4 : 6, 1.3F),
            PartPose.offsetAndRotation(sign * 4.14F, -3.7F, -3.14F, -0.08F, 0, -sign * 0.07F));
        final PartDefinition arm = body.addOrReplaceChild(name + "_arm",
            CubeListBuilder.create().texOffs(62, 32).addBox(-1, -0.5F, -1, 2, 5, 2)
                .texOffs(72, 32).addBox(-1.25F, -0.7F, -1.25F, 2.5F, 2.5F, 2.5F),
            PartPose.offsetAndRotation(sign * 3.8F, -2.05F, 0, -0.12F, 0, -sign * 0.16F));
        arm.addOrReplaceChild("hand", CubeListBuilder.create()
            .texOffs(84, 32).addBox(-1, 0, -1, 2, 3, 2),
            PartPose.offsetAndRotation(0, 4.5F, 0, -0.13F, 0, 0));
        final PartDefinition leg = body.addOrReplaceChild(name + "_leg",
            CubeListBuilder.create().texOffs(56, 48).addBox(-1, 0, -1, 2, 6, 2),
            PartPose.offset(sign * 1.5F, 5, 0));
        leg.addOrReplaceChild("foot", CubeListBuilder.create()
            .texOffs(66, 48).addBox(-1, -0.5F, -2, 2, 2, 3),
            PartPose.offset(0, 5.5F, 0));

        // Two tiers of fin rays. The trailing lobe folds separately when perched.
        final PartDefinition fan = body.addOrReplaceChild(name + "_fan",
            CubeListBuilder.create().mirror(left)
                .texOffs(0, 64).addBox(left ? 0 : -7, -1, -0.5F, 7, 5, 1)
                .texOffs(18, 64).addBox(left ? 0 : -6, 3.95F, -0.45F, 6, 2, 1),
            PartPose.offsetAndRotation(sign * 2.35F, -1.5F, 1.75F, 0, -sign * 0.88F, -sign * 0.54F));
        fan.addOrReplaceChild("tip", CubeListBuilder.create().mirror(left)
            .texOffs(34, 64).addBox(left ? 0 : -5, -1, -0.5F, 5, 3, 1)
            .texOffs(48, 64).addBox(left ? 4.95F : -6.95F, -1, -0.45F, 2, 1, 1)
            .texOffs(56, 64).addBox(left ? 0 : -3, 1.9F, -0.48F, 3, 2, 1),
            PartPose.offset(sign * 6.95F, 0, 0));
        body.addOrReplaceChild(name + "_ribbon", CubeListBuilder.create().mirror(left)
            .texOffs(68, 64).addBox(left ? 0 : -3, -0.5F, -0.5F, 3, 9, 1)
            .texOffs(80, 64).addBox(left ? 0 : -2, 8.4F, -0.48F, 2, 3, 1),
            PartPose.offsetAndRotation(sign * 2.6F, 0, 2.7F, 0.49F, -sign * 0.25F, -sign * 0.47F));
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float time = state.ageInTicks;
        final float sway = Mth.sin(time * 0.13F);
        final float buoyancy = Math.max(state.flight, state.swim);
        final float beat = time * 0.48F;
        final float stroke = Mth.lerp(state.swim, Mth.sin(beat), Mth.sin(time * 0.26F));
        final float step = Mth.cos(state.walkAnimationPos * 0.75F)
            * Math.clamp(state.walkAnimationSpeed, 0, 1) * (1 - buoyancy);
        final float dive = state.swim * 0.69F;
        body.y += state.perch * 0.7F - buoyancy * (1.15F + 0.47F * Mth.sin(beat * 0.5F));
        body.xRot += dive + state.flight * 0.1F - state.windup * 0.14F;
        body.zRot += sway * (0.02F + 0.046F * buoyancy);
        head.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD, -1.1F, 1.1F);
        head.xRot += Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.58F, 0.62F)
            - dive * 0.92F - 0.04F * sway;
        head.zRot += state.inspect * (0.23F + sway * 0.07F);
        hair.xRot += 0.16F * buoyancy + 0.12F * Mth.sin(time * 0.13F - 0.65F) - head.xRot * 0.48F;
        plume.xRot += 0.16F * Mth.sin(time * 0.13F - 1.48F) + 0.18F * buoyancy;
        plume.zRot += 0.12F * Mth.sin(time * 0.16F);
        skirt.xRot += 0.1F * buoyancy + 0.03F * sway;
        skirt.zRot += 0.05F * step;
        left.pose(state, step, sway, stroke, buoyancy);
        right.pose(state, step, sway, stroke, buoyancy);
    }

    private static final class Side {
        final int sign;
        final ModelPart gill, curl, arm, hand, leg, foot, fan, tip, ribbon;

        Side(final ModelPart body, final ModelPart head, final String name, final int sign) {
            this.sign = sign;
            gill = head.getChild(name + "_gill");
            curl = head.getChild(name + "_curl");
            arm = body.getChild(name + "_arm");
            hand = arm.getChild("hand");
            leg = body.getChild(name + "_leg");
            foot = leg.getChild("foot");
            fan = body.getChild(name + "_fan");
            tip = fan.getChild("tip");
            ribbon = body.getChild(name + "_ribbon");
        }

        void pose(final State state, final float step, final float sway, final float stroke, final float air) {
            final float cast = state.windup;
            final float time = state.ageInTicks;
            final float follow = Mth.lerp(state.swim, Mth.sin(time * 0.48F - 0.76F), Mth.sin(time * 0.26F - 0.76F));
            gill.zRot += sign * (0.055F * sway - state.inspect * 0.21F + cast * 0.12F);
            curl.xRot += 0.05F * sway - air * 0.07F;
            fan.yRot += sign * (air * 0.57F + cast * 0.16F + stroke * air * 0.36F - state.perch * 0.28F);
            fan.zRot -= sign * (0.08F * sway + stroke * air * 0.24F - 0.29F * (1 - air));
            tip.yRot += sign * (follow * air * 0.47F - 0.28F * (1 - air));
            tip.zRot += sign * (0.12F * (1 - air) - follow * air * 0.23F);
            ribbon.xRot += 0.13F * Mth.sin(time * 0.17F - 0.52F) + air * 0.26F;
            ribbon.zRot -= sign * (air * 0.24F + 0.11F * Mth.sin(time * 0.17F - 1.16F));
            arm.xRot -= sign * step * 0.64F + (sign > 0 ? 1.28F : 0.92F) * cast + state.inspect * 0.55F;
            arm.zRot -= sign * (0.05F * sway + air * 0.38F + cast * 0.16F);
            arm.yRot += sign * (0.26F * cast + 0.33F * state.inspect);
            hand.xRot -= 0.46F * state.inspect - 0.23F * cast;
            leg.xRot += sign * step * 0.85F + air * (0.44F + sign * (0.16F + stroke * 0.16F))
                - state.perch * 0.64F;
            foot.xRot += -sign * step * 0.62F + air * (0.32F + 0.1F * follow) + state.perch * 0.44F;
        }
    }

    @Override
    public void translateToHand(final State state, final HumanoidArm arm, final PoseStack poseStack) {
        final Side side = arm == HumanoidArm.LEFT ? left : right;
        body.translateAndRotate(poseStack);
        side.arm.translateAndRotate(poseStack);
        side.hand.translateAndRotate(poseStack);
    }

    public static void extractRenderState(final ImpEntity entity, final State state, final float partialTicks) {
        state.action = entity.presentationAction();
        state.airborne = PoseBlend.airborne(entity);
        state.flight = FLIGHT.sample(entity, partialTicks, state.airborne && !entity.isInWater());
        state.swim = SWIM.sample(entity, partialTicks, entity.isInWater());
        state.windup = WINDUP.sample(entity, partialTicks, state.action == Action.RANGED_WINDUP);
        state.inspect = INSPECT.sample(entity, partialTicks, state.action == Action.INSPECT);
        state.perch = PERCH.sample(entity, partialTicks, state.action == Action.PERCH);
    }

    public static final class State extends ArmedEntityRenderState {
        public Action action = Action.NONE;
        public boolean airborne;
        public float flight;
        public float swim;
        public float windup;
        public float inspect;
        public float perch;
    }
}
