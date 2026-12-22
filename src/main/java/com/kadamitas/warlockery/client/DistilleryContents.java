package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.MagicMachineBlock;
import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/** The glass stays in the block model. Only the distillate depends on the synchronized batch. */
final class DistilleryContents {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
        Warlockery.MOD_ID, "textures/machine/distillery_contents.png"
    );
    private static final float X = 12.5F;
    private static final float Z = 6.63F;
    private static final float BASE = 2.71F;
    private static final float SPOUT = 8.12F;
    private static final int FRAMES = 12;
    private static final int TICKS_PER_FRAME = 2;
    private final ModelPart[] liquid = new ModelPart[FRAMES];
    private final ModelPart drop;

    DistilleryContents() {
        final MeshDefinition mesh = new MeshDefinition();
        final var root = mesh.getRoot();
        for (int i = 0; i < FRAMES; i++) {
            root.addOrReplaceChild("fill_" + i, CubeListBuilder.create()
                .texOffs(0, i * 16).addBox(-5, 0, -5, 10, 4, 10), PartPose.ZERO);
        }
        root.addOrReplaceChild("drop", CubeListBuilder.create()
            .texOffs(40, 0).addBox(-1.5F, -1.5F, -1.5F, 3, 3, 3), PartPose.ZERO);
        final ModelPart parts = LayerDefinition.create(mesh, 64, 192).bakeRoot();
        for (int i = 0; i < FRAMES; i++) {
            liquid[i] = parts.getChild("fill_" + i);
        }
        drop = parts.getChild("drop");
    }

    static final class State {
        private int color;
        private float height;
        private float phase;
    }

    void extract(final MagicMachineBlockEntity machine, final State state, final float partialTicks) {
        final var display = machine.getMachineDisplay();
        final var batch = display.diagnostic();
        final boolean running = display.status().active() && machine.getBlockState().getValue(MagicMachineBlock.LIT);
        state.color = 0;
        if (!running && display.progressPercent() == 0) {
            return;
        }
        state.color = color(batch.recipe(), batch.output());
        state.height = 0.72F + 1.68F * display.progressPercent() / 100.0F;
        final var level = machine.getLevel();
        state.phase = running && level != null
            ? (level.getGameTime() % (FRAMES * TICKS_PER_FRAME) + partialTicks) / TICKS_PER_FRAME
            : -1;
    }

    // The named distillate may follow a solid byproduct such as gypsum or soul sand.
    private static int color(final String recipe, final String output) {
        final String liquid = switch (recipe) {
            case "warlockery:distill_condensed_fear" -> "warlockery:ingredient_condensed_fear";
            case "warlockery:distill_infernal_blood_from_netherrack" -> "warlockery:ingredient_infernal_blood";
            case "warlockery:distill_magic" -> "warlockery:ingredient_whiff_of_magic";
            case "warlockery:distill_refined_evil" -> "warlockery:ingredient_refined_evil";
            case "warlockery:distill_vitriol" -> "warlockery:ingredient_oil_of_vitriol";
            default -> output;
        };
        // Highlight colors of the ingredient jars. The shaded texture supplies the darker tones.
        return switch (liquid) {
            case "warlockery:ingredient_condensed_fear" -> 0xFF725C92;
            case "warlockery:ingredient_diamond_vapour" -> 0xFF87F9FF;
            case "warlockery:ingredient_ender_dew" -> 0xFFBF78EA;
            case "minecraft:glowstone_dust" -> 0xFFFFCE56;
            case "warlockery:ingredient_infernal_blood" -> 0xFF13BCBA;
            case "warlockery:ingredient_whiff_of_magic" -> 0xFF99E468;
            case "warlockery:ingredient_refined_evil" -> 0xFF8043B5;
            case "warlockery:ingredient_oil_of_vitriol" -> 0xFFE3FB52;
            case "warlockery:ingredient_tear_of_the_goddess" -> 0xFF99EBFF;
            case "warlockery:ingredient_odour_of_purity" -> 0xFFD8F5E8;
            case "warlockery:ingredient_foul_fume" -> 0xFF95BA5A;
            case "warlockery:ingredient_reek_of_misfortune" -> 0xFFA0B34D;
            default -> 0xFF65E4CB;
        };
    }

    void submit(final State state, final PoseStack pose, final SubmitNodeCollector collector, final int light) {
        if (state.color == 0) {
            return;
        }
        final int frame = Math.clamp((int) state.phase, 0, FRAMES - 1);
        render(liquid[frame], pose, collector, light, state.color, BASE, 0.5F, state.height / 4);
        // Condense, fall under gravity, then let the expanding rings on frames 8–11 take over.
        if (state.phase >= 0 && state.phase < 8) {
            final float size = Math.min(1, (state.phase + 0.2F) / 3);
            final float fall = Math.max(0, (state.phase - 3) / 5);
            final float start = SPOUT - 0.3F * size;
            final float y = start - (start - BASE - state.height) * fall * fall;
            render(drop, pose, collector, light, state.color, y, 0.18F * size, (0.21F + 0.06F * fall) * size);
        }
    }

    private static void render(
        final ModelPart part, final PoseStack pose, final SubmitNodeCollector collector, final int light,
        final int color, final float y, final float width, final float height
    ) {
        pose.pushPose();
        pose.translate(X / 16, y / 16, Z / 16);
        pose.scale(width, height, width);
        collector.submitModelPart(part, pose, RenderTypes.entityCutout(TEXTURE),
            light, OverlayTexture.NO_OVERLAY, null, color, null);
        pose.popPose();
    }
}
