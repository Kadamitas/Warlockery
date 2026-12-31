package com.kadamitas.warlockery.entity;

import com.kadamitas.warlockery.entity.familiar.AnimalFamiliarMob;
import com.kadamitas.warlockery.entity.familiar.FamiliarBondRules;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronRules;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronEntity;
import com.kadamitas.warlockery.entity.guardian.EldritchWatcherEntity;
import com.kadamitas.warlockery.entity.guardian.UmbralSigilEntity;
import com.kadamitas.warlockery.entity.illusion.MimicEntity;
import com.kadamitas.warlockery.entity.lycan.HunterBoltItem;
import com.kadamitas.warlockery.entity.lycan.WerewolfEntity;
import com.kadamitas.warlockery.entity.lycan.WerewolfHunterEntity;
import com.kadamitas.warlockery.entity.undead.DeathRules;
import com.kadamitas.warlockery.magic.MagicPathState;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.transformation.SupernaturalForm;
import com.kadamitas.warlockery.transformation.SupernaturalState;
import com.kadamitas.warlockery.world.VillageGuardRuntime;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

public final class CreatureCombat {
    private CreatureCombat() {
    }

    public static void handleDamage(final LivingDamageEvent.Pre event) {
        if (event.getNewDamage() <= 0.0F) {
            return;
        }
        final ItemStack projectile = event.getSource().getDirectEntity() instanceof AbstractArrow arrow
            ? arrow.getPickupItemStackOrigin() : ItemStack.EMPTY;
        final ItemStack weapon = event.getSource().getWeaponItem();
        final boolean silver = projectile.is(WarlockeryTags.Items.SILVER_PROJECTILES)
            || weapon != null && weapon.is(WarlockeryTags.Items.SILVER_WEAPONS)
            || (
                event.getSource().getEntity() != null
                    && VillageGuardRuntime.isHobgoblinSettlementGuard(event.getSource().getEntity())
            );
        final boolean hunterShot = event.getSource().getEntity() instanceof WerewolfHunterEntity
            && projectile.getItem() instanceof HunterBoltItem;
        final boolean wooden = projectile.is(ModItems.ALL.get("ingredient_bolt_stake").get())
            || projectile.is(ModItems.ALL.get("ingredient_bolt_anti_magic").get())
            || weapon != null && weapon.is(ModItems.ALL.get("thorn_spear").get());
        final boolean holy = projectile.is(ModItems.ALL.get("ingredient_bolt_holy").get());

        final boolean silverWeapon = projectile.is(ModItems.ALL.get("ingredient_bolt_silver").get())
            || weapon != null && weapon.is(ModItems.ALL.get("silversword").get());
        if ((hunterShot || silverWeapon) && silver && isWerewolfTarget(event.getEntity())) {
            event.setNewDamage(HunterBoltItem.silverDamage(event.getEntity(), event.getNewDamage()));
        } else if (holy && HunterBoltItem.holyWeakness(event.getEntity())) {
            final float damage = event.getNewDamage();
            // The legacy bolt rounds its raw damage down. Keep fractional damage after modern armor.
            final float consecrated = damage == (int) damage ? (int) (damage * 1.5F) : damage * 1.5F;
            event.setNewDamage(event.getEntity() instanceof ArcaneCreature creature
                && creature.creatureKind() == ArcaneCreature.CreatureKind.DEATH
                ? DeathRules.capIncoming(consecrated) : consecrated);
        } else if (event.getEntity() instanceof ArcaneCreature creature) {
            event.setNewDamage(adjustedDamage(
                creature.creatureKind(),
                event.getNewDamage(),
                silver,
                wooden,
                holy,
                creature instanceof SpiritMob || creature instanceof EldritchWatcherEntity
                    || creature instanceof UmbralSigilEntity,
                isWerewolfTarget(event.getEntity()),
                WerewolfEntity.isHarmWerewolves(event.getSource())
            ));
            applyPairedPatronProtection(event, creature.creatureKind());
        } else if (silver && isWerewolfTarget(event.getEntity())) {
            event.setNewDamage(event.getNewDamage() * 2.0F);
        }
        if (isNullifyingHunterShot(event)) {
            event.getEntity().getActiveEffects().stream()
                .map(effect -> effect.getEffect())
                .filter(effect -> !persistsThroughNullification(effect) && effect != MobEffects.NAUSEA)
                .toList()
                .forEach(event.getEntity()::removeEffect);
            if (event.getEntity() instanceof Player target) {
                MagicPathState.active(target).forEach(path -> {
                    final int reserve = MagicPathState.reserve(target, path);
                    final int cost = Math.min(reserve, Math.max(1, MagicPathState.maximumReserve(target, path) / 2));
                    if (cost > 0) MagicPathState.spend(target, path, cost);
                });
            }
        }
        final ItemStack meleeWeapon = event.getSource().getWeaponItem();
        if (meleeWeapon != null
            && meleeWeapon.is(ModItems.ALL.get("ingredient_stake").get())
            && isVampireTarget(event.getEntity())
            && com.kadamitas.warlockery.block.CoffinRest.isResting(event.getEntity())) {
            event.setNewDamage(Math.max(event.getNewDamage(), event.getEntity().getMaxHealth() * 100.0F));
        }
        transferDamageToFamiliar(event);
    }

