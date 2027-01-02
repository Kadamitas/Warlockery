package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.MagicMachineBlock;
import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.brew.BrewFactory;
import com.kadamitas.warlockery.brew.BrewKind;
import com.kadamitas.warlockery.brew.custom.CustomBrewCauldronState;
import com.kadamitas.warlockery.crafting.MachineDisplay;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/** Expose the tank while idle. A running batch supplies its own pigment and bubbles. */
final class VesselContents {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
        Warlockery.MOD_ID, "textures/machine/vessel_contents.png"
    );

    static final class State {
        private int color;
        private boolean boiling;
        private int size;
        private float x;
        private float y;
        private float time;
        private float progress;
    }

    void extract(final MagicMachineBlockEntity machine, final State state, final float partialTicks) {
        state.size = 0;
        if (!(machine.getLevel() instanceof ClientLevel level)) return;

        final var contents = machine.getVisibleContents();
        final String kind = machine.machineKind();
        final boolean kettle = "kettle".equals(kind);
        final int batch = batchColor(machine);
        state.boiling = batch != -1;
        if (state.boiling) {
            state.color = batch;
        } else {
            if (contents.amount() == 0 || contents.fluid() == Fluids.EMPTY) return;
            state.color = fluidColor(contents.fluid(), level, machine.getBlockPos());
        }
        state.size = kettle ? 6 : 10;
        state.x = kettle ? 7 : 8;
        state.progress = progress(machine);
        state.time = ((level.getGameTime() + machine.getBlockPos().hashCode()) & 127) + partialTicks;
        state.y = surfaceHeight(machine);
        if (state.boiling) state.y += 0.026F * Mth.sin(state.time * Mth.PI / 8);
    }

    // Heights in model pixels. The kettle lip is at 11, the cauldron lip at 13.75.
    static float surfaceHeight(final MagicMachineBlockEntity machine) {
        final int amount = machine.getVisibleContents().amount();
        final float fill = amount / ("cauldron".equals(machine.machineKind())
            ? (float) com.kadamitas.warlockery.brew.custom.CustomBrewBottling.CAPACITY : 4_000.0F);
        final float rise = machine.getBlockState().getValueOrElse(MagicMachineBlock.LIT, false)
            ? 0.13F + 0.39F * progress(machine) : 0;
        return switch (machine.machineKind()) {
            case "kettle" -> 10 + Math.max(rise, amount == 0 ? 0 : 0.08F + 0.72F * fill);
            case "cauldron" -> 12 + Math.max(rise, amount == 0 ? 0 : 0.08F + 1.47F * fill);
            case "silvervat" -> 13 + rise;
            default -> 0;
        };
    }

    private static float progress(final MagicMachineBlockEntity machine) {
        final CustomBrewCauldronState brew = machine.getCustomBrewState();
        return (brew.engaged() ? brew.progressPercent() : machine.getMachineDisplay().progressPercent()) * 0.01F;
    }

    private static int batchColor(final MagicMachineBlockEntity machine) {
        if (!machine.getBlockState().getValueOrElse(MagicMachineBlock.LIT, false)) return -1;
        final CustomBrewCauldronState custom = machine.getCustomBrewState();
        if ("cauldron".equals(machine.machineKind()) && custom.engaged()) {
            return custom.formula().isPresent() ? custom.formula().get().color() : -1;
        }
        final MachineDisplay display = machine.getMachineDisplay();
        return display.status().canRun() ? outputColor(display.diagnostic().output()) : -1;
    }

    private static int fluidColor(final Fluid fluid, final ClientLevel level, final BlockPos pos) {
        if (fluid.isSame(Fluids.LAVA)) return 0xFF7426;
        final var state = fluid.defaultFluidState();
        final var tint = Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(state).fluidTintSource();
        return tint == null ? -1 : tint.colorInWorld(state, state.createLegacyBlock(), level, pos);
    }

    private static int outputColor(final String output) {
        final String prefix = Warlockery.MOD_ID + ":";
        if (!output.startsWith(prefix)) return -1;
        final String item = output.substring(prefix.length());
        if (BrewFactory.supports(item)) return BrewFactory.requireKind(item).color();
        // The remaining products use their bottle pigments, fluid tints or item highlights.
        return switch (item) {
            case "bucketbrew" -> 0x9A4FC3;
            case "bucketspirit" -> 0xD4C7FF;
            case "ingredient_drop_of_luck" -> 0x77B951;
            case "ingredient_infusion_base" -> 0xA86FD0;
            case "ingredient_mysticunguent" -> 0x254B4B;
            case "ingredient_redstone_soup" -> 0xD33D42;
            case "ingredient_silverdust" -> 0xBBC8D2;
            case "ingredient_verdant_catalyst_prime" -> 0x7FCB55;
            case "playercompass" -> 0xC62848;
            default -> BrewFactory.legacyKind(item).map(BrewKind::color).orElse(-1);
        };
    }

    void submit(final State state, final PoseStack pose, final SubmitNodeCollector collector, final int light) {
        if (state.size == 0) return;
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE), new Surface(
            state.x, state.y, state.size, state.time, state.progress, state.boiling, ARGB.opaque(state.color), light
        ));
    }

    /** Capture only immutable render data. One draw covers the bath, rising beads and burst rings. */
    private record Surface(float x, float y, int size, float time, float progress, boolean boiling, int color, int light)
        implements SubmitNodeCollector.CustomGeometryRenderer {
        @Override
        public void render(final PoseStack.Pose pose, final VertexConsumer vertices) {
            // Each 16px frame contains a full 10px bath and a separate 6px kettle swirl.
            final int frame = (int) time / (boiling ? 2 : 8) % 16;
            final int u = frame % 4 * 16 + (size == 6 ? 10 : 0);
            final int v = frame / 4 * 16;
            final float r = size * 0.5F;
            vertex(pose, vertices, x - r, y, 8 - r, u, v, color);
            vertex(pose, vertices, x - r, y, 8 + r, u, v + size, color);
            vertex(pose, vertices, x + r, y, 8 + r, u + size, v + size, color);
            vertex(pose, vertices, x + r, y, 8 - r, u + size, v, color);

            if (!boiling) return;
            final int shine = ARGB.srgbLerp(0.71F, color, -1);
            final int rim = ARGB.srgbLerp(0.34F, color, -1);
            final float spread = size * 0.21F;
            for (int i = 0; i < 4; ++i) {
                final float age = ((time + 8 * i) % 32) / 32;
                if (age >= 0.57F) continue;
                final float cx = x + (i < 2 ? -spread : spread);
                final float cz = 8 + (i % 2 == 0 ? -spread : spread);
                final float radius = size * (0.056F + 0.024F * progress);
                if (age < 0.39F) {
                    final float step = age / 0.39F;
                    final float width = radius * (0.28F + 0.72F * Mth.sin(step * 2.55F));
                    final float height = radius * (step * 1.48F + 0.04F);
                    bead(pose, vertices, cx, cz, width, height, rim, shine);
                } else {
                    // A square wave spreads out and thins as each bubble bursts.
                    final float step = (age - 0.39F) / 0.18F;
                    final float width = radius * (0.55F + 1.5F * step);
                    final float thickness = radius * 0.34F * (1 - step);
                    for (int sign = -1; sign <= 1; sign += 2) {
                        crest(pose, vertices, cx + sign * width, cz, thickness, width * 0.58F, rim);
                        crest(pose, vertices, cx, cz + sign * width, width * 0.58F, thickness, rim);
                    }
                }
            }
        }

        private void bead(final PoseStack.Pose pose, final VertexConsumer out, final float cx, final float cz,
                          final float radius, final float height, final int rim, final int shine) {
            final float top = y + height;
            vertex(pose, out, cx - radius, top, cz - radius, 15, 15, shine);
            vertex(pose, out, cx - radius, top, cz + radius, 15, 15, shine);
            vertex(pose, out, cx + radius, top, cz + radius, 15, 15, shine);
            vertex(pose, out, cx + radius, top, cz - radius, 15, 15, shine);
            for (int edge = 0; edge < 4; ++edge) {
                final float dx = (edge < 2 ? 1 : -1) * radius;
                final float dz = (edge == 1 || edge == 2 ? 1 : -1) * radius;
                vertex(pose, out, cx + dx, y, cz + dz, 15, 15, color);
                vertex(pose, out, cx + dx, top, cz + dz, 15, 15, rim);
                vertex(pose, out, cx - dz, top, cz + dx, 15, 15, rim);
                vertex(pose, out, cx - dz, y, cz + dx, 15, 15, color);
            }
        }

        private void crest(final PoseStack.Pose pose, final VertexConsumer out, final float cx, final float cz,
                           final float dx, final float dz, final int tint) {
            vertex(pose, out, cx - dx, y + 0.025F, cz - dz, 15, 15, tint);
            vertex(pose, out, cx - dx, y + 0.025F, cz + dz, 15, 15, tint);
            vertex(pose, out, cx + dx, y + 0.025F, cz + dz, 15, 15, tint);
            vertex(pose, out, cx + dx, y + 0.025F, cz - dz, 15, 15, tint);
        }

        private void vertex(final PoseStack.Pose pose, final VertexConsumer out, final float x, final float y,
                            final float z, final int u, final int v, final int tint) {
            out.addVertex(pose, x / 16, y / 16, z / 16).setColor(tint).setUv(u / 64.0F, v / 64.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
        }
    }
}
