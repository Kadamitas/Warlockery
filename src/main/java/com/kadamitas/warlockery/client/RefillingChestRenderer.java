package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.block.entity.RefillingChestBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The labyrinth chest uses the ordinary chest opener signal and a hinged, two-part baked model. */
public final class RefillingChestRenderer
    implements BlockEntityRenderer<RefillingChestBlockEntity, RefillingChestRenderer.State> {
    private static final float HINGE_Y = 8.76F / 16;
    private static final float HINGE_Z = 14.73F / 16;

    public RefillingChestRenderer(final BlockEntityRendererProvider.Context context) {}

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(
        final RefillingChestBlockEntity chest,
        final State state,
        final float partialTicks,
        final Vec3 cameraPosition,
        final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
    ) {
        BlockEntityRenderer.super.extractRenderState(chest, state, partialTicks, cameraPosition, breakProgress);
        final var block = chest.getBlockState();
        state.yaw = 180 - block.getValue(ChestBlock.FACING).toYRot();
        final float closing = 1 - chest.getOpenNess(partialTicks);
        state.angle = 88 * (1 - closing * closing * closing);

        // The blockstate declares body first, then lid. Rotate both around the same local north-facing hinge.
        final var north = block.setValue(ChestBlock.FACING, Direction.NORTH);
        final var model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(north);
        final var parts = new ArrayList<BlockStateModelPart>(2);
        model.collectParts(Minecraft.getInstance().level, chest.getBlockPos(), north, RandomSource.create(42), parts);
        if (parts.size() == 2) {
            state.body = List.of(parts.getFirst());
            state.lid = List.of(parts.getLast());
        } else {
            // Resource packs may replace the two-part chest with a single static mesh.
            state.body = List.copyOf(parts);
            state.lid = List.of();
        }
    }

    @Override
    public void submit(final State state, final PoseStack pose, final SubmitNodeCollector collector,
                       final CameraRenderState camera) {
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.rotate(Axis.YP.rotationDegrees(state.yaw));
        pose.translate(-0.5, 0, -0.5);
        collector.submitBlockModel(pose, Sheets.cutoutBlockItemSheet(), state.body, BlockModelRenderState.EMPTY_TINTS,
            state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        if (!state.lid.isEmpty()) {
            pose.translate(0, HINGE_Y, HINGE_Z);
            pose.rotate(Axis.XP.rotationDegrees(state.angle));
            pose.translate(0, -HINGE_Y, -HINGE_Z);
            collector.submitBlockModel(pose, Sheets.cutoutBlockItemSheet(), state.lid, BlockModelRenderState.EMPTY_TINTS,
                state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        }
        pose.popPose();
    }

    public static final class State extends BlockEntityRenderState {
        private List<BlockStateModelPart> body = List.of();
        private List<BlockStateModelPart> lid = List.of();
        private float yaw;
        private float angle;
    }
}
