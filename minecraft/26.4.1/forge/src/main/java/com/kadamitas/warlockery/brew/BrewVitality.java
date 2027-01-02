package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import static com.kadamitas.warlockery.brew.BrewMarkerKind.*;
import static com.kadamitas.warlockery.brew.BrewMarkerState.isActive;
import static com.kadamitas.warlockery.brew.BrewMarkerState.strength;

import com.kadamitas.warlockery.brew.BrewRuntime.ImpactResult;
import com.kadamitas.warlockery.entity.guard.VillageGuardEntity;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.transformation.SupernaturalForm;
import com.kadamitas.warlockery.transformation.SupernaturalProgression;
import com.kadamitas.warlockery.transformation.SupernaturalState;
import java.util.Comparator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Timed brew effects. Record the dose once and tick only on the logical server. */
final class BrewVitality {
    private BrewVitality() {
    }

    static ImpactResult apply(final BrewBehavior action, final BrewImpact context) {
        final BrewMarkerKind marker = switch (action) {
            case EXTRA_JUMPS, INVERTED_FROGS_LEG -> EXTRA_JUMPS;
            case FLOATING -> FLOATING;
            case FEATHER_FALL -> FEATHER_FALL;
            case REMOVE_NAUSEA -> STOUT_BELLY;
            case PARALYSIS -> PARALYSIS;
            case FREEZE -> CHILLED;
            case BREW_MASTERY -> BREW_MASTERY;
            case BREED_ANIMALS -> LOVING;
            case APPLY_NIGHTMARE -> WAKING_NIGHTMARE;
            case APPLY_INSANITY -> INSANITY;
            case APPLY_DISEASE -> SICKNESS;
            case APPLY_OVERHEATING -> HEAT;
            case APPLY_SINKING -> SINK;
            case FEAR -> FRIGHT;
            default -> throw new IllegalArgumentException(action.id());
        };
        if (action == BrewBehavior.EXTRA_JUMPS && (!(context.owner() instanceof Player brewer)
            || !BodegaBrewingRules.hasBoundFamiliar(context.level(), brewer.blockPosition(), "toad", brewer.getUUID()))) {
            return ImpactResult.ZERO;
        }
        int blocks = 0;
        if (marker == CHILLED && !context.skipBlocks()) {
            final int radius = 2 + 2 * context.strength();
            final var center = context.blockCenter();
            blocks = (int) BrewArea.sphere(center, radius)
                .filter(pos -> context.level().hasChunkAt(pos) && context.level().getBlockState(pos).is(Blocks.WATER))
                .filter(pos -> MagicBlockProtection.mayReplace(context.level(), pos, context.owner()))
                .filter(pos -> context.level().setBlockAndUpdate(pos, Blocks.ICE.defaultBlockState())).count();
        }
        int count = 0;
        for (LivingEntity target : context.targets()) {
            final boolean boss = target.getType() == EntityTypes.WITHER || target.getType() == EntityTypes.ENDER_DRAGON;
            if (marker == PARALYSIS && (boss || target instanceof Player && context.strength() < 2)) continue;
            if (marker == SICKNESS && BrewDisease.immune(target)) continue;
            if (marker == INSANITY && !(target instanceof Player)) continue;
            if (context.duration(target, marker.defaultDuration()) <= 0) continue;
            BrewMarkerState.apply(target, marker, context);
            count++;
        }
        return new ImpactResult(count, blocks, 0);
    }

