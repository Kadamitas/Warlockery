package com.kadamitas.warlockery.entity.behavior;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.behavior.CreatureBehavior.Feature;
import com.kadamitas.warlockery.entity.coven.CircleMageEntity;
import com.kadamitas.warlockery.entity.coven.CircleMageRecruitment;
import com.kadamitas.warlockery.entity.familiar.FamiliarDelivery;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronRules;
import com.kadamitas.warlockery.entity.infernal.HellhoundEntity;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyEntity;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyRuntime;
import com.kadamitas.warlockery.entity.undead.DeathRuntime;
import com.kadamitas.warlockery.entity.wildlife.MinedrakeCombat;
import com.kadamitas.warlockery.item.WaystoneItem;
import com.kadamitas.warlockery.item.WaystoneState;
import com.kadamitas.warlockery.item.divination.BeastSpeechCharmItem;
import com.kadamitas.warlockery.magic.ImpContractRuntime;
import com.kadamitas.warlockery.magic.NymphFrost;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.transformation.SupernaturalForm;
import com.kadamitas.warlockery.transformation.SupernaturalState;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

public final class CreatureBehaviorRuntime {
    private static final ThreadLocal<Boolean> APPLYING_THORNS = ThreadLocal.withInitial(() -> false);
    private static final List<EquipmentSlot> ARMOR_SLOTS = List.of(
        EquipmentSlot.HEAD,
        EquipmentSlot.CHEST,
        EquipmentSlot.LEGS,
        EquipmentSlot.FEET
    );
    private static final List<HexPulse> HEDGE_CRONE_PULSES = List.of(
        new HexPulse(MobEffects.POISON, 120, 0),
        new HexPulse(MobEffects.SLOWNESS, 160, 1),
        new HexPulse(MobEffects.WEAKNESS, 160, 1),
        new HexPulse(MobEffects.BLINDNESS, 80, 0)
    );

    private CreatureBehaviorRuntime() {
    }

    public static void tick(
        final Mob creature,
        final ServerLevel level,
        final CreatureBehavior profile
    ) {
        tickBoundCompanion(creature, level, profile);
        if (!profile.pulseDue(creature)) {
            return;
        }
        switch (profile.kind()) {
            case HEDGE_CRONE -> tickHedgeCrone(creature);
            case DEATH -> creature.heal(1.0F);
            case FORGEWARDEN -> tickGoblinAura(creature, level, true);
            case ABYSSAL_REGENT -> InfernalHierarchyRuntime.tickAbyssalTorment(creature, level);
            case SPECTRE -> pulseFear(creature);
            case STONEBROKER -> tickStonebroker(creature, level);

            case POLTERGEIST -> tickPoltergeist(creature, level);
            case EMBERHORN_ARCHFIEND -> InfernalHierarchyRuntime.tickCauldronAura(creature, level);
            case FAMILIAR -> tickOreGuidance(creature, level);
            case VAMPIRE, BLOOD_THRALL, NAAMAH -> tickSunlightWeakness(creature, level);
            default -> {
            }
        }
    }

    public static InteractionResult interact(
        final Mob creature,
        final Player player,
        final InteractionHand hand,
        final CreatureBehavior profile
    ) {
        final ItemStack held = player.getItemInHand(hand);
        final boolean courier = profile.kind() == CreatureKind.OWL || profile.kind() == CreatureKind.STORM_SIMIAN;
        if (!(creature.level() instanceof ServerLevel level)) {
            // Consume the click locally too. A second use packet could throw the parcel
            // or teleport the sender immediately after the server dispatches the courier.
            return courier && !held.isEmpty() ? InteractionResult.SUCCESS : InteractionResult.PASS;
        }
        if (courier) {
            final var result = FamiliarDelivery.interact(creature, level, player, hand);
            if (result != null) return result;
        }
        return switch (profile.kind()) {
            case BANSHEE -> empowerBanshee(creature, player, held);
            case PALE_STEED, NIGHTMARE -> interactMount(creature, player, held, profile);
            case CIRCLE_MAGE -> creature instanceof CircleMageEntity mage
                ? CircleMageRecruitment.interact(mage, level, player, held) : InteractionResult.PASS;
            case DEMON -> barterWithDemon(creature, player, held, profile);
            case HELLHOUND -> cureHellhound(creature, level, player, held);
            case CAT, LOST_SOUL, OWL, SPIRIT, TOAD -> bindCompanion(creature, player, held, profile);
            case IMP -> ImpContractRuntime.interact(creature, player, held, profile);
            case STORM_SIMIAN -> interactStormSimian(creature, level, player, held, profile);
            case FORGEWARDEN, DREAMROOT, STONEBROKER ->
                empowerWithHeart(creature, player, held, profile);
            case NAAMAH -> interactNaamah(creature, player, hand, profile);

            case FAMILIAR -> interactSpectralFamiliar(creature, player, held, profile);
            default -> InteractionResult.PASS;
        };
    }

