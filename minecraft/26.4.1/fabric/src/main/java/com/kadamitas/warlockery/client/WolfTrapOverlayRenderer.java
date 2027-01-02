package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.block.entity.WolfTrapBlockEntity;
import com.kadamitas.warlockery.diagnostic.DiagnosticChecklist;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class WolfTrapOverlayRenderer
    implements BlockEntityRenderer<WolfTrapBlockEntity, WolfTrapOverlayRenderer.State> {

    private final WolfTrapJaws jaws = new WolfTrapJaws();

    public WolfTrapOverlayRenderer(final BlockEntityRendererProvider.Context context) {
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(
        final WolfTrapBlockEntity trap,
        final State state,
        final float partialTicks,
        final Vec3 cameraPosition,
        final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
    ) {
        BlockEntityRenderer.super.extractRenderState(trap, state, partialTicks, cameraPosition, breakProgress);
        state.angle = jaws.sample(trap, partialTicks);
        final double distance = cameraPosition.distanceTo(Vec3.atCenterOf(trap.getBlockPos()));
        state.lines = distance < 20 && !Minecraft.getInstance().gui.hud.isHidden() && hasFencePost(trap)
            ? createLines(trap.getDisplay()) : List.of();
        // At bite range a full-size name tag can be wider than the viewport.
        state.scale = (float) Math.min(1.0, distance * 0.13);
    }

    @Override
    public void submit(
        final State state,
        final PoseStack poseStack,
        final SubmitNodeCollector submitNodeCollector,
        final CameraRenderState camera
    ) {
        jaws.submit(state.angle, poseStack, submitNodeCollector, state.lightCoords);
        if (state.lines.isEmpty()) return;
        poseStack.pushPose();
        poseStack.translate(0.5, 0.36 + state.angle / 200, 0.5);
        poseStack.scale(state.scale, state.scale, state.scale);
        for (int index = 0; index < state.lines.size(); index++) {
            submitNodeCollector.submitNameTag(
                poseStack,
                Vec3.ZERO,
                (index - state.lines.size() + 1) * 10,
                state.lines.get(index),
                true,
                LightCoordsUtil.FULL_BRIGHT,
                camera
            );
        }
        poseStack.popPose();
    }

    @Override
    public int getViewDistance() {
        return 64;
    }

    private static boolean hasFencePost(final WolfTrapBlockEntity trap) {
        final var level = trap.getLevel();
        if (level == null) return false;
        for (final Direction side : Direction.Plane.HORIZONTAL) {
            if (level.getBlockState(trap.getBlockPos().relative(side)).is(BlockTags.FENCES)) return true;
        }
        return false;
    }

    private static List<Component> createLines(final WolfTrapBlockEntity.TrapDisplay display) {
        final ArrayList<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("overlay.warlockery.wolftrap.title").withColor(0xDDAAFF));
        if (!display.capturedName().isBlank()) {
            lines.add(Component.translatable(
                "overlay.warlockery.wolftrap.captured",
                capturedName(display.capturedName())
            ).withColor(0x55FF55));
            if (display.lured()) {
                lines.add(Component.translatable("overlay.warlockery.wolftrap.bite").withColor(0xFFCC66));
            }
            lines.add(Component.translatable("overlay.warlockery.wolftrap.release").withColor(0xAAAAAA));
            return List.copyOf(lines);
        }
        lines.add(check("overlay.warlockery.wolftrap.armed", display.armed()));
        lines.add(check("overlay.warlockery.wolftrap.full_moon", display.fullMoon()));
        lines.add(check("overlay.warlockery.wolftrap.altar", display.wolfAltar()));
        lines.add(check("overlay.warlockery.wolftrap.bait", display.bait()));
        final DiagnosticChecklist checklist = DiagnosticChecklist.from(List.of(
            display.armed(), display.fullMoon(), display.wolfAltar(), display.bait()
        ));
        if (checklist.complete()) {
            lines.add(Component.translatable("overlay.warlockery.all_conditions_met").withColor(checklist.color()));
        }
        if (display.lured()) {
            lines.add(Component.translatable("overlay.warlockery.wolftrap.lured").withColor(0x55FFFF));
        } else if (display.armed() && display.fullMoon() && display.wolfAltar() && display.bait()) {
            lines.add(Component.translatable("overlay.warlockery.wolftrap.luring", display.progress()).withColor(0x55FFFF));
        }
        return List.copyOf(lines);
    }

    private static Component check(final String key, final boolean passed) {
        return Component.translatable(
            passed ? "overlay.warlockery.requirement.met" : "overlay.warlockery.requirement.missing",
            Component.translatable(key)
        ).withColor(passed ? 0x55FF55 : 0xFF5555);
    }

    private static Component capturedName(final String encodedName) {
        return encodedName.startsWith("@")
            ? Component.translatable(encodedName.substring(1))
            : Component.literal(encodedName);
    }

    public static final class State extends BlockEntityRenderState {
        private float angle;
        private float scale;
        private List<Component> lines = List.of();
    }
}
