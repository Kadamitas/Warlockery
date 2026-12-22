package com.kadamitas.warlockery.magic;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/** The path retains its original save key so circles and existing characters keep their attunement. */
final class TidalInfusion {
    private TidalInfusion() {}

    static InfernalPower gift(final LivingEntity offering) {
        final var type = offering.getType();
        if (type == EntityTypes.GUARDIAN) return InfernalPower.GUARDIAN;
        if (type == EntityTypes.ELDER_GUARDIAN) return InfernalPower.ELDER_GUARDIAN;
        if (type == EntityTypes.DROWNED) return InfernalPower.DROWNED;
        if (type == EntityTypes.DOLPHIN) return InfernalPower.DOLPHIN;
        if (type == EntityTypes.TURTLE) return InfernalPower.TURTLE;
        if (type == EntityTypes.AXOLOTL) return InfernalPower.AXOLOTL;
        if (type == EntityTypes.PUFFERFISH) return InfernalPower.PUFFERFISH;
        if (type == EntityTypes.GLOW_SQUID) return InfernalPower.GLOW_SQUID;
        if (type == EntityTypes.COD) return InfernalPower.SHOAL;
        return InfernalPower.NONE;
    }

    static void showCharges(final ServerPlayer player) {
        final var line = Component.translatable("magic_path.warlockery.infernal");
        MagicPathState.offeringName(player).ifPresent(name -> line.append("  ·  ").append(name));
        player.sendOverlayMessage(line.append("  " + MagicPathState.beastCharges(player) + "/20")
            .withStyle(net.minecraft.ChatFormatting.AQUA));
    }

    static boolean cast(final ServerPlayer player, final InfernalPower power, final int elapsed) {
        return switch (power) {
            case GUARDIAN, ELDER_GUARDIAN, DROWNED -> TidalCombat.cast(player, power, elapsed);
            case DOLPHIN, TURTLE, AXOLOTL -> TidalMovement.cast(player, power, elapsed);
            case AQUATIC, GLOW_SQUID, PUFFERFISH, SHOAL -> burst(player, power);
            default -> false;
        };
    }

    private static boolean burst(final ServerPlayer player, final InfernalPower power) {
        final var level = player.level();
        final int radius = switch (power) {
            case GLOW_SQUID -> 36;
            case AQUATIC -> 15;
            case PUFFERFISH -> 10;
            default -> 9;
        };
        final var threats = level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius),
            other -> player.distanceToSqr(other) <= radius * radius && TidalCombat.enemy(player, other)
                && (power == InfernalPower.GLOW_SQUID || player.hasLineOfSight(other)));
        if (threats.isEmpty() && power != InfernalPower.AQUATIC && power != InfernalPower.GLOW_SQUID) return false;
        for (final LivingEntity foe : threats) {
            switch (power) {
                case GLOW_SQUID -> foe.addEffect(new MobEffectInstance(MobEffects.GLOWING, 500, 0));
                case AQUATIC -> {
                    foe.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 200, 0));
                    if (foe instanceof Mob mob && mob.getTarget() == player) {
                        mob.setTarget(null);
                        mob.getNavigation().stop();
                    }
                }
                case PUFFERFISH -> {
                    foe.hurtServer(level, level.damageSources().indirectMagic(player, player), 10);
                    foe.addEffect(new MobEffectInstance(MobEffects.POISON, 200, 2));
                    final var away = foe.position().subtract(player.position()).multiply(1.0, 0.0, 1.0).normalize();
                    foe.push(away.x * 1.5, 0.5, away.z * 1.5);
                    foe.syncVelocity = true;
                }
                case SHOAL -> {
                    foe.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 60, 2));
                    foe.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 160, 2));
                    level.sendParticles(ParticleTypes.SPLASH, foe.getX(), foe.getY(), foe.getZ(), 24, 0.5, 1, 0.5, 0.35);
                }
                default -> { }
            }
        }
        if (power == InfernalPower.AQUATIC) player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 300, 0));
        if (power == InfernalPower.GLOW_SQUID) player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 900, 0));
        final var particles = switch (power) {
            case GLOW_SQUID -> ParticleTypes.GLOW;
            case AQUATIC -> ParticleTypes.SQUID_INK;
            case PUFFERFISH -> ParticleTypes.CRIT;
            default -> ParticleTypes.SPLASH;
        };
        level.sendParticles(particles, player.getX(), player.getY() + 1, player.getZ(), 90, 1.3, 0.7, 1.3, 0.45);
        level.playSound(null, player.blockPosition(), switch (power) {
            case GLOW_SQUID -> SoundEvents.GLOW_SQUID_SQUIRT;
            case AQUATIC -> SoundEvents.SQUID_SQUIRT;
            case PUFFERFISH -> SoundEvents.PUFFER_FISH_BLOW_UP;
            default -> SoundEvents.PLAYER_SPLASH_HIGH_SPEED;
        }, SoundSource.PLAYERS, 1, 1);
        return true;
    }
}
