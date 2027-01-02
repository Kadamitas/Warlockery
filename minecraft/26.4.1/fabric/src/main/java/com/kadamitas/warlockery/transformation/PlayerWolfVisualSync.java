package com.kadamitas.warlockery.transformation;

import com.kadamitas.warlockery.network.ModNetwork;
import com.kadamitas.warlockery.network.ModNetwork.PlayerWolfVisualPayload;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

public final class PlayerWolfVisualSync {
    private static final StateLedger LAST_BROADCAST = new StateLedger();
    private static boolean registered;

    private PlayerWolfVisualSync() {
    }

    public static void registerEvents() {
        if (registered) {
            return;
        }
        registered = true;
        EntityTrackingEvents.START_TRACKING.register(PlayerWolfVisualSync::handleStartTracking);
        EntityTrackingEvents.STOP_TRACKING.register(PlayerWolfVisualSync::handleStopTracking);
        ServerPlayerEvents.JOIN.register(PlayerWolfVisualSync::handleLogin);
        ServerPlayerEvents.LEAVE.register(PlayerWolfVisualSync::handleLogout);
    }

    public static void refresh(final ServerPlayer player) {
        final PlayerWolfVisualPayload visual = visual(player);
        if (LAST_BROADCAST.changed(visual)) {
            ModNetwork.broadcastPlayerWolfVisual(player, visual);
        }
    }

    private static void handleStartTracking(final Entity trackedEntity, final ServerPlayer recipient) {
        if (trackedEntity instanceof ServerPlayer subject) {
            ModNetwork.sendPlayerWolfVisual(recipient, visual(subject));
        }
    }

    private static void handleStopTracking(final Entity trackedEntity, final ServerPlayer recipient) {
        if (trackedEntity instanceof ServerPlayer subject && recipient != subject) {
            ModNetwork.sendPlayerWolfVisual(
                recipient, new PlayerWolfVisualPayload(subject.getUUID(), WerewolfShape.HUMAN)
            );
        }
    }

    private static void handleLogin(final ServerPlayer player) {
        LAST_BROADCAST.remove(player.getUUID());
        refresh(player);
    }

    private static void handleLogout(final ServerPlayer player) {
        LAST_BROADCAST.remove(player.getUUID());
        ModNetwork.clearPlayerWolfVisual(player);
    }

    private static PlayerWolfVisualPayload visual(final ServerPlayer player) {
        if (SupernaturalState.getForm(player) != SupernaturalForm.WEREWOLF) {
            return new PlayerWolfVisualPayload(player.getUUID(), WerewolfShape.HUMAN);
        }
        // Resolve legacy coats at login even if the player is still in human shape.
        return new PlayerWolfVisualPayload(
            player.getUUID(), SupernaturalProgression.werewolfShape(player), SupernaturalProgression.wolfVariant(player)
        );
    }

    static final class StateLedger {
        private final ConcurrentMap<UUID, PlayerWolfVisualPayload> values = new ConcurrentHashMap<>();

        boolean changed(final PlayerWolfVisualPayload visual) {
            return !visual.equals(values.put(visual.playerId(), visual));
        }

        void remove(final UUID playerId) {
            values.remove(playerId);
        }
    }
}
