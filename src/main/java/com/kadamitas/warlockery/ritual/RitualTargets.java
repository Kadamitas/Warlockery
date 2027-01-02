package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.item.SympatheticBinding;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class RitualTargets {
    private RitualTargets() {
    }

    private static AABB offeringArea(final BlockPos center) {
        return new AABB(center).inflate(RitualManager.OFFERING_RADIUS);
    }

    static List<ItemEntity> nearbyItems(final ServerLevel level, final BlockPos center) {
        return level.getEntitiesOfClass(ItemEntity.class, offeringArea(center), ItemEntity::isAlive);
    }

    static List<Mob> nearbyMobs(final ServerLevel level, final BlockPos center) {
        return level.getEntitiesOfClass(Mob.class, offeringArea(center), Mob::isAlive);
    }

    private static Stream<SympatheticBinding> bindings(final ServerLevel level, final BlockPos center) {
        return nearbyItems(level, center).stream()
            .map(ItemEntity::getItem)
            .map(SympatheticBinding::read)
            .flatMap(Optional::stream);
    }

    static Optional<SympatheticBinding> firstBinding(final ServerLevel level, final BlockPos center) {
        return bindings(level, center).findFirst();
    }

    static Optional<LivingEntity> bound(final ServerLevel level, final BlockPos center) {
        return bindings(level, center)
            .map(binding -> binding.resolve(level.getServer()))
            .flatMap(Optional::stream)
            .findFirst();
    }

    static Optional<LivingEntity> boundWithin(
        final ServerLevel level,
        final BlockPos center,
        final int radius
    ) {
        return bound(level, center)
            .filter(target -> target.level() == level)
            .filter(target -> target.distanceToSqr(Vec3.atCenterOf(center)) <= (double) radius * radius);
    }

    static List<Player> players(final ServerLevel level, final BlockPos center, final int radius) {
        return bound(level, center)
            .filter(Player.class::isInstance)
            .map(Player.class::cast)
            .map(List::of)
            .orElseGet(() -> level.getEntitiesOfClass(Player.class, new AABB(center).inflate(radius)));
    }

    static List<LivingEntity> living(final ServerLevel level, final BlockPos center, final int radius) {
        return boundWithin(level, center, radius)
            .map(List::of)
            .orElseGet(() -> level.getEntitiesOfClass(LivingEntity.class, new AABB(center).inflate(radius)));
    }
}
