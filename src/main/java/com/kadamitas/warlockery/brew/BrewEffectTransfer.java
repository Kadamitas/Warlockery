package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.brew.BrewRuntime.ImpactResult;
import java.util.List;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

final class BrewEffectTransfer {
    private BrewEffectTransfer() {
    }

    static ImpactResult extend(final BrewImpact c) {
        int affected = 0;
        for (LivingEntity target : c.targets()) {
            if (BrewMarkerState.isActive(target, BrewMarkerKind.QUEASY)) {
                target.addEffect(c.level().getRandom().nextInt(3) == 0
                    ? new MobEffectInstance(MobEffects.BLINDNESS, 2_400, 0, true, true)
                    : new MobEffectInstance(MobEffects.NAUSEA, 6_000, 0, true, true));
                affected++;
                continue;
            }
            final int bonus = (int) Math.ceil(3_600 * c.scale(target));
            if (bonus <= 0) {
                continue;
            }
            boolean changed = false;
            for (MobEffectInstance effect : List.copyOf(target.getActiveEffects())) {
                if (effect.isInfiniteDuration() || effect.getEffect().value().isInstantaneous()) {
                    continue;
                }
                final int ticks = extended(effect.getDuration(), bonus);
                target.addEffect(new MobEffectInstance(effect.getEffect(), ticks, effect.getAmplifier(),
                    effect.isAmbient(), effect.isVisible(), effect.showIcon()));
                changed = true;
            }
            for (BrewMarkerKind kind : BrewMarkerState.active(target)) {
                if (kind != BrewMarkerKind.POISON_TOAD) {
                    BrewMarkerState.apply(target, kind, extended(BrewMarkerState.remainingTicks(target, kind), bonus));
                    changed = true;
                }
            }
            if (changed) {
                BrewMarkerState.apply(target, BrewMarkerKind.QUEASY, 3_600 * Math.max(1, 4 - c.strength()), 0);
                affected++;
            }
        }
        return ImpactResult.entities(affected);
    }

    private static int extended(final int remaining, final int bonus) {
        return (int) Math.min(Integer.MAX_VALUE, (long) remaining + Math.min(remaining, bonus));
    }

    static ImpactResult steal(final BrewImpact c) {
        int affected = 0;
        for (LivingEntity recipient : c.targets()) {
            final int limit = (int) Math.ceil((1 + c.strength()) * 2 * c.scale(recipient));
            int transferred = 0;
            for (LivingEntity donor : nearby(c, recipient, 8 * (1 + c.strength()))) {
                if (transferred >= limit) {
                    break;
                }
                for (MobEffectInstance offered : List.copyOf(donor.getActiveEffects())) {
                    if (transferred >= limit) {
                        break;
                    }
                    if (BrewDispelRuntime.harmful(offered) || !BrewDispelRuntime.curable(offered)
                        || offered.getAmplifier() > c.strength()) {
                        continue;
                    }
                    final MobEffectInstance current = recipient.getEffect(offered.getEffect());
                    if (current != null && (current.getAmplifier() > offered.getAmplifier()
                        || !offered.isInfiniteDuration() && (current.isInfiniteDuration()
                        || current.getDuration() > offered.getDuration()))) {
                        continue;
                    }
                    recipient.addEffect(new MobEffectInstance(offered));
                    donor.removeEffect(offered.getEffect());
                    transferred++;
                }
                for (BrewMarkerKind kind : BrewMarkerState.active(donor)) {
                    if (transferred >= limit) {
                        break;
                    }
                    if (!BrewDispelRuntime.harmful(kind) && BrewDispelRuntime.curable(kind)
                        && BrewMarkerState.strength(donor, kind) <= c.strength()
                        && BrewMarkerState.strength(donor, kind) >= BrewMarkerState.strength(recipient, kind)
                        && BrewMarkerState.remainingTicks(donor, kind) >= BrewMarkerState.remainingTicks(recipient, kind)) {
                        copyMarker(donor, recipient, kind);
                        BrewMarkerState.remove(donor, kind);
                        transferred++;
                    }
                }
            }
            if (transferred > 0) {
                affected++;
            }
        }
        return ImpactResult.entities(affected);
    }

    static ImpactResult spread(final BrewImpact c) {
        int affected = 0;
        final int maximumRank = Math.max(1, c.strength() - 1);
        for (LivingEntity source : c.targets()) {
            final int limit = (int) Math.ceil((1 + c.strength()) * c.scale(source));
            final List<LivingEntity> recipients = nearby(c, source, 4 * (1 + c.strength()));
            int transferred = 0;
            for (MobEffectInstance effect : List.copyOf(source.getActiveEffects())) {
                if (transferred >= limit) {
                    break;
                }
                if (BrewDispelRuntime.harmful(effect) && BrewDispelRuntime.curable(effect)
                    && effect.getAmplifier() <= maximumRank) {
                    recipients.forEach(other -> other.addEffect(new MobEffectInstance(effect)));
                    source.removeEffect(effect.getEffect());
                    transferred++;
                }
            }
            for (BrewMarkerKind kind : BrewMarkerState.active(source)) {
                if (transferred >= limit) {
                    break;
                }
                if (BrewDispelRuntime.harmful(kind) && BrewDispelRuntime.curable(kind)
                    && BrewMarkerState.strength(source, kind) <= maximumRank) {
                    recipients.forEach(other -> copyMarker(source, other, kind));
                    BrewMarkerState.remove(source, kind);
                    transferred++;
                }
            }
            if (transferred > 0) {
                affected++;
            }
        }
        return ImpactResult.entities(affected);
    }

    private static List<LivingEntity> nearby(final BrewImpact c, final LivingEntity center, final int radius) {
        return c.level().getEntitiesOfClass(LivingEntity.class, center.getBoundingBox().inflate(radius),
            entity -> entity != center && entity.isAlive() && entity.distanceToSqr(center) < (double) radius * radius);
    }

    private static void copyMarker(final LivingEntity donor, final LivingEntity recipient, final BrewMarkerKind kind) {
        final int rank = BrewMarkerState.strength(donor, kind);
        final int ticks = BrewMarkerState.remainingTicks(donor, kind);
        final int currentRank = BrewMarkerState.strength(recipient, kind);
        if (rank > currentRank || rank == currentRank && ticks >= BrewMarkerState.remainingTicks(recipient, kind)) {
            BrewMarkerState.data(donor, kind).ifPresent(data ->
                BrewMarkerState.apply(recipient, kind, ticks, rank).merge(data.copy()));
        }
    }
}
