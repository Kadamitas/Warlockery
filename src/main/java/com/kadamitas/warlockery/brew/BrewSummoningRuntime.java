package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.brew.BrewRuntime.ImpactResult;
import com.kadamitas.warlockery.entity.wildlife.HexBatEntity;
import com.kadamitas.warlockery.entity.wildlife.HexBatRuntime;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.registry.ModEntities;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class BrewSummoningRuntime {
    private BrewSummoningRuntime() {
    }

    private static ImpactResult summoned(final int count) {
        return count == 0 ? ImpactResult.ZERO : new ImpactResult(count, 0, 1);
    }

    static ImpactResult summonBats(final BrewImpact context) {
        final BlockPos center = context.blockCenter();
        final int requested = Math.clamp((int) Math.ceil(context.potency() * 4.0F), 2, 12);
        int spawned = 0;
        for (int index = 0; index < requested; index++) {
            final BlockPos position = center.offset(index % 3 - 1, 1 + index / 6, index % 2 * 2 - 1);
            if (EntityTypes.BAT.spawn(context.level(), position, EntitySpawnReason.EVENT) != null) {
                spawned++;
            }
        }
        return summoned(spawned);
    }

    static ImpactResult summonMurderousFlock(final BrewImpact context) {
        final BlockPos center = context.blockCenter();
        final int requested = Math.clamp((int) Math.ceil(context.potency() * 4.0F), 3, 8);
        final List<LivingEntity> targets = context.targets().stream()
            .filter(context::canAffectOwner)
            .toList();
        // Rank once per cast so the explicit target takes priority for every bat.
        final Optional<LivingEntity> flockTarget = HexBatRuntime
            .flockTargets(context.owner(), context.target(), context.center(), targets)
            .stream().findFirst();
        int spawned = 0;
        for (int index = 0; index < requested; index++) {
            final BlockPos position = center.offset(index % 3 - 1, 1 + index / 4, index % 2 * 2 - 1);
            final Entity entity = ModEntities.ALL.get("hex_bat").get().spawn(
                context.level(), position, EntitySpawnReason.EVENT
            );
            if (entity instanceof Mob mob) {
                if (mob instanceof HexBatEntity hexBat) {
                    HexBatRuntime.initializeFlockSpawn(
                        hexBat, context.level(), center, context.owner(), flockTarget
                    );
                } else {
                    targets.stream()
                        .min(Comparator.comparingDouble(mob::distanceToSqr))
                        .ifPresent(mob::setTarget);
                }
                mob.setPersistenceRequired();
                spawned++;
            }
        }
        return summoned(spawned);
    }

    static ImpactResult summonOwls(final BrewImpact context) {
        final BlockPos center = context.blockCenter();
        final Optional<LivingEntity> target = context.targets().stream()
            .filter(context::canAffectOwner)
            .filter(entity -> isBodegaTarget(
                entity.typeHolder().is(BrewCompatibilityTags.BODEGA_TARGETS),
                entity instanceof Enemy,
                entity instanceof Mob mob && mob.getTarget() == context.owner(),
                context.owner() != null && CreatureBehaviorState.isOwnedBy(entity, context.owner().getUUID())
            ))
            .min(Comparator.comparingDouble(entity -> entity.distanceToSqr(context.center())));
        int spawned = 0;
        for (int index = 0; index < 3; index++) {
            final BlockPos position = center.offset(index % 3 - 1, 1 + index / 3, index % 2 * 2 - 1);
            final Entity owl = ModEntities.ALL.get("owl").get().spawn(
                context.level(), position, EntitySpawnReason.EVENT
            );
            if (!(owl instanceof Mob mob)) {
                continue;
            }
            mob.setPersistenceRequired();
            if (context.owner() instanceof LivingEntity owner) {
                CreatureBehaviorState.bind(mob, owner.getUUID());
            }
            target.ifPresent(mob::setTarget);
            spawned++;
        }
        return summoned(spawned);
    }

    static boolean isBodegaTarget(
        final boolean tagged,
        final boolean enemy,
        final boolean attackingOwner,
        final boolean ownerBound
    ) {
        return !ownerBound && (tagged || enemy || attackingOwner);
    }

    static ImpactResult summonAbyssalRegent(final BrewImpact context) {
        final BlockPos position = context.blockCenter().above();
        final Entity summoned = ModEntities.ALL.get("abyssal_regent").get().spawn(
            context.level(), position, EntitySpawnReason.EVENT
        );
        if (!(summoned instanceof Mob mob)) {
            return ImpactResult.ZERO;
        }
        context.targets().stream()
            .filter(entity -> context.canAffectOwner(entity) && entity != mob)
            .min(Comparator.comparingDouble(entity -> entity.distanceToSqr(context.center())))
            .ifPresent(mob::setTarget);
        mob.setPersistenceRequired();
        return summoned(1);
    }

    static ImpactResult breedAnimals(final BrewImpact context) {
        final Player owner = context.owner() instanceof Player player ? player : null;
        final List<Animal> candidates = context.targets(Animal.class).stream()
            .filter(animal -> animal.getAge() == 0 && animal.canFallInLove())
            .toList();
        candidates.forEach(animal -> {
            animal.setInLove(owner);
            animal.heal(2.0F);
        });
        final List<Villager> villagers = context.targets(Villager.class).stream()
            .filter(villager -> !villager.isBaby())
            .toList();
        villagers.forEach(villager -> villager.getInventory().addItem(new ItemStack(Items.BREAD, 3)));
        final int enthralledOffspring = breedEnthralledZombies(context);
        return ImpactResult.entities(candidates.size() + villagers.size() + enthralledOffspring);
    }

    private static int breedEnthralledZombies(final BrewImpact context) {
        if (context.owner() == null || context.target() != null) {
            return 0;
        }
        final List<Zombie> enthralled = context.targets(Zombie.class).stream()
            .filter(zombie -> !zombie.isBaby() && CreatureBehaviorState.isOwnedBy(zombie, context.owner().getUUID()))
            .toList();
        final int offspring = enthralled.size() / 2;
        int spawned = 0;
        for (int index = 0; index < offspring; index++) {
            final Zombie first = enthralled.get(index * 2);
            final Zombie second = enthralled.get(index * 2 + 1);
            final ZombieVillager child = EntityTypes.ZOMBIE_VILLAGER.create(
                context.level(), EntitySpawnReason.BREEDING
            );
            if (child == null) {
                continue;
            }
            child.setBaby(true);
            child.snapTo(
                (first.getX() + second.getX()) * 0.5,
                Math.max(first.getY(), second.getY()),
                (first.getZ() + second.getZ()) * 0.5,
                first.getYRot(),
                0.0F
            );
            CreatureBehaviorState.bind(child, context.owner().getUUID());
            if (context.level().addFreshEntity(child)) {
                spawned++;
            }
        }
        return spawned;
    }
}