    public static float adjustedDamage(
        final ArcaneCreature.CreatureKind kind,
        final float baseDamage,
        final boolean silver,
        final boolean wooden,
        final boolean holy,
        final boolean spirit
    ) {
        return adjustedDamage(kind, baseDamage, silver, wooden, holy, spirit, isWerewolfKind(kind), false);
    }

    public static float adjustedDamage(
        final ArcaneCreature.CreatureKind kind,
        final float baseDamage,
        final boolean silver,
        final boolean wooden,
        final boolean holy,
        final boolean spirit,
        final boolean werewolfTarget,
        final boolean antiWerewolfTyped
    ) {
        final boolean silverWeakness = silver && werewolfTarget;
        final boolean woodenWeakness = wooden && kind.isWoodenVulnerable();
        final boolean consecratedWeakness = holy
            && (kind.isUndead() || kind.isDemonic() || spirit
                || kind == ArcaneCreature.CreatureKind.HEX_BAT);
        final boolean typedBypass = antiWerewolfTyped && werewolfTarget;
        float damage = kind.isSupernatural()
            && !silverWeakness && !woodenWeakness && !consecratedWeakness && !typedBypass
            ? Math.max(0.25F, baseDamage * 0.15F)
            : baseDamage;
        if (silverWeakness) damage *= 2.0F;
        if (woodenWeakness) damage *= 2.0F;
        if (consecratedWeakness) damage *= 1.5F;
        return kind == ArcaneCreature.CreatureKind.DEATH ? DeathRules.capIncoming(damage) : damage;
    }

    public static boolean isNullifyingHunterShot(final LivingDamageEvent.Pre event) {
        return isNullifyingHunterShot(event.getSource());
    }

    public static boolean isNullifyingHunterShot(final DamageSource source) {
        return source.getDirectEntity() instanceof AbstractArrow arrow
            && arrow.getPickupItemStackOrigin().is(ModItems.ALL.get("ingredient_bolt_anti_magic").get())
            && (source.getEntity() instanceof WerewolfHunterEntity
                || arrow.entityTags().contains(HunterBoltItem.POWERED)
                || source.getEntity() instanceof MimicEntity mirror && mirror.isMirrorGuardian());
    }

    static boolean persistsThroughNullification(final Holder<MobEffect> effect) {
        return effect == MobEffects.POISON || effect == MobEffects.WITHER;
    }

    public static boolean isWerewolfTarget(final LivingEntity target) {
        return target.typeHolder().is(WarlockeryTags.EntityTypes.WEREWOLVES)
            || target instanceof MimicEntity mirror && mirror.reflectsWolfman()
            || target instanceof Player player && SupernaturalState.getForm(player) == SupernaturalForm.WEREWOLF
            || target instanceof ArcaneCreature creature && isWerewolfKind(creature.creatureKind());
    }

