package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.lycan.LycanPackRules;
import com.kadamitas.warlockery.entity.lycan.WerewolfEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.util.Mth;

/** A single skeleton keeps the same head, paws and pelt as the wolf changes stance. */
public final class FeralLycanModel extends EntityModel<FeralLycanModel.State> {
    public static final int TEXTURE_WIDTH = WerewolfModel.TEXTURE_WIDTH;
    public static final int TEXTURE_HEIGHT = WerewolfModel.TEXTURE_HEIGHT;

    private static final PoseBlend FLEE = new PoseBlend(9.0F);
    private static final PoseBlend PANIC = new PoseBlend(5.0F);

    private final ModelPart chest;
    private final ModelPart waist;
    private final ModelPart neck;
    private final ModelPart head;
    private final ModelPart pelvis;
    private final ModelPart tail;
    private final ModelPart tailMid;
    private final Side left;
    private final Side right;

    public FeralLycanModel(final ModelPart root) {
        super(root);
        chest = root.getChild("chest");
        waist = chest.getChild("waist");
        neck = chest.getChild("neck");
        head = neck.getChild("head");
        pelvis = root.getChild("pelvis");
        tail = root.getChild("tail");
        tailMid = tail.getChild("tail_mid");
        left = new Side(root, "left_");
        right = new Side(root, "right_");
    }

    public static LayerDefinition createBodyLayer() {
        return WerewolfModel.createBodyLayer();
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        WerewolfModel.poseUpperBody(state, chest, head, left.arm, right.arm, left.elbow, right.elbow);
        WerewolfModel.poseLegs(state, left.leg, left.shin, left.foot, right.leg, right.shin, right.foot);

        final float down = state.flee;
        final float gather = 4.0F * down * (1.0F - down);
        final float phase = state.walkAnimationPos * 0.68F;
        final float speed = Math.clamp(state.walkAnimationSpeed, 0.0F, 1.0F);
        final float roll = Mth.cos(phase) * speed;
        final float breath = Mth.sin(state.ageInTicks * 0.14F);
        final float bounce = Mth.sin(2.0F * phase) * speed;

        // Drop the shoulders before the hips move back. Counter-rotate the head to keep the gaze level.
        final float gaze = head.xRot + chest.xRot;
        chest.xRot = Mth.lerp(down, chest.xRot, 1.42F + breath * 0.016F);
        chest.zRot += down * roll * 0.054F;
        chest.y += down * (4.52F + bounce * 0.26F) + gather * 0.65F;
        chest.z -= 3.68F * down + gather * 0.71F;
        waist.y += 0.46F * down;
        waist.yScale += down * 0.96F;
        waist.zScale += down * 0.12F;
        chest.getChild("belly").z += 0.45F * down;
        neck.z += 1.63F * down;
        neck.xRot -= 0.48F * down;
        head.xRot = gaze - chest.xRot - neck.xRot + 0.12F * gather;
        head.yRot += Mth.sin(state.ageInTicks * 0.48F) * 0.07F * state.panic;
        head.getChild("lower_jaw").xRot += state.snarl * 0.23F + state.pounce * 0.15F
            + (0.13F + 0.055F * breath) * down;
        final float flatten = 0.52F * down + 0.19F * state.panic;
        head.getChild("left_ear").xRot -= flatten;
        head.getChild("right_ear").xRot -= flatten;

        // Sit into the hind legs and extend the spine, keeping the tail attached to the pelvis.
        final float shift = 5.83F * down - 0.56F * gather;
        pelvis.z += shift;
        pelvis.y += gather * 1.06F - down * 0.52F;
        pelvis.xRot += down * 1.38F;
        pelvis.yScale += down * 0.39F;
        tail.z += shift + down * 0.67F;
        tail.y += gather * 1.06F - down * 0.52F;
        tail.xRot += down * 0.33F + state.pounce * 0.48F - gather * 0.13F;
        tail.yRot += breath * 0.13F + down * roll * 0.12F;
        tailMid.yRot += Mth.sin(state.ageInTicks * 0.14F - 0.72F) * (0.11F + down * 0.16F);

        if (down > 0.0F) {
            left.plant(down, gather, shift, phase, speed);
            right.plant(down, gather, shift, phase + Mth.PI, speed);
        }
    }

    private static final class Side {
        private final ModelPart arm;
        private final ModelPart elbow;
        private final ModelPart hand;
        private final ModelPart[] claws = new ModelPart[3];
        private final ModelPart leg;
        private final ModelPart shin;
        private final ModelPart foot;

        private Side(final ModelPart root, final String prefix) {
            arm = root.getChild(prefix + "arm");
            elbow = arm.getChild(prefix + "forearm");
            hand = elbow.getChild(prefix + "hand");
            for (int i = 0; i < claws.length; i++) {
                claws[i] = hand.getChild("claw_" + (i - 1));
            }
            leg = root.getChild(prefix + "leg");
            shin = leg.getChild(prefix + "shin");
            foot = shin.getChild(prefix + "foot");
        }

        private void plant(final float down, final float gather, final float shift, final float phase, final float speed) {
            // Opposite feet share a beat. Solve the hind feet while the hips lower through the transition.
            leg.z += shift;
            leg.y += 1.15F * gather - 0.14F * down;
            StridePose.step(leg, shin, foot, phase + Mth.PI, 2.98F * speed, 2.0F, true);

            final float reach = arm.xRot;
            final float bend = elbow.xRot;
            final float wrist = hand.xRot;
            arm.x *= 1.0F - 0.44F * down;
            arm.y += 8.22F * down + 0.51F * gather;
            arm.z -= 4.92F * down + 0.65F * gather;
            arm.zRot *= 1.0F - down;
            arm.yRot *= 1.0F - down;
            elbow.y += 0.25F * down;
            elbow.yRot *= 1.0F - down;
            elbow.zRot *= 1.0F - down;
            hand.y += 0.62F * down;
            hand.yRot *= 1.0F - down;
            // Reach forward first, then roll the palm down as it takes the weight.
            StridePose.step(arm, elbow, hand, phase, 3.14F * speed, 1.365F, false);
            arm.xRot = Mth.lerp(down, reach, arm.xRot) - gather * 0.50F;
            elbow.xRot = Mth.lerp(down, bend, elbow.xRot);
            hand.xRot = Mth.lerp(down, wrist, hand.xRot - Mth.HALF_PI);
            for (final ModelPart claw : claws) {
                claw.z += 1.79F * down;
                claw.xRot += 0.52F * down;
            }
        }
    }

    public static void extractRenderState(final WerewolfEntity entity, final State state, final float partialTicks) {
        WerewolfModel.extractRenderState(entity, state, partialTicks);
        state.flee = FLEE.sample(entity, partialTicks, entity.presentationFleeing());
        state.panic = PANIC.sample(entity, partialTicks, state.fear >= LycanPackRules.PANIC_FEAR);
    }

    public static final class State extends WerewolfModel.State {
        public float flee;
        public float panic;
    }
}
