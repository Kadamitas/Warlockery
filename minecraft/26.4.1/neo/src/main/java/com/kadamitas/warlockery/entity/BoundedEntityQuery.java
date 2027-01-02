package com.kadamitas.warlockery.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;

public final class BoundedEntityQuery {
    private BoundedEntityQuery() {}

    public static <T extends Entity> List<T> collect(
        final ServerLevel level,
        final Class<T> type,
        final AABB bounds,
        final Predicate<? super T> predicate,
        final int limit
    ) {
        if (limit <= 0) {
            return List.of();
        }
        // In solo worlds the player list gives the same answer without opening every
        // intersecting entity section. Keep native traversal order when a cap could matter.
        if ((type == Player.class || type == ServerPlayer.class) && level.players().size() <= 1) {
            if (level.players().isEmpty()) return List.of();
            final T player = type.cast(level.players().getFirst());
            return !player.isRemoved() && bounds.intersects(player.getBoundingBox()) && predicate.test(player)
                ? List.of(player) : List.of();
        }
        final var matches = new ArrayList<T>(Math.min(limit, 16));
        level.getEntities(EntityTypeTest.forClass(type), bounds, predicate, matches, limit);
        return matches;
    }

    public static List<ServerPlayer> players(
        final ServerLevel level, final AABB bounds, final Predicate<? super ServerPlayer> predicate
    ) {
        return collect(level, ServerPlayer.class, bounds, predicate, Integer.MAX_VALUE);
    }

    public static <T extends Entity> boolean any(
        final ServerLevel level,
        final Class<T> type,
        final AABB bounds,
        final Predicate<? super T> predicate
    ) {
        return !collect(level, type, bounds, predicate, 1).isEmpty();
    }
}
