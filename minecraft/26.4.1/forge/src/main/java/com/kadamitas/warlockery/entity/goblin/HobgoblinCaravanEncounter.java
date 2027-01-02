package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.config.WarlockeryConfig;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.world.HobgoblinJourneyData;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;

/** Visitors join an ordinary caravan. Only their journey AI can pitch and dismantle a camp. */
public final class HobgoblinCaravanEncounter {
    private HobgoblinCaravanEncounter() {}

    public static boolean start(final ServerLevel level, final BlockPos origin) {
        if (!WarlockeryConfig.hobgoblinEnclaves() || !HobgoblinCamp.clear(level, origin)
            || level.isVillage(origin)) {
            return false;
        }
        final long key = HobgoblinJourneyRules.caravanKey(origin.getX(), origin.getZ());
        final HobgoblinJourneyData data = HobgoblinJourneyData.get(level);
        if (data.population(key) != 0 || data.caravanHasCamp(key) || data.overlapsCamp(origin)
            || data.siteClaimed(origin) || data.caravanCount() >= HobgoblinJourneyRules.MAX_CARAVAN_RECORDS
            || BoundedEntityQuery.any(level, AbstractGoblinMerchantEntity.class,
                new AABB(origin).inflate(64, 24, 64), AbstractGoblinMerchantEntity::isAlive)
            || BoundedEntityQuery.any(level, Villager.class,
                new AABB(origin).inflate(HobgoblinJourneyRules.VILLAGER_SIGNAL_RADIUS + 2), Villager::isAlive)) {
            return false;
        }

        // Leave the door and the two post positions free if the crew beds down here at dusk.
        final BlockPos front = origin.south(2);
        final int count = 2 + level.getRandom().nextInt(3);
        final List<BlockPos> spots = List.of(origin, front, front.west(2), front.east(2)).subList(0, count);
        final var type = ModEntities.HOBGOBLIN.get();
        for (final BlockPos pos : spots) {
            final AABB bounds = type.getSpawnAABB(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
            if (level.isVillage(pos) || !level.noCollision(bounds)
                || BoundedEntityQuery.any(level, LivingEntity.class, bounds, entity -> entity.isAlive() && !entity.isSpectator())) {
                return false;
            }
        }
        final List<HobgoblinEntity> travelers = new ArrayList<>(count);
        for (final BlockPos pos : spots) {
            final HobgoblinEntity traveler = type.spawn(level, pos, EntitySpawnReason.EVENT);
            if (traveler == null || !traveler.isAlive() || level.getEntity(traveler.getUUID()) != traveler
                || !data.joinCaravan(key, traveler.getUUID())) {
                if (traveler != null) traveler.discard();
                for (final HobgoblinEntity previous : travelers) {
                    data.leaveCaravan(key, previous.getUUID());
                    previous.discard();
                }
                return false;
            }
            traveler.setAge(0);
            traveler.setJourneyState(traveler.journeyState().withCaravan(
                traveler.journeyState().caravan().withKey(key)));
            travelers.add(traveler);
        }
        if (level.getGameRules().get(GameRules.MOB_GRIEFING) && data.claimStarterKit(key)) {
            HobgoblinCamp.provision(travelers.getFirst());
        }
        return true;
    }
}