    public static boolean isVampireTarget(final LivingEntity target) {
        return target.typeHolder().is(WarlockeryTags.EntityTypes.VAMPIRES)
            || target instanceof MimicEntity mirror && mirror.reflectsVampire()
            || target instanceof Player player && SupernaturalState.getForm(player) == SupernaturalForm.VAMPIRE
            || target instanceof ArcaneCreature creature && creature.creatureKind().isVampiric();
    }

    public static void capDeathDamage(final LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof ArcaneCreature creature
            && creature.creatureKind() == ArcaneCreature.CreatureKind.DEATH) {
            event.setNewDamage(DeathRules.capIncoming(event.getNewDamage()));
        }
    }

    private static boolean isWerewolfKind(final ArcaneCreature.CreatureKind kind) {
        return kind == ArcaneCreature.CreatureKind.WEREWOLF || kind == ArcaneCreature.CreatureKind.LYCAN_VILLAGER;
    }

    public static boolean isSilverDamage(final LivingDamageEvent.Pre event) {
        final ItemStack projectile = event.getSource().getDirectEntity() instanceof AbstractArrow arrow
            ? arrow.getPickupItemStackOrigin() : ItemStack.EMPTY;
        final ItemStack weapon = event.getSource().getWeaponItem();
        return projectile.is(WarlockeryTags.Items.SILVER_PROJECTILES)
            || weapon != null && weapon.is(WarlockeryTags.Items.SILVER_WEAPONS);
    }

    private static void applyPairedPatronProtection(
        final LivingDamageEvent.Pre event,
        final ArcaneCreature.CreatureKind kind
    ) {
        // The F12 ward stance is the complete protection model for the dedicated patron bodies,
        // so the 1.4 symmetric reduction must not compose with it: nobody chose the combined
        // number. The guard is deliberately the narrowest available, an exact instanceof against
        // the F12 body contract, so a patron that is still the shared 1.4 body keeps 1.4
        // behaviour exactly and nothing outside this one family is touched.
        if (event.getEntity() instanceof GoblinPatronEntity) {
            return;
        }
        final var counterpart = GoblinPatronRules.counterpart(kind);
        if (counterpart.isEmpty() || !(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        final double distanceSquared = level.getEntitiesOfClass(
            LivingEntity.class,
            event.getEntity().getBoundingBox().inflate(16.0),
            candidate -> candidate != event.getEntity()
                && candidate instanceof ArcaneCreature arcane
                && arcane.creatureKind() == counterpart.orElseThrow()
        ).stream().mapToDouble(event.getEntity()::distanceToSqr).min().orElse(Double.POSITIVE_INFINITY);
        event.setNewDamage(event.getNewDamage() * GoblinPatronRules.pairedDamageMultiplier(distanceSquared));
    }

    private static void transferDamageToFamiliar(final LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof Player player)
            || !(player.level() instanceof ServerLevel playerLevel)
            || event.getNewDamage() <= 0.0F) {
            return;
        }
        final ActiveFamiliarData bonds = ActiveFamiliarData.get(playerLevel);
        if (!bonds.hasBond(player.getUUID())) {
            return;
        }
        // The bond still absorbs its distant share while the familiar is unloaded or dismissed.
        final var familiar = bonds.loaded(playerLevel, player.getUUID());
        final double distanceSquared = familiar.map(player::distanceToSqr).orElse(Double.POSITIVE_INFINITY);
        final float transferred = event.getNewDamage() * FamiliarBondRules.transferredDamageFraction(distanceSquared);
        event.setNewDamage(event.getNewDamage() - transferred);
        if (transferred >= 1.0F && familiar.orElse(null) instanceof AnimalFamiliarMob body) {
            body.shareOwnerDamage(event.getSource(), transferred);
        }
    }
}
