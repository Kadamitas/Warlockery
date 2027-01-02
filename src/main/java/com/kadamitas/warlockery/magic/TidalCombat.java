package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyRuntime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Tidal attacks share their targeting rules. Only the whirlpool lasts beyond release. */
final class TidalCombat {
    private static final Map<ServerPlayer, Whirlpool> WHIRLPOOLS = new WeakHashMap<>();

    private TidalCombat() {}

    static boolean enemy(final ServerPlayer player, final LivingEntity target) {
        final ServerLevel level = player.level();
        if (target == player || !player.isAlive() || player.isSpectator()
            || target.level() != level || !target.isAlive() || !target.isAttackable()
            || target.isSpectator() || target.isInvulnerable() || player.isAlliedTo(target) || target.isAlliedTo(player)
            || !loaded(level, target.blockPosition())) return false;
        if (target instanceof Player other) return !other.getAbilities().invulnerable && !other.isCreative() && player.canHarmPlayer(other);
        if (!(target instanceof Mob mob) || mob instanceof TamableAnimal pet && pet.isTame()
            || mob instanceof OwnableEntity pet && pet.getOwnerReference() != null
            || CreatureBehaviorState.owner(mob).isPresent() || BranchDomination.bond(mob) != null
            || InfernalHierarchyRuntime.animusOwner(mob).isPresent()
            || WarlockeryEntityData.get(mob).contains("WarlockeryGraveOwner")
            || WarlockeryEntityData.get(mob).contains("WarlockerySummoningOwner")) return false;

        // Some traders and companions use a monster base class. Neutral creatures must be fighting.
        if (mob instanceof ArcaneCreature creature) {
            return switch (creature.creatureKind()) {
                case CIRCLE_MAGE, HOBGOBLIN, GOBLIN, FAMILIAR, CAT, OWL, TOAD, LYCAN_VILLAGER, WEREWOLF_HUNTER,
                    IRONBOUND_SENTINEL, SPIRIT, LOST_SOUL -> false;
                default -> mob.isAggressive() || mob.getTarget() != null;
            };
        }
        if (!(mob instanceof Enemy)) return false;
        if (mob instanceof NeutralMob || mob.is(EntityTypes.PIGLIN)
            || mob.is(EntityTypes.SPIDER) || mob.is(EntityTypes.CAVE_SPIDER)) {
            return mob.isAggressive() || mob.getTarget() != null;
        }
        return true;
    }

    static boolean cast(final ServerPlayer player, final InfernalPower power, final int elapsed) {
        if (!player.isAlive() || player.isSpectator()) return false;
        final float charge = Math.clamp(elapsed, 0, 40) / 40.0F;
        final Vec3 start = player.getEyePosition();
        final double reach = power == InfernalPower.GUARDIAN ? 48 + charge * 32 : 32 + charge * 16;
        final Vec3 end = clip(player, start, start.add(player.getLookAngle().scale(reach)));
        final List<LivingEntity> hits = player.level().getEntitiesOfClass(LivingEntity.class,
            new AABB(start, end).inflate(0.5), entity -> enemy(player, entity)
                && (entity.getBoundingBox().contains(start) || entity.getBoundingBox().clip(start, end).isPresent()));
        if (hits.isEmpty()) return false;
        hits.sort(Comparator.comparingDouble(entity -> entity.getBoundingBox().distanceToSqr(start)));
        return switch (power) {
            case GUARDIAN -> beam(player, start, end, hits, charge);
            case ELDER_GUARDIAN -> whirlpool(player, hits.getFirst(), charge);
            case DROWNED -> lightning(player, hits.getFirst(), charge);
            default -> false;
        };
    }

