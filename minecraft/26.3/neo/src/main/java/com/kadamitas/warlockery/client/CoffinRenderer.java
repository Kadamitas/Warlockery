package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.block.CoffinBlock;
import com.kadamitas.warlockery.block.entity.CoffinBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CoffinRenderer implements BlockEntityRenderer<CoffinBlockEntity, CoffinRenderer.State> {
    public CoffinRenderer(final BlockEntityRendererProvider.Context context) {}

    // Older worlds send coffin states without a block entity. Only scan sections with coffins in their palette.
    static void restoreMissingLids(final LevelChunk chunk) {
        chunk.findBlocks(state -> state.getBlock() instanceof CoffinBlock,
            (pos, state) -> chunk.getBlockEntity(pos.immutable(), LevelChunk.EntityCreationType.IMMEDIATE));
    }

    @Override
    public AABB getRenderBoundingBox(final CoffinBlockEntity coffin) {
        return new AABB(coffin.getBlockPos()).expandTowards(0, 1, 0);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(final CoffinBlockEntity coffin, final State state, final float partialTicks,
        final Vec3 cameraPosition, final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(coffin, state, partialTicks, cameraPosition, breakProgress);
        final var block = coffin.getBlockState();
        final var part = block.getValue(CoffinBlock.PART);
        final var facing = block.getValue(BlockStateProperties.HORIZONTAL_FACING);
        state.yaw = 180 - facing.toYRot();
        state.hingeX = (part == CoffinBlock.Part.SINGLE ? 2.65F : -0.77F) / 16;
        state.hingeY = (part == CoffinBlock.Part.SINGLE ? 8.25F : 14.32F) / 16;
        state.tints[0] = 0xFF000000 | coffin.liningColor();
        state.occupied = block.getValue(BlockStateProperties.OCCUPIED);
        final float remaining = 1.0F - lidDriver(coffin, part, facing).getOpenness(partialTicks);
        state.angle = 90.0F * (1.0F - remaining * remaining * remaining);

        // Both halves pivot on one north-facing axis. Their multipart order is case, optional bolster, lid.
        final var north = block.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
        final var model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(north);
        final var parts = new ArrayList<BlockStateModelPart>(3);
        model.collectParts(Minecraft.getInstance().level, coffin.getBlockPos(), north, RandomSource.create(42), parts);
        final boolean bolster = parts.size() == 3 && part == CoffinBlock.Part.HEAD;
        if (parts.size() == 2 || bolster) {
            state.body = List.of(parts.getFirst());
            state.pillow = bolster ? List.of(parts.get(1)) : List.of();
            state.lid = List.of(parts.getLast());
        } else {
            state.body = List.copyOf(parts);
            state.pillow = List.of();
            state.lid = List.of();
        }
    }

    // The two block updates may arrive on different ticks or opposite sides of a chunk boundary.
    private static CoffinBlockEntity lidDriver(final CoffinBlockEntity coffin, final CoffinBlock.Part part,
                                                final Direction facing) {
        if (part != CoffinBlock.Part.FOOT) return coffin;
        final var level = coffin.getLevel();
        final var head = coffin.getBlockPos().relative(facing);
        if (level != null && level.isLoaded(head) && level.getBlockEntity(head) instanceof CoffinBlockEntity mate
            && mate.getBlockState().getValue(CoffinBlock.PART) == CoffinBlock.Part.HEAD
            && mate.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING) == facing) return mate;
        return coffin;
    }

    @Override
    public void submit(final State state, final PoseStack pose, final SubmitNodeCollector collector,
                       final CameraRenderState camera) {
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.rotate(Axis.YP.rotationDegrees(state.yaw));
        pose.translate(-0.5, 0, -0.5);
        draw(pose, collector, state.body, state);
        if (!state.pillow.isEmpty()) {
            pose.pushPose();
            if (state.occupied) pose.translate(0, -0.5 / 16, 0);
            draw(pose, collector, state.pillow, state);
            pose.popPose();
        }
        if (!state.lid.isEmpty()) {
            pose.translate(state.hingeX, state.hingeY, 0);
            pose.rotate(Axis.ZP.rotationDegrees(state.angle));
            pose.translate(-state.hingeX, -state.hingeY, 0);
            draw(pose, collector, state.lid, state);
        }
        pose.popPose();
    }

    private static void draw(final PoseStack pose, final SubmitNodeCollector collector,
                             final List<BlockStateModelPart> parts, final State state) {
        collector.submitBlockModel(pose, Sheets.cutoutBlockItemSheet(), parts, state.tints,
            state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
    }

    public static final class State extends BlockEntityRenderState {
        private List<BlockStateModelPart> body = List.of();
        private List<BlockStateModelPart> pillow = List.of();
        private List<BlockStateModelPart> lid = List.of();
        private final int[] tints = new int[1];
        private boolean occupied;
        private float hingeX;
        private float hingeY;
        private float yaw;
        private float angle;
    }
}
