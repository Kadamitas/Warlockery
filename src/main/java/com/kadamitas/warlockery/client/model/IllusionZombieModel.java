package com.kadamitas.warlockery.client.model;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.util.ARGB;

/** The ordinary zombie mesh and animations, fading as the illusion unravels. */
public final class IllusionZombieModel extends ZombieModel<IllusionZombieModel.State> {
    private static final int TINT = 0x80DCF7FF;

    public IllusionZombieModel(final ModelPart root) {
        super(root);
    }

    /** The same mesh as ModelLayers.ZOMBIE for standalone previews without a renderer context. */
    public static LayerDefinition createBodyLayer() {
        return LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0.0F), 64, 64);
    }

    public static int tint(final State state) {
        return ARGB.multiplyAlpha(TINT, (1.0F - state.recoil) * (1.0F - 0.8F * state.reveal));
    }

    public static final class State extends ZombieRenderState {
        public float recoil;
        public float reveal;
    }
}
