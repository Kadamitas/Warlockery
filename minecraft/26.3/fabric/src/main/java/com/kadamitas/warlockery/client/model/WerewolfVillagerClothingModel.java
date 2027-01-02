package com.kadamitas.warlockery.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.VillagerLikeModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Clothing-only mesh for temporary full-moon villagers rendered on the werewolf body. */
public final class WerewolfVillagerClothingModel extends EntityModel<WerewolfModel.State>
    implements VillagerLikeModel<WerewolfModel.State> {
    public static final int TEXTURE_WIDTH = 64;
    public static final int TEXTURE_HEIGHT = 64;

    private final ModelPart professionHat;
    private final ModelPart villagerCoat;
    private final ModelPart leftSleeve;
    private final ModelPart rightSleeve;
    private final ModelPart leftForearmSleeve;
    private final ModelPart rightForearmSleeve;
    private final ModelPart leftTrouser;
    private final ModelPart rightTrouser;
    private final ModelPart leftShinTrouser;
    private final ModelPart rightShinTrouser;

    public WerewolfVillagerClothingModel(final ModelPart root) {
        super(root);
        professionHat = root.getChild("villager_coat").getChild("neck").getChild("profession_hat");
        villagerCoat = root.getChild("villager_coat");
        leftSleeve = root.getChild("left_sleeve");
        rightSleeve = root.getChild("right_sleeve");
        leftForearmSleeve = leftSleeve.getChild("left_forearm_sleeve");
        rightForearmSleeve = rightSleeve.getChild("right_forearm_sleeve");
        leftTrouser = root.getChild("left_trouser");
        rightTrouser = root.getChild("right_trouser");
        leftShinTrouser = leftTrouser.getChild("left_shin_trouser");
        rightShinTrouser = rightTrouser.getChild("right_shin_trouser");
    }

    public static LayerDefinition createBodyLayer(final boolean noHat) {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition coat = root.addOrReplaceChild(
            "villager_coat",
            CubeListBuilder.create().texOffs(0, 38)
                .addBox(-4.9F, -4.1F, -3.1F, 9.8F, 13.1F, 6.2F, new CubeDeformation(0.18F)),
            PartPose.offset(0.0F, 7.0F, -0.19F)
        );
        final PartDefinition neck = coat.addOrReplaceChild("neck", CubeListBuilder.create(),
            PartPose.offset(0.0F, -3.42F, -1.21F));
        neck.addOrReplaceChild(
            "profession_hat",
            noHat ? CubeListBuilder.create() : CubeListBuilder.create().texOffs(32, 0)
                .addBox(-4.0F, -10.0F, -4.0F, 8.0F, 10.0F, 8.0F, new CubeDeformation(0.12F)),
            new PartPose(0.0F, -3.21F, -1.91F, 0.0F, 0.0F, 0.0F, 1.15F, 0.82F, 1.025F)
        );
        final PartDefinition leftSleeve = root.addOrReplaceChild(
            "left_sleeve",
            CubeListBuilder.create().texOffs(44, 22).mirror()
                .addBox(-0.49F, -1.61F, -2.1F, 3.78F, 6.82F, 4.2F, new CubeDeformation(0.12F)),
            PartPose.offsetAndRotation(4.45F, 5.12F, -0.63F, 0.0F, -0.13F, -0.16F)
        );
        leftSleeve.addOrReplaceChild(
            "left_forearm_sleeve",
            CubeListBuilder.create().texOffs(44, 22).mirror()
                .addBox(-1.67F, -0.39F, -1.8F, 3.34F, 5.36F, 3.6F, new CubeDeformation(0.14F)),
            PartPose.offsetAndRotation(1.38F, 4.55F, 0.0F, 0.0F, 0.19F, 0.21F)
        );
        final PartDefinition rightSleeve = root.addOrReplaceChild(
            "right_sleeve",
            CubeListBuilder.create().texOffs(44, 22)
                .addBox(-3.29F, -1.61F, -2.1F, 3.78F, 6.82F, 4.2F, new CubeDeformation(0.12F)),
            PartPose.offsetAndRotation(-4.45F, 5.12F, -0.63F, 0.0F, 0.13F, 0.16F)
        );
        rightSleeve.addOrReplaceChild(
            "right_forearm_sleeve",
            CubeListBuilder.create().texOffs(44, 22)
                .addBox(-1.67F, -0.39F, -1.8F, 3.34F, 5.36F, 3.6F, new CubeDeformation(0.14F)),
            PartPose.offsetAndRotation(-1.38F, 4.55F, 0.0F, 0.0F, -0.19F, -0.21F)
        );
        final PartDefinition leftTrouser = root.addOrReplaceChild(
            "left_trouser",
            CubeListBuilder.create().texOffs(0, 22).mirror()
                .addBox(-1.0F, 0.0F, -2.1F, 4.1F, 6.0F, 4.2F, new CubeDeformation(0.1F)),
            PartPose.offset(2.2F, 14.65F, 0.6F)
        );
        final PartDefinition leftShin = leftTrouser.addOrReplaceChild(
            "left_shin_trouser",
            CubeListBuilder.create().texOffs(0, 22).mirror()
                .addBox(-0.7F, 0.0F, -1.7F, 3.2F, 4.0F, 3.4F, new CubeDeformation(0.12F)),
            PartPose.offset(0.2F, 5.0F, 0.0F)
        );
        final PartDefinition rightTrouser = root.addOrReplaceChild(
            "right_trouser",
            CubeListBuilder.create().texOffs(0, 22)
                .addBox(-3.1F, 0.0F, -2.1F, 4.1F, 6.0F, 4.2F, new CubeDeformation(0.1F)),
            PartPose.offset(-2.2F, 14.65F, 0.6F)
        );
        final PartDefinition rightShin = rightTrouser.addOrReplaceChild(
            "right_shin_trouser",
            CubeListBuilder.create().texOffs(0, 22)
                .addBox(-2.5F, 0.0F, -1.7F, 3.2F, 4.0F, 3.4F, new CubeDeformation(0.12F)),
            PartPose.offset(-0.2F, 5.0F, 0.0F)
        );
        leftShin.addOrReplaceChild("ankle", CubeListBuilder.create(), PartPose.offset(0.0F, 3.0F, 0.0F));
        rightShin.addOrReplaceChild("ankle", CubeListBuilder.create(), PartPose.offset(0.0F, 3.0F, 0.0F));
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    @Override
    public void setupAnim(final WerewolfModel.State state) {
        super.setupAnim(state);
        WerewolfModel.poseUpperBody(state, villagerCoat, professionHat, leftSleeve, rightSleeve,
            leftForearmSleeve, rightForearmSleeve);
        WerewolfModel.poseLegs(state, leftTrouser, leftShinTrouser, leftShinTrouser.getChild("ankle"),
            rightTrouser, rightShinTrouser, rightShinTrouser.getChild("ankle"));
    }

    @Override
    public void translateToArms(final WerewolfModel.State state, final PoseStack poseStack) {
        root.translateAndRotate(poseStack);
        villagerCoat.translateAndRotate(poseStack);
    }
}