    static void tick(final ServerLevel level, final LivingEntity target) {
        if (target instanceof ServerPlayer player && isActive(player, EXTRA_JUMPS)) {
            BrewMarkerState.data(player, EXTRA_JUMPS).ifPresent(data -> jump(player, data));
        }
        if (target instanceof Mob follower && (target instanceof VillageGuardEntity || target instanceof Villager)
            && isActive(target, PARALYSIS) && strength(target, PARALYSIS) >= 5) {
            // High doses draw villagers and their guards to the nearest elder vampire.
            if (follower.getTarget() != null) follower.setTarget(null);
            if (follower.getLastHurtByMob() != null) follower.setLastHurtByMob(null);
            if (BrewMarkerState.remainingTicks(follower, PARALYSIS) == 1) {
                stopFollowing(follower);
            } else if (follower.tickCount % 20 == 0 || follower.getNavigation().isDone()) {
                level.players().stream()
                    .filter(player -> player.isAlive() && !player.isSpectator() && follower.distanceToSqr(player) <= 256
                        && SupernaturalState.getForm(player) == SupernaturalForm.VAMPIRE
                        && SupernaturalProgression.level(player, SupernaturalProgression.Path.VAMPIRE) >= 8)
                    .min(Comparator.comparingDouble(follower::distanceToSqr))
                    .filter(player -> follower.distanceToSqr(player) >= 1.0)
                    .ifPresentOrElse(player -> {
                        // Villager AI replaces a bare navigation path with its remembered destination.
                        if (follower instanceof Villager villager) {
                            villager.getBrain().setMemoryWithExpiry(MemoryModuleType.WALK_TARGET,
                                new WalkTarget(player, 0.8F, 1), 21);
                        }
                        follower.getNavigation().moveTo(player, 0.8);
                    }, () -> stopFollowing(follower));
            }
        } else if (isActive(target, PARALYSIS)) {
            target.setDeltaMovement(0, -0.2, 0);
            if (target instanceof Mob mob) mob.getNavigation().stop();
            if (target instanceof Creeper creeper) creeper.setSwellDir(-1);
            target.syncVelocity = true;
            if (target instanceof Player && strength(target, PARALYSIS) >= 4
                && BrewMarkerState.remainingTicks(target, PARALYSIS) == 1) {
                BrewMarkerState.apply(target, QUEASY, 1_800);
            }
        } else if (isActive(target, FLOATING)) {
            boolean supported = false;
            for (int i = 1; i <= 3 + strength(target, FLOATING); i++) {
                if (!level.isEmptyBlock(target.blockPosition().below(i))) {
                    supported = true;
                    break;
                }
            }
            target.fallDistance = 0;
            vertical(target, supported ? 0.25 : target.getRandom().nextInt(5) == 0 ? -0.05 : 0);
        } else if (isActive(target, FEATHER_FALL)) {
            final int rank = Math.min(3, strength(target, FEATHER_FALL));
            if (target.fallDistance >= Math.max(3, 5 - rank) && target.getDeltaMovement().y < -0.2) {
                target.fallDistance = Math.min(target.fallDistance, 6 - rank);
                vertical(target, -0.2);
            }
        }
        if (isActive(target, SINK)) sink(level, target, strength(target, SINK));
        if (target.tickCount % 5 == 0 && isActive(target, FRIGHT)) repel(level, target);
        if (level.getGameTime() % 5 == 3 && isActive(target, HEAT) && !target.isOnFire()) {
            final int rank = strength(target, HEAT);
            if (level.getRandom().nextInt(30 - 5 * Math.min(2, rank)) == 0) {
                final var biome = level.getBiome(target.blockPosition()).value();
                if (biome.getBaseTemperature() >= 1.5F && (!biome.hasPrecipitation() || !level.isRaining())
                    && !target.isInWater()) {
                    target.igniteForSeconds(Math.min(4, 1 + level.getRandom().nextInt(rank < 3 ? 2 : rank)));
                }
            }
        }
        if (BrewMarkerState.remainingTicks(target, SICKNESS) % 40 == 4) BrewDisease.leaveTrail(level, target);
        BrewVisions.affect(level, target);
        if (level.getGameTime() % 20 == 7 && isActive(target, LOVING)) BrewCourtship.encourage(level, target);
        if (target.tickCount % 20 != 0) return;
        if (isActive(target, STOUT_BELLY) && strength(target, STOUT_BELLY) > 0) target.removeEffect(MobEffects.NAUSEA);
    }

    private static void sink(final ServerLevel level, final LivingEntity target, final int rank) {
        if (target instanceof Player player) {
            if (player.isInWater()) {
                // The server's own velocity often omits a player's client-reported descent.
                final Vec3 movement = player instanceof ServerPlayer server ? server.getKnownMovement() : player.getDeltaMovement();
                if (!player.onGround() && movement.y < -0.03) {
                    setMotion(player, movement, movement.y * (1.5 + 0.05 * Math.min(rank, 4)));
                }
            } else if (!player.isCreative() && !player.isSpectator()
                && player.getAbilities().mayfly && player.getAbilities().flying) {
                vertical(player, -0.2);
            }
        } else if (level.getGameTime() % 20 == 3 && target.isInWater()) {
            final double speed = target.getDeltaMovement().y;
            if (speed != 0.0) vertical(target, speed - Math.abs(speed) * (0.2 + 0.1 * Math.min(rank, 2)));
        }
    }

    private static void jump(final ServerPlayer player, final CompoundTag data) {
        boolean held = player.getLastClientInput().jump();
        boolean pressed = held && !data.getBooleanOr("jump_held", false);
        data.putBoolean("jump_held", held);
        if (player.onGround()) {
            data.putInt("air_jumps", 0);
            return;
        }
        final int used = data.getIntOr("air_jumps", 0);
        if (pressed && used <= strength(player, EXTRA_JUMPS) && !player.isPassenger()
            && !player.isInWater() && !player.getAbilities().flying) {
            player.jumpFromGround();
            player.syncVelocity = true;
            player.fallDistance = 0;
            data.putInt("air_jumps", used + 1);
        }
    }

    private static void vertical(final LivingEntity target, final double y) {
        setMotion(target, target.getDeltaMovement(), y);
    }

    private static void setMotion(final LivingEntity target, final Vec3 movement, final double y) {
        target.setDeltaMovement(movement.x, y, movement.z);
        target.syncVelocity = true;
    }

    private static void repel(final ServerLevel level, final LivingEntity target) {
        for (Mob mob : level.getEntitiesOfClass(Mob.class, target.getBoundingBox().inflate(4))) {
            if (target == mob || mob.distanceToSqr(target) >= 16.0 || mob instanceof AbstractGolem
                || mob.typeHolder().is(WarlockeryTags.EntityTypes.DEMONS)
                || mob.getType() == EntityTypes.WITHER || mob.getType() == EntityTypes.ENDER_DRAGON) continue;
            mob.addDeltaMovement(mob.position().subtract(target.position()).normalize().scale(0.22));
            mob.syncVelocity = true;
        }
    }

    private static void stopFollowing(final Mob follower) {
        follower.getNavigation().stop();
        if (follower instanceof Villager villager) villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
    }

    static void onDamage(final LivingEntity target, final float amount) {
        if (amount >= 1 && isActive(target, PARALYSIS) && strength(target, PARALYSIS) >= 4) {
            if (target instanceof Mob mob && (mob instanceof Villager || mob instanceof VillageGuardEntity)
                && strength(mob, PARALYSIS) >= 5) stopFollowing(mob);
            BrewMarkerState.remove(target, PARALYSIS);
        }
    }
}
