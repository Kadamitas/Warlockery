package com.kadamitas.warlockery.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

/** Camera-relative pose for the empty paw, before vanilla's human arm transforms. */
final class WolfPawPose {
    private WolfPawPose() {
    }

    static void apply(
        final PoseStack stack, final HumanoidArm arm,
        final float swing, final float equip, final boolean upright
    ) {
        final float side = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        final float phase = Mth.sqrt(Mth.clamp(swing, 0.0F, 1.0F)) * Mth.PI;
        final float reach = Mth.sin(phase);
        final float lift = Mth.sin(phase * 2.0F);
        stack.translate(side * (0.44F - 0.20F * reach), -0.48F - 0.52F * equip + 0.105F * lift,
            -0.33F - 0.18F * reach);
        stack.mulPose(Axis.YP.rotationDegrees(side * (10.0F + 5.0F * reach)));
        stack.mulPose(Axis.XP.rotationDegrees((upright ? -64.0F : -66.0F) + 7.0F * reach));
        stack.mulPose(Axis.YP.rotationDegrees(side * (upright ? 24.0F : 7.0F)));
        final float scale = upright ? 0.94F : 0.96F;
        stack.scale(scale, scale, scale);
    }
}
