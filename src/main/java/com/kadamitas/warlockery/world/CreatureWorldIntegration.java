package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.config.WarlockeryConfig;
import com.kadamitas.warlockery.entity.goblin.HobgoblinCaravanEncounter;
import com.kadamitas.warlockery.entity.lycan.LycanPackRules;
import com.kadamitas.warlockery.entity.lycan.WerewolfEntity;
import com.kadamitas.warlockery.entity.lycan.WerewolfHunterEntity;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.MoonPhase;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

public final class CreatureWorldIntegration {
    public static final int MAX_RAW_ARMING_VISITS = LycanPackRules.MAX_RAW_ARMING_VISITS;
    public static final int MAX_RETAINED_ARMING = LycanPackRules.MAX_RETAINED_ARMING;

    private CreatureWorldIntegration() {
    }

    public static void tick(final ServerLevel level) {
        WildernessSites.tick(level);
        VillageAssaultRuntime.tick(level);
        VillageGuardRuntime.tick(level);
        if (level.players().isEmpty()) return;
        final long gameTime = level.getGameTime();
        final boolean overworld = level.dimension() == Level.OVERWORLD;
        final boolean scanForPillagers = WarlockeryConfig.armPillagers()
            && scheduled(gameTime, WarlockeryConfig.pillagerScanInterval());
        final boolean attemptCaravan = overworld && WarlockeryConfig.hobgoblinEnclaves()
            && scheduled(gameTime, WarlockeryConfig.hobgoblinEnclaveInterval());
        final boolean attemptHunt = overworld && WarlockeryConfig.silverHunts()
            && scheduled(gameTime, WarlockeryConfig.silverHuntInterval());
        if (overworld && scheduled(gameTime, 100)) VillageDistricts.visit(level);
        final boolean attemptGathering = overworld && scheduled(gameTime, 200);
        if (!scanForPillagers && !attemptCaravan && !attemptHunt
            && !attemptGathering) return;

        final ServerPlayer player = level.players().get(level.getRandom().nextInt(level.players().size()));
        if (scanForPillagers) armNearbyPillagers(level, player);
        if (attemptGathering) gatherCircleMages(level, player);

        if (attemptCaravan && level.getRandom().nextDouble() < WarlockeryConfig.hobgoblinEnclaveChance()) {
            tryHobgoblinCaravan(level, player);
        }
        if (attemptHunt
            && level.getRandom().nextDouble() < WarlockeryConfig.silverHuntChance()
            && isFullMoonNight(level, player)) {
            spawnSilverHunt(level, player);
        }
    }

    static boolean scheduled(final long gameTime, final int interval) {
        return gameTime % interval == 0L;
    }

    private static void tryHobgoblinCaravan(final ServerLevel level, final ServerPlayer player) {
        final int distance = 24 + level.getRandom().nextInt(17);
        final BlockPos candidate = player.blockPosition().offset(
            level.getRandom().nextBoolean() ? distance : -distance,
            0,
            level.getRandom().nextInt(distance * 2 + 1) - distance
        );
        if (!level.hasChunkAt(candidate)) return;
        HobgoblinCaravanEncounter.start(level, surface(level, candidate));
    }

    private static boolean loadedLandmark(ServerLevel level, BlockPos center) {
        return VillageWallSurvey.loaded(level, center.getX() - 5, center.getZ() - 5,
            center.getX() + 5, center.getZ() + 5);
    }

    private static void gatherCircleMages(final ServerLevel level, final ServerPlayer player) {
        if (!night(level)) {
            return;
        }
        final Block circle = ModBlocks.ALL.get("circle").get();
        LegacySiteIndex.get(level).nearbyCircles(player.blockPosition(), 48.0).stream()
            .filter(pos -> loadedLandmark(level, pos) && level.getBlockState(pos).is(circle))
            .filter(pos -> stoneCirclePresent(level, pos))
            .findFirst()
            .ifPresent(center -> spawnCircleMages(level, center));
    }

    private static boolean stoneCirclePresent(final ServerLevel level, final BlockPos center) {
        return List.of(center.north(4), center.south(4), center.east(4), center.west(4)).stream()
            .allMatch(pos -> level.getBlockState(pos).is(Blocks.MOSSY_COBBLESTONE));
    }

    private static void spawnCircleMages(final ServerLevel level, final BlockPos center) {
        if (!night(level)) {
            return;
        }
        final var mageType = ModEntities.ALL.get("circle_mage").get();
        final int present = BoundedEntityQuery.collect(
            level, Mob.class, new AABB(center).inflate(12.0), mob -> mob.getType() == mageType, 3
        ).size();
        if (present >= 3) {
            return;
        }
        final List<BlockPos> positions = List.of(center.north(2), center.south(2), center.east(2));
        for (int index = present; index < 3; index++) {
            final Mob mage = (Mob) mageType.spawn(
                level,
                positions.get(index),
                EntitySpawnReason.STRUCTURE
            );
            if (mage != null) {
                mage.setPersistenceRequired();
            }
        }
    }

    private static boolean night(final ServerLevel level) {
        final long time = level.getOverworldClockTime() % 24_000L;
        return time >= 13_000L && time <= 23_000L;
    }

    private static void spawnSilverHunt(final ServerLevel level, final ServerPlayer player) {
        final BlockPos origin = surface(level, player.blockPosition().offset(20 + level.getRandom().nextInt(12), 0, level.getRandom().nextInt(25) - 12));
        runSilverHuntTransaction(level, origin, false);
    }

