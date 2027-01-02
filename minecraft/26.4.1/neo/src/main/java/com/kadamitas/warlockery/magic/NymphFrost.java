package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** The Nymph's borrowed path, snowballs and contracts all use the powder snow freeze meter. */
public final class NymphFrost {
    private NymphFrost() {}

    public static void chill(final LivingEntity target, final int durationTicks, final int slownessAmplifier) {
        if (!(target.level() instanceof ServerLevel level) || !target.isAlive() || !target.canFreeze()) return;
        // Outside powder snow, living entities thaw by two frozen ticks each game tick.
        final int frozen = target.getTicksRequiredToFreeze() + 2 * durationTicks;
        target.clearFire();
        final int previous = target.getTicksFrozen();
        target.setTicksFrozen(Math.max(previous, frozen));
        if (slownessAmplifier >= 0) {
            target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, durationTicks, slownessAmplifier));
        }
        // A stronger Frostbite contract may already have chilled this target on the same hit.
        if (previous >= frozen) return;
        level.sendParticles(ParticleTypes.SNOWFLAKE, target.getX(), target.getY(0.5), target.getZ(),
            18, 0.35, 0.5, 0.35, 0.04);
        SoundEvents.POWDER_SNOW.breakSound().ifPresent(sound ->
            level.playSound(null, target.blockPosition(), sound.value(), target.getSoundSource(), 0.8F, 1.25F));
    }

    public static boolean strike(final Entity direct, final LivingEntity caster, final LivingEntity target) {
        if (!(target.level() instanceof ServerLevel level) || !target.canFreeze() || !target.isAlive()) return false;
        final var frost = new DamageSource(level.damageSources().freeze().typeHolder(), direct, caster);
        if (!target.hurtServer(level, frost, 4.0F)) return false;
        chill(target, 60, 1);
        return true;
    }

    static boolean swim(final ServerPlayer player) {
        if (!player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 600, 0))) return false;
        player.level().sendParticles(ParticleTypes.SPLASH, player.getX(), player.getY(0.5), player.getZ(),
            24, 0.4, 0.6, 0.4, 0.15);
        player.level().playSound(null, player.blockPosition(), SoundEvents.DOLPHIN_SPLASH, SoundSource.PLAYERS, 0.8F, 1.1F);
        return true;
    }

    static boolean target(final ServerPlayer player, final LivingEntity victim, final boolean wave) {
        if (!TidalCombat.enemy(player, victim) || !player.hasLineOfSight(victim)) return false;
        if (!wave) return strike(player, player, victim);

        final Vec3 away = victim.position().subtract(player.position()).multiply(1, 0, 1).normalize();
        victim.push(away.x * 1.5, 0.45, away.z * 1.5);
        victim.syncVelocity = true;
        player.level().sendParticles(ParticleTypes.SPLASH, victim.getX(), victim.getY(0.4), victim.getZ(),
            36, 0.5, 0.45, 0.5, 0.35);
        player.level().playSound(null, victim.blockPosition(), SoundEvents.PLAYER_SPLASH_HIGH_SPEED,
            SoundSource.PLAYERS, 1.0F, 0.9F);
        return true;
    }

    static boolean freezeSurface(final ServerPlayer player, final BlockPos center) {
        final ServerLevel level = player.level();
        if (!MagicBlockProtection.accessible(level, center, player)) return false;
        final var ice = Blocks.FROSTED_ICE.defaultBlockState();
        final List<MagicConstructData.Cell> frozen = new ArrayList<>();
        for (final BlockPos cursor : BlockPos.betweenClosed(center.offset(-2, -2, -2), center.offset(2, 2, 2))) {
            if (cursor.distSqr(center) > 4 || !level.isLoaded(cursor)) continue;
            final var state = level.getBlockState(cursor);
            if (!state.is(Blocks.WATER) || !state.getFluidState().isSource()
                || !level.isEmptyBlock(cursor.above())
                || !level.isUnobstructed(ice, cursor, CollisionContext.empty())
                || !MagicBlockProtection.mayReplace(level, cursor, player)) continue;
            final BlockPos cell = cursor.immutable();
            if (level.setBlockAndUpdate(cell, ice)) {
                frozen.add(new MagicConstructData.Cell(cell.asLong(), state));
                level.scheduleTick(cell, Blocks.FROSTED_ICE, level.getRandom().nextIntBetweenInclusive(60, 120));
                level.sendParticles(ParticleTypes.SNOWFLAKE, cell.getX() + 0.5, cell.getY() + 1.1,
                    cell.getZ() + 0.5, 3, 0.25, 0.05, 0.25, 0.01);
            }
        }
        if (frozen.isEmpty()) return false;
        // Vanilla ice can otherwise linger indefinitely in a dark cavern.
        MagicConstructData.get(level).scheduleThaw(frozen, level.getGameTime() + 200L);
        SoundEvents.POWDER_SNOW.placeSound().ifPresent(sound ->
            level.playSound(null, center, sound.value(), SoundSource.PLAYERS, 1.0F, 0.75F));
        return true;
    }
}
