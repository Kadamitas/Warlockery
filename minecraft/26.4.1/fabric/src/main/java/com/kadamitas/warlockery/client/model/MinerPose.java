package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.goblin.AbstractGoblinMerchantEntity;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

/** Shared flipper and tool motion. The server starts the stroke and confirms contact. */
final class MinerPose {
    private boolean carrying;
    private HumanoidArm main = HumanoidArm.RIGHT;
    private float lift;
    private float strike;
    private float recover;
    private float pitch;
    private float wrist;

    void extract(final AbstractGoblinMerchantEntity miner, final ArmedEntityRenderState state, final float partialTicks) {
        main = miner.getMainArm();
        carrying = miner.getMainHandItem().is(WarlockeryTags.Items.HOBGOBLIN_MINING_TOOLS);
        final float age = miner.miningAge(partialTicks);
        final BlockPos target = miner.miningTarget();
        lift = strike = recover = pitch = 0;
        if (!carrying || age < 0 || target == null) {
            return;
        }
        final double dx = target.getX() + 0.5 - miner.getX();
        final double dz = target.getZ() + 0.5 - miner.getZ();
        final double dy = miner.getY() + miner.getBbHeight() * 0.58 - target.getY() - 0.5;
        if (dx * dx + dz * dz > 0.0001) {
            // A stationary mob's body normally follows its head after the entire downswing.
            final float aim = smooth(age / 4) * (1 - smooth((age - 10) / 5));
            final float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            state.bodyRot += Mth.wrapDegrees(yaw - state.bodyRot) * aim;
            state.yRot *= 1 - aim;
        }
        pitch = Math.clamp((float) Math.atan2(dy, Math.max(0.4, Math.hypot(dx, dz))), -0.88F, 1.03F);
        final float down = smooth((age - 5) / 3);
        lift = smooth(age / 5) * (1 - down);
        strike = down * (1 - smooth((age - 8.4F) / 3.7F));
        recover = smooth((age - 8.4F) / 3.7F) * (1 - smooth((age - 12) / 3));
    }

    private static float smooth(final float offset) {
        final float t = Math.clamp(offset, 0, 1);
        return t * t * (3 - 2 * t);
    }

    void animate(
        final ModelPart body, final ModelPart head, final ModelPart right, final ModelPart rightTip,
        final ModelPart left, final ModelPart leftTip, final float free
    ) {
        wrist = 0;
        if (!carrying) {
            return;
        }
        final boolean leftHanded = main == HumanoidArm.LEFT;
        final ModelPart arm = leftHanded ? left : right;
        final ModelPart tip = leftHanded ? leftTip : rightTip;
        final ModelPart brace = leftHanded ? right : left;
        final float side = leftHanded ? -1 : 1;
        final float active = lift + strike + recover;

        body.xRot += -0.1F * lift + 0.23F * strike + 0.08F * recover;
        body.yRot += side * (-0.13F * lift + 0.15F * strike);
        body.y += 0.81F * strike - 0.41F * lift;
        body.z -= 0.8F * strike;
        head.xRot += 0.07F * lift - 0.16F * strike;
        head.yRot -= body.yRot;
        arm.xRot = Mth.lerp(free, arm.xRot, -0.57F + 0.33F * arm.xRot);
        arm.xRot = arm.xRot * (1 - active) - 2.43F * lift + (pitch - 1.24F) * strike - 1.15F * recover;
        arm.yRot = Mth.lerp(active, arm.yRot, -side * 0.13F);
        arm.zRot = Mth.lerp(free, arm.zRot, side * (0.23F - 0.2F * active));
        arm.y += 0.79F * strike - 0.42F * lift;
        arm.z -= 0.9F * strike;
        tip.xRot = Mth.lerp(free, tip.xRot, -0.16F - 0.31F * lift + 0.22F * strike);
        tip.zRot = Mth.lerp(free, tip.zRot, -side * 0.085F);
        brace.xRot -= 0.72F * lift - 0.51F * strike;
        brace.zRot -= side * (0.22F * lift + 0.4F * strike);
        wrist = free * (-0.55F + 1.11F * active) + 0.25F * lift + 0.55F * strike;
    }

    void grip(final PoseStack poses, final HumanoidArm arm, final boolean baby) {
        final int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        poses.translate(-side * 0.5F / 16, 3.95F / 16, -0.65F / 16);
        if (arm == main && carrying) {
            poses.rotate(Axis.XP.rotation(wrist));
        }
        // ItemInHandLayer adds a humanoid forearm. Our flipper tip already supplies that length.
        poses.translate(baby ? 0 : side / 16.0F, (baby ? -4.5F : -10.0F) / 16, (baby ? 1 : 2) / 16.0F);
    }
}
