package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.MagicMachineBlock;
import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.crafting.MachineUpgradeRules;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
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

/** The server sends the primary output (often ash) and the recipe ID, which identifies the fume or rite. */
final class FireboxContents {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
        Warlockery.MOD_ID, "textures/machine/firebox.png"
    );

    private enum Effect {
        NONE(0, -1), ROAST(0xFFDFC7, -1),
        MAGIC(0xCA90FF, -1), PURITY(0x9FFFE9, -1), MISFORTUNE(0xDF765F, -1),
        GODDESS(0x92CEFF, -1), REBIRTH(0x9EFF6B, -1), FOUL(0xADBC50, -1), HORNED(0xFFBB64, -1),
        SPECTRE(0x9CFFBA, 0), BANSHEE(0x78DAFF, 1), POLTERGEIST(0xD09AFF, 2),
        MIST(0xDBFFEF, 3), ANGUISH(0xFF504B, 4), FORTIFY(0xFFDF62, 5),
        VEIL(0xC880FF, 6), DRAIN(0xACFF50, 7);

        final int color;
        final int sign;

        Effect(final int color, final int sign) {
            this.color = color;
            this.sign = sign;
        }
    }

    private final ModelPart jar;
    private final ModelPart liquid;
    private final ModelPart roast;

    FireboxContents() {
        final var mesh = new MeshDefinition();
        final var root = mesh.getRoot();
        root.addOrReplaceChild("jar", CubeListBuilder.create()
            .texOffs(0, 48).addBox(-1.5F, 0, -1.5F, 3, 0.8F, 3)
            .texOffs(0, 48).addBox(-1.5F, 2.45F, -1.5F, 3, 0.85F, 3)
            .texOffs(16, 48).addBox(-1, 3.3F, -1, 2, 0.7F, 2)
            .texOffs(0, 48).addBox(-1.2F, 4, -1.2F, 2.4F, 0.5F, 2.4F)
            .texOffs(16, 48).addBox(-1.5F, 0.8F, -0.3F, 3, 1.65F, 0.6F)
            .texOffs(16, 48).addBox(-0.3F, 0.8F, -1.5F, 0.6F, 1.65F, 3), PartPose.ZERO);
        root.addOrReplaceChild("liquid", CubeListBuilder.create()
            .texOffs(32, 48).addBox(-1.36F, 0, -1.36F, 2.72F, 1.65F, 2.72F), PartPose.ZERO);
        root.addOrReplaceChild("roast", CubeListBuilder.create()
            .texOffs(16, 48).addBox(-4.1F, -0.17F, -0.17F, 8.2F, 0.34F, 0.34F)
            .texOffs(48, 48).addBox(-2.25F, -1.04F, -0.55F, 4.5F, 2.08F, 1.1F)
            .texOffs(48, 48).addBox(-1.8F, -0.6F, -0.8F, 3.6F, 1.2F, 1.6F), PartPose.ZERO);
        final ModelPart parts = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        jar = parts.getChild("jar");
        liquid = parts.getChild("liquid");
        roast = parts.getChild("roast");
    }

    static final class State {
        private Effect effect = Effect.NONE;
        private float progress;
        private float time;
        private float yaw;
        private float ovenYaw;
        private boolean collectingFumes;
        private float vent;
    }

    void extract(final MagicMachineBlockEntity machine, final State state, final float partialTicks) {
        state.effect = Effect.NONE;
        final var level = machine.getLevel();
        final var display = machine.getMachineDisplay();
        if (level == null || !display.status().active() || !machine.getBlockState().getValue(MagicMachineBlock.LIT)) {
            return;
        }
        final var diagnostic = display.diagnostic();
        state.effect = switch (machine.machineKind()) {
            case "alchemical_oven" -> oven(diagnostic.recipe(), diagnostic.output());
            case "brazier" -> rite(diagnostic.recipe());
            default -> Effect.NONE;
        };
        if (state.effect == Effect.NONE) return;
        final var pos = machine.getBlockPos();
        state.time = (Math.floorMod(level.getGameTime() + pos.hashCode(), 120) + partialTicks) / 120;
        state.progress = display.progressPercent() * 0.01F;
        state.yaw = -Minecraft.getInstance().gameRenderer.mainCamera().yRot();
        state.collectingFumes = display.collectingFumes();
        state.vent = 0;
        if (state.effect.sign < 0) {
            final var facing = machine.getBlockState().getValue(
                net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING);
            state.ovenYaw = switch (facing) {
                case EAST -> -90;
                case SOUTH -> 180;
                case WEST -> 90;
                default -> 0;
            };
            final var above = level.getBlockState(pos.above());
            state.vent = switch (MachineUpgradeRules.funnel(above, facing)) {
                case FILTERED -> 28;
                case BASIC -> 25;
                case NONE -> above.isSolidRender() ? 0 : 15;
            };
        }
    }

    private static Effect oven(final String recipe, final String output) {
        return switch (recipe) {
            case "warlockery:oven_rowan_sapling" -> Effect.MAGIC;
            case "warlockery:oven_hawthorn_sapling" -> Effect.PURITY;
            case "warlockery:oven_alder_sapling" -> Effect.MISFORTUNE;
            case "warlockery:oven_fume_breath_of_the_goddess" -> Effect.GODDESS;
            case "warlockery:oven_fume_hint_of_rebirth" -> Effect.REBIRTH;
            case "warlockery:oven_logs", "warlockery:oven_other_saplings", "warlockery:oven_essence_rowan",
                 "warlockery:oven_essence_hawthorn", "warlockery:oven_essence_alder" -> Effect.FOUL;
            case "warlockery:oven_saplings" -> Effect.HORNED;
            case "warlockery:oven_food", "warlockery:oven_stew" -> Effect.ROAST;
            default -> switch (output) {
                case "warlockery:ingredient_whiff_of_magic" -> Effect.MAGIC;
                case "warlockery:ingredient_odour_of_purity" -> Effect.PURITY;
                case "warlockery:ingredient_reek_of_misfortune" -> Effect.MISFORTUNE;
                case "warlockery:ingredient_breath_of_the_goddess" -> Effect.GODDESS;
                case "warlockery:ingredient_hint_of_rebirth" -> Effect.REBIRTH;
                case "warlockery:ingredient_foul_fume" -> Effect.FOUL;
                case "warlockery:ingredient_exhale_of_the_horned_one" -> Effect.HORNED;
                default -> Effect.NONE;
            };
        };
    }

    private static Effect rite(final String recipe) {
        return switch (recipe) {
            case "warlockery:brazier_summon_spectre" -> Effect.SPECTRE;
            case "warlockery:brazier_summon_banshee" -> Effect.BANSHEE;
            case "warlockery:brazier_summon_poltergeist" -> Effect.POLTERGEIST;
            case "warlockery:brazier_graveyard_mist" -> Effect.MIST;
            case "warlockery:brazier_anguish_of_the_dead" -> Effect.ANGUISH;
            case "warlockery:brazier_fortification_of_the_corpse" -> Effect.FORTIFY;
            case "warlockery:brazier_deathly_veil" -> Effect.VEIL;
            case "warlockery:brazier_drain_growth" -> Effect.DRAIN;
            default -> Effect.NONE;
        };
    }

    void submit(final State state, final PoseStack pose, final SubmitNodeCollector collector, final int light) {
        final Effect effect = state.effect;
        if (effect == Effect.NONE) return;
        final int glow = LightCoordsUtil.lightCoordsWithEmission(light, 15);
        final float time = state.time;
        if (effect == Effect.ROAST) {
            pose.pushPose();
            pose.translate(0.5F, 0, 0.5F);
            pose.mulPose(Axis.YP.rotationDegrees(state.ovenYaw));
            pose.translate(-0.5F, 0, -0.5F);
            pose.translate(0.5F, 8.72F / 16, 1.4F / 16);
            pose.mulPose(Axis.XP.rotation(time * Mth.TWO_PI * 2));
            collector.submitModelPart(roast, pose, RenderTypes.entityCutout(TEXTURE), light, OverlayTexture.NO_OVERLAY, null);
            pose.popPose();
        } else if (state.vent != 0 && state.collectingFumes) {
            // A collection jar on the front corner stays clear of the central funnel socket.
            pose.pushPose();
            pose.translate(0.5F, 0, 0.5F);
            pose.mulPose(Axis.YP.rotationDegrees(state.ovenYaw));
            pose.translate(-0.5F, 0, -0.5F);
            pose.translate(13.25F / 16, 15.0F / 16, 3.0F / 16);
            collector.submitModelPart(jar, pose, RenderTypes.entityCutout(TEXTURE), light, OverlayTexture.NO_OVERLAY, null);
            pose.translate(0, 0.8F / 16, 0);
            pose.scale(1, 0.22F + state.progress * 0.78F, 1);
            collector.submitModelPart(liquid, pose, RenderTypes.entityCutout(TEXTURE), glow,
                OverlayTexture.NO_OVERLAY, null, 0, null, 0xFF000000 | effect.color);
            pose.popPose();
        }
        if (effect.sign < 0 && state.vent == 0) return;
        final float vent = state.vent;
        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(state.yaw));
        pose.scale(1.0F / 16, 1.0F / 16, 1.0F / 16);
        collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(TEXTURE), (matrix, vertices) -> {
            if (effect.sign < 0) {
                for (int i = 0; i < 6; i++) {
                    final float age = Mth.frac(time * 4 + i / 6.0F);
                    final float dx = (0.5F + age * 1.5F) * Mth.sin((time - age) * Mth.TWO_PI);
                    final float size = 2.5F + age * 5;
                    sprite(matrix, vertices, glow, 8 + i % 2, dx, vent + age * 13, size, size,
                        effect.color, 0.74F * Mth.sin(age * Mth.PI));
                }
            } else {
                // The warm bed remains visible through a crown of colored tongues.
                for (int i = 0; i < 5; i++) {
                    final float phase = time * Mth.TWO_PI * 7 + i * 2.5F;
                    final float height = 6 + 1.4F * Mth.sin(phase);
                    sprite(matrix, vertices, glow, 10 + i % 2, (i - 2) * 1.8F + Mth.cos(phase) * 0.43F,
                        12.6F + height * 0.5F, 4.1F, height, effect.color, 0.92F);
                }
                final float pulse = Mth.sin(time * Mth.TWO_PI * 3);
                sprite(matrix, vertices, glow, effect.sign, 0, 19.8F + pulse * 0.65F,
                    8, 8, effect.color, 0.82F + pulse * 0.15F);
            }
        });
        pose.popPose();
    }

    private static void sprite(
        final PoseStack.Pose matrix, final VertexConsumer vertices, final int light, final int frame,
        final float x, final float y, final float width, final float height, final int color, final float opacity
    ) {
        final float u = (frame % 4) * 0.25F;
        final float v = (frame / 4) * 0.25F;
        final int tint = Math.round(opacity * 255) << 24 | color;
        final float left = x - width * 0.5F;
        final float right = x + width * 0.5F;
        final float bottom = y - height * 0.5F;
        final float top = y + height * 0.5F;
        vertex(matrix, vertices, light, tint, left, bottom, u, v + 0.25F);
        vertex(matrix, vertices, light, tint, left, top, u, v);
        vertex(matrix, vertices, light, tint, right, top, u + 0.25F, v);
        vertex(matrix, vertices, light, tint, right, bottom, u + 0.25F, v + 0.25F);
    }

    private static void vertex(
        final PoseStack.Pose matrix, final VertexConsumer vertices, final int light, final int tint,
        final float x, final float y, final float u, final float v
    ) {
        vertices.addVertex(matrix, x, y, 0).setColor(tint).setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(matrix, 0, 1, 0);
    }
}
