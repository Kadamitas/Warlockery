package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.block.DollShelfBlock;
import com.kadamitas.warlockery.block.entity.DollShelfBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class DollShelfRenderer implements BlockEntityRenderer<DollShelfBlockEntity, DollShelfRenderer.State> {
    private static final float ITEM_SIZE = 3.75F / 16;
    private final ItemModelResolver itemModels;

    public DollShelfRenderer(final BlockEntityRendererProvider.Context context) {
        itemModels = context.itemModelResolver();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(
        final DollShelfBlockEntity shelf,
        final State state,
        final float partialTicks,
        final Vec3 cameraPosition,
        final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
    ) {
        BlockEntityRenderer.super.extractRenderState(shelf, state, partialTicks, cameraPosition, breakProgress);
        state.yaw = 180.0F - shelf.getBlockState().getValue(DollShelfBlock.FACING).toYRot();
        for (int slot = 0; slot < state.items.length; slot++) {
            final ItemStack stack = shelf.getItem(slot);
            if (stack.isEmpty()) {
                state.items[slot] = null;
                continue;
            }
            if (state.items[slot] == null) {
                state.items[slot] = new ItemStackRenderState();
            }
            itemModels.updateForTopItem(state.items[slot], stack, ItemDisplayContext.FIXED, shelf.getLevel(),
                null, shelf.getBlockPos().hashCode() + slot);
        }
    }

    @Override
    public void submit(final State state, final PoseStack pose, final SubmitNodeCollector collector,
        final CameraRenderState camera) {
        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(state.yaw));
        for (int slot = 0; slot < state.items.length; slot++) {
            final ItemStackRenderState item = state.items[slot];
            if (item == null) {
                continue;
            }
            // The model opens north, so the leftmost menu slot has the highest local X.
            final float x = (1 - slot % 3) * 4.5F / 16;
            final float ledge = (11 - slot / 3 * 5) / 16.0F;
            pose.pushPose();
            // Seat each doll near the front lip so the shelf above does not cover its head.
            pose.translate(x, ledge + ITEM_SIZE / 2, -7.25F / 16);
            pose.scale(ITEM_SIZE, ITEM_SIZE, 0.75F);
            item.submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();
        }
        pose.popPose();
    }

    public static final class State extends BlockEntityRenderState {
        private final ItemStackRenderState[] items = new ItemStackRenderState[DollShelfBlockEntity.CAPACITY];
        private float yaw;
    }
}
