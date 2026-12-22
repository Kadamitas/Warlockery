package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/** Ingredients resting on the coals or floating in an open vessel. Positions are in model pixels. */
final class MachineIngredients {
    private final ItemStackRenderState[] items = new ItemStackRenderState[6];
    private int count;
    private float x;
    private float y;
    private float width;

    void extract(final MagicMachineBlockEntity machine, final ItemModelResolver resolver) {
        final var ingredients = machine.getVisibleContents().ingredients();
        count = ingredients.size();
        if (count == 0) return;

        final boolean kettle = "kettle".equals(machine.machineKind());
        x = kettle ? 7 : 8;
        width = kettle ? 6 : 10;
        y = "brazier".equals(machine.machineKind()) ? 13.24F : VesselContents.surfaceHeight(machine);
        for (int i = 0; i < count; i++) {
            if (items[i] == null) items[i] = new ItemStackRenderState();
            resolver.updateForTopItem(items[i], new ItemStack(ingredients.get(i)), ItemDisplayContext.NONE,
                machine.getLevel(), null, machine.getBlockPos().hashCode() + i);
        }
    }

    void submit(final PoseStack pose, final SubmitNodeCollector collector, final int light) {
        if (count == 0) return;
        final int columns = count <= 2 ? count : (count + 1) / 2;
        final float spacing = width / columns;
        final float size = count == 1 ? width * 0.64F : spacing * 0.82F;
        for (int i = 0; i < count; i++) {
            final ItemStackRenderState item = items[i];
            if (item.isEmpty()) continue;
            final int row = i / columns;
            final int rowSize = Math.min(columns, count - row * columns);
            final float dx = (i % columns - (rowSize - 1) * 0.5F) * spacing;
            final float dz = count <= 2 ? 0 : (row == 0 ? -0.24F : 0.24F) * width;

            // Lay thin sprites face up. Keep 3D items upright and seat their base on the surface.
            final AABB bounds = item.getModelBoundingBox();
            final boolean flat = bounds.getZsize() < 0.25 * bounds.getYsize();
            final double span = Math.max(bounds.getXsize(), Math.max(bounds.getYsize(), bounds.getZsize()));
            if (!(span > 0)) continue;
            final float scale = size / (float) span;
            final double base = flat ? bounds.getZsize() : bounds.getYsize();
            pose.pushPose();
            pose.translate((x + dx) / 16, (y + 0.06 + base * scale * 0.5) / 16, (8 + dz) / 16);
            if (flat) {
                pose.mulPose(Axis.YP.rotationDegrees(i % 2 == 0 ? -9 : 9));
                pose.mulPose(Axis.XP.rotationDegrees(-90));
            }
            pose.scale(scale / 16, scale / 16, scale / 16);
            final var center = bounds.getCenter();
            pose.translate(-center.x, -center.y, -center.z);
            item.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();
        }
    }
}