    private static boolean loaded(final ServerLevel level, final BlockPos pos) {
        return level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos) && level.isLoaded(pos);
    }

    // Check every crossed cell, including narrow diagonal crossings, before the engine reads any terrain.
    private static Vec3 clip(final ServerPlayer player, final Vec3 start, final Vec3 end) {
        final ServerLevel level = player.level();
        final BlockPos boundary = BlockGetter.traverseBlocks(start, end, level,
            (world, pos) -> loaded(world, pos) ? null : pos.immutable(), world -> null);
        final Vec3 limit = boundary == null ? end : new AABB(boundary).clip(start, end)
            .map(hit -> hit.lerp(start, 0.00001)).orElse(start);
        if (limit.equals(start)) return start;
        return level.clip(new ClipContext(start, limit, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))
            .getLocation();
    }

    private static boolean visible(final ServerPlayer player, final Vec3 start, final Vec3 end) {
        return clip(player, start, end).distanceToSqr(end) < 1.0E-10;
    }

    private static boolean strike(final ServerPlayer player, final LivingEntity target, final float damage) {
        return target.hurtServer(player.level(), player.damageSources().indirectMagic(player, player), damage);
    }

    private static boolean beam(final ServerPlayer player, final Vec3 start, final Vec3 end,
                                final List<LivingEntity> hits, final float charge) {
        final ServerLevel level = player.level();
        float drained = 0;
        boolean hit = false;
        for (final LivingEntity target : hits) {
            final float before = target.getHealth();
            if (!strike(player, target, 10 + 10 * charge)) continue;
            hit = true;
            drained += Math.max(0, before - target.getHealth());
            final Vec3 point = target.getBoundingBox().getCenter();
            level.sendParticles(ParticleTypes.SPLASH, point.x, point.y, point.z, 18, 0.4, 0.65, 0.4, 0.18);
        }
        if (!hit) return false;
        if (drained > 0 && player.isAlive()) player.heal(Math.min(8.0F, drained * 0.3F));
        level.playSound(null, player.blockPosition(), SoundEvents.GUARDIAN_ATTACK, SoundSource.PLAYERS, 1.2F, 1.25F);
        trail(level, start, end, false);
        return true;
    }

    // Spark bolts are magic damage only. A real lightning entity could ignite blocks or transform bystanders.
    private static boolean lightning(final ServerPlayer player, final LivingEntity first, final float charge) {
        final ServerLevel level = player.level();
        final Set<UUID> struck = new HashSet<>();
        final int limit = 4 + (int) (charge * 4);
        Vec3 start = player.getEyePosition();
        LivingEntity target = first;
        while (target != null) {
            final Vec3 point = target.getBoundingBox().getCenter();
            if (!visible(player, start, point) || !strike(player, target, 12 + charge * 4)) break;
            struck.add(target.getUUID());
            trail(level, start, point, true);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, point.x, point.y, point.z, 22, 0.45, 0.6, 0.45, 0.45);
            level.playSound(null, BlockPos.containing(point),
                struck.size() == 1 ? SoundEvents.TRIDENT_THUNDER.value() : SoundEvents.LIGHTNING_BOLT_IMPACT,
                SoundSource.PLAYERS, struck.size() == 1 ? 1.0F : 0.35F, 1 + struck.size() * 0.1F);
            if (struck.size() >= limit) break;
            start = point;
            target = level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(point, 18, 18, 18),
                candidate -> !struck.contains(candidate.getUUID()) && enemy(player, candidate)
                    && candidate.getBoundingBox().getCenter().distanceToSqr(point) <= 81
                    && visible(player, point, candidate.getBoundingBox().getCenter()))
                .stream().min(Comparator.comparingDouble(candidate -> candidate.getBoundingBox().getCenter()
                    .distanceToSqr(point))).orElse(null);
        }
        return !struck.isEmpty();
    }

    private static void trail(final ServerLevel level, final Vec3 start, final Vec3 end, final boolean lightning) {
        final int steps = (int) Math.ceil(start.distanceTo(end) * 1.5);
        for (int i = 1; i <= steps; ++i) {
            Vec3 point = start.lerp(end, i / (double) steps);
            if (lightning && i < steps) point = point.offsetRandom(level.getRandom(), 0.55F);
            level.sendParticles(lightning ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.GLOW,
                true, false, point.x, point.y, point.z, 3, 0.09, 0.09, 0.09, 0.02);
            if (!lightning && i % 2 == 0) {
                level.sendParticles(ParticleTypes.SPLASH, point.x, point.y, point.z, 3, 0.1, 0.1, 0.1, 0.04);
            }
        }
    }

    private static boolean whirlpool(final ServerPlayer player, final LivingEntity target, final float charge) {
        final Vec3 center = target.getBoundingBox().getCenter();
        if (!visible(player, player.getEyePosition(), center)) return false;
        final Whirlpool whirlpool = new Whirlpool(player.level().dimension(), center, charge);
        if (!whirlpool.surge(player)) return false;
        WHIRLPOOLS.put(player, whirlpool);
        player.level().playSound(null, BlockPos.containing(center), SoundEvents.ELDER_GUARDIAN_CURSE,
            SoundSource.PLAYERS, 1.4F, 0.8F);
        return true;
    }

    static void tick(final ServerPlayer player) {
        final Whirlpool pool = WHIRLPOOLS.get(player);
        if (pool == null) return;
        if (!player.isAlive() || player.isSpectator() || player.level().dimension() != pool.dimension
            || !loaded(player.level(), BlockPos.containing(pool.center))
            || player.distanceToSqr(pool.center) > 96 * 96 || ++pool.age >= pool.duration) {
            WHIRLPOOLS.remove(player);
        } else if (pool.age % 4 == 0) {
            pool.surge(player);
        }
    }

    private static final class Whirlpool {
        final ResourceKey<Level> dimension;
        final Vec3 center;
        final double radius;
        final int duration;
        final float damage;
        final Set<UUID> caught = new HashSet<>();
        int age;

        Whirlpool(final ResourceKey<Level> dimension, final Vec3 center, final float charge) {
            this.dimension = dimension;
            this.center = center;
            radius = 8 + charge * 4;
            duration = 60 + (int) (charge * 2) * 20;
            damage = 4 + charge * 2;
        }

        boolean surge(final ServerPlayer player) {
            final ServerLevel level = player.level();
            final boolean pulse = age % 20 == 0;
            if (pulse) caught.clear();
            for (final LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                AABB.ofSize(center, radius * 2, radius * 2, radius * 2), candidate -> enemy(player, candidate))) {
                final Vec3 at = target.getBoundingBox().getCenter();
                final Vec3 delta = center.subtract(at);
                if (delta.lengthSqr() > radius * radius || !visible(player, center, at)) continue;
                if (pulse && strike(player, target, damage)) {
                    caught.add(target.getUUID());
                    target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1), player);
                    target.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 600, 2), player);
                }
                if (!caught.contains(target.getUUID()) || !target.isAlive()) continue;
                final Vec3 pull = delta.scale(1.0 / Math.max(2, delta.length()));
                target.setDeltaMovement(target.getDeltaMovement().scale(0.35).add(
                    pull.x * 0.85 - pull.z * 0.24, Math.clamp(delta.y * 0.16, -0.35, 0.28),
                    pull.z * 0.85 + pull.x * 0.24));
                target.syncVelocity = true;
            }
            if (age == 0 && caught.isEmpty()) return false;
            if (pulse) level.playSound(null, BlockPos.containing(center), SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_AMBIENT,
                SoundSource.PLAYERS, 1.3F, 0.85F);
            // Two curling arms mark the radius and direction even out of water.
            for (int i = 0; i < 20; i++) {
                final double angle = age * 0.14 + (i % 10) * 0.48 + (i / 10) * Math.PI;
                final double distance = radius * (i % 10 + 1) / 10;
                level.sendParticles(ParticleTypes.SPLASH, center.x + distance * Math.cos(angle), center.y - 0.55,
                    center.z + distance * Math.sin(angle), 5, 0.3, 0.3, 0.3, 0.18);
            }
            return true;
        }
    }
}