    public static SilverHuntReport runSilverHuntTransaction(
        final ServerLevel level,
        final BlockPos origin,
        final boolean injectConstructionFailure
    ) {
        final long now = level.getGameTime();
        final SilverHuntData hunts = SilverHuntData.get(level);
        hunts.reconcile(now);
        final Optional<UUID> reserved = hunts.reserve(origin, now);
        if (reserved.isEmpty()) {
            return new SilverHuntReport(false, Optional.empty(), false, 0);
        }
        final UUID huntId = reserved.orElseThrow();
        final int[] spawnReadBudget = {com.kadamitas.warlockery.entity.lycan.WerewolfHunterRules.MAX_SPAWN_BLOCK_READS};
        final Optional<BlockPos> quarrySite = findHuntSpawnSite(level, origin, spawnReadBudget);
        final Optional<BlockPos> hunterSite = findHuntSpawnSite(level, origin.offset(9, 0, 2), spawnReadBudget);
        if (quarrySite.isEmpty() || hunterSite.isEmpty()) {
            hunts.discard(huntId);
            return new SilverHuntReport(true, Optional.of(huntId), false, 0);
        }
        final WerewolfEntity quarry = ModEntities.WEREWOLF.get()
            .spawn(level, quarrySite.orElseThrow(), EntitySpawnReason.EVENT);
        final WerewolfHunterEntity hunter = injectConstructionFailure
            ? null
            : ModEntities.WEREWOLF_HUNTER.get().spawn(
                level, hunterSite.orElseThrow(), EntitySpawnReason.EVENT
            );
        final int constructed = (quarry == null ? 0 : 1) + (hunter == null ? 0 : 1);
        if (quarry == null || hunter == null) {
            if (quarry != null) quarry.discard();
            if (hunter != null) hunter.discard();
            hunts.discard(huntId);
            return new SilverHuntReport(true, Optional.of(huntId), false, constructed);
        }
        com.kadamitas.warlockery.entity.lycan.WerewolfHunterRuntime.assignHuntEvent(
            hunter, huntId, quarry.getUUID(), origin, now
        );
        hunts.activate(huntId, hunter.getUUID(), quarry.getUUID());
        return new SilverHuntReport(true, Optional.of(huntId), true, constructed);
    }

    static Optional<BlockPos> findHuntSpawnSite(
        final ServerLevel level,
        final BlockPos around,
        final int[] readBudget
    ) {
        for (final BlockPos candidate : List.of(
            around, around.offset(2, 0, 0), around.offset(-2, 0, 0),
            around.offset(0, 0, 2), around.offset(0, 0, -2)
        )) {
            if (readBudget[0] < 3) return Optional.empty();
            if (!level.hasChunkAt(candidate)) continue;
            readBudget[0] -= 3;
            final BlockPos site = surface(level, candidate);
            if (com.kadamitas.warlockery.util.BlockSupport.blocksMotion(level.getBlockState(site.below()))
                && level.getBlockState(site).getCollisionShape(level, site).isEmpty()
                && level.getBlockState(site.above()).getCollisionShape(level, site.above()).isEmpty()) {
                return Optional.of(site);
            }
        }
        return Optional.empty();
    }

    public record SilverHuntReport(
        boolean reserved,
        Optional<UUID> huntId,
        boolean committed,
        int constructedParticipants
    ) {
    }

    private static void armNearbyPillagers(final ServerLevel level, final ServerPlayer player) {
        final AABB bounds = new AABB(player.blockPosition()).inflate(48);
        final List<WerewolfEntity> rawLycans = BoundedEntityQuery.collect(
            level, WerewolfEntity.class, bounds, _ -> true, MAX_RAW_ARMING_VISITS
        );
        final List<WerewolfEntity> retainedLycans = rawLycans.stream()
            .filter(LivingEntity::isAlive)
            .sorted(Comparator.<WerewolfEntity>comparingDouble(player::distanceToSqr)
                .thenComparing(WerewolfEntity::getUUID, LycanPackRules.unsignedUuidOrder()))
            .limit(MAX_RETAINED_ARMING)
            .toList();
        if (retainedLycans.isEmpty()) {
            return;
        }
        final List<Pillager> rawPillagers = BoundedEntityQuery.collect(
            level, Pillager.class, bounds, _ -> true, MAX_RAW_ARMING_VISITS
        );
        final List<Pillager> retainedPillagers = rawPillagers.stream()
            .filter(LivingEntity::isAlive)
            .filter(candidate -> !(candidate instanceof WerewolfHunterEntity))
            .sorted(Comparator.<Pillager>comparingDouble(player::distanceToSqr)
                .thenComparing(Pillager::getUUID, LycanPackRules.unsignedUuidOrder()))
            .limit(MAX_RETAINED_ARMING)
            .toList();
        for (final Pillager pillager : retainedPillagers) {
            final WerewolfEntity target = retainedLycans.stream()
                .min(Comparator.<WerewolfEntity>comparingDouble(pillager::distanceToSqr)
                    .thenComparing(WerewolfEntity::getUUID, LycanPackRules.unsignedUuidOrder()))
                .orElseThrow();
            equipSilver(pillager);
            pillager.setTarget(target);
        }
    }

    private static void equipSilver(final Pillager pillager) {
        pillager.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
        pillager.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModItems.ALL.get("ingredient_bolt_silver").get(), 64));
    }

    private static boolean isFullMoonNight(final ServerLevel level, final ServerPlayer player) {
        final long time = level.getOverworldClockTime() % 24_000L;
        return time >= 13_000L && time <= 23_000L
            && level.environmentAttributes().getValue(EnvironmentAttributes.MOON_PHASE, player.position()) == MoonPhase.FULL_MOON;
    }

    private static BlockPos surface(final ServerLevel level, final BlockPos pos) {
        return new BlockPos(pos.getX(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()), pos.getZ());
    }
}
