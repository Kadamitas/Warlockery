package com.kadamitas.warlockery.brew;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

final class BrewDefenses {
    private BrewDefenses() {
    }

    static void tick(final ServerLevel level, final LivingEntity target) {
        if (level.getGameTime() % 20 == 2 && BrewMarkerState.isActive(target, BrewMarkerKind.MOONSHINE)) {
            final int strength = BrewMarkerState.strength(target, BrewMarkerKind.MOONSHINE);
            if (strength > 0 && !target.hasEffect(MobEffects.NAUSEA)
                && !BrewMarkerState.isActive(target, BrewMarkerKind.STOUT_BELLY)
                && level.getRandom().nextInt(5 - Math.min(strength, 3)) == 0) {
                target.addEffect(new MobEffectInstance(MobEffects.NAUSEA, (6 + 2 * strength) * 20));
            }
        }
        if (BrewMarkerState.isActive(target, BrewMarkerKind.REFLECT_ARROWS)) {
            final double factor = -0.25 * (1 + BrewMarkerState.strength(target, BrewMarkerKind.REFLECT_ARROWS));
            for (Projectile projectile : level.getEntitiesOfClass(Projectile.class, target.getBoundingBox().inflate(2))) {
                if (projectile.getOwner() == target) {
                    continue;
                }
                final Vec3 velocity = projectile.getDeltaMovement();
                final double x = velocity.x * factor;
                // The vertical test runs after X reverses but before Z reverses.
                final double y = x > 0.0 || velocity.z > 0.0 ? velocity.y * factor : velocity.y;
                projectile.setDeltaMovement(x, y, velocity.z * factor);
                projectile.needsSync = true;
            }
        }
        if (BrewMarkerState.isActive(target, BrewMarkerKind.ATTRACT_ARROWS)) {
            final double radius = 3.0 * (1 + BrewMarkerState.strength(target, BrewMarkerKind.ATTRACT_ARROWS));
            for (Projectile projectile : level.getEntitiesOfClass(Projectile.class, target.getBoundingBox().inflate(radius))) {
                final int delay = projectile.getDeltaMovement().lengthSqr() > 0.25 ? 1 : 10;
                final Vec3 direction = target.position().add(0, target.getBbHeight() * 0.75, 0).subtract(projectile.position());
                if (projectile.tickCount >= delay && direction.horizontalDistanceSqr() >= 1.0E-14) {
                    projectile.shoot(direction.x, direction.y, direction.z, 1.0F, 1.0F);
                    projectile.needsSync = true;
                }
            }
        }
    }

    static float damage(final LivingEntity target, final DamageSource source, final float incoming) {
        if (incoming <= 0 || target.level().isClientSide()) {
            return incoming;
        }
        final float amount = source.is(DamageTypeTags.IS_FIRE)
            ? incoming * BrewGrowthActions.fireMultiplier(target) : incoming;
        final boolean melee = "player".equals(source.getMsgId()) || "mob".equals(source.getMsgId());
        if (target instanceof Player player && BrewMarkerState.isActive(player, BrewMarkerKind.MOONSHINE)
            && (melee || source.getEntity() instanceof LivingEntity) && player.getFoodData().getFoodLevel() > 0) {
            final int strength = BrewMarkerState.strength(player, BrewMarkerKind.MOONSHINE);
            final float cost = strength == 0 ? Math.max(amount * 2, 3) : Math.max(amount / strength, strength > 1 ? 1 : 2);
            final int food = player.getFoodData().getFoodLevel();
            player.getFoodData().eat(-Math.min(food, (int) Math.ceil(cost)), 2.0F);
            return 0.0F;
        }
        if (source.getEntity() instanceof LivingEntity attacker && attacker != target) {
            if (melee && BrewMarkerState.isActive(attacker, BrewMarkerKind.POISON_WEAPON)) {
                final int strength = BrewMarkerState.strength(attacker, BrewMarkerKind.POISON_WEAPON);
                target.addEffect(strength >= 3
                    ? new MobEffectInstance(MobEffects.WITHER, 400, 0)
                    : new MobEffectInstance(MobEffects.POISON, strength == 2 ? 300 : 100, Math.min(strength, 1)));
            }
            if (!source.is(DamageTypeTags.IS_PROJECTILE) && attacker.distanceToSqr(target) < 9.0
                && BrewMarkerState.isActive(target, BrewMarkerKind.REPEL_ATTACKER)) {
                final int strength = BrewMarkerState.strength(target, BrewMarkerKind.REPEL_ATTACKER);
                final double factor = 1 + strength * 0.75;
                final Vec3 outward = attacker.position().subtract(target.position()).normalize();
                attacker.setDeltaMovement(outward.x * factor, Math.max(outward.y, 0.5 + strength * 0.2), outward.z * factor);
                attacker.syncVelocity = true;
            }
        }
        BrewVitality.onDamage(target, amount);
        return BrewAdvancedActions.damage(target, source, amount);
    }
}
