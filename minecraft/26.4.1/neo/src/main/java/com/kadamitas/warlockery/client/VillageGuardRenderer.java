package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.entity.guard.VillageGuardEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Items;

/** Keep the villager's face and robe, with independent arms for weapons and fitted armor. */
final class VillageGuardRenderer extends HumanoidMobRenderer<VillageGuardEntity, VillageGuardRenderer.State,
        HumanoidModel<VillageGuardRenderer.State>> {
    private static final Identifier SKIN = Identifier.withDefaultNamespace("textures/entity/villager/villager.png");

    VillageGuardRenderer(EntityRendererProvider.Context context) {
        super(context, guardModel(), 0.5F);
        ArmorModelSet<HumanoidModel<State>> armor = ArmorModelSet.bake(
            ModelLayers.ZOMBIE_VILLAGER_ARMOR, context.getModelSet(), HumanoidModel::new);
        addLayer(new HumanoidArmorLayer<>(this, armor, context.getEquipmentRenderer()));
    }

    private static HumanoidModel<State> guardModel() {
        var mesh = VillagerModel.createBodyModel();
        var root = mesh.getRoot();
        root.clearChild("arms");
        // The regular villager jacket is too wide for a breastplate. Tuck it under the armor.
        root.getChild("body").addOrReplaceChild("jacket", CubeListBuilder.create().texOffs(0, 38)
            .addBox(-4, 0, -3, 8, 17, 6, new CubeDeformation(0.05F)), PartPose.ZERO);
        for (boolean left : new boolean[]{false, true}) {
            float x = left ? -1 : -3;
            root.addOrReplaceChild(left ? "left_arm" : "right_arm", CubeListBuilder.create()
                .texOffs(44, 22).addBox(x, -2, -2, 4, 8, 4, left)
                .texOffs(40, 38).addBox(x, 6, -2, 4, 4, 4, left),
                PartPose.offset(left ? 5 : -5, 2, 0));
        }
        return new HumanoidModel<>(LayerDefinition.create(mesh, 64, 64).bakeRoot());
    }

    @Override
    protected ArmPose getArmPose(VillageGuardEntity guard, HumanoidArm arm) {
        var held = guard.getItemHeldByArm(arm);
        if (held.is(Items.BOW) && guard.isAggressive()) return ArmPose.BOW_AND_ARROW;
        return held.isEmpty() ? ArmPose.EMPTY : ArmPose.ITEM;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return SKIN;
    }

    @Override
    public void extractRenderState(VillageGuardEntity guard, State state, float partialTicks) {
        super.extractRenderState(guard, state, partialTicks);
        state.elite = guard.getGuardType() == 1;
    }

    @Override
    protected void scale(State state, PoseStack pose) {
        if (state.elite) pose.scale(1.2F, 1.3F, 1.2F);
    }

    static final class State extends HumanoidRenderState {
        boolean elite;
    }
}
