package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.world.VillageAssaultData.AssaultState;
import com.kadamitas.warlockery.world.VillageAssaultRules.SettlementKind;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.AABB;

final class VillageAssaultTargets {
    private static final double TARGET_SEARCH_RADIUS = 64.0;

    private VillageAssaultTargets() {
    }

    static Optional<SettlementTarget> nearRandomPlayer(final ServerLevel level) {
        final List<ServerPlayer> players = level.players().stream()
            .filter(player -> !player.isSpectator())
            .toList();
        if (players.isEmpty()) {
            return Optional.empty();
        }
        final ServerPlayer player = players.get(level.getRandom().nextInt(players.size()));
        return near(level, player.blockPosition());
    }

    static Optional<SettlementTarget> near(final ServerLevel level, final BlockPos origin) {
        return humanVillageCenter(level, origin)
            .map(center -> new SettlementTarget(center, SettlementKind.HUMAN));
    }

    static boolean settlementPresent(final ServerLevel level, final AssaultState state) {
        final AABB bounds = settlementBounds(state.center());
        return switch (state.settlement()) {
            case HUMAN -> hasVillagers(level, bounds);
            case HOBGOBLIN -> BoundedEntityQuery.any(
                level, AbstractVillager.class, bounds, VillageAssaultTargets::livingHobgoblin
            );
        };
    }

    private static AABB settlementBounds(final BlockPos center) {
        return new AABB(center).inflate(64.0, 24.0, 64.0);
    }

    private static Optional<BlockPos> humanVillageCenter(final ServerLevel level, final BlockPos origin) {
        final Optional<BlockPos> registered = SettlementFortificationRuntime.findRegisteredCenter(
            level, origin, SettlementKind.HUMAN, 96.0
        ).filter(center -> hasVillagers(level, settlementBounds(center)));
        if (registered.isPresent()) {
            return registered;
        }
        if (!level.isVillage(origin) || !hasVillagers(level, new AABB(origin).inflate(48.0, 16.0, 48.0))) {
            return Optional.empty();
        }
        return SectionPos.cube(SectionPos.of(origin), 2)
            .filter(level::isVillage)
            .map(SectionPos::center)
            .min(Comparator.comparingDouble(origin::distSqr));
    }

    private static boolean hasVillagers(final ServerLevel level, final AABB bounds) {
        return BoundedEntityQuery.any(
            level, Villager.class, bounds, villager -> villager.isAlive() && villager.getType() == EntityTypes.VILLAGER
        );
    }

    private static boolean livingHobgoblin(final AbstractVillager resident) {
        return resident.isAlive() && isHobgoblin(resident);
    }

    private static boolean isHobgoblin(final AbstractVillager resident) {
        return resident instanceof ArcaneCreature creature
            && creature.creatureKind() == ArcaneCreature.CreatureKind.HOBGOBLIN;
    }

    static AABB objectiveArea(final AssaultState state) {
        return new AABB(state.center()).inflate(TARGET_SEARCH_RADIUS, 20.0, TARGET_SEARCH_RADIUS);
    }

    static Optional<AbstractVillager> nearestObjective(
        final ServerLevel level,
        final AssaultState state,
        final Mob raider
    ) {
        final Class<? extends AbstractVillager> type = switch (state.settlement()) {
            case HUMAN -> Villager.class;
            case HOBGOBLIN -> AbstractVillager.class;
        };
        return level.getEntitiesOfClass(
            type,
            objectiveArea(state),
            resident -> resident.isAlive() && freshObjective(level, state, resident)
        ).stream()
            .map(AbstractVillager.class::cast)
            .min(Comparator.comparingDouble(raider::distanceToSqr));
    }

    static boolean freshObjective(
        final ServerLevel level,
        final AssaultState state,
        final AbstractVillager resident
    ) {
        return eligibleObjectiveResident(state, resident)
            && VillageAssaultRules.isFreshObjectiveTarget(
                state.kind(),
                resident.getStringUUID(),
                state.objectiveVictims(),
                VillageAssaultRuntime.isBloodDrained(resident, level.getGameTime()),
                resident instanceof Villager villager && WerewolfVillagerInfectionRuntime.isInfected(villager)
            );
    }

    static boolean eligibleObjectiveResident(final AssaultState state, final AbstractVillager resident) {
        return switch (state.settlement()) {
            case HUMAN -> resident.getType() == EntityTypes.VILLAGER;
            case HOBGOBLIN -> isHobgoblin(resident) && !VillageAssaultRuntime.isAssaultRaider(resident);
        };
    }

    record SettlementTarget(BlockPos center, SettlementKind kind) {
        SettlementTarget {
            center = center.immutable();
        }
    }
}
