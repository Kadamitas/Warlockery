package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.brew.BrewRuntime.ImpactResult;
import com.kadamitas.warlockery.brew.BrewTargeting.Target;
import com.kadamitas.warlockery.entity.lycan.WerewolfEntity;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.registry.ModEffects;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.phys.Vec3;

final class BrewEntityRuntime {
    private BrewEntityRuntime() {
    }

    static ImpactResult moveRadially(final BrewImpact context, final boolean inward) {
        final List<LivingEntity> entities = context.targets();
        entities.forEach(entity -> moveRadially(entity, context.center(), context.potency(), inward));
        return ImpactResult.entities(entities.size());
    }

    private static void moveRadially(
        final LivingEntity entity,
        final Vec3 center,
        final float potency,
        final boolean inward
    ) {
        entity.addDeltaMovement(BrewRules.radialVelocity(center, entity.position(), potency, inward));
        entity.syncVelocity = true;
    }

    static ImpactResult lift(final BrewImpact context) {
        final List<LivingEntity> entities = context.targets();
        entities.forEach(entity -> {
            entity.addDeltaMovement(new Vec3(0.0, Math.clamp(context.potency(), 0.25F, 2.0F), 0.0));
            entity.resetFallDistance();
            entity.syncVelocity = true;
        });
        return ImpactResult.entities(entities.size());
    }

    static ImpactResult attractAnimals(final BrewImpact context) {
        final List<Animal> animals = context.targets(Animal.class);
        animals.forEach(animal -> animal.getNavigation().moveTo(
            context.center().x, context.center().y, context.center().z, 1.0 + context.potency() * 0.25
        ));
        return ImpactResult.entities(animals.size());
    }

    static ImpactResult repelAnimals(final BrewImpact context) {
        final List<Animal> animals = context.targets(Animal.class);
        animals.forEach(animal -> {
            animal.getNavigation().stop();
            moveRadially(animal, context.center(), context.potency(), false);
        });
        return ImpactResult.entities(animals.size());
    }

    static ImpactResult fear(final BrewImpact context) {
        final List<LivingEntity> entities = context.targets().stream()
            .filter(context::canAffectOwner)
            .toList();
        entities.forEach(entity -> {
            if (entity instanceof Mob mob) {
                mob.getNavigation().stop();
            }
            BrewMarkerState.setOrigin(entity, BrewMarkerKind.FEAR, context.blockCenter());
            moveRadially(entity, context.center(), context.potency(), false);
        });
        return ImpactResult.entities(entities.size());
    }

    static ImpactResult pullToOwner(final BrewImpact context) {
        final Vec3 destination = context.owner() == null ? context.center() : context.owner().position();
        final List<LivingEntity> entities = context.targets().stream()
            .filter(context::canAffectOwner)
            .toList();
        entities.forEach(entity -> moveRadially(entity, destination, context.potency(), true));
        return ImpactResult.entities(entities.size());
    }

    static ImpactResult reveal(final BrewImpact context) {
        final int changed = (int) context.targets().stream().filter(entity ->
            entity.isInvisible() || entity.hasEffect(MobEffects.INVISIBILITY)
        ).peek(entity -> {
            entity.setInvisible(false);
            entity.removeEffect(MobEffects.INVISIBILITY);
            entity.addEffect(new MobEffectInstance(MobEffects.GLOWING, 300));
        }).count();
        return ImpactResult.entities(changed);
    }

    static ImpactResult removeEffects(final BrewImpact context, final boolean beneficial) {
        final int changed = (int) context.targets().stream().filter(entity -> {
            final List<MobEffectInstance> removed = entity.getActiveEffects().stream()
                .filter(effect -> BrewRules.shouldRemoveEffect(
                    effect.getEffect().value().isBeneficial(), beneficial
                ))
                .toList();
            removed.forEach(effect -> entity.removeEffect(effect.getEffect()));
            return !removed.isEmpty();
        }).count();
        return ImpactResult.entities(changed);
    }

    static ImpactResult removeNausea(final BrewImpact context) {
        final int changed = (int) context.targets().stream()
            .filter(entity -> entity.removeEffect(MobEffects.NAUSEA))
            .count();
        return ImpactResult.entities(changed);
    }

    static ImpactResult harm(final BrewImpact context, final Predicate<LivingEntity> matches) {
        final List<LivingEntity> entities = context.targets().stream().filter(matches).toList();
        entities.forEach(entity -> entity.hurtServer(
            context.level(),
            context.directSource() != null && context.owner() != null
                ? context.level().damageSources().indirectMagic(context.directSource(), context.owner())
                : context.level().damageSources().magic(),
            12.0F * context.potency()
        ));
        return ImpactResult.entities(entities.size());
    }

    static ImpactResult harmWerewolves(final BrewImpact context) {
        final List<LivingEntity> entities = context.targets().stream()
            .filter(entity -> BrewTargeting.matches(entity, Target.WEREWOLF))
            .toList();
        entities.forEach(entity -> entity.hurtServer(
            context.level(),
            WerewolfEntity.harmWerewolvesSource(
                context.level(), context.directSource(), context.owner()
            ),
            10.0F * context.potency()
        ));
        return ImpactResult.entities(entities.size());
    }

    static ImpactResult weakenVampires(final BrewImpact context) {
        final List<LivingEntity> entities = context.targets().stream()
            .filter(entity -> BrewTargeting.matches(entity, Target.VAMPIRE))
            .toList();
        entities.forEach(entity -> entity.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 1_200, 2)));
        return ImpactResult.entities(entities.size());
    }

    static ImpactResult buffUndead(final BrewImpact context) {
        if (!(context.owner() instanceof LivingEntity owner)) {
            return ImpactResult.ZERO;
        }
        final List<LivingEntity> entities = context.targets().stream()
            .filter(entity -> entity.typeHolder().is(EntityTypeTags.UNDEAD))
            .filter(entity -> entity == owner || CreatureBehaviorState.isOwnedBy(entity, owner.getUUID()))
            .toList();
        entities.forEach(entity -> {
            entity.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 1_200, 1));
            entity.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 1_200, 0));
            entity.addEffect(new MobEffectInstance(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(
                ModEffects.UNDEAD_MENDING.get()), 600, 0));
        });
        return ImpactResult.entities(entities.size());
    }

    static ImpactResult curseUndead(final BrewImpact context) {
        final List<LivingEntity> entities = context.targets().stream()
            .filter(entity -> entity.typeHolder().is(EntityTypeTags.UNDEAD))
            .toList();
        entities.forEach(entity -> {
            entity.igniteForSeconds(30.0F * context.potency());
            entity.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 1_200, 1));
        });
        return ImpactResult.entities(entities.size());
    }

    static ImpactResult moonlight(final BrewImpact context) {
        final List<LivingEntity> entities = context.targets().stream()
            .filter(entity -> BrewRules.isMoonlit(
                context.level().canSeeSky(entity.blockPosition()),
                context.level().getMoonBrightness(entity.blockPosition())
            ))
            .toList();
        entities.forEach(entity -> {
            final int amplifier = context.level().getMoonBrightness(entity.blockPosition()) > 0.75F ? 1 : 0;
            entity.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 2_400, 0));
            entity.addEffect(new MobEffectInstance(MobEffects.LUCK, 2_400, amplifier));
            entity.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 600, amplifier));
        });
        return ImpactResult.entities(entities.size());
    }
}
