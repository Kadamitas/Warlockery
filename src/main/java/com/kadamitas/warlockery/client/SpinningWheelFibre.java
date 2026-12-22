package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.crafting.MachineDisplay;
import com.kadamitas.warlockery.crafting.MachineStatus;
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

/** Raw fibre on the distaff feeds through a fixed guide into the moving bobbin. */
final class SpinningWheelFibre {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
        Warlockery.MOD_ID, "textures/machine/spinningwheel_fibre.png"
    );

    enum Fibre {
        GOLD, FANCIFUL, TORMENTED, WEB, PLAIN;

        static Fibre forBatch(final MachineDisplay display) {
            // An incomplete diagnosis names a possible result even before a recipe is ready.
            if (display.status() != MachineStatus.PROCESSING && display.progressPercent() == 0) return null;
            return switch (display.diagnostic().output()) {
                case "warlockery:ingredient_golden_thread" -> GOLD;
                case "warlockery:ingredient_fanciful_thread" -> FANCIFUL;
                case "warlockery:ingredient_tormented_twine" -> TORMENTED;
                case "minecraft:cobweb" -> WEB;
                default -> PLAIN;
            };
        }
    }

    private final ModelPart[] skeins = new ModelPart[Fibre.values().length];
    private final ModelPart[] windings = new ModelPart[Fibre.values().length];

    SpinningWheelFibre() {
        for (final Fibre fibre : Fibre.values()) {
            final int index = fibre.ordinal();
            final int v = 12 * index;
            final var mesh = new MeshDefinition();
            final var root = mesh.getRoot();
            final var skein = root.addOrReplaceChild("distaff", CubeListBuilder.create()
                    .texOffs(0, v).addBox(12.78F, 11.91F, 8.73F, 2.44F, 2.48F, 2.54F)
                    .texOffs(3, v).addBox(13.15F, 14.36F, 9.14F, 1.7F, 0.76F, 1.72F)
                    .texOffs(16, v).addBox(12.71F, 12.43F, 8.65F, 2.58F, 0.47F, 2.7F)
                    .texOffs(16, v + 8).addBox(13.87F, 9.98F, 4.37F, 0.36F, 2.0F, 0.36F),
                PartPose.ZERO);
            skein.addOrReplaceChild("leader", CubeListBuilder.create()
                    .texOffs(2, v).addBox(-0.16F, -0.16F, -0.05F, 0.32F, 0.32F, 4.93F),
                PartPose.offsetAndRotation(14.05F, 11.9F, 4.55F, -0.3926991F, 0, 0));
            // Cross two flats to wind a compact octagonal bundle around the spindle.
            final var bobbin = root.addOrReplaceChild("bobbin", CubeListBuilder.create(), PartPose.ZERO);
            for (int i = 0; i < 2; i++) {
                bobbin.addOrReplaceChild("wrap_" + i, CubeListBuilder.create()
                        .texOffs(16, v).addBox(-1.25F, -0.52F, -0.91F, 2.5F, 1.04F, 1.82F)
                        .texOffs(16, v).addBox(-0.52F, -1.25F, -0.94F, 1.04F, 2.5F, 1.88F),
                    PartPose.offsetAndRotation(0, 0, i * 0.012F, 0, 0, i * 0.7853982F));
            }
            final ModelPart parts = LayerDefinition.create(mesh, 32, 64).bakeRoot();
            skeins[index] = parts.getChild("distaff");
            windings[index] = parts.getChild("bobbin");
        }
    }

    void submit(final Fibre fibre, final int progress, final float angle, final PoseStack pose,
                final SubmitNodeCollector collector, final int light) {
        if (fibre == null) return;
        final var material = RenderTypes.entityCutout(TEXTURE);
        collector.submitModelPart(skeins[fibre.ordinal()], pose, material, light, OverlayTexture.NO_OVERLAY, null);
        pose.pushPose();
        pose.translate(14F / 16, 9.55F / 16, 4.74F / 16);
        pose.mulPose(Axis.ZP.rotation(angle * 3));
        final float fill = 0.75F + 0.0025F * progress;
        pose.scale(fill, fill, 1);
        collector.submitModelPart(windings[fibre.ordinal()], pose, material, light, OverlayTexture.NO_OVERLAY, null);
        pose.popPose();
    }
}
