package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.entity.BroomEntity;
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
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class BroomEntityRenderer extends EntityRenderer<BroomEntity, BroomEntityRenderer.State> {
    private static final Identifier GLINT = Identifier.fromNamespaceAndPath(
        Warlockery.MOD_ID, "textures/block/altar_focus.png"
    );
    private final ItemModelResolver itemModelResolver;
    private final Map<BroomEntity, BroomRenderPose.Motion> motions = new WeakHashMap<>();
    private final ModelPart spark;

    public BroomEntityRenderer(final EntityRendererProvider.Context context) {
        super(context);
        itemModelResolver = context.getItemModelResolver();
        shadowRadius = 0.22F;
        shadowStrength = 0.45F;
        final MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("spark", CubeListBuilder.create()
            .texOffs(4, 0).addBox(-0.5F, -2, -0.5F, 1, 4, 1)
            .texOffs(1, 3).addBox(-1.5F, -0.5F, -0.55F, 3, 1, 1.1F)
            .texOffs(1, 12).addBox(-0.58F, -0.58F, -0.58F, 1.16F, 1.16F, 1.16F), PartPose.ZERO);
        spark = LayerDefinition.create(mesh, 16, 16).bakeRoot().getChild("spark");
    }

    @Override
    protected AABB getBoundingBoxForCulling(final BroomEntity entity, final float partialTicks) {
        // Keep the long handle and glint trail visible when the saddle is just out of frame.
        return super.getBoundingBoxForCulling(entity, partialTicks).inflate(1.75);
    }

    @Override
    public void submit(
        final State state,
        final PoseStack poseStack,
        final SubmitNodeCollector submitNodeCollector,
        final CameraRenderState camera
    ) {
        final BroomRenderPose pose = state.pose;
        poseStack.pushPose();
        poseStack.translate(0.0F, BroomRenderPose.HEIGHT + pose.bob(), 0.0F);
        poseStack.rotate(Axis.YP.rotationDegrees(pose.yawDegrees()));
        poseStack.rotate(Axis.XP.rotationDegrees(pose.pitchDegrees()));
        poseStack.rotate(Axis.ZP.rotationDegrees(pose.rollDegrees()));
        poseStack.scale(BroomRenderPose.SCALE, BroomRenderPose.SCALE, BroomRenderPose.SCALE);
        state.item.submit(
            poseStack,
            submitNodeCollector,
            state.lightCoords,
            OverlayTexture.NO_OVERLAY,
            state.outlineColor
        );
        if (pose.wake() > 0 && !state.item.isEmpty()) {
            submitWake(pose, poseStack, submitNodeCollector, state.lightCoords);
        }
        poseStack.popPose();
        super.submit(state, poseStack, submitNodeCollector, camera);
    }

    private void submitWake(
        final BroomRenderPose pose, final PoseStack stack, final SubmitNodeCollector collector, final int light
    ) {
        // A handful of glints leave the tuft ends, drift outside the turn, then shrink away.
        final int glow = LightCoordsUtil.lightCoordsWithEmission(light, 14);
        for (int i = 0; i < 5; i++) {
            final float age = (pose.phase() + i * 0.2F) % 1;
            final float turn = i * 2.4F + age * 0.85F;
            final float size = Mth.sin(age * Mth.PI) * pose.wake() * ((i & 1) == 0 ? 0.41F : 0.25F);
            if (size < 0.015F) continue;
            stack.pushPose();
            stack.translate(
                Mth.cos(turn) * 0.205F + pose.rollDegrees() * age * age * 0.015F,
                Mth.sin(turn) * 0.13F + age * age * 0.18F,
                1.29F + age * (0.25F + 0.85F * pose.wake())
            );
            stack.rotate(Axis.YP.rotation(turn));
            stack.rotate(Axis.ZP.rotation(age * Mth.PI));
            stack.scale(size, size, size);
            collector.submitModelPart(spark, stack, RenderTypes.entitySolid(GLINT), glow, OverlayTexture.NO_OVERLAY, null);
            stack.popPose();
        }
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(
        final BroomEntity entity,
        final State state,
        final float partialTicks
    ) {
        super.extractRenderState(entity, state, partialTicks);
        state.pose = motions.computeIfAbsent(entity, ignored -> new BroomRenderPose.Motion()).sample(
            (double) entity.tickCount + partialTicks, new Vec3(state.x, state.y, state.z),
            entity.getYRot(partialTicks), entity.getXRot(partialTicks), entity.isGliding()
        );
        // The mounted model has its own pivot and scale. Ground drops have a separate item transform.
        itemModelResolver.updateForNonLiving(state.item, entity.getBroomStack(), ItemDisplayContext.NONE, entity);
    }

    public static final class State extends EntityRenderState {
        private final ItemStackRenderState item = new ItemStackRenderState();
        private BroomRenderPose pose;
    }
}
