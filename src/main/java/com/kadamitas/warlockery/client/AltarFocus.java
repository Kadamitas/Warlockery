package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.Warlockery;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** One suspended gem above the joined seal. All parts are baked once and posed by the render stack. */
final class AltarFocus {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
        Warlockery.MOD_ID, "textures/block/altar_focus.png"
    );
    private final ModelPart jewel;
    private final ModelPart runes;

    AltarFocus() {
        final MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("jewel",
            CubeListBuilder.create().texOffs(0, 0).addBox(-2, -2, -2, 4, 4, 4), PartPose.ZERO);
        final var halo = mesh.getRoot().addOrReplaceChild("runes", CubeListBuilder.create(), PartPose.ZERO);
        for (int i = 0; i < 4; i++) {
            final float turn = i * Mth.HALF_PI;
            halo.addOrReplaceChild("star_" + i, CubeListBuilder.create()
                .texOffs(0, 8).addBox(-0.5F, -2, -0.5F, 1, 4, 1)
                .texOffs(4, 8).addBox(-1.5F, -0.5F, -0.65F, 3, 1, 1.3F)
                .texOffs(0, 13).addBox(-0.5F, -0.5F, 0.65F, 1, 1, 1),
                PartPose.offsetAndRotation(Mth.sin(turn) * 6, 0, Mth.cos(turn) * 6, 0, turn, 0));
        }
        final ModelPart root = LayerDefinition.create(mesh, 16, 16).bakeRoot();
        jewel = root.getChild("jewel");
        runes = root.getChild("runes");
    }

    void submit(
        final PoseStack pose,
        final SubmitNodeCollector collector,
        final Vec3 center,
        final float angle,
        final float charge,
        final int light
    ) {
        final float bob = Mth.sin(3 * angle);
        final float scale = 0.85F + 0.15F * charge;
        final int glow = LightCoordsUtil.lightCoordsWithEmission(light, 8 + Math.round(charge * 7));
        pose.pushPose();
        pose.translate((float) center.x, 1.32F + charge * 0.08F + bob * 0.024F, (float) center.z);
        pose.mulPose(Axis.YP.rotation(2 * angle));
        // Stand the cube on a body diagonal, then elongate the vertical axis.
        pose.scale(0.77F * scale, 1.1F * scale, 0.77F * scale);
        pose.mulPose(Axis.XP.rotationDegrees(35.26439F));
        pose.mulPose(Axis.ZP.rotationDegrees(45));
        collector.submitModelPart(jewel, pose, RenderTypes.entitySolid(TEXTURE), glow, OverlayTexture.NO_OVERLAY, null);
        pose.popPose();

        pose.pushPose();
        pose.translate((float) center.x, 1.27F - bob * 0.014F, (float) center.z);
        pose.mulPose(Axis.YP.rotation(-angle));
        pose.scale(scale, 0.75F, scale);
        collector.submitModelPart(runes, pose, RenderTypes.entitySolid(TEXTURE), glow, OverlayTexture.NO_OVERLAY, null);
        pose.popPose();
    }
}
