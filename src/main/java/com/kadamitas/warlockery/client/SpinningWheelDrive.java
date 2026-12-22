package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.MagicMachineBlock;
import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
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

/** The wooden rim and drive band are rotationally symmetric. Only the moving joinery needs a draw. */
final class SpinningWheelDrive {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
        Warlockery.MOD_ID, "textures/machine/spinningwheel_drive.png"
    );
    private static final float HUB_X = 6.25F;
    private static final float HUB_Y = 9.55F;
    private static final float CRANK = 0.65F;
    private static final float LINK = 8.0F;
    private static final float PEDAL_RADIUS = 3.25F;
    private final ModelPart wheel;
    private final ModelPart flyer;
    private final ModelPart footman;
    private final ModelPart treadle;
    private final Map<MagicMachineBlockEntity, Motion> motions = new WeakHashMap<>();

    SpinningWheelDrive() {
        final var mesh = new MeshDefinition();
        final var root = mesh.getRoot();
        final var rim = root.addOrReplaceChild("wheel", CubeListBuilder.create()
            .texOffs(0, 16).addBox(-1.32F, -1.32F, -1.16F, 2.64F, 2.64F, 2.3F)
            .texOffs(0, 8).addBox(-1, -1, -1.57F, 2, 2, 0.46F)
            .texOffs(0, 24).addBox(-0.5F, -0.5F, -1.79F, 1, 1, 0.28F)
            .texOffs(10, 8).addBox(CRANK - 0.27F, -0.27F, -2.45F, 0.54F, 0.54F, 1.03F),
            PartPose.ZERO);
        for (int i = 0; i < 8; i++) {
            rim.addOrReplaceChild("spoke_" + i, CubeListBuilder.create()
                    .texOffs(0, 0).addBox(1.13F, -0.38F, -0.39F, 3.7F, 0.76F, 0.78F)
                    .texOffs(12, 0).addBox(1.67F, -0.55F, -0.54F, 0.87F, 1.1F, 1.08F)
                    .texOffs(0, 8).addBox(3.63F, -0.46F, -0.46F, 0.53F, 0.92F, 0.92F),
                PartPose.rotation(0, 0, i * Mth.PI / 4));
        }
        root.addOrReplaceChild("flyer", CubeListBuilder.create()
                .texOffs(0, 16).addBox(-1.14F, -1.14F, -0.33F, 2.28F, 2.28F, 0.73F)
                .texOffs(0, 8).addBox(-1, -1, -0.61F, 2, 2, 0.35F)
                .texOffs(0, 8).addBox(-0.62F, -0.62F, -2.98F, 1.24F, 1.24F, 0.59F)
                .texOffs(0, 16).addBox(-0.29F, -0.29F, -3.12F, 0.58F, 0.58F, 0.23F)
                .texOffs(12, 8).addBox(0.58F, 0.58F, -0.7F, 0.46F, 0.46F, 0.46F),
            PartPose.ZERO);
        root.addOrReplaceChild("footman", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-0.23F, -LINK, -0.24F, 0.46F, LINK, 0.48F)
                .texOffs(0, 8).addBox(-0.39F, -0.39F, -0.37F, 0.78F, 0.78F, 0.74F)
                .texOffs(0, 8).addBox(-0.39F, -LINK - 0.39F, -0.37F, 0.78F, 0.78F, 0.74F),
            PartPose.ZERO);
        root.addOrReplaceChild("treadle", CubeListBuilder.create()
                .texOffs(0, 16).addBox(-1.45F, -0.25F, -6.45F, 2.9F, 0.5F, 6.6F)
                .texOffs(0, 8).addBox(-1.48F, -0.29F, -5.78F, 2.96F, 0.58F, 0.47F),
            PartPose.ZERO);
        final ModelPart parts = LayerDefinition.create(mesh, 32, 32).bakeRoot();
        wheel = parts.getChild("wheel");
        flyer = parts.getChild("flyer");
        footman = parts.getChild("footman");
        treadle = parts.getChild("treadle");
    }

    float sample(final MagicMachineBlockEntity machine, final float partialTicks) {
        final var level = machine.getLevel();
        if (level == null) return 0;
        return motions.computeIfAbsent(machine, ignored -> new Motion()).sample(
            (double) level.getGameTime() + partialTicks, machine.getBlockState().getValue(MagicMachineBlock.LIT)
        );
    }

    static final class Motion {
        private double time = Double.NaN;
        private double angle;
        private double velocity;

        float sample(final double now, final boolean active) {
            final double dt = now - time;
            time = now;
            final double target = active ? Math.PI / 16 : 0;
            if (!Double.isFinite(dt) || dt < 0 || dt > 20) {
                velocity = target;
            } else {
                // Integrate exponential acceleration exactly so the wheel coasts equally at any frame rate.
                final double tau = active ? 3 : 4;
                final double change = (target - velocity) * -Math.expm1(-dt / tau);
                angle = (angle + target * dt - tau * change) % (2 * Math.PI);
                velocity += change;
            }
            return (float) angle;
        }
    }

    void submit(final float angle, final PoseStack pose, final SubmitNodeCollector collector, final int light) {
        final float pinX = CRANK * Mth.cos(angle);
        final float pinY = CRANK * Mth.sin(angle);
        // Constrain the bottom of the connecting rod to the center line of the pedal.
        final float tilt = (float) Math.asin(-pinX / LINK);
        final float height = pinY + LINK * (1 - Mth.cos(tilt));
        final float pedal = (float) Math.asin(height / PEDAL_RADIUS);
        render(wheel, pose, collector, light, HUB_X, HUB_Y, 7.1F, Axis.ZP, angle);
        render(flyer, pose, collector, light, 14, HUB_Y, 6.23F, Axis.ZP, angle * 3);
        render(footman, pose, collector, light, HUB_X + pinX, HUB_Y + pinY, 4.97F, Axis.ZP, tilt);
        render(treadle, pose, collector, light, HUB_X, HUB_Y - LINK, 8.22F, Axis.XP, pedal);
    }

    private static void render(
        final ModelPart part, final PoseStack pose, final SubmitNodeCollector collector, final int light,
        final float x, final float y, final float z, final Axis axis, final float rotation
    ) {
        pose.pushPose();
        pose.translate(x / 16, y / 16, z / 16);
        pose.mulPose(axis.rotation(rotation));
        collector.submitModelPart(part, pose, RenderTypes.entityCutout(TEXTURE), light, OverlayTexture.NO_OVERLAY, null);
        pose.popPose();
    }
}
