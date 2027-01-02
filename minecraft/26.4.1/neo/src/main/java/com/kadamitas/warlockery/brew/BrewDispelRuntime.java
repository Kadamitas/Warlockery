package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.brew.BrewRuntime.ImpactResult;
import com.kadamitas.warlockery.registry.ModBlocks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SpellParticleOption;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;

final class BrewDispelRuntime {
    private BrewDispelRuntime() {
    }

    static boolean harmful(final MobEffectInstance effect) {
        return effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL;
    }

    static boolean curable(final MobEffectInstance effect) {
        // Incurable brew effects are stored separately from vanilla potion instances.
        return true;
    }

    static boolean harmful(final BrewMarkerKind kind) {
        return switch (kind) {
            case ATTRACT_ARROWS, ENDER_INHIBITION, ILL_FITTING, TINT_SKIN, VOLATILITY, DISEASE, INFECTION,
                SINKING, SUNLIGHT_CURSE, CURSED_LEAPING, EROSION, FEAR, FRIGHT, GRUES_PREY, OVERHEATING, SLEEPING,
                WRAPPED_IN_VINE, QUEASY, PARALYSIS, WAKING_NIGHTMARE, INSANITY, SICKNESS, HEAT, SINK -> true;
            default -> false;
        };
    }

    static boolean curable(final BrewMarkerKind kind) {
        return switch (kind) {
            case BREW_GAS_IMMUNITY, ILL_FITTING, TINT_SKIN, VOLATILITY, DISEASE, SINKING, SUNLIGHT_CURSE,
                GRUES_PREY, OVERHEATING, MOONSHINE, WRAPPED_IN_VINE, QUEASY, STOUT_BELLY, PARALYSIS,
                WAKING_NIGHTMARE, INSANITY, SICKNESS, HEAT, SINK, POISON_TOAD -> false;
            default -> true;
        };
    }

    static boolean permanent(final BrewMarkerKind kind) {
        return switch (kind) {
            case KEEP_EFFECTS, ILL_FITTING, INSANITY, WAKING_NIGHTMARE, SINK, SINKING, HEAT, OVERHEATING -> true;
            default -> false;
        };
    }

    static ImpactResult remove(final BrewImpact context, final boolean beneficial) {
        if (!beneficial && context.taglock()) {
            return cleanseRitual(context);
        }
        int changed = 0;
        int blocks = 0;
        for (LivingEntity target : context.targets()) {
            final int strength = context.strength();
            boolean affected = false;
            for (MobEffectInstance effect : List.copyOf(target.getActiveEffects())) {
                if (harmful(effect) != beneficial && curable(effect) && effect.getAmplifier() <= strength) {
                    affected |= target.removeEffect(effect.getEffect());
                }
            }
            for (BrewMarkerKind kind : BrewMarkerState.active(target)) {
                if (kind == BrewMarkerKind.POISON_TOAD || harmful(kind) == beneficial) {
                    continue;
                }
                final boolean disease = kind == BrewMarkerKind.SICKNESS || kind == BrewMarkerKind.DISEASE;
                if (disease && strength >= 2) {
                    if (strength >= 3) {
                        blocks += clearDisease(context, target.blockPosition());
                    }
                } else if (!curable(kind) || BrewMarkerState.strength(target, kind) > strength) {
                    continue;
                }
                BrewMarkerState.remove(target, kind);
                affected = true;
            }
            if (affected) {
                changed++;
            }
        }
        return new ImpactResult(changed, blocks, 0);
    }

    static double backlashChance(final int amplifier, final int strength) {
        return amplifier < strength ? 0.01 : amplifier == strength ? 0.25 : 0.75;
    }

    private static ImpactResult cleanseRitual(final BrewImpact context) {
        final ServerLevel level = context.level();
        final List<LivingEntity> targets = context.targets();
        int affected = 0;
        for (LivingEntity target : targets) {
            final List<MobEffectInstance> returning = new ArrayList<>();
            boolean changed = false;
            for (MobEffectInstance effect : List.copyOf(target.getActiveEffects())) {
                if (!harmful(effect) || !target.removeEffect(effect.getEffect())) {
                    continue;
                }
                changed = true;
                final int amplifier = effect.getAmplifier();
                if (level.getRandom().nextDouble() < backlashChance(amplifier, context.strength())) {
                    returning.add(new MobEffectInstance(effect.getEffect(), effect.getDuration(), Math.min(255, amplifier + 1)));
                }
            }
            boolean backlash = !returning.isEmpty();
            for (BrewMarkerKind kind : BrewMarkerState.active(target)) {
                if (!harmful(kind)) {
                    continue;
                }
                changed = true;
                final int amplifier = BrewMarkerState.strength(target, kind);
                if (level.getRandom().nextDouble() < backlashChance(amplifier, context.strength())) {
                    BrewMarkerState.strengthenDebuff(target, kind);
                    backlash = true;
                } else {
                    BrewMarkerState.remove(target, kind);
                }
            }
            returning.forEach(target::addEffect);
            if (changed) {
                affected++;
            }
            level.playSound(null, target.blockPosition(), backlash ? SoundEvents.ENDER_DRAGON_GROWL : SoundEvents.PLAYER_LEVELUP,
                SoundSource.PLAYERS, 1.0F, 1.0F);
            level.sendParticles(backlash
                    ? ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0xFF5A1E7D)
                    : SpellParticleOption.create(ParticleTypes.EFFECT, 0xFFFFFFFF, 1.0F),
                target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 16, 0.5, 1.0, 0.5, 0.0);
        }
        return new ImpactResult(affected, 0, targets.size());
    }

    private static int clearDisease(final BrewImpact context, final BlockPos center) {
        final ServerLevel level = context.level();
        final var disease = ModBlocks.ALL.get("disease").get();
        int changed = 0;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-9, -9, -9), center.offset(9, 9, 9))) {
            if (level.isLoaded(pos) && level.getBlockState(pos).is(disease)
                && MagicBlockProtection.mayReplace(level, pos, context.owner())
                && level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState())) {
                changed++;
            }
        }
        return changed;
    }
}
