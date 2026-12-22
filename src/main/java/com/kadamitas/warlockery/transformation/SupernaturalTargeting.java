package com.kadamitas.warlockery.transformation;

import com.kadamitas.warlockery.brew.BrewMarkerKind;
import com.kadamitas.warlockery.brew.BrewMarkerState;
import com.kadamitas.warlockery.entity.guard.VillageGuardEntity;
import com.kadamitas.warlockery.entity.lycan.LycanVillagerEntity;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.ModSounds;
import java.util.Comparator;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.Vec3;

final class SupernaturalTargeting {
    private static final String MESMERIZED_BY = "WarlockeryMesmerizedBy";
    private static final SupernaturalProgression.Path VAMPIRE = SupernaturalProgression.Path.VAMPIRE;

    private SupernaturalTargeting() {
    }

    static Optional<LivingEntity> lookedAt(final ServerPlayer player, final double range) {
        final Vec3 eye = player.getEyePosition();
        final Vec3 look = player.getLookAngle();
        return player.level().getEntitiesOfClass(
            LivingEntity.class,
            player.getBoundingBox().inflate(range),
            target -> {
                if (target == player || !target.isAlive()) {
                    return false;
                }
                final Vec3 direction = target.getEyePosition().subtract(eye);
                return direction.lengthSqr() <= range * range
                    && direction.normalize().dot(look) >= 0.94
                    && player.hasLineOfSight(target);
            }
        ).stream().min(Comparator.comparingDouble(player::distanceToSqr));
    }

    static boolean isTransfixed(final LivingEntity target) {
        return BrewMarkerState.isActive(target, BrewMarkerKind.PARALYSIS)
            && BrewMarkerState.strength(target, BrewMarkerKind.PARALYSIS) >= 4;
    }

    static boolean transfix(final ServerPlayer player, final boolean mesmerize) {
        final LivingEntity target = lookedAt(player, 16.0).orElse(null);
        if (target == null || target.isSpectator() || target instanceof LycanVillagerEntity
            || !(target instanceof Villager || target instanceof VillageGuardEntity || target instanceof ServerPlayer)
            || target instanceof ServerPlayer other && (other.getAbilities().invulnerable || !player.canHarmPlayer(other))
            || SupernaturalSummons.batSwarmActive(player) || isTransfixed(player)
            || BrewMarkerState.isActive(target, BrewMarkerKind.PARALYSIS)) return false;

        final int level = SupernaturalProgression.level(player, VAMPIRE);
        if (level < 2) return false;
        final int bonus = Math.max(0, (level - 4) / 2) + (lightVampirePieces(player) >= 3 ? 3 : 0);
        final int duration = 20 * (5 + level / 2 + bonus);
        final int strength = level >= 8 && (mesmerize || target instanceof VillageGuardEntity) ? 5 : 4;
        // The paralysis handler already leads villagers and guards, including stopping on expiry.
        final var marker = BrewMarkerState.apply(target, BrewMarkerKind.PARALYSIS, duration, strength);
        if (strength >= 5) marker.putString(MESMERIZED_BY, player.getStringUUID());
        if (target instanceof net.minecraft.world.entity.Mob mob) {
            mob.setTarget(null);
            mob.getNavigation().stop();
            if (strength >= 5 && mob.distanceToSqr(player) >= 1.0) mob.getNavigation().moveTo(player, 0.8);
        }
        player.level().playSound(null, player.blockPosition(), ModSounds.HYPNOSIS.get(), SoundSource.PLAYERS, 0.5F, 1.0F);
        return true;
    }

    static int lightVampirePieces(final ServerPlayer player) {
        int pieces = 0;
        if (player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.ALL.get("vampirehat").get())) pieces++;
        final var coat = player.getItemBySlot(EquipmentSlot.CHEST);
        if (coat.is(ModItems.ALL.get("vampirecoat").get()) || coat.is(ModItems.ALL.get("vampirecoat_female").get())) pieces++;
        final var legs = player.getItemBySlot(EquipmentSlot.LEGS);
        if (legs.is(ModItems.ALL.get("vampirelegs").get()) || legs.is(ModItems.ALL.get("vampirelegs_kilt").get())) pieces++;
        if (player.getItemBySlot(EquipmentSlot.FEET).is(ModItems.ALL.get("vampireboots").get())) pieces++;
        return pieces;
    }

    static boolean isMesmerizedBy(final LivingEntity target, final ServerPlayer player) {
        return BrewMarkerState.isActive(target, BrewMarkerKind.PARALYSIS)
            && BrewMarkerState.strength(target, BrewMarkerKind.PARALYSIS) >= 5
            && BrewMarkerState.data(target, BrewMarkerKind.PARALYSIS)
                .filter(marker -> player.getStringUUID().equals(marker.getStringOr(MESMERIZED_BY, ""))).isPresent();
    }
}
