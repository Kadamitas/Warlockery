package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.entity.WolfTrapBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** The fixed plate is baked. Both jaws turn about the axle through the two brass pins. */
final class WolfTrapJaws {
    private static final Identifier STEEL = Identifier.fromNamespaceAndPath(
        Warlockery.MOD_ID, "textures/block/wolftrap_silver.png"
    );
    private static final Identifier TEETH = Identifier.fromNamespaceAndPath(
        Warlockery.MOD_ID, "textures/block/silver_block.png"
    );
    private static final Identifier TRIM = Identifier.fromNamespaceAndPath(
        Warlockery.MOD_ID, "textures/block/silvervat.png"
    );
    private final Map<WolfTrapBlockEntity, Motion> motions = new WeakHashMap<>();
    private final ModelPart rim;
    private final ModelPart teeth;
    private final ModelPart trim;

    WolfTrapJaws() {
        final var mesh = new MeshDefinition();
        final var root = mesh.getRoot();
        final var frame = CubeListBuilder.create()
            .texOffs(1, 1).addBox(-6.58F, -0.62F, -4.18F, 1.5F, 1.14F, 3.84F)
            .texOffs(1, 1).addBox(5.08F, -0.62F, -4.18F, 1.5F, 1.14F, 3.84F)
            .texOffs(1, 1).addBox(-5.6F, -0.62F, -5.66F, 2.02F, 1.14F, 1.48F)
            .texOffs(1, 1).addBox(3.58F, -0.62F, -5.66F, 2.02F, 1.14F, 1.48F)
            .texOffs(0, 1).addBox(-4.4F, -0.62F, -6.96F, 4.4F, 1.14F, 1.3F)
            .texOffs(0, 1).addBox(0, -0.62F, -6.96F, 4.4F, 1.14F, 1.3F);
        final var fangs = CubeListBuilder.create();
        for (int i = 0; i < 4; i++) {
            final float x = -3.77F + i * 2.18F;
            fangs.texOffs(0, 0).addBox(x, 0.52F, -6.83F, 1.23F, 1.33F, 1.06F)
                .texOffs(1, 1).addBox(x + 0.26F, 1.85F, -6.64F, 0.71F, 0.96F, 0.69F);
        }
        for (final float x : new float[]{-6.34F, 5.24F}) {
            fangs.texOffs(0, 0).addBox(x, 0.52F, -3.97F, 1.1F, 1.07F, 1.13F)
                .texOffs(1, 1).addBox(x + 0.25F, 1.59F, -3.69F, 0.6F, 0.73F, 0.62F);
        }
        root.addOrReplaceChild("rim", frame, PartPose.ZERO);
        root.addOrReplaceChild("teeth", fangs, PartPose.ZERO);
        root.addOrReplaceChild("trim", CubeListBuilder.create()
            .texOffs(0, 9).addBox(-4.15F, -0.47F, -7.22F, 4.15F, 0.83F, 0.26F)
            .texOffs(0, 9).addBox(0, -0.47F, -7.22F, 4.15F, 0.83F, 0.26F)
            .texOffs(12, 7).addBox(-6.34F, 0.52F, -1.88F, 1.1F, 0.28F, 0.74F)
            .texOffs(12, 7).addBox(5.24F, 0.52F, -1.88F, 1.1F, 0.28F, 0.74F), PartPose.ZERO);
        final var parts = LayerDefinition.create(mesh, 16, 16).bakeRoot();
        rim = parts.getChild("rim");
        teeth = parts.getChild("teeth");
        trim = parts.getChild("trim");
    }

    float sample(final WolfTrapBlockEntity trap, final float partialTicks) {
        if (trap.getLevel() == null) return 0;
        final var display = trap.getDisplay();
        final float goal = !display.capturedName().isBlank() ? 59 : display.armed() ? 22.5F : 0;
        final double now = trap.getLevel().getGameTime() + (double) partialTicks;
        return motions.computeIfAbsent(trap, ignored -> new Motion()).sample(now, goal);
    }

    private static final class Motion {
        private double changed;
        private double last = Double.NaN;
        private float start;
        private float angle;
        private float target;

        float sample(final double now, final float goal) {
            if (!Double.isFinite(last) || now < last || now - last > 20) {
                start = target = angle = goal;
                changed = now;
            } else if (goal != target) {
                start = angle;
                target = goal;
                changed = now;
            }
            last = now;
            final float t = Mth.clamp((float) (now - changed) / (target > 45 ? 3 : 7), 0, 1);
            angle = Mth.lerp(t * t * (3 - 2 * t), start, target);
            return angle;
        }
    }

    void submit(final float angle, final PoseStack pose, final SubmitNodeCollector collector, final int light) {
        for (int side = 0; side < 2; side++) {
            pose.pushPose();
            pose.translate(0.5, 1.6 / 16, 0.5);
            if (side == 1) pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.mulPose(Axis.XP.rotationDegrees(angle));
            collector.submitModelPart(rim, pose, RenderTypes.entityCutout(STEEL), light, OverlayTexture.NO_OVERLAY, null);
            collector.submitModelPart(teeth, pose, RenderTypes.entityCutout(TEETH), light, OverlayTexture.NO_OVERLAY, null);
            collector.submitModelPart(trim, pose, RenderTypes.entityCutout(TRIM), light, OverlayTexture.NO_OVERLAY, null);
            pose.popPose();
        }
    }
}
