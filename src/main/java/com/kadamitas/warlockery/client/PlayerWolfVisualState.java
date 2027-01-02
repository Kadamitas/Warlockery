package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.network.ModNetwork.PlayerWolfVisualPayload;
import com.kadamitas.warlockery.transformation.WerewolfShape;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.animal.wolf.WolfVariant;
import net.minecraft.world.entity.animal.wolf.WolfVariants;

public final class PlayerWolfVisualState {
    private static final ConcurrentMap<UUID, PlayerWolfVisualPayload> VISUALS = new ConcurrentHashMap<>();

    private PlayerWolfVisualState() {
    }

    public static boolean isWolf(final UUID playerId) {
        return shape(playerId) == WerewolfShape.WOLF;
    }

    public static WerewolfShape shape(final UUID playerId) {
        final PlayerWolfVisualPayload visual = VISUALS.get(playerId);
        return visual == null ? WerewolfShape.HUMAN : visual.shape();
    }

    public static ResourceKey<WolfVariant> wolfVariant(final UUID playerId) {
        final PlayerWolfVisualPayload visual = VISUALS.get(playerId);
        return visual == null ? WolfVariants.DEFAULT : visual.wolfVariant();
    }

    public static void update(final PlayerWolfVisualPayload payload) {
        if (payload.shape() == WerewolfShape.HUMAN) {
            VISUALS.remove(payload.playerId());
        } else {
            VISUALS.put(payload.playerId(), payload);
        }
    }

    public static void clear() {
        VISUALS.clear();
    }
}
