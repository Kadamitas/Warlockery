package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.vampire.VampireCourtEntity;
import com.kadamitas.warlockery.fabric.event.LivingDamageContext;
import com.kadamitas.warlockery.transformation.VampireProgressionRules;
import com.kadamitas.warlockery.transformation.WerewolfProgressionRules;
import com.kadamitas.warlockery.world.VillageAssaultRules.AssaultKind;
import java.util.Set;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

final class VillageAssaultPowers {
    private VillageAssaultPowers() {
    }

    static void apply(final Mob raider, final AssaultKind kind, final int wave) {
        final var profile = VillageAssaultRules.npcPowers(kind, wave);
        if (kind == AssaultKind.VAMPIRE) {
            applyVampirePowers(raider, profile.vampireAbilities());
        } else if (kind == AssaultKind.WEREWOLF) {
            applyWerewolfPowers(raider, profile.werewolfAbilities());
        }
    }

    private static boolean isVampireLeader(final Mob raider) {
        return WarlockeryEntityData.get(raider).getBooleanOr(VillageAssaultRuntime.ASSAULT_LEADER, false)
            && raider instanceof VampireCourtEntity court
            && court.creatureKind() == ArcaneCreature.CreatureKind.VAMPIRE;
    }

    private static void applyVampirePowers(final Mob raider, final Set<VampireProgressionRules.Ability> powers) {
        final boolean leader = isVampireLeader(raider);
        if (leader && powers.contains(VampireProgressionRules.Ability.POISON_AND_DISEASE_IMMUNITY)) {
            clearAilments(raider);
        }
        if (powers.contains(VampireProgressionRules.Ability.SPEED)) {
            raider.addEffect(new MobEffectInstance(MobEffects.SPEED, 60, 1, false, false));
        }
        if (powers.contains(VampireProgressionRules.Ability.SUPERNATURAL_RESILIENCE)) {
            raider.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 0, false, false));
        }
        if (!leader) {
            return;
        }
        if (powers.contains(VampireProgressionRules.Ability.RESIST_SUN)) {
            raider.clearFire();
        }
        if (powers.contains(VampireProgressionRules.Ability.NIGHT_VISION)) {
            raider.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 240, 0, false, false));
        }
        if (powers.contains(VampireProgressionRules.Ability.TRANSFIX)
            && raider.getTarget() != null && raider.distanceToSqr(raider.getTarget()) < 36.0) {
            raider.getTarget().addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 45, 1));
        }
        if (powers.contains(VampireProgressionRules.Ability.MESMERIZE)
            && raider.getTarget() != null && raider.distanceToSqr(raider.getTarget()) < 64.0) {
            raider.getTarget().addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 1));
        }
        if (powers.contains(VampireProgressionRules.Ability.TELEPORT)
            && raider.getTarget() != null
            && raider.tickCount % 100 == Math.floorMod(raider.getId(), 100)
            && raider.distanceToSqr(raider.getTarget()) > 36.0) {
            final Vec3 target = raider.getTarget().position();
            raider.randomTeleport(
                target.x + raider.getRandom().nextIntBetweenInclusive(-3, 3),
                target.y,
                target.z + raider.getRandom().nextIntBetweenInclusive(-3, 3),
                true, com.kadamitas.warlockery.util.BlockSupport.NO_ADDITIONAL_TELEPORT_AVOIDANCE
            );
        }
        if (powers.contains(VampireProgressionRules.Ability.BAT_SWARM)
            && raider.getTarget() != null && raider.distanceToSqr(raider.getTarget()) < 100.0) {
            raider.getTarget().addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0));
        }
    }

    private static void applyWerewolfPowers(final Mob raider, final Set<WerewolfProgressionRules.Ability> powers) {
        if (powers.contains(WerewolfProgressionRules.Ability.POISON_AND_DISEASE_IMMUNITY)) {
            clearAilments(raider);
        }
        if (powers.contains(WerewolfProgressionRules.Ability.SUPERNATURAL_RESILIENCE)) {
            raider.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 0, false, false));
        }
        if (powers.contains(WerewolfProgressionRules.Ability.FEAST)) {
            raider.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0, false, false));
        }
        if (powers.contains(WerewolfProgressionRules.Ability.CHARGE_ATTACK)) {
            raider.addEffect(new MobEffectInstance(MobEffects.SPEED, 60, 1, false, false));
        }
        if (powers.contains(WerewolfProgressionRules.Ability.PACK_HOWL)) {
            raider.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 60, 0, false, false));
        }
        if (powers.contains(WerewolfProgressionRules.Ability.ARMOR_RENDING)
            && raider.getTarget() != null && raider.distanceToSqr(raider.getTarget()) < 16.0) {
            raider.getTarget().addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0));
        }
        if (powers.contains(WerewolfProgressionRules.Ability.STUN_HOWL)
            && raider.getTarget() != null
            && raider.tickCount % 100 == Math.floorMod(raider.getId(), 100)) {
            raider.getTarget().addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 3));
        }
    }

    private static void clearAilments(final Mob raider) {
        raider.removeEffect(MobEffects.POISON);
        raider.removeEffect(MobEffects.NAUSEA);
        raider.removeEffect(MobEffects.HUNGER);
    }

    static void applyAttack(
        final LivingDamageContext event,
        final Mob raider,
        final AssaultKind kind
    ) {
        final int wave = Math.clamp(WarlockeryEntityData.get(raider).getIntOr(VillageAssaultRuntime.ASSAULT_WAVE, 1), 1,
            VillageAssaultRules.WAVE_COUNT);
        final var profile = VillageAssaultRules.npcPowers(kind, wave);
        if (kind == AssaultKind.VAMPIRE
            && isVampireLeader(raider)
            && profile.vampireAbilities().contains(VampireProgressionRules.Ability.KNOCKBACK)) {
            final Vec3 push = event.getEntity().position().subtract(raider.position()).multiply(1.0, 0.0, 1.0);
            if (push.lengthSqr() > 1.0E-4) {
                final Vec3 normalized = push.normalize().scale(0.65);
                event.getEntity().push(normalized.x, 0.2, normalized.z);
            }
        }
        if (kind == AssaultKind.WEREWOLF
            && profile.werewolfAbilities().contains(WerewolfProgressionRules.Ability.ARMOR_RENDING)) {
            event.setAmount(event.getAmount() * 1.25F);
        }
        if (kind == AssaultKind.WEREWOLF
            && profile.werewolfAbilities().contains(WerewolfProgressionRules.Ability.CHARGE_ATTACK)
            && raider.getDeltaMovement().horizontalDistanceSqr() > 0.12) {
            event.setAmount(event.getAmount() + 2.0F);
        }
    }
}
