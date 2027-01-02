package com.kadamitas.warlockery.client.model;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerSkin;

/** A tinted player silhouette. The distortion when recognised is entirely in the pose. */
public final class GlassDoppelgangerModel extends HumanoidModel<GlassDoppelgangerModel.State> {
    public static final int TINT = 0xCE51CFFF;

    public GlassDoppelgangerModel(final ModelPart root) {
        super(root);
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float tilt = Mth.sin(state.ageInTicks * 0.12F);
        head.zRot += 0.03F * tilt + 0.18F * state.fracture;
        head.xRot += 0.12F * state.fracture;
        rightArm.xRot -= state.fracture * 0.87F;
        leftArm.xRot -= state.fracture * 0.87F;
        rightArm.zRot += state.fracture * (0.39F + 0.04F * tilt);
        leftArm.zRot -= state.fracture * (0.39F - 0.04F * tilt);
    }

    // AvatarRenderState is reserved for the player dispatcher and would bypass our tint.
    public static final class State extends HumanoidRenderState {
        public PlayerSkin skin;
        public boolean hasReflectedProfile;
        public WerewolfModel.State wolfman;
        public float fracture;
    }
}
