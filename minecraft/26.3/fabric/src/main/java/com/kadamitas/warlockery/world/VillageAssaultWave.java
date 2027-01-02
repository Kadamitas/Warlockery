package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.world.VillageAssaultRules.AssaultKind;
import com.kadamitas.warlockery.world.VillageAssaultRules.SettlementKind;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.level.levelgen.Heightmap;

record VillageAssaultWave(
    ServerLevel level,
    BlockPos center,
    int wave,
    AssaultKind kind,
    SettlementKind settlement
) {
    int spawn(final int radius) {
        final int size = VillageAssaultRules.waveSize(kind, wave);
        final int direction = level.getRandom().nextInt(8);
        final BlockPos entry = entryPoint(level, center, radius, direction);
        if (entry.equals(center)) return 0; // No loaded approach. The assault timer will retry.
        final int stepX = Integer.signum(entry.getZ() - center.getZ());
        final int stepZ = -Integer.signum(entry.getX() - center.getX());
        int spawned = 0;
        for (int index = 0; index < size; index++) {
            final int offset = index - size / 2;
            final BlockPos column = entry.offset(stepX * offset * 2, 0, stepZ * offset * 2);
            if (!level.hasChunkAt(column) || !level.isPositionEntityTicking(column)) continue;
            final BlockPos position = surface(level, column);
            final Mob raider = kind == AssaultKind.GOBLIN
                ? spawnRaidMember(position, spawned == 0)
                : spawnApproachMember(position, spawned == 0);
            if (raider != null) {
                spawned++;
            }
        }
        return spawned;
    }

    int spawnCompact() {
        final int size = VillageAssaultRules.waveSize(kind, wave);
        int spawned = 0;
        for (int index = 0; index < size; index++) {
            final BlockPos position = center.offset(index % 3 - 1, 0, index / 3 % 3 - 1);
            if (spawnRaidMember(position, spawned == 0) != null) {
                spawned++;
            }
        }
        return spawned;
    }

    Mob spawnApproachMember(final BlockPos position, final boolean leader) {
        final Mob approach = spawnAnimalForm(level, position, kind, EntitySpawnReason.PATROL);
        if (approach == null) {
            return null;
        }
        mark(approach, leader);
        WarlockeryEntityData.get(approach).putBoolean(VillageAssaultRuntime.APPROACH_FORM, true);
        if (approach instanceof Bat bat) {
            bat.setResting(false);
        }
        register(approach);
        return approach;
    }

    Mob spawnRaidMember(final BlockPos position, final boolean leader) {
        final Mob raider = spawnRaider(level, position, kind, leader);
        if (raider == null) {
            return null;
        }
        mark(raider, leader);
        VillageAssaultPowers.apply(raider, kind, wave);
        register(raider);
        return raider;
    }

    private void mark(final Mob raider, final boolean leader) {
        final boolean variant = settlement == SettlementKind.HOBGOBLIN && kind != AssaultKind.GOBLIN;
        VillageAssaultRuntime.markRaider(raider, center, wave, kind, settlement, variant, leader);
    }

    private void register(final Mob raider) {
        final VillageAssaultData data = VillageAssaultData.get(level);
        data.active()
            .filter(state -> state.center().equals(center))
            .map(state -> state.addRaiders(Set.of(raider.getStringUUID())))
            .filter(updated -> data.active().orElseThrow() != updated)
            .ifPresent(data::update);
    }

    static Mob spawnAnimalForm(
        final ServerLevel level,
        final BlockPos position,
        final AssaultKind kind,
        final EntitySpawnReason reason
    ) {
        return switch (kind) {
            case VAMPIRE -> EntityTypes.BAT.spawn(level, position, reason);
            case WEREWOLF -> EntityTypes.WOLF.spawn(level, position, reason);
            case GOBLIN -> null;
        };
    }

    static Mob spawnRaider(
        final ServerLevel level,
        final BlockPos position,
        final AssaultKind kind,
        final boolean leader
    ) {
        final Entity entity = switch (kind) {
            case GOBLIN -> ModEntities.GOBLIN.get().spawn(level, position, EntitySpawnReason.PATROL);
            case VAMPIRE -> ModEntities.ALL.get(VillageAssaultRuntime.vampireRaiderId(leader)).get().spawn(
                level, position, EntitySpawnReason.PATROL
            );
            case WEREWOLF -> ModEntities.WEREWOLF.get().spawn(level, position, EntitySpawnReason.PATROL);
        };
        return entity instanceof Mob mob ? mob : null;
    }

    private static BlockPos entryPoint(
        final ServerLevel level,
        final BlockPos center,
        final int radius,
        final int initialDirection
    ) {
        BlockPos fallback = center;
        for (int attempt = 0; attempt < 8; attempt++) {
            final double angle = (initialDirection + attempt) * Math.PI / 4.0;
            final BlockPos column = center.offset(
                (int) Math.round(Math.cos(angle) * radius),
                0,
                (int) Math.round(Math.sin(angle) * radius)
            );
            if (!level.hasChunkAt(column) || !level.isPositionEntityTicking(column)) continue;
            final BlockPos candidate = surface(level, column);
            fallback = candidate;
            if (!level.isVillage(candidate)) {
                return candidate;
            }
        }
        return fallback;
    }

    static BlockPos surface(final ServerLevel level, final BlockPos position) {
        return new BlockPos(
            position.getX(),
            level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, position.getX(), position.getZ()),
            position.getZ()
        );
    }
}
