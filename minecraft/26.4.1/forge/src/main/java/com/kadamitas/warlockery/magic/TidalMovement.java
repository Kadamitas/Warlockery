package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Tidal powers with no need for an enemy. A refused cast leaves both charge pools untouched. */
final class TidalMovement {
    private static final Map<ServerPlayer, Dash> DASHES = new WeakHashMap<>();
    private static final int LANDING_WINDOW = 240;
    private static final double STEP = 2.4;

    private TidalMovement() {
    }

    static boolean cast(final ServerPlayer player, final InfernalPower power, final int elapsed) {
        if (!player.isAlive() || player.isSpectator()) return false;
        return switch (power) {
            case DOLPHIN -> launch(player, elapsed);
            case TURTLE -> shelter(player, false);
            case AXOLOTL -> shelter(player, true);
            default -> false;
        };
    }

    private static boolean launch(final ServerPlayer player, final int elapsed) {
        final Dash active = DASHES.get(player);
        if (active != null && active.remaining > 0 || cannotDash(player)) return false;
        final var level = (ServerLevel) player.level();
        final Vec3 impulse = course(level, player);
        if (impulse.lengthSqr() < 1) return false;
        final int duration = 8 + Math.clamp(elapsed, 0, 40) * 12 / 40;
        DASHES.put(player, new Dash(level.dimension(), duration - 1, level.getGameTime()));
        propel(level, player, impulse);
        reinforce(player, MobEffects.DOLPHINS_GRACE, 600, 0);
        reinforce(player, MobEffects.WATER_BREATHING, 600, 0);
        level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_RIPTIDE_3.value(), SoundSource.PLAYERS, 1, 1.2F);
        return true;
    }

    private static boolean cannotDash(final ServerPlayer player) {
        return player.isPassenger() || player.isVehicle() || player.isSleeping() || player.isFallFlying();
    }

    /** Send ordinary movement impulses so collisions apply on both sides. Never dig through a wall or load terrain. */
    private static Vec3 course(final ServerLevel level, final ServerPlayer player) {
        Vec3 look = player.getLookAngle();
        if (player.onGround() && look.y < 0 && look.y > -0.35) look = new Vec3(look.x, 0, look.z).normalize();
        final Vec3 sample = look.scale(STEP / 8);
        AABB box = player.getBoundingBox().deflate(1.0E-5);
        for (int i = 0; i < 8; i++) {
            final AABB swept = box.expandTowards(sample);
            final var low = BlockPos.containing(swept.minX, swept.minY, swept.minZ);
            final var high = BlockPos.containing(swept.maxX, swept.maxY, swept.maxZ);
            if (!level.isInWorldBounds(low) || !level.isInWorldBounds(high)
                || !level.getWorldBorder().isWithinBounds(low) || !level.getWorldBorder().isWithinBounds(high)
                || !level.hasChunksAt(low, high) || !level.noCollision(player, swept)) {
                return sample.scale(i);
            }
            box = box.move(sample);
        }
        return sample.scale(8);
    }

    private static void propel(final ServerLevel level, final ServerPlayer player, final Vec3 impulse) {
        player.setDeltaMovement(impulse);
        player.syncVelocity = true;
        player.resetFallDistance();
        level.sendParticles(player.isInWater() ? ParticleTypes.BUBBLE : ParticleTypes.SPLASH,
            player.getX(), player.getY() + 0.6, player.getZ(), 14, 0.3, 0.45, 0.3, 0.08);
    }

    static void tick(final ServerPlayer player) {
        final Dash dash = DASHES.get(player);
        if (dash == null) return;
        final var level = (ServerLevel) player.level();
        if (!player.isAlive() || player.isSpectator() || cannotDash(player) || level.dimension() != dash.dimension) {
            DASHES.remove(player);
            return;
        }
        if (level.getGameTime() == dash.started) return;
        player.resetFallDistance();
        if (dash.remaining < 0) {
            if (player.onGround() || player.isInWater() || --dash.remaining < -LANDING_WINDOW) DASHES.remove(player);
            return;
        }
        if (dash.remaining > 0) {
            final Vec3 impulse = course(level, player);
            if (impulse.lengthSqr() > 0.01) {
                propel(level, player, impulse);
                dash.remaining--;
                return;
            }
        }
        // Remove residual thrust before the caster lands or reaches the next obstacle.
        dash.remaining = -1;
        propel(level, player, Vec3.ZERO);
        level.playSound(null, player.blockPosition(), SoundEvents.DOLPHIN_SPLASH, SoundSource.PLAYERS, 0.7F, 1);
    }

    private static final class Dash {
        private final ResourceKey<Level> dimension;
        private int remaining;
        private final long started;

        private Dash(final ResourceKey<Level> dimension, final int remaining, final long started) {
            this.dimension = dimension;
            this.remaining = remaining;
            this.started = started;
        }
    }

    private static boolean shelter(final ServerPlayer player, final boolean rescue) {
        final var level = (ServerLevel) player.level();
        final double radius = rescue ? 16 : 14;
        boolean changed = aid(level, player, rescue);
        for (final var target : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius),
            other -> other != player && other.isAlive() && !other.isSpectator()
                && player.distanceToSqr(other) <= radius * radius && ally(level, player, other))) {
            changed |= aid(level, target, rescue);
        }
        if (changed) {
            level.playSound(null, player.blockPosition(), rescue ? SoundEvents.AXOLOTL_SPLASH : SoundEvents.CONDUIT_ACTIVATE,
                SoundSource.PLAYERS, 1, rescue ? 1.2F : 0.85F);
        }
        return changed;
    }

    private static boolean ally(final ServerLevel level, final ServerPlayer player, final LivingEntity target) {
        if (player.isAlliedTo(target)) return true;
        if (target instanceof OwnableEntity pet && pet.getOwner() instanceof ServerPlayer owner
            && (owner == player || player.isAlliedTo(owner))) return true;
        return CreatureBehaviorState.owner(target).filter(id -> {
            if (id.equals(player.getUUID())) return true;
            final var owner = level.getPlayerByUUID(id);
            return owner != null && player.isAlliedTo(owner);
        }).isPresent();
    }

    private static boolean aid(final ServerLevel level, final LivingEntity target, final boolean rescue) {
        if (!(rescue ? restore(target) : fortify(target))) return false;
        level.sendParticles(rescue ? ParticleTypes.HEART : ParticleTypes.NAUTILUS,
            target.getX(), target.getY() + target.getBbHeight() * 0.65, target.getZ(),
            rescue ? 6 : 24, 0.5, 0.5, 0.5, 0.05);
        return true;
    }

    private static boolean fortify(final LivingEntity target) {
        boolean changed = reinforce(target, MobEffects.RESISTANCE, 240, 3);
        changed |= reinforce(target, MobEffects.ABSORPTION, 900, 3);
        changed |= reinforce(target, MobEffects.WATER_BREATHING, 900, 0);
        final float previous = target.getAbsorptionAmount();
        if (previous < 16 && target.hasEffect(MobEffects.ABSORPTION)) {
            target.setAbsorptionAmount(Math.min(16, target.getMaxAbsorption()));
            changed |= target.getAbsorptionAmount() > previous;
        }
        return changed;
    }

    private static boolean restore(final LivingEntity target) {
        boolean changed = false;
        if (target.isOnFire()) {
            target.clearFire();
            changed = true;
        }
        if (target.getAirSupply() < target.getMaxAirSupply()) {
            target.setAirSupply(target.getMaxAirSupply());
            changed = true;
        }
        for (final MobEffectInstance effect : List.copyOf(target.getActiveEffects())) {
            if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                changed |= target.removeEffect(effect.getEffect());
            }
        }
        final float health = target.getHealth();
        if (health < target.getMaxHealth()) {
            target.heal(16);
            changed |= target.getHealth() > health;
        }
        if (!changed) return false;
        reinforce(target, MobEffects.REGENERATION, 200, 2);
        reinforce(target, MobEffects.WATER_BREATHING, 600, 0);
        return true;
    }

    /** Preserve stronger gifts and ignore repeat uses while a buff has over a quarter of its time left. */
    private static boolean reinforce(final LivingEntity target, final Holder<MobEffect> effect,
        final int ticks, final int amplifier) {
        final MobEffectInstance current = target.getEffect(effect);
        if (current != null && (current.getAmplifier() > amplifier || current.getAmplifier() == amplifier
            && (current.isInfiniteDuration() || current.getDuration() > ticks / 4))) return false;
        return target.addEffect(new MobEffectInstance(effect, ticks, amplifier, true, false));
    }
}
