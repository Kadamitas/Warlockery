package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.block.entity.AltarSurface;
import com.kadamitas.warlockery.block.entity.AltarBlockEntity;
import com.kadamitas.warlockery.diagnostic.DiagnosticChecklist;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class AltarOverlayRenderer implements BlockEntityRenderer<AltarBlockEntity, AltarOverlayRenderer.State> {
    private final ItemModelResolver itemModelResolver;
    private final AltarFocus focus = new AltarFocus();

    public AltarOverlayRenderer(final BlockEntityRendererProvider.Context context) {
        itemModelResolver = context.itemModelResolver();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(
        final AltarBlockEntity altar,
        final State state,
        final float partialTicks,
        final Vec3 cameraPosition,
        final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
    ) {
        BlockEntityRenderer.super.extractRenderState(altar, state, partialTicks, cameraPosition, breakProgress);
        final Set<BlockPos> cluster = AltarSurface.connected(altar);
        final var placementResult = AltarOverlayLayout.placeIfPresent(cluster);
        if (placementResult.isEmpty()) {
            state.visible = false;
            state.lines = List.of();
            state.attachments = List.of();
            return;
        }
        final AltarOverlayLayout.Placement placement = placementResult.orElseThrow();
        state.visible = altar.getBlockPos().equals(placement.anchor());
        // The anchor renders the entire table once. Incomplete structures still display local items.
        state.attachments = state.visible || !AltarSurface.complete(cluster)
            ? extractAttachments(altar, cluster) : List.of();
        if (!state.visible) {
            state.lines = List.of();
            return;
        }
        state.position = placement.position();
        final AltarBlockEntity.AltarDisplay display = altar.getDisplay();
        state.showFocus = display.valid() && cluster.size() == 6 && clearAboveSeal(altar, state.position);
        if (state.showFocus) {
            final long tick = altar.getLevel().getGameTime();
            state.angle = (Math.floorMod(tick, 240) + partialTicks) * (Mth.TWO_PI / 240.0F);
            state.charge = Mth.clamp((float) display.power() / Math.max(1, display.capacity()), 0.0F, 1.0F);
        }
        if (Minecraft.getInstance().gui.hud.isHidden()) {
            state.lines = List.of();
            return;
        }
        final boolean focused = cluster.stream().anyMatch(pos ->
            altar.getLevel().getBlockEntity(pos) instanceof AltarBlockEntity tile && tile.hasRangeFocus()
        );
        final DiagnosticChecklist checklist = DiagnosticChecklist.from(List.of(display.valid()));
        state.lines = checklist.complete()
            ? List.of(
                Component.translatable("overlay.warlockery.altar.title").withColor(0xDDAAFF),
                Component.translatable("overlay.warlockery.all_conditions_met").withColor(checklist.color()),
                Component.translatable("overlay.warlockery.altar.power", display.power(), display.capacity()).withColor(0x55FF55),
                Component.translatable("overlay.warlockery.altar.environment", display.environmentalPower()).withColor(0xAAAAAA),
                Component.translatable(
                    "overlay.warlockery.altar.upgrades",
                    display.activeUpgradeCount(),
                    display.capacityMultiplier(),
                    display.rechargeMultiplier()
                ).withColor(0xFFD966),
                Component.translatable(
                    focused
                        ? "overlay.warlockery.altar.range_focused"
                        : "overlay.warlockery.altar.range_normal"
                ).withColor(focused ? 0x55FF55 : 0xAAAAAA)
            )
            : List.of(
                Component.translatable("overlay.warlockery.altar.title").withColor(0xDDAAFF),
                Component.translatable("overlay.warlockery.altar.structure", display.connectedBlocks(), 6).withColor(0xFF5555)
            );
    }

    private List<Attachment> extractAttachments(final AltarBlockEntity altar, final Set<BlockPos> cluster) {
        final List<Attachment> attachments = new ArrayList<>();
        final BlockPos origin = altar.getBlockPos();
        for (final var offering : AltarSurface.offerings(altar, cluster)) {
            final ItemStackRenderState item = new ItemStackRenderState();
            itemModelResolver.updateForTopItem(
                item, offering.stack(), ItemDisplayContext.NONE, altar.getLevel(), null,
                offering.owner().getBlockPos().hashCode() + offering.slot()
            );
            final int light = LightCoordsUtil.getLightCoords(altar.getLevel(), offering.tile().above());
            attachments.add(new Attachment(item, offering.x() - origin.getX(), offering.z() - origin.getZ(),
                offering.width(), offering.flat(), offering.yaw(), light));
        }
        return attachments;
    }

    private static boolean clearAboveSeal(final AltarBlockEntity altar, final Vec3 center) {
        final Level level = altar.getLevel();
        final BlockPos origin = altar.getBlockPos();
        return level != null
            && level.isEmptyBlock(origin.offset(Mth.floor(center.x - 0.45), 0, Mth.floor(center.z - 0.45)).above())
            && level.isEmptyBlock(origin.offset(Mth.floor(center.x + 0.45), 0, Mth.floor(center.z + 0.45)).above());
    }

    @Override
    public void submit(
        final State state,
        final PoseStack poseStack,
        final SubmitNodeCollector submitNodeCollector,
        final CameraRenderState camera
    ) {
        submitAttachments(state, poseStack, submitNodeCollector);
        if (!state.visible) {
            return;
        }
        if (state.showFocus) {
            focus.submit(poseStack, submitNodeCollector, state.position, state.angle, state.charge, state.lightCoords);
        }
        final Vec3 label = state.showFocus || !state.attachments.isEmpty()
            ? state.position.add(0, 0.5, 0) : state.position;
        for (int index = 0; index < state.lines.size(); index++) {
            submitNodeCollector.submitNameTag(
                poseStack, label, (index - state.lines.size() + 1) * 10,
                state.lines.get(index), true, state.lightCoords, camera
            );
        }
    }

    private static void submitAttachments(
        final State state,
        final PoseStack poseStack,
        final SubmitNodeCollector submitNodeCollector
    ) {
        if (state.attachments.isEmpty()) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0, 1.001, 0);
        for (final Attachment attachment : state.attachments) {
            final AABB bounds = attachment.item.getModelBoundingBox();
            final Vec3 center = bounds.getCenter();
            final double width = Math.max(bounds.getXsize(), attachment.flat ? bounds.getYsize() : bounds.getZsize());
            final double height = attachment.flat ? bounds.getZsize() : bounds.getYsize();
            final double maxHeight = Math.min(0.58, attachment.width);
            final float scale = (float) Math.min(1.5, Math.min(attachment.width / width, maxHeight / height));
            poseStack.pushPose();
            poseStack.translate(attachment.x, 0, attachment.z);
            poseStack.mulPose(Axis.YP.rotationDegrees(attachment.angle));
            poseStack.scale(scale, scale, scale);
            // Seat the actual transformed item bounds on the cloth, including offset skull and block models.
            if (attachment.flat) {
                poseStack.mulPose(Axis.XP.rotationDegrees(-90));
                poseStack.translate(-center.x, -center.y, -bounds.minZ);
            } else {
                poseStack.translate(-center.x, -bounds.minY, -center.z);
            }
            attachment.item.submit(poseStack, submitNodeCollector, attachment.light, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    private record Attachment(ItemStackRenderState item, double x, double z, float width, boolean flat, float angle, int light) {}

    // The anchor may be just outside the camera frustum while the near end of the altar is visible.
    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 18;
    }

    public static final class State extends BlockEntityRenderState {
        private List<Component> lines = List.of();
        private Vec3 position = new Vec3(0.5, 1.3, 0.5);
        private boolean visible;
        private boolean showFocus;
        private float angle;
        private float charge;
        private List<Attachment> attachments = List.of();
    }
}