    public static boolean canAttack(
        final Mob creature,
        final LivingEntity target,
        final CreatureBehavior profile
    ) {
        final Optional<UUID> owner = CreatureBehaviorState.owner(creature);
        if (owner.filter(target.getUUID()::equals).isPresent()) {
            return false;
        }
        if (target instanceof Mob other
            && owner.isPresent()
            && CreatureBehaviorState.owner(other).equals(owner)) {
            return false;
        }
        if (profile.has(Feature.DEATH_DISGUISE)
            && target instanceof Player player
            && DeathRuntime.isComplete(player)) {
            return false;
        }
        if (profile.kind() == CreatureKind.DEMON
            && target instanceof Player player
            && BeastSpeechCharmItem.pacifiesDemon(player, creature)) {
            return false;
        }
        if (creature instanceof InfernalHierarchyEntity hierarchy) {
            return InfernalHierarchyRuntime.restraintAllows(hierarchy, target);
        }
        return !profile.has(Feature.PASSIVE_UNTIL_HURT) || creature.getLastHurtByMob() == target;
    }

    public static void afterAttack(
        final Mob creature,
        final ServerLevel level,
        final Entity target,
        final CreatureBehavior profile
    ) {
        if (!(target instanceof LivingEntity living)) {
            return;
        }
        if (profile.has(Feature.FROST_MELEE)) NymphFrost.chill(living, 40, 0);
        if (profile.has(Feature.FIRE_MELEE)
            && !(creature instanceof HellhoundEntity hound && hound.isTameSeawolf())) {
            living.igniteForSeconds(4.0F);
        }
        if (profile.kind() == CreatureKind.FORGEWARDEN) {
            final float bonus = GoblinPatronRules.pairedAttackBonus(nearestPatronDistanceSquared(creature, level));
            if (bonus > 0.0F) {
                living.push(0.0, 0.45, 0.0);
            }
        }
        if (profile.has(Feature.BLOOD_DRAIN)) {
            creature.heal(3.0F + CreatureBehaviorState.empowerment(creature));
            living.addEffect(new MobEffectInstance(MobEffects.HUNGER, 120, 1));
        }
        if (profile.has(Feature.SOUL_REAP)) {
            living.addEffect(new MobEffectInstance(MobEffects.WITHER, 120, 1));
        }
        if (profile.has(Feature.TORMENT_BANISHMENT)) {
            final double x = living.getX() + level.getRandom().nextIntBetweenInclusive(-8, 8);
            final double z = living.getZ() + level.getRandom().nextIntBetweenInclusive(-8, 8);
            // The Darkness rider applies only after the displacement actually succeeded. randomTeleport
            // validates the destination footprint itself and returns false while leaving the victim at
            // the original position, so a rejected displacement adds no rider at all.
            if (living.randomTeleport(x, living.getY(), z, true, com.kadamitas.warlockery.util.BlockSupport.NO_ADDITIONAL_TELEPORT_AVOIDANCE)) {
                living.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 160, 0));
            }
        }
        if (profile.has(Feature.ROOTED_DRAIN)) {
            living.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 0));
            creature.heal(2.0F);
        }

        if (profile.has(Feature.SAFE_BLAST)) {
            MinedrakeCombat.detonate(creature, level);
        }
    }

    public static float attackDamageBonus(
        final Mob creature,
        final ServerLevel level,
        final CreatureBehavior profile
    ) {
        return profile.kind() == CreatureKind.FORGEWARDEN
            ? GoblinPatronRules.pairedAttackBonus(nearestPatronDistanceSquared(creature, level))
            : 0.0F;
    }

    public static void afterHurt(
        final Mob creature,
        final ServerLevel level,
        final DamageSource source,
        final float amount,
        final CreatureBehavior profile
    ) {
        if (profile.has(Feature.THORN_RETALIATION)
            && !APPLYING_THORNS.get()
            && source.getEntity() instanceof LivingEntity attacker
            && attacker != creature) {
            APPLYING_THORNS.set(true);
            try {
                attacker.hurtServer(
                    level,
                    creature.damageSources().thorns(creature),
                    Math.min(6.0F, 2.0F + amount * 0.25F)
                );
            } finally {
                APPLYING_THORNS.set(false);
            }
        }
        if (profile.has(Feature.PHASED) && amount >= 2.0F) {
            creature.randomTeleport(
                creature.getX() + level.getRandom().nextIntBetweenInclusive(-4, 4),
                creature.getY() + level.getRandom().nextIntBetweenInclusive(-2, 2),
                creature.getZ() + level.getRandom().nextIntBetweenInclusive(-4, 4), true, com.kadamitas.warlockery.util.BlockSupport.NO_ADDITIONAL_TELEPORT_AVOIDANCE);
        }
        if (profile.has(Feature.SAFE_BLAST)) {
            MinedrakeCombat.detonate(creature, level);
        }
    }

    private static InteractionResult empowerBanshee(
        final Mob creature,
        final Player player,
        final ItemStack held
    ) {
        if (!held.is(WarlockeryTags.Items.BANSHEE_EMPOWERMENT)) {
            return InteractionResult.PASS;
        }
        final CreatureBehaviorState.EmpowermentResult result = CreatureBehaviorState.empower(creature, 1);
        if (!result.changed()) {
            send(player, "message.warlockery.creature.empowerment_full", creature.getDisplayName());
            return InteractionResult.FAIL;
        }
        increaseAttributes(creature, 6.0, 0.0);
        consumeOne(player, held);
        send(player, "message.warlockery.creature.empowered", creature.getDisplayName(), result.after());
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult interactMount(
        final Mob creature,
        final Player player,
        final ItemStack held,
        final CreatureBehavior profile
    ) {
        final Optional<UUID> owner = CreatureBehaviorState.owner(creature);
        if (owner.isEmpty()) {
            return bindCompanion(creature, player, held, profile);
        }
        if (!owner.orElseThrow().equals(player.getUUID())) {
            send(player, "message.warlockery.creature.bound_elsewhere", creature.getDisplayName());
            return InteractionResult.FAIL;
        }
        if (!held.isEmpty() && !profile.accepts(held)) {
            return InteractionResult.PASS;
        }
        return player.startRiding(creature) ? InteractionResult.SUCCESS : InteractionResult.FAIL;
    }

    private static InteractionResult barterWithDemon(
        final Mob creature,
        final Player player,
        final ItemStack held,
        final CreatureBehavior profile
    ) {
        if (!profile.accepts(held)) {
            return InteractionResult.PASS;
        }
        if (!CreatureBehaviorState.bind(creature, player.getUUID())) {
            send(player, "message.warlockery.creature.bound_elsewhere", creature.getDisplayName());
            return InteractionResult.FAIL;
        }
        creature.setTarget(null);
        creature.setPersistenceRequired();
        player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 1_200, 0));
        consumeOne(player, held);
        send(player, "message.warlockery.creature.bartered", creature.getDisplayName());
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult bindCompanion(
        final Mob creature,
        final Player player,
        final ItemStack held,
        final CreatureBehavior profile
    ) {
        if (!profile.accepts(held)) {
            return InteractionResult.PASS;
        }
        if (!CreatureBehaviorState.bind(creature, player.getUUID())) {
            send(player, "message.warlockery.creature.bound_elsewhere", creature.getDisplayName());
            return InteractionResult.FAIL;
        }
        return finishBinding(creature, player, held);
    }

    private static InteractionResult finishBinding(
        final Mob creature,
        final Player player,
        final ItemStack held
    ) {
        creature.setTarget(null);
        creature.setPersistenceRequired();
        consumeOne(player, held);
        send(player, "message.warlockery.creature.bound", creature.getDisplayName());
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult interactStormSimian(
        final Mob creature,
        final ServerLevel level,
        final Player player,
        final ItemStack held,
        final CreatureBehavior profile
    ) {
        final boolean blooded = held.getItem() instanceof WaystoneItem stone && stone.kind() == WaystoneItem.Kind.CREATURE;
        if (!blooded && !held.is(WarlockeryTags.Items.BOUND_WAYSTONES)) {
            return bindCompanion(creature, player, held, profile);
        }
        if (!CreatureBehaviorState.isOwnedBy(creature, player.getUUID())) {
            send(player, "message.warlockery.creature.owner_required", creature.getDisplayName());
            return InteractionResult.FAIL;
        }
        if (blooded) {
            if (!StormSimianTravel.toCreature(level, player, creature, held)) {
                send(player, "message.warlockery.creature.travel_failed", creature.getDisplayName());
                return InteractionResult.FAIL;
            }
        } else {
            final var location = WaystoneState.read(held).orElse(null);
            if (location == null || !location.dimension().equals(level.dimension().identifier())
                    || !level.isLoaded(location.position())) {
                send(player, "message.warlockery.creature.travel_failed", creature.getDisplayName());
                return InteractionResult.FAIL;
            }
            final BlockPos destination = location.position();
            player.teleportTo(destination.getX() + 0.5, destination.getY() + 1.0, destination.getZ() + 0.5);
            creature.teleportTo(destination.getX() + 1.5, destination.getY() + 1.0, destination.getZ() + 0.5);
        }
        send(player, "message.warlockery.creature.travel_succeeded", creature.getDisplayName());
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult cureHellhound(
        final Mob creature,
        final ServerLevel level,
        final Player player,
        final ItemStack held
    ) {
        return HellhoundEntity.cure(creature, level, player, held);
    }

    private static InteractionResult empowerWithHeart(
        final Mob creature,
        final Player player,
        final ItemStack held,
        final CreatureBehavior profile
    ) {
        if (!profile.accepts(held)) {
            return InteractionResult.PASS;
        }
        final CreatureBehaviorState.EmpowermentResult result = CreatureBehaviorState.empower(creature, 1);
        if (!result.changed()) {
            send(player, "message.warlockery.creature.empowerment_full", creature.getDisplayName());
            return InteractionResult.FAIL;
        }
        increaseAttributes(creature, 4.0, 1.0);
        consumeOne(player, held);
        send(player, "message.warlockery.creature.empowered", creature.getDisplayName(), result.after());
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult initiateVampire(
        final Player player,
        final InteractionHand hand,
        final CreatureBehavior profile
    ) {
        final boolean useOffhand = !profile.accepts(player.getMainHandItem()) && profile.accepts(player.getOffhandItem());
        if (hand != (useOffhand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND)) {
            return InteractionResult.PASS;
        }
        final ItemStack held = player.getItemInHand(hand);
        if (!profile.accepts(held)) {
            send(player, "message.warlockery.creature.vampire_missing_blood", player.getDisplayName());
            return InteractionResult.CONSUME;
        }
        if (SupernaturalState.getForm(player) != SupernaturalForm.NONE) {
            send(player, "message.warlockery.creature.transformation_blocked", player.getDisplayName());
            return InteractionResult.CONSUME;
        }
        com.kadamitas.warlockery.transformation.SupernaturalAdvancement.beginVampire(player);
        consumeOne(player, held);
        send(player, "message.warlockery.creature.vampire_initiated", player.getDisplayName());
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult interactNaamah(
        final Mob creature,
        final Player player,
        final InteractionHand hand,
        final CreatureBehavior profile
    ) {
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer
            && SupernaturalState.getForm(player) == SupernaturalForm.VAMPIRE
            && com.kadamitas.warlockery.transformation.SupernaturalProgression.level(
                player,
                com.kadamitas.warlockery.transformation.SupernaturalProgression.Path.VAMPIRE
            ) == 6) {
            com.kadamitas.warlockery.transformation.SupernaturalProgressionRuntime
                .recordNaamahAudience(serverPlayer);
            WarlockeryEntityData.get(creature).putString(
                com.kadamitas.warlockery.transformation.SupernaturalProgressionRuntime.NAAMAH_TRIAL_OWNER,
                player.getStringUUID()
            );
            final ItemStack offering = player.getItemInHand(hand);
            if (offering.is(Items.POPPY)) {
                if (com.kadamitas.warlockery.transformation.SupernaturalProgression.counter(
                    player,
                    com.kadamitas.warlockery.transformation.SupernaturalProgression.Path.VAMPIRE,
                    com.kadamitas.warlockery.transformation.VampireProgressionRules.Metric.NAAMAH_DEFEATED
                ) == 0) {
                    send(player, "message.warlockery.vampire_progression.naamah_must_be_defeated");
                    return InteractionResult.CONSUME;
                }
                com.kadamitas.warlockery.transformation.SupernaturalProgressionRuntime
                    .recordPoppyOffering(serverPlayer);
                consumeOne(player, offering);
                send(player, "message.warlockery.creature.naamah_poppy_accepted", player.getDisplayName());
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.CONSUME;
        }
        return initiateVampire(player, hand, profile);
    }

    private static InteractionResult interactSpectralFamiliar(
        final Mob creature,
        final Player player,
        final ItemStack held,
        final CreatureBehavior profile
    ) {
        if (!held.is(WarlockeryTags.Items.SPECTRAL_ORE_SAMPLES)) {
            return bindCompanion(creature, player, held, profile);
        }
        if (!CreatureBehaviorState.isOwnedBy(creature, player.getUUID())
            || !(held.getItem() instanceof BlockItem blockItem)) {
            send(player, "message.warlockery.creature.owner_required", creature.getDisplayName());
            return InteractionResult.FAIL;
        }
        CreatureBehaviorState.setSampleBlock(creature, BuiltInRegistries.BLOCK.getKey(blockItem.getBlock()));
        consumeOne(player, held);
        send(player, "message.warlockery.creature.ore_sampled", creature.getDisplayName());
        return InteractionResult.SUCCESS;
    }

    private static void tickBoundCompanion(
        final Mob creature,
        final ServerLevel level,
        final CreatureBehavior profile
    ) {
        if (!profile.has(Feature.OWNER_AURA) && !profile.has(Feature.PROTECT_OWNER)
            && !profile.has(Feature.BROOM_AURA) && !profile.has(Feature.AMPHIBIOUS_AURA)) {
            return;
        }
        CreatureBehaviorState.owner(creature)
            .map(level::getEntity)
            .filter(LivingEntity.class::isInstance)
            .map(LivingEntity.class::cast)
            .filter(LivingEntity::isAlive)
            .ifPresent(owner -> {
                if (profile.has(Feature.PROTECT_OWNER)) {
                    final LivingEntity attacker = owner.getLastHurtByMob();
                    if (attacker != null && attacker.isAlive() && creature.canAttack(attacker)) {
                        creature.setTarget(attacker);
                    }
                }
                if (owner.getVehicle() != creature) {
                    followOwner(creature, owner);
                }
                if (creature.tickCount % 20 == 0) {
                    applyOwnerAura(creature, owner, profile.kind());
                }
            });
    }

    private static void followOwner(final Mob creature, final LivingEntity owner) {
        final double distance = creature.distanceToSqr(owner);
        if (distance >= CreatureBehavior.OWNER_TELEPORT_DISTANCE_SQUARED) {
            creature.teleportTo(owner.getX() + 1.0, owner.getY(), owner.getZ() + 1.0);
        } else if (distance >= CreatureBehavior.OWNER_FOLLOW_DISTANCE_SQUARED) {
            creature.getNavigation().moveTo(owner.getX(), owner.getY(), owner.getZ(), 1.1);
        }
    }

    private static void applyOwnerAura(
        final Mob creature,
        final LivingEntity owner,
        final CreatureKind kind
    ) {
        switch (kind) {
            case CAT -> owner.addEffect(new MobEffectInstance(MobEffects.LUCK, 60, 0, true, false));
            case CIRCLE_MAGE -> owner.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0, true, false));
            case IMP -> owner.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 60, 0, true, false));
            case DEMON -> owner.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 60, 0, true, false));
            case STORM_SIMIAN -> owner.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 60, 0, true, false));
            case LOST_SOUL, SPIRIT -> owner.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 240, 0, true, false));
            case PALE_STEED -> creature.addEffect(new MobEffectInstance(MobEffects.SPEED, 60, 0, true, false));
            case NIGHTMARE -> {
                creature.addEffect(new MobEffectInstance(MobEffects.SPEED, 60, 1, true, false));
                owner.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 60, 0, true, false));
            }
            case OWL -> {
                if (owner instanceof Player player && inventoryContains(player, WarlockeryTags.Items.BROOMS)) {
                    owner.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 60, 0, true, false));
                    owner.addEffect(new MobEffectInstance(MobEffects.SPEED, 60, 0, true, false));
                }
            }
            case FAMILIAR -> owner.addEffect(new MobEffectInstance(MobEffects.HASTE, 60, 0, true, false));
            case TOAD -> {
                owner.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 60, 0, true, false));
                owner.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 60, 0, true, false));
            }
            default -> {
            }
        }
    }

    private static void tickHedgeCrone(final Mob creature) {
        final LivingEntity target = creature.getTarget();
        if (target == null || creature.distanceToSqr(target) < 9.0 || creature.distanceToSqr(target) > 196.0) {
            return;
        }
        final HexPulse pulse = HEDGE_CRONE_PULSES.get(Math.floorMod(
            creature.tickCount / 80 + creature.getId(),
            HEDGE_CRONE_PULSES.size()
        ));
        target.addEffect(new MobEffectInstance(pulse.effect(), pulse.durationTicks(), pulse.amplifier()));
    }

    @SafeVarargs
    private static void pulseEffects(
        final Mob creature,
        final double radius,
        final net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>... effects
    ) {
        creature.level().getEntitiesOfClass(
            Player.class,
            creature.getBoundingBox().inflate(radius),
            player -> player.isAlive() && creature.canAttack(player)
        ).forEach(player -> List.of(effects).forEach(effect ->
            player.addEffect(new MobEffectInstance(effect, 120, 0))
        ));
    }

    private static void pulseFear(final Mob creature) {
        pulseEffects(creature, 10.0, MobEffects.DARKNESS, MobEffects.WEAKNESS);
    }

    private static void tickGoblinAura(
        final Mob creature,
        final ServerLevel level,
        final boolean forgeAura
    ) {
        level.getEntitiesOfClass(
            LivingEntity.class,
            creature.getBoundingBox().inflate(12.0),
            entity -> entity.typeHolder().is(WarlockeryTags.EntityTypes.GOBLINS)
        ).forEach(entity -> {
            entity.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 100, 0));
            entity.addEffect(new MobEffectInstance(forgeAura ? MobEffects.FIRE_RESISTANCE : MobEffects.HASTE, 100, 0));
        });
    }

    private static void tickStonebroker(final Mob creature, final ServerLevel level) {
        tickGoblinAura(creature, level, false);
        nearestPatron(creature, level, 32.0)
            .filter(counterpart -> creature.distanceToSqr(counterpart) > 36.0)
            .ifPresent(counterpart -> creature.getNavigation().moveTo(counterpart, 1.1));
        final LivingEntity target = creature.getTarget();
        if (target != null
            && creature.distanceToSqr(target) <= 256.0
            && creature.getSensing().hasLineOfSight(target)) {
            fireArrow(creature, target, level, 6.0, 1.8F, 3.0F, 1.15F);
        }
    }

    private static double nearestPatronDistanceSquared(final Mob creature, final ServerLevel level) {
        return nearestPatron(creature, level, 16.0)
            .map(creature::distanceToSqr)
            .orElse(Double.POSITIVE_INFINITY);
    }

    private static java.util.Optional<LivingEntity> nearestPatron(
        final Mob creature,
        final ServerLevel level,
        final double radius
    ) {
        final var counterpart = GoblinPatronRules.counterpart(
            creature instanceof ArcaneCreature arcane ? arcane.creatureKind() : null
        );
        if (counterpart.isEmpty()) {
            return java.util.Optional.empty();
        }
        return level.getEntitiesOfClass(
            LivingEntity.class,
            creature.getBoundingBox().inflate(radius),
            candidate -> candidate != creature
                && candidate instanceof ArcaneCreature arcane
                && arcane.creatureKind() == counterpart.orElseThrow()
        ).stream().min(java.util.Comparator.comparingDouble(creature::distanceToSqr));
    }

    private static void fireArrow(
        final Mob creature,
        final LivingEntity target,
        final ServerLevel level,
        final double damage,
        final float velocity,
        final float inaccuracy,
        final float pitch
    ) {
        final ItemStack projectileStack = new ItemStack(Items.ARROW);
        final Arrow thorn = new Arrow(level, creature, projectileStack, null);
        thorn.setBaseDamage(damage);
        final double x = target.getX() - creature.getX();
        final double z = target.getZ() - creature.getZ();
        final double arc = Math.sqrt(x * x + z * z) * 0.12;
        Projectile.spawnProjectile(thorn, level, projectileStack, projectile -> projectile.shoot(
            x,
            target.getEyeY() - projectile.getY() + arc,
            z,
            velocity,
            inaccuracy
        ));
        creature.playSound(SoundEvents.SKELETON_SHOOT, 1.0F, pitch);
    }

    private static void tickPoltergeist(final Mob creature, final ServerLevel level) {
        level.getEntitiesOfClass(
            Player.class,
            creature.getBoundingBox().inflate(8.0),
            player -> player.isAlive() && creature.canAttack(player)
        ).forEach(player -> player.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 40, 0)));
        level.getEntitiesOfClass(ItemEntity.class, creature.getBoundingBox().inflate(6.0)).forEach(item -> {
            final Vec3 push = item.position().subtract(creature.position()).normalize().scale(0.25).add(0.0, 0.2, 0.0);
            item.setDeltaMovement(push);
            item.syncVelocity = true;
        });
    }

    private static void tickOreGuidance(final Mob creature, final ServerLevel level) {
        final Optional<Identifier> sample = CreatureBehaviorState.sampleBlock(creature);
        if (sample.isEmpty()) {
            return;
        }
        BuiltInRegistries.BLOCK.get(sample.orElseThrow()).ifPresent(block -> BlockPos.betweenClosedStream(
                creature.blockPosition().offset(-12, -8, -12),
                creature.blockPosition().offset(12, 8, 12)
            )
            .filter(position -> {
                final var state = level.getBlockState(position);
                return state.is(block.value()) && state.is(WarlockeryTags.Blocks.SPECTRAL_ORES);
            })
            .min(Comparator.comparingDouble(position -> creature.distanceToSqr(Vec3.atCenterOf(position))))
            .ifPresent(position -> {
                creature.getNavigation().moveTo(position.getX() + 0.5, position.getY(), position.getZ() + 0.5, 1.2);
                creature.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80, 0, true, false));
            }));
    }

    private static void tickSunlightWeakness(final Mob creature, final ServerLevel level) {
        final long dayTime = level.getOverworldClockTime() % 24_000L;
        final boolean daylight = dayTime < 13_000L || dayTime > 23_000L;
        if (daylight && level.canSeeSky(creature.blockPosition())
            && !creature.hasEffect(MobEffects.FIRE_RESISTANCE) && !creature.isInWaterOrRain()) {
            creature.igniteForSeconds(3.0F);
        }
    }

    private static void increaseAttributes(
        final Mob creature,
        final double healthIncrease,
        final double attackIncrease
    ) {
        final AttributeInstance health = creature.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(health.getBaseValue() + healthIncrease);
            creature.heal((float) healthIncrease);
        }
        final AttributeInstance attack = creature.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attack != null && attackIncrease > 0.0) {
            attack.setBaseValue(attack.getBaseValue() + attackIncrease);
        }
    }

    private static boolean inventoryContains(
        final Player player,
        final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> tag
    ) {
        final var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (inventory.getItem(slot).is(tag)) {
                return true;
            }
        }
        return false;
    }

    private static boolean armorContains(
        final LivingEntity entity,
        final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> tag
    ) {
        return ARMOR_SLOTS.stream().map(entity::getItemBySlot).anyMatch(stack -> stack.is(tag));
    }

    private static void consumeOne(final Player player, final ItemStack stack) {
        if (!player.hasInfiniteMaterials()) {
            stack.shrink(1);
        }
    }

    private static void send(final Player player, final String key, final Object... arguments) {
        player.sendSystemMessage(Component.translatable(key, arguments));
    }

    private record HexPulse(
        net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect,
        int durationTicks,
        int amplifier
    ) {
    }

}
