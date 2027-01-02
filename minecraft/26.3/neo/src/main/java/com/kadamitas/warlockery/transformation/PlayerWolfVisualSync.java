package com.kadamitas.warlockery.transformation;

import com.kadamitas.warlockery.network.ModNetwork;
import com.kadamitas.warlockery.network.ModNetwork.PlayerWolfVisualPayload;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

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
        NeoForge.EVENT_BUS.addListener((PlayerEvent.StartTracking event) -> handleStartTracking(event));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.StopTracking event) -> handleStopTracking(event));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> handleLogin(event));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> handleLogout(event));
    }

    public static void refresh(final ServerPlayer player) {
        final PlayerWolfVisualPayload visual = visual(player);
        if (LAST_BROADCAST.changed(visual)) {
            ModNetwork.broadcastPlayerWolfVisual(player, visual);
        }
    }

    private static void handleStartTracking(final PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer recipient
            && event.getTarget() instanceof ServerPlayer subject) {
            ModNetwork.sendPlayerWolfVisual(recipient, visual(subject));
        }
    }

    private static void handleStopTracking(final PlayerEvent.StopTracking event) {
        if (event.getEntity() instanceof ServerPlayer recipient
            && event.getTarget() instanceof ServerPlayer subject && recipient != subject) {
            ModNetwork.sendPlayerWolfVisual(
                recipient, new PlayerWolfVisualPayload(subject.getUUID(), WerewolfShape.HUMAN)
            );
        }
    }

    private static void handleLogin(final PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LAST_BROADCAST.remove(player.getUUID());
            refresh(player);
        }
    }

    private static void handleLogout(final PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LAST_BROADCAST.remove(player.getUUID());
            ModNetwork.clearPlayerWolfVisual(player);
        }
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
