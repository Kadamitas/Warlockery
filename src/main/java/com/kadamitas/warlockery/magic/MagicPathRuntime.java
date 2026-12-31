package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import net.minecraft.world.phys.Vec3;
import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.entity.undead.CorpseEntity;
import com.kadamitas.warlockery.entity.undead.CorpseRuntime;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.infernal.HellhoundEntity;
import com.kadamitas.warlockery.item.InfernalPactEffects;
import com.kadamitas.warlockery.ritual.ManifestationRuntime;
import com.kadamitas.warlockery.util.DataParsing;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.core.registries.BuiltInRegistries;
import com.kadamitas.warlockery.brew.BrewExplosion;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public final class MagicPathRuntime {
    private static final String GRAVE_OWNER = "WarlockeryGraveOwner";
    private static final String GRAVE_EXPIRATION = "WarlockeryGraveExpiration";
    private static boolean registered;

    private MagicPathRuntime() {
    }

    public static void registerEvents() {
        if (registered) {
            return;
        }
        registered = true;
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> tick(event.getEntity()));
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post event) -> {
            if (event.getLevel() instanceof ServerLevel level) {
                MagicConstructData.get(level).tick(level);
                ManifestationRuntime.tick(level);
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent event) -> {
            final float guarded = BranchDrawing.guardedDamage(event.getEntity(), event.getSource(), event.getAmount());
            if (guarded != event.getAmount()) event.setAmount(guarded);
        });
        NeoForge.EVENT_BUS.addListener(MagicPathRuntime::handleDamage);
        NeoForge.EVENT_BUS.addListener(MagicPathRuntime::handleDeath);
        NeoForge.EVENT_BUS.addListener(MagicPathState::copyAfterClone);
    }

    public static void infuse(final List<? extends Player> players, final MagicPath path) {
        players.forEach(player -> MagicPathState.grantPermanent(player, path));
    }

    public static void recharge(final List<? extends Player> players, final int amount) {
        players.forEach(player -> MagicPathState.active(player)
            .forEach(path -> MagicPathState.recharge(player, path, amount)));
    }

    public static InteractionResult begin(final Player user, final InteractionHand hand, final @org.jspecify.annotations.Nullable BlockHitResult block) {
        if (user instanceof ServerPlayer player) {
            final MagicPath path = MagicPathState.selected(player).orElse(null);
            if (path == null) {
                show(player, null, MagicPathRules.Diagnostic.NOT_ATTUNED);
                return InteractionResult.FAIL;
            }
            final boolean secondary = player.isSecondaryUseActive();
            final boolean held = path == MagicPath.LIGHT || path == MagicPath.OTHERWHERE
                || path == MagicPath.OVERWORLD || path == MagicPath.INFERNAL;
            // Leave crouched casts available when several gifts are active.
            if (block == null && secondary && (!held || player.getXRot() < -70)
                && MagicPathState.active(player).size() > 1) {
                show(player, MagicPathState.cycle(player).orElseThrow(), MagicPathRules.Diagnostic.READY);
                return InteractionResult.SUCCESS;
            }
            if (!held) {
                return block == null ? useSelf(player, secondary)
                    : useBlock(player, block.getBlockPos(), block.getDirection(), secondary);
            }
        }
        user.startUsingItem(hand);
        return InteractionResult.SUCCESS;
    }

    public static void hold(final ServerPlayer player, final int elapsed) {
        final MagicPath path = MagicPathState.selected(player).orElse(null);
        if (path == MagicPath.LIGHT) LightInfusion.hold(player, elapsed);
        if (path == MagicPath.OVERWORLD && player.isShiftKeyDown() && elapsed >= 40 && elapsed % 4 == 0) {
            OverworldInfusion.extract(player);
        }
        if (path == MagicPath.OTHERWHERE && player.isShiftKeyDown() && elapsed == 60
            || path == MagicPath.OVERWORLD && !player.isShiftKeyDown() && elapsed >= 40 && elapsed % 20 == 0) {
            show(player, path, MagicPathRules.Diagnostic.READY);
        }
    }

    public static boolean release(final ServerPlayer player, final int elapsed) {
        LightInfusion.stop(player);
        if (!player.isAlive()) return false;
        final MagicPath path = MagicPathState.selected(player).orElse(null);
        if (path == null) return false;
        final boolean secondary = player.isShiftKeyDown();
        if (path == MagicPath.OTHERWHERE) {
            return OtherwhereInfusion.release(player, secondary, elapsed).consumesAction();
        }
        if (path == MagicPath.INFERNAL && !secondary) {
            return activateInfernalPower(player, elapsed).consumesAction();
        }
        if (path == MagicPath.LIGHT && (!secondary || elapsed >= 20)) return false;
        if (path != MagicPath.OVERWORLD && path != MagicPath.LIGHT && path != MagicPath.INFERNAL) return false;
        if (path == MagicPath.OVERWORLD && secondary && elapsed >= 40) return false;
        final HitResult hit = InfusionAim.pick(player, switch (path) {
            case LIGHT -> 16.0;
            case OVERWORLD -> 4.0;
            case INFERNAL -> 15.0;
            default -> 0.0;
        });
        if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK) {
            return useBlock(player, block.getBlockPos(), block.getDirection(), secondary).consumesAction();
        }
        if (hit instanceof EntityHitResult entity && entity.getEntity() instanceof LivingEntity target) {
            if (path == MagicPath.LIGHT) return useTarget(player, target, true).consumesAction();
            if (path == MagicPath.OVERWORLD && !secondary && target instanceof Mob mob) {
                return OverworldInfusion.disarm(player, mob).consumesAction();
            }
        }
        return path == MagicPath.OVERWORLD && !secondary && elapsed >= 40
            && OverworldInfusion.wave(player, elapsed / 20).consumesAction();
    }

    public static InteractionResult useSelf(final ServerPlayer player, final boolean secondary) {
        final MagicPath path = MagicPathState.selected(player).orElse(null);
        if (path == null) {
            show(player, null, MagicPathRules.Diagnostic.NOT_ATTUNED);
            return InteractionResult.FAIL;
        }
        return switch (path) {
            case IMP -> selfEffect(player, path, MobEffects.FIRE_RESISTANCE, 600, 0);
            case GRAVE -> selfEffect(player, path, MobEffects.NIGHT_VISION, 1_200, 0);
            case SKY -> skyLaunch(player);
            case INFERNAL -> activateInfernalPower(player, 0);
            case OTHERWHERE -> OtherwhereInfusion.release(player, secondary, 0);
            case LIGHT, OVERWORLD -> InteractionResult.FAIL;
        };
    }

    static InteractionResult cast(final ServerPlayer player, final MagicPath path, final int cost,
        final java.util.function.BooleanSupplier action) {
        final var decision = MagicPathRules.decide(MagicPathState.has(player, path),
            MagicPathState.reserve(player, path), cost, true);
        if (!decision.success()) return fail(player, path, decision);
        if (!action.getAsBoolean()) return invalidTarget(player, path);
        return succeed(player, path, decision);
    }

    public static InteractionResult useTarget(
        final ServerPlayer player,
        final LivingEntity target,
        final boolean secondary
    ) {
        final Optional<MagicPath> selected = MagicPathState.selected(player);
        if (selected.isEmpty()) {
            show(player, null, MagicPathRules.Diagnostic.NOT_ATTUNED);
            return InteractionResult.FAIL;
        }
        final MagicPath path = selected.orElseThrow();
        return switch (path) {
            case IMP -> impTarget(player, target, secondary);
            case INFERNAL -> infernalTarget(player, target, secondary);
            case GRAVE -> bindUndead(player, target);
            case LIGHT -> LightInfusion.prison(player, target, secondary);
            case OTHERWHERE -> OtherwhereInfusion.travel(player, target, secondary);
            case OVERWORLD -> OverworldInfusion.push(player, target, secondary);
            case SKY -> skyTarget(player, target);
        };
    }

    public static InteractionResult useBlock(
        final ServerPlayer player,
        final BlockPos position,
        final Direction face,
        final boolean secondary
    ) {
        final Optional<MagicPath> selected = MagicPathState.selected(player);
        if (selected.isEmpty()) {
            show(player, null, MagicPathRules.Diagnostic.NOT_ATTUNED);
            return InteractionResult.FAIL;
        }
        final MagicPath path = selected.orElseThrow();
        return switch (path) {
            case IMP -> evaporate(player, position);
            case INFERNAL -> face == Direction.UP ? commandOwned(player, position, InfernalPactEffects.OWNER_KEY, path)
                : invalidTarget(player, path);
            case GRAVE -> commandOwned(player, position, GRAVE_OWNER, path);
            case LIGHT -> LightInfusion.wall(player, position, face);
            case OTHERWHERE -> OtherwhereInfusion.release(player, secondary, 0);
            case OVERWORLD -> secondary ? OverworldInfusion.convert(player, position, 2)
                : face == Direction.UP ? OverworldInfusion.raise(player, position) : launchEarthBlock(player, position, face);
            case SKY -> updraft(player, position);
        };
    }

    public static boolean hasOtherwhere(final Player player) {
        return MagicPathState.has(player, MagicPath.OTHERWHERE);
    }

    public static boolean teleportToRecall(final ServerPlayer player) {
        return OtherwhereInfusion.recall(player, null);
    }

    public static boolean teleportToBoundPosition(
        final ServerPlayer player,
        final net.minecraft.resources.Identifier dimension,
        final BlockPos position
    ) {
        return teleport(player, new MagicPathState.Recall(dimension, position));
    }

    public static void tick(final Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        LightInfusion.checkHeld(serverPlayer);
        TidalMovement.tick(serverPlayer);
        TidalCombat.tick(serverPlayer);
        applyInfernalMotionPassive(serverPlayer);
        if (serverPlayer.tickCount % 20 == 0) {
            refreshImpPact(serverPlayer);
            applyPassives(serverPlayer);
            tickGraveThralls(serverPlayer);
        }
    }

    public static void handleDamage(final LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof ServerPlayer player
            && MagicPathState.has(player, MagicPath.INFERNAL)) {
            final InfernalPower power = MagicPathState.lastPower(player);
            if (event.getSource().is(DamageTypeTags.IS_FALL)
                && (power == InfernalPower.LEAPING || power == InfernalPower.FLIGHT)) {
                event.setNewDamage(0.0F);
                player.resetFallDistance();
            }
            if (event.getSource().is(DamageTypes.LIGHTNING_BOLT) && power == InfernalPower.EXPLOSION) {
                MagicPathState.recharge(player, MagicPath.INFERNAL, 25);
                event.setNewDamage(0.0F);
            }
            if (event.getSource().is(DamageTypeTags.IS_FIRE)
                && (power == InfernalPower.PIGMAN || power == InfernalPower.FIRE || power == InfernalPower.GHAST)
                && !player.hasEffect(MobEffects.FIRE_RESISTANCE) && MagicPathState.spend(player, MagicPath.INFERNAL, 3)) {
                effect(player, MobEffects.FIRE_RESISTANCE, power == InfernalPower.PIGMAN ? 1200 : 200, 0);
                if (power == InfernalPower.PIGMAN) event.setNewDamage(0.0F);
            }
            if (event.getSource().is(DamageTypes.DROWN)
                && (power == InfernalPower.AQUATIC || power == InfernalPower.PROJECTILE)
                && MagicPathState.spend(player, MagicPath.INFERNAL, power == InfernalPower.AQUATIC ? 1 : 5)) {
                effect(player, MobEffects.WATER_BREATHING, power == InfernalPower.AQUATIC ? 1200 : 600,
                    power == InfernalPower.AQUATIC ? 1 : 0);
                player.setAirSupply(player.getMaxAirSupply());
                event.setNewDamage(0.0F);
            }
        }
        if (event.getEntity() instanceof ServerPlayer player
            && event.getSource().is(DamageTypeTags.IS_FALL)
            && MagicPathState.has(player, MagicPath.OVERWORLD)) {
            cushionOverworldFall(player, event);
        }
        if (event.getEntity() instanceof ServerPlayer player
            && event.getSource().getEntity() instanceof LivingEntity attacker
            && attacker != player
            && MagicPathState.spend(player, MagicPath.LIGHT, 4)) {
            event.setNewDamage(event.getNewDamage() * 0.6F);
            attacker.addEffect(new MobEffectInstance(MobEffects.GLOWING, 160, 0));
            attacker.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 3));
        }
        if (event.getSource().getEntity() instanceof ServerPlayer attacker
            && event.getEntity() != attacker
            && MagicPathState.spend(attacker, MagicPath.IMP, 2)) {
            event.getEntity().igniteForSeconds(4.0F);
        }
    }

    public static void handleDeath(final LivingDeathEvent event) {
        final LivingEntity victim = event.getEntity();
        final ServerPlayer killer = ownerFrom(event.getSource().getEntity()).orElse(null);
        if (killer != null
            && MagicPathState.has(killer, MagicPath.GRAVE)
            && isNourishing(victim)) {
            killer.heal(4.0F);
            killer.getFoodData().eat(4, 0.6F);
            MagicPathState.recharge(killer, MagicPath.GRAVE, 4);
        }
    }

    private static Optional<ServerPlayer> ownerFrom(final Entity source) {
        if (source instanceof ServerPlayer player) {
            return Optional.of(player);
        }
        if (!(source instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)) {
            return Optional.empty();
        }
        return DataParsing.uuid(mob.getPersistentData().getStringOr(GRAVE_OWNER, ""))
            .map(level.getServer().getPlayerList()::getPlayer);
    }

    private static boolean isNourishing(final LivingEntity victim) {
        return victim instanceof Player
            || victim instanceof Villager
            || victim.getType().getCategory() == MobCategory.CREATURE
            || victim.typeHolder().is(MagicCompatibilityTags.GRAVE_NOURISHING_VICTIMS);
    }

    private static void refreshImpPact(final ServerPlayer player) {
        final boolean boundImp = BoundedEntityQuery.any(
            player.level(),
            Mob.class,
            player.getBoundingBox().inflate(32.0),
            mob -> mob instanceof ArcaneCreature creature
                && creature.creatureKind() == ArcaneCreature.CreatureKind.IMP
                && CreatureBehaviorState.isOwnedBy(mob, player.getUUID())
        );
        if (boundImp) {
            MagicPathState.grantTimed(player, MagicPath.IMP, 60);
        }
    }

    private static void applyPassives(final ServerPlayer player) {
        MagicPathState.active(player).forEach(path -> {
            switch (path) {
                case IMP -> effect(player, MobEffects.FIRE_RESISTANCE, 60, 0);
                case INFERNAL -> applyInfernalPassive(player);
                case GRAVE -> effect(player, MobEffects.NIGHT_VISION, 240, 0);
                case LIGHT -> effect(player, MobEffects.NIGHT_VISION, 240, 0);
                case OTHERWHERE -> effect(player, MobEffects.SPEED, 60, 0);
                case OVERWORLD -> {
                    effect(player, MobEffects.HASTE, 60, 0);
                    effect(player, MobEffects.RESISTANCE, 60, 0);
                }
                case SKY -> effect(player, MobEffects.SLOW_FALLING, 60, 0);
            }
        });
    }

    private static boolean ownedBy(final ServerPlayer player, final Mob mob, final String ownerKey) {
        final String owner = mob.getPersistentData().getStringOr(ownerKey, "");
        if (InfernalPactEffects.OWNER_KEY.equals(ownerKey)) {
            if (mob instanceof HellhoundEntity hound && hound.isTameSeawolf()
                || mob.typeHolder().is(MagicCompatibilityTags.INFERNAL_ENTHRALLMENT_IMMUNE)) return false;
            if (!mob.typeHolder().is(com.kadamitas.warlockery.registry.WarlockeryTags.EntityTypes.DEMONS)) {
                if (BranchDomination.bond(mob) != null) return BranchDomination.protects(mob, player);
                if (!owner.isEmpty() && BranchDomination.protectedPet(mob)) return false;
            }
        }
        return player.getStringUUID().equals(owner);
    }

    private static void tickGraveThralls(final ServerPlayer player) {
        final ServerLevel level = (ServerLevel) player.level();
        level.getEntitiesOfClass(
            Mob.class,
            player.getBoundingBox().inflate(48.0),
            mob -> !(mob instanceof CorpseEntity) && ownedBy(player, mob, GRAVE_OWNER)
        ).forEach(thrall -> {
            if (level.getGameTime() >= thrall.getPersistentData().getLongOr(GRAVE_EXPIRATION, 0L)
                || !MagicPathState.has(player, MagicPath.GRAVE)) {
                thrall.getPersistentData().remove(GRAVE_OWNER);
                thrall.getPersistentData().remove(GRAVE_EXPIRATION);
                return;
            }
            if (thrall.getTarget() == player) {
                thrall.setTarget(null);
            }
            final LivingEntity threat = player.getLastHurtMob() != null ? player.getLastHurtMob() : player.getLastHurtByMob();
            if (threat != null && threat.isAlive() && thrall.canAttack(threat)) {
                thrall.setTarget(threat);
            }
        });
    }

    private static InteractionResult selfEffect(
        final ServerPlayer player,
        final MagicPath path,
        final net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect,
        final int duration,
        final int amplifier
    ) {
        final MagicPathRules.Decision decision = decision(player, path, MagicPathRules.ActionKind.SELF, true);
        if (!decision.success()) {
            return fail(player, path, decision);
        }
        player.addEffect(new MobEffectInstance(effect, duration, amplifier));
        return succeed(player, path, decision);
    }

    private static InteractionResult impTarget(
        final ServerPlayer player,
        final LivingEntity target,
        final boolean secondary
    ) {
        final MagicPathRules.Decision decision = decision(player, MagicPath.IMP, MagicPathRules.ActionKind.TARGET, target != player);
        if (!decision.success()) {
            return fail(player, MagicPath.IMP, decision);
        }
        if (secondary) {
            target.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 1_200, 0));
        } else {
            target.igniteForSeconds(10.0F);
        }
        return succeed(player, MagicPath.IMP, decision);
    }

    private static InteractionResult infernalTarget(
        final ServerPlayer player,
        final LivingEntity target,
        final boolean secondary
    ) {
        if (!secondary) {
            return cast(player, MagicPath.INFERNAL, 1, () -> {
                if (!InfusionAim.hostileTarget(player, target) || player.isAlliedTo(target)
                    || target instanceof Mob pet && BranchDomination.protectedPet(pet)) return false;
                final var nearby = player.getBoundingBox().inflate(50.0, 15.0, 50.0);
                boolean accepted = false;
                for (final Mob minion : player.level().getEntitiesOfClass(Mob.class, nearby,
                    mob -> mob != target && mob.isAlive() && ownedBy(player, mob, InfernalPactEffects.OWNER_KEY))) {
                    if (minion.isAlliedTo(target)) continue;
                    minion.setTarget(target);
                    if (minion.getTarget() != target) continue;
                    minion.getNavigation().moveTo(target, 1.0);
                    accepted = true;
                }
                return accepted;
            });
        }
        if (!(target instanceof Mob mob) || !mob.isAlive() || BranchDomination.protectedPet(mob)
            || mob instanceof HellhoundEntity hound && hound.isTameSeawolf()
            || mob.typeHolder().is(MagicCompatibilityTags.INFERNAL_ENTHRALLMENT_IMMUNE)
            || mob.typeHolder().is(com.kadamitas.warlockery.registry.WarlockeryTags.EntityTypes.DEMONS)) {
            return invalidTarget(player, MagicPath.INFERNAL);
        }
        if (!ownedBy(player, mob, InfernalPactEffects.OWNER_KEY)) {
            return cast(player, MagicPath.INFERNAL, 5, () -> {
                if (!BranchDomination.bind((ServerLevel) player.level(), player, mob)) return false;
                mob.setPersistenceRequired();
                return true;
            });
        }
        return cast(player, MagicPath.INFERNAL, 1, () -> {
            final InfernalPower power = classifySacrifice(mob);
            if (power == InfernalPower.NONE) return false;
            final int yield = power != InfernalPower.HEALING ? 10
                : mob instanceof Villager || mob.getType() == EntityTypes.MOOSHROOM ? 2 : 1;
            MagicPathState.sacrifice(player, power, BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()), yield);
            TidalInfusion.showCharges(player);
            mob.discard();
            return true;
        });
    }

    private static InfernalPower classifySacrifice(final LivingEntity target) {
        // Drowned and glow squid take precedence over their old family tags.
        final InfernalPower gift = TidalInfusion.gift(target);
        if (gift != InfernalPower.NONE) return gift;
        if (target.typeHolder().is(MagicCompatibilityTags.INFERNAL_EXPLOSION_POWER)) {
            return InfernalPower.EXPLOSION;
        }
        if (target.typeHolder().is(MagicCompatibilityTags.INFERNAL_PROJECTILE_POWER)) {
            return InfernalPower.PROJECTILE;
        }
        if (target.typeHolder().is(MagicCompatibilityTags.INFERNAL_WEB_POWER)) {
            return InfernalPower.WEB;
        }
        if (target.typeHolder().is(MagicCompatibilityTags.INFERNAL_LEAPING_POWER)) {
            return InfernalPower.LEAPING;
        }
        if (target.typeHolder().is(MagicCompatibilityTags.INFERNAL_FLIGHT_POWER)) {
            return InfernalPower.FLIGHT;
        }
        if (target.typeHolder().is(MagicCompatibilityTags.INFERNAL_GHAST_POWER)) return InfernalPower.GHAST;
        if (target.typeHolder().is(MagicCompatibilityTags.INFERNAL_PIGMAN_POWER)) return InfernalPower.PIGMAN;
        if (target.typeHolder().is(MagicCompatibilityTags.INFERNAL_FIRE_POWER)) {
            return InfernalPower.FIRE;
        }
        if (target.typeHolder().is(MagicCompatibilityTags.INFERNAL_TELEPORT_POWER)) {
            return InfernalPower.TELEPORT;
        }
        if (target.typeHolder().is(MagicCompatibilityTags.INFERNAL_AQUATIC_POWER)) {
            return InfernalPower.AQUATIC;
        }
        if (target.typeHolder().is(MagicCompatibilityTags.INFERNAL_UNDEAD_POWER)) {
            return InfernalPower.UNDEAD;
        }
        if (target.typeHolder().is(MagicCompatibilityTags.INFERNAL_SPEED_POWER)) {
            return InfernalPower.SPEED;
        }
        return target.typeHolder().is(MagicCompatibilityTags.INFERNAL_HEALING_POWER)
            ? InfernalPower.HEALING : InfernalPower.NONE;
    }

    private static InteractionResult activateInfernalPower(final ServerPlayer player, final int elapsed) {
        final InfernalPower power = MagicPathState.lastPower(player);
        final int charges = power == InfernalPower.EXPLOSION && elapsed >= 60 ? 2 : 1;
        if (power == InfernalPower.NONE || MagicPathState.beastCharges(player) < charges) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.tidal.need_charges", charges)
                .withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }
        return cast(player, MagicPath.INFERNAL, 1, () -> {
            switch (power) {
                case EXPLOSION -> {
                    final ServerLevel level = (ServerLevel) player.level();
                    BrewExplosion.detonate(level, player, player, player.position(), charges * 3.0F,
                        level.getGameRules().get(GameRules.MOB_GRIEFING)
                            ? Level.ExplosionInteraction.BLOCK : Level.ExplosionInteraction.NONE);
                }
                case PROJECTILE -> infernalArrow(player, elapsed);
                case WEB -> {
                    if (!infernalWeb(player)) return false;
                }
                case FIRE, GHAST -> infernalFireball(player, power == InfernalPower.GHAST);
                case SPEED -> effect(player, MobEffects.SPEED, 400, 3);
                case HEALING -> effect(player, MobEffects.INSTANT_HEALTH, 10, 0);
                case TELEPORT -> {
                    if (!OtherwhereInfusion.blink(player, 15)) return false;
                }
                case LEAPING -> effect(player, MobEffects.JUMP_BOOST, 400, 3);
                case FLIGHT -> effect(player, MobEffects.NIGHT_VISION, 400, 0);
                case AQUATIC, GUARDIAN, ELDER_GUARDIAN, DROWNED, DOLPHIN, TURTLE, AXOLOTL,
                     PUFFERFISH, GLOW_SQUID, SHOAL -> {
                    if (!TidalInfusion.cast(player, power, elapsed)) return false;
                }
                case UNDEAD, PIGMAN -> {
                    effect(player, MobEffects.RESISTANCE, 600, power == InfernalPower.PIGMAN ? 2 : 1);
                    effect(player, MobEffects.STRENGTH, 600, power == InfernalPower.PIGMAN ? 2 : 0);
                }
            }
            MagicPathState.consumeBeastCharges(player, charges);
            TidalInfusion.showCharges(player);
            return true;
        });
    }

    private static void applyInfernalMotionPassive(final ServerPlayer player) {
        if (!MagicPathState.has(player, MagicPath.INFERNAL)
            || MagicPathState.lastPower(player) != InfernalPower.WEB
            || !pressingAgainstWall(player)) {
            return;
        }
        final Vec3 movement = player.getDeltaMovement();
        player.setDeltaMovement(movement.x, Math.max(0.2, movement.y), movement.z);
        player.resetFallDistance();
        player.syncVelocity = true;
    }

    /**
     * A real client clips its own movement before reporting a position, so the server never sees
     * {@code horizontalCollision}; wall contact is read from the bounding box instead, gated on the
     * client actually pushing in some direction.
     */
    private static boolean pressingAgainstWall(final ServerPlayer player) {
        final var input = player.getLastClientInput();
        if (!(input.forward() || input.backward() || input.left() || input.right())) {
            return false;
        }
        final var box = player.getBoundingBox().inflate(0.08, 0.0, 0.08).deflate(0.0, 0.1, 0.0);
        return !player.level().noCollision(player, box);
    }

    private static void applyInfernalPassive(final ServerPlayer player) {
        if (player.isInWater()) {
            effect(player, MobEffects.CONDUIT_POWER, 80, 0);
            effect(player, MobEffects.DOLPHINS_GRACE, 60, 0);
        }
        switch (MagicPathState.lastPower(player)) {
            case SPEED -> effect(player, MobEffects.SPEED, 60, 1);
            case LEAPING -> effect(player, MobEffects.JUMP_BOOST, 60, 0);
            case FLIGHT -> effect(player, MobEffects.SLOW_FALLING, 60, 0);
            case AQUATIC, GLOW_SQUID -> effect(player, MobEffects.DOLPHINS_GRACE, 60, 0);
            default -> { }
        }
    }

    private static void infernalArrow(final ServerPlayer player, final int elapsed) {
        final ServerLevel level = (ServerLevel) player.level();
        final float seconds = elapsed / 20.0F;
        final float draw = Math.min(1.0F, (seconds * seconds + 2 * seconds) / 3.0F);
        final ItemStack bow = new ItemStack(Items.BOW);
        bow.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
            .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.PUNCH), 1);
        final Arrow arrow = new Arrow(level, player, Items.ARROW.getDefaultInstance(), bow);
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        arrow.setBaseDamage(3.0);
        arrow.setCritArrow(draw == 1);
        arrow.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, draw * 3, 1.0F);
        level.addFreshEntity(arrow);
    }

    private static boolean infernalWeb(final ServerPlayer player) {
        final HitResult hit = InfusionAim.pick(player, 15);
        if (hit.getType() == HitResult.Type.MISS) return false;
        if (hit instanceof EntityHitResult entity && entity.getEntity() instanceof LivingEntity target
            && (!InfusionAim.hostileTarget(player, target) || player.isAlliedTo(target)
                || target instanceof Mob pet && BranchDomination.protectedPet(pet))) return false;
        final BlockPos pos = hit instanceof BlockHitResult block
            ? block.getBlockPos().relative(block.getDirection()) : BlockPos.containing(hit.getLocation());
        return player.level().getBlockState(pos).canBeReplaced()
            && MagicBlockProtection.mayReplace((ServerLevel) player.level(), pos, player)
            && player.level().setBlockAndUpdate(pos, Blocks.COBWEB.defaultBlockState());
    }

    private static void infernalFireball(final ServerPlayer player, final boolean large) {
        final Vec3 look = player.getLookAngle();
        final Vec3 origin = player.getEyePosition().add(look);
        for (int i = 0; i < (large ? 1 : 3); i++) {
            final Vec3 direction = large ? look : look.add(player.getRandom().nextDouble() * 0.2, 0,
                player.getRandom().nextDouble() * 0.2).normalize();
            final Entity fireball = large ? new LargeFireball(player.level(), player, direction, 1)
                : new SmallFireball(player.level(), player, direction);
            fireball.setPos(origin);
            player.level().addFreshEntity(fireball);
        }
    }

    private static InteractionResult bindUndead(final ServerPlayer player, final LivingEntity target) {
        final boolean valid = target instanceof Mob && target.typeHolder().is(EntityTypeTags.UNDEAD);
        final MagicPathRules.Decision decision = decision(
            player,
            MagicPath.GRAVE,
            MagicPathRules.ActionKind.TARGET,
            valid
        );
        if (!decision.success()) {
            return fail(player, MagicPath.GRAVE, decision);
        }
        final Mob mob = (Mob) target;
        mob.getPersistentData().putString(GRAVE_OWNER, player.getStringUUID());
        mob.getPersistentData().putLong(GRAVE_EXPIRATION, player.level().getGameTime() + 144_000L);
        mob.setTarget(null);
        mob.setPersistenceRequired();
        if (mob instanceof CorpseEntity corpse) {
            CorpseRuntime.notifyGraveBind(corpse, (ServerLevel) player.level());
        }
        return succeed(player, MagicPath.GRAVE, decision);
    }

    private static InteractionResult skyTarget(final ServerPlayer player, final LivingEntity target) {
        final MagicPathRules.Decision decision = decision(
            player,
            MagicPath.SKY,
            MagicPathRules.ActionKind.TARGET,
            target != player
        );
        if (!decision.success()) {
            return fail(player, MagicPath.SKY, decision);
        }
        target.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 60, 1));
        target.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 240, 0));
        return succeed(player, MagicPath.SKY, decision);
    }

    private static InteractionResult commandOwned(
        final ServerPlayer player,
        final BlockPos position,
        final String ownerKey,
        final MagicPath path
    ) {
        final ServerLevel level = (ServerLevel) player.level();
        final List<Mob> owned = level.getEntitiesOfClass(
            Mob.class,
            path == MagicPath.INFERNAL ? player.getBoundingBox().inflate(50.0, 15.0, 50.0)
                : player.getBoundingBox().inflate(32.0),
            mob -> !(mob instanceof CorpseEntity) && ownedBy(player, mob, ownerKey)
        );
        final List<CorpseEntity> bodies = GRAVE_OWNER.equals(ownerKey)
            ? boundedOwnedBodies(player, level)
            : List.of();
        final MagicPathRules.Decision decision = decision(
            player,
            path,
            MagicPathRules.ActionKind.WORLD,
            !owned.isEmpty() || !bodies.isEmpty()
        );
        if (!decision.success()) {
            return fail(player, path, decision);
        }
        owned.forEach(mob -> {
            mob.setTarget(null);
            if (path == MagicPath.INFERNAL) mob.setLastHurtByMob(null);
            mob.getNavigation().moveTo(position.getX() + 0.5, position.getY() + 1.0, position.getZ() + 0.5, 1.1);
        });
        for (final CorpseEntity body : bodies) {
            if (!CorpseRuntime.takeGraveDirectiveToken(level)) {
                break;
            }
            CorpseRuntime.deliverGraveDirective(body, level, position);
        }
        return succeed(player, path, decision);
    }

    /**
     * Bounded exact-Body Grave command discovery: at most two scans per level tick,
     * a raw snapshot of at most 64 Bodies inside the existing 32-block box before
     * owner filtering, deterministic UUID ordering, and normal failure when the
     * budget is exhausted or no owned Body is inside the bounded snapshot.
     */
    private static List<CorpseEntity> boundedOwnedBodies(final ServerPlayer player, final ServerLevel level) {
        if (!CorpseRuntime.takeGraveScanToken(level)) {
            return List.of();
        }
        final java.util.ArrayList<CorpseEntity> raw = new java.util.ArrayList<>();
        level.getEntities().get(
            net.minecraft.world.level.entity.EntityTypeTest.forClass(CorpseEntity.class),
            player.getBoundingBox().inflate(32.0),
            body -> {
                raw.add(body);
                return raw.size() >= 64
                    ? net.minecraft.util.Continuation.ABORT
                    : net.minecraft.util.Continuation.CONTINUE;
            }
        );
        return raw.stream()
            .filter(body -> ownedBy(player, body, GRAVE_OWNER))
            .sorted(Comparator.comparing(CorpseEntity::getUUID))
            .toList();
    }

    private static InteractionResult evaporate(final ServerPlayer player, final BlockPos center) {
        final ServerLevel level = (ServerLevel) player.level();
        final List<BlockPos> fluids = BlockPos.betweenClosedStream(center.offset(-2, -2, -2), center.offset(2, 2, 2))
            .filter(level::isLoaded)
            .filter(pos -> level.getFluidState(pos).is(MagicCompatibilityTags.IMP_EVAPORATABLE_FLUIDS))
            .filter(pos -> MagicBlockProtection.mayReplace(level, pos, player))
            .limit(32)
            .map(BlockPos::immutable)
            .toList();
        final MagicPathRules.Decision decision = decision(
            player,
            MagicPath.IMP,
            MagicPathRules.ActionKind.WORLD,
            !fluids.isEmpty()
        );
        if (!decision.success()) {
            return fail(player, MagicPath.IMP, decision);
        }
        fluids.forEach(pos -> level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()));
        level.sendParticles(ParticleTypes.CLOUD, center.getX() + 0.5, center.getY() + 1.0, center.getZ() + 0.5, 24, 2, 1, 2, 0.02);
        return succeed(player, MagicPath.IMP, decision);
    }

    private static boolean inAbyss(final ServerPlayer player) {
        return player.level().dimension().equals(com.kadamitas.warlockery.item.AbyssalBanishment.DIMENSION);
    }

    private static boolean allowedRecall(final MagicPathState.Recall recall) {
        return !recall.dimension().equals(com.kadamitas.warlockery.item.AbyssalBanishment.DIMENSION.identifier());
    }

    private static boolean teleport(final ServerPlayer player, final MagicPathState.Recall recall) {
        if (inAbyss(player) || !allowedRecall(recall)) return false;
        final ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, recall.dimension());
        final ServerLevel destination = player.level().getServer().getLevel(dimension);
        if (destination == null) {
            return false;
        }
        if (com.kadamitas.warlockery.dream.SpiritWorldRuntime.isSpiritWorld(destination)
            && !com.kadamitas.warlockery.dream.SpiritWorldRuntime.isDreaming(player)) {
            return com.kadamitas.warlockery.dream.SpiritWorldRuntime.enterAt(player,
                new Vec3(recall.position().getX() + 0.5, recall.position().getY() + 1.0,
                    recall.position().getZ() + 0.5));
        }
        destination.getChunkAt(recall.position());
        return player.teleportTo(
            destination,
            recall.position().getX() + 0.5,
            recall.position().getY() + 1.0,
            recall.position().getZ() + 0.5,
            Set.of(),
            player.getYRot(),
            player.getXRot(),
            true
        );
    }

    private static InteractionResult launchEarthBlock(final ServerPlayer player, final BlockPos position, final Direction face) {
        final ServerLevel level = (ServerLevel) player.level();
        final BlockState state = level.getBlockState(position);
        final boolean rock = face.getAxis().isHorizontal();
        // A loose rock needs a free edge clockwise from the selected side.
        final BlockPos edge = rock ? position.relative(face.getClockWise()) : position;
        final boolean valid = state.is(rock ? MagicCompatibilityTags.THROWABLE_ROCKS : MagicCompatibilityTags.EARTH_CONTROLLED_BLOCKS)
            && !state.isAir()
            && (!rock || level.isLoaded(edge) && !com.kadamitas.warlockery.util.BlockSupport.blocksMotion(level.getBlockState(edge)))
            && MagicBlockProtection.mayReplace(level, position, player);
        final MagicPathRules.Decision decision = rock
            ? MagicPathRules.decide(MagicPathState.has(player, MagicPath.OVERWORLD),
                MagicPathState.reserve(player, MagicPath.OVERWORLD), 3, valid)
            : decision(player, MagicPath.OVERWORLD, MagicPathRules.ActionKind.WORLD, valid);
        if (!decision.success()) {
            return fail(player, MagicPath.OVERWORLD, decision);
        }
        if (rock) {
            final var stone = new net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball(level, player,
                new net.minecraft.world.item.ItemStack(com.kadamitas.warlockery.registry.ModItems.ALL.get("ingredient_rock").get()));
            stone.setPos(Vec3.atCenterOf(position));
            stone.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, 1.5F, 1.0F);
            if (!level.removeBlock(position, false)) return InteractionResult.FAIL;
            if (!level.addFreshEntity(stone)) {
                level.setBlockAndUpdate(position, state);
                return InteractionResult.FAIL;
            }
            return succeed(player, MagicPath.OVERWORLD, decision);
        }
        final FallingBlockEntity projectile = FallingBlockEntity.fall(level, position, state);
        final Vec3 look = player.getLookAngle();
        final Vec3 direction = look.lengthSqr() == 0.0 ? new Vec3(0, 0, 1) : look.normalize();
        projectile.setDeltaMovement(direction.scale(1.35).add(0, 0.45, 0));
        projectile.setHurtsEntities(6.0F, 20);
        return succeed(player, MagicPath.OVERWORLD, decision);
    }

    private static InteractionResult skyLaunch(final ServerPlayer player) {
        final MagicPathRules.Decision decision = decision(player, MagicPath.SKY, MagicPathRules.ActionKind.SELF, true);
        if (!decision.success()) {
            return fail(player, MagicPath.SKY, decision);
        }
        player.setDeltaMovement(player.getDeltaMovement().add(0.0, 1.1, 0.0));
        player.syncVelocity = true;
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 300, 0));
        return succeed(player, MagicPath.SKY, decision);
    }

    private static InteractionResult updraft(final ServerPlayer player, final BlockPos center) {
        final List<LivingEntity> targets = ((ServerLevel) player.level()).getEntitiesOfClass(
            LivingEntity.class,
            new AABB(center).inflate(4.0),
            LivingEntity::isAlive
        );
        final MagicPathRules.Decision decision = decision(
            player,
            MagicPath.SKY,
            MagicPathRules.ActionKind.WORLD,
            !targets.isEmpty()
        );
        if (!decision.success()) {
            return fail(player, MagicPath.SKY, decision);
        }
        targets.forEach(target -> {
            target.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 40, 0));
            target.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 240, 0));
        });
        return succeed(player, MagicPath.SKY, decision);
    }

    private static void cushionOverworldFall(final ServerPlayer player, final LivingDamageEvent.Pre event) {
        final BlockPos below = player.blockPosition().below();
        final ServerLevel level = (ServerLevel) player.level();
        if (!level.getBlockState(below).is(MagicCompatibilityTags.OVERWORLD_LANDING_BLOCKS)
            || !MagicBlockProtection.mayReplace(level, below, player)
            || !MagicPathState.spend(player, MagicPath.OVERWORLD, player.isShiftKeyDown() ? 10 : 5)) {
            return;
        }
        event.setNewDamage(0.0F);
        player.resetFallDistance();
        if (player.isShiftKeyDown()) {
            BrewExplosion.detonate(level, player, player, new Vec3(player.getX(), below.getY() + 0.5,
                player.getZ()), 3.0F, Level.ExplosionInteraction.BLOCK);
        } else {
            final ItemStack drop = new ItemStack(level.getBlockState(below).getBlock());
            if (level.removeBlock(below, false)) Block.popResource(level, below, drop);
        }
    }

    private static MagicPathRules.Decision decision(
        final ServerPlayer player,
        final MagicPath path,
        final MagicPathRules.ActionKind action,
        final boolean valid
    ) {
        final int cost = path.cost(action);
        return MagicPathRules.decide(
            MagicPathState.has(player, path),
            MagicPathState.reserve(player, path),
            cost,
            valid
        );
    }

    private static InteractionResult succeed(
        final ServerPlayer player,
        final MagicPath path,
        final MagicPathRules.Decision decision
    ) {
        MagicPathState.spend(player, path, decision.reserveSpent());
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult fail(
        final ServerPlayer player,
        final MagicPath path,
        final MagicPathRules.Decision decision
    ) {
        show(player, path, decision.diagnostic());
        return InteractionResult.FAIL;
    }

    private static InteractionResult invalidTarget(final ServerPlayer player, final MagicPath path) {
        show(player, path, MagicPathRules.Diagnostic.INVALID_TARGET);
        return InteractionResult.FAIL;
    }

    private static void show(
        final ServerPlayer player,
        final MagicPath path,
        final MagicPathRules.Diagnostic diagnostic
    ) {
        final ChatFormatting color = diagnostic == MagicPathRules.Diagnostic.READY
            ? ChatFormatting.GRAY
            : ChatFormatting.RED;
        final Component pathName = path == null
            ? Component.translatable("item.warlockery.arcane_focus")
            : Component.translatable("magic_path.warlockery." + path.id());
        final Component message = switch (diagnostic) {
            case NOT_ATTUNED -> Component.translatable(diagnostic.messageKey());
            case INVALID_TARGET -> Component.translatable(diagnostic.messageKey(), pathName);
            case READY -> pathName;
            case INSUFFICIENT_RESERVE -> Component.translatable(
                diagnostic.messageKey(),
                pathName,
                path == null ? 0 : MagicPathState.reserve(player, path),
                path == null ? 0 : MagicPathState.maximumReserve(player, path)
            );
        };
        player.sendOverlayMessage(message.copy().withStyle(color));
    }

    private static void effect(
        final LivingEntity target,
        final net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect,
        final int duration,
        final int amplifier
    ) {
        target.addEffect(new MobEffectInstance(effect, duration, amplifier, true, false));
    }
}
