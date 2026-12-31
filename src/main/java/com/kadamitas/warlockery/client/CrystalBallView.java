package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.item.divination.ScryingEye;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

/** Only the local renderer moves. The server never moves the player or tracks a camera entity. */
final class CrystalBallView {
    private static final ScryingEye VIEW = new ScryingEye();
    private static @Nullable CameraType previousPerspective;

    private CrystalBallView() {}

    /** Run before key handling so a held Use cannot immediately spend another charge after interruption. */
    static void beforeInput(final Minecraft minecraft) {
        if (!VIEW.active() && !ScryingEye.channeling(minecraft.player)) return;
        if (minecraft.player == null || minecraft.level == null || minecraft.player.level() != minecraft.level) {
            reset(minecraft);
        } else if (interrupted(minecraft)) {
            cancel(minecraft);
        }
    }

    private static boolean interrupted(final Minecraft minecraft) {
        return minecraft.gui.screen() != null || minecraft.gui.overlay() != null
            || !minecraft.isWindowActive() || !minecraft.options.keyUse.isDown()
            || !ScryingEye.channeling(minecraft.player) || VIEW.active() && !VIEW.owns(minecraft.getCameraEntity());
    }

    static void tick(final Minecraft minecraft) {
        beforeInput(minecraft);
        final var player = minecraft.player;
        final var level = minecraft.level;
        if (player == null || level == null || player.level() != level || !ScryingEye.channeling(player)) return;
        final var current = minecraft.getCameraEntity();
        final var next = VIEW.update(player, current);
        if (!VIEW.active() || next == null) {
            if (next != current) switchCamera(minecraft, next);
            cancel(minecraft);
            return;
        }
        final var chunk = next.chunkPosition();
        if (level.getChunkSource().getChunkNow(chunk.x(), chunk.z()) == null) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.divination.unloaded"));
            cancel(minecraft);
            return;
        }
        if (previousPerspective == null) previousPerspective = minecraft.options.getCameraType();
        minecraft.options.setCameraType(CameraType.FIRST_PERSON);
        // Changing just the camera entity leaves unrelated post-processing effects alone.
        if (next != current) switchCamera(minecraft, next);
    }

    private static void switchCamera(final Minecraft minecraft, final @Nullable Entity next) {
        final var camera = minecraft.gameRenderer.mainCamera();
        camera.setEntity(next);
        if (next == null) return;
        // Vanilla smooths crouching by blending the last two eye heights. Don't blend two different bodies.
        final var height = (com.kadamitas.warlockery.mixin.client.ScryingCameraAccessor) (Object) camera;
        height.warlockery$setEyeHeight(next.getEyeHeight());
        height.warlockery$setOldEyeHeight(next.getEyeHeight());
    }

    static void cancel(final Minecraft minecraft) {
        final var player = minecraft.player;
        final boolean channeling = ScryingEye.channeling(player);
        if (!channeling && !VIEW.active() && previousPerspective == null) return;
        reset(minecraft);
        if (player == null || player.isUsingItem() && !channeling) return;
        if (!channeling) return;
        if (minecraft.gameMode != null && player.connection.isAcceptingMessages()) {
            minecraft.gameMode.releaseUsingItem(player);
        } else {
            player.stopUsingItem();
        }
    }

    /** Safe during logout and level replacement, even if the player or connection is already gone. */
    static void reset(final Minecraft minecraft) {
        final var current = minecraft.getCameraEntity();
        final var player = minecraft.player;
        if ((VIEW.active() || previousPerspective != null || ScryingEye.channeling(player))
                && (player == null || !player.isUsingItem() || ScryingEye.channeling(player))) {
            // A queued Use click must not start another paid view while the button is still held.
            minecraft.options.keyUse.setDown(false);
            while (minecraft.options.keyUse.consumeClick()) { }
        }
        final var next = VIEW.close(player != null && player.level() == minecraft.level ? player : null, current);
        if (next != current) switchCamera(minecraft, next);
        if (previousPerspective != null && minecraft.options.getCameraType() == CameraType.FIRST_PERSON) {
            minecraft.options.setCameraType(previousPerspective);
        }
        previousPerspective = null;
    }
}
