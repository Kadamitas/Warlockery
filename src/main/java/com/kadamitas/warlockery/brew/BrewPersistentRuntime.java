package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.item.EquipmentSetEffects;
import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.brew.custom.CustomBrewTriggerData;
import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.network.ModNetwork;
import com.kadamitas.warlockery.ritual.hex.HexRuntime;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

public final class BrewPersistentRuntime {
    private static boolean registered;

    private BrewPersistentRuntime() {
    }

    public static synchronized void registerEvents() {
        if (registered) {
            return;
        }
        registered = true;
        LivingDamageEvent.BUS.addListener((Predicate<LivingDamageEvent>) BrewPersistentRuntime::handleDamage);
        LivingEvent.LivingTickEvent.BUS.addListener(BrewPersistentRuntime::tick);
        LivingDropsEvent.BUS.addListener(BrewPersistentRuntime::handleDrops);
        LivingDeathEvent.BUS.addListener(BrewPersistentRuntime::handleDeath);
        PlayerEvent.Clone.BUS.addListener(BrewPersistentRuntime::handleClone);
        PlayerInteractEvent.RightClickBlock.BUS.addListener(CustomBrewTriggerData::handleBlockUse);
        PlayerInteractEvent.RightClickItem.BUS.addListener(event -> {
            BrewRitualDelivery.onItemUse(event.getEntity(), event.getItemStack());
        });
        PlayerInteractEvent.RightClickBlock.BUS.addListener(event -> {
            BrewRitualDelivery.onItemUse(event.getEntity(), event.getItemStack());
        });
        TickEvent.LevelTickEvent.Post.BUS.addListener(event -> {
            if (event.level() instanceof ServerLevel level) {
                BrewWorldData.get(level).tick(level);
                CustomBrewTriggerData.get(level).tick(level);
            }
        });
        EntityTeleportEvent.EntityRandom.BUS.addListener(
            (Predicate<EntityTeleportEvent.EntityRandom>) BrewPersistentRuntime::cancelTeleport
        );
        EntityTeleportEvent.EnderPearl.BUS.addListener(
            (Predicate<EntityTeleportEvent.EnderPearl>) BrewPersistentRuntime::cancelTeleport
        );
        EntityTeleportEvent.ChorusFruit.BUS.addListener(
            (Predicate<EntityTeleportEvent.ChorusFruit>) BrewPersistentRuntime::cancelTeleport
        );
    }

    public static void tick(final LivingEvent.LivingTickEvent event) {
        final LivingEntity target = event.getEntity();
        if (!(target.level() instanceof ServerLevel level)) {
            return;
        }
        FixedBrewRuntime.tick(level, target);
        final boolean hasMarkers = BrewMarkerState.removeExpired(target);
        BrewAdvancedActions.tick(level, target);
        if (!hasMarkers) {
            return;
        }
        BrewVitality.tick(level, target);
        BrewGrowthActions.tick(level, target);
        BrewDefenses.tick(level, target);
        tickSwimming(level, target);
        final int snowTicks = BrewMarkerState.remainingTicks(target, BrewMarkerKind.SNOW_TRAIL);
        if (snowTicks > 0 && snowTicks % 10 == 0) {
            tickSnowTrail(level, target);
        }
        if (BrewMarkerState.isActive(target, BrewMarkerKind.SINKING) && HexRuntime.tickSinking(target)) {
            target.syncVelocity = true;
        }
        if (BrewMarkerState.isActive(target, BrewMarkerKind.CURSED_LEAPING)) {
            tickCursedLeaping(target);
        }
        if (target.tickCount % 5 == 0) {
            tickFear(target);
            tickGrotesque(level, target);
        }
        if (target.tickCount % 20 != 0) {
            return;
        }
        tickErosion(target);
        if (BrewMarkerState.isActive(target, BrewMarkerKind.OVERHEATING)) {
            HexRuntime.tickOverheating(level, target);
        }
        tickSleeping(level, target);
        tickDepths(level, target);
        tickTint(target);
        if (target.tickCount % 40 == 0) {
            tickContagion(level, target, BrewMarkerKind.DISEASE);
            tickContagion(level, target, BrewMarkerKind.INFECTION);
        }
    }

    public static boolean handleDamage(final LivingDamageEvent event) {
        final float original = event.getAmount();
        final float amount = BrewDefenses.damage(event.getEntity(), event.getSource(), original);
        event.setAmount(amount);
        return original > 0.0F && amount <= 0.0F;
    }

    public static boolean cancelTeleport(final EntityTeleportEvent event) {
        return event.getEntity() instanceof LivingEntity target
            && (target.level().dimension().equals(com.kadamitas.warlockery.item.AbyssalBanishment.DIMENSION)
                || event instanceof EntityTeleportEvent.EnderPearl && target instanceof Player player
                    && EquipmentSetEffects.wearsCompleteHunterSet(player)
                || BrewMarkerState.isActive(target, BrewMarkerKind.ENDER_INHIBITION));
    }

    public static void handleDeath(final LivingDeathEvent event) {
        final LivingEntity target = event.getEntity();
        final DamageSource source = event.getSource();
        com.kadamitas.warlockery.item.InfusedBrewItem.onDeath(target, source);
        BrewInheritance.snapshot(target);
        if (target.level() instanceof ServerLevel level && BrewMarkerState.isActive(target, BrewMarkerKind.REINCARNATE)) {
            BrewAdvancedActions.reincarnate(level, target, source);
        }
    }

    public static void handleDrops(final LivingDropsEvent event) {
        if (!(event.getEntity() instanceof Player) && (event.getEntity().entityTags().contains(BrewAdvancedStatus.RAISED)
            || event.getEntity().entityTags().contains(CreatureBehaviorState.NO_DROPS))) {
            event.getDrops().clear();
            return;
        }
        BrewInheritance.capture(event.getEntity(), event.getDrops());
    }

    public static void handleClone(final PlayerEvent.Clone event) {
        if (!event.isWasDeath()) {
            BrewMarkerState.copyActive(event.getOriginal(), event.getEntity());
            return;
        }
        BrewInheritance.restore(event.getOriginal(), event.getEntity());
    }

    private static void tickSwimming(final ServerLevel level, final LivingEntity target) {
        if (!BrewMarkerState.isActive(target, BrewMarkerKind.SWIM_BOOST) || !target.isInWater()) {
            return;
        }
        final boolean paralyzed = BrewMarkerState.isActive(target, BrewMarkerKind.PARALYSIS);
        final double factor;
        if (target instanceof ServerPlayer player && player.getLastClientInput().forward() && !paralyzed) {
            factor = 1.24;
        } else if (!(target instanceof Player) && paralyzed && level.getGameTime() % 10 == 3) {
            factor = 1.15 + 0.03 * BrewMarkerState.strength(target, BrewMarkerKind.SWIM_BOOST);
        } else {
            return;
        }
        target.setDeltaMovement(target.getDeltaMovement().multiply(factor, 1.0, factor));
        target.syncVelocity = true;
    }

    private static void tickErosion(final LivingEntity target) {
        if (!BrewMarkerState.isActive(target, BrewMarkerKind.EROSION)) {
            return;
        }
        for (final EquipmentSlot slot : EquipmentSlot.VALUES) {
            final ItemStack stack = target.getItemBySlot(slot);
            if (stack.isDamageableItem()) {
                stack.hurtAndBreak(1, target, slot);
            }
        }
    }

    private static void tickCursedLeaping(final LivingEntity target) {
        if (!target.onGround() || Math.floorMod(target.tickCount + target.getId(), 40) != 0) {
            return;
        }
        final double direction = Math.floorMod(target.getId() * 37 + target.tickCount, 360) * Math.PI / 180.0;
        target.addDeltaMovement(new Vec3(Math.cos(direction) * 0.25, 1.05, Math.sin(direction) * 0.25));
        target.syncVelocity = true;
    }

    private static void tickFear(final LivingEntity target) {
        if (!(target instanceof Mob mob) || !BrewMarkerState.isActive(target, BrewMarkerKind.FEAR)) {
            return;
        }
        BrewMarkerState.origin(target, BrewMarkerKind.FEAR)
            .map(Vec3::atCenterOf)
            .ifPresent(origin -> flee(mob, origin, 1.35));
    }

    private static void tickGrotesque(final ServerLevel level, final LivingEntity subject) {
        if (!BrewMarkerState.isActive(subject, BrewMarkerKind.GROTESQUE)) {
            return;
        }
        BoundedEntityQuery.collect(
            level, Mob.class, subject.getBoundingBox().inflate(10.0),
            mob -> mob != subject && mob.isAlive()
                && !mob.typeHolder().is(BrewCompatibilityTags.GROTESQUE_IMMUNE),
            48
        ).forEach(mob -> flee(mob, subject.position(), 1.25));
    }

    private static void flee(final Mob mob, final Vec3 threat, final double speed) {
        Vec3 direction = mob.position().subtract(threat);
        if (direction.horizontalDistanceSqr() < 1.0E-6) {
            direction = mob.getLookAngle().reverse();
        }
        final Vec3 destination = mob.position().add(direction.normalize().scale(10.0));
        mob.setTarget(null);
        mob.getNavigation().moveTo(destination.x, mob.getY(), destination.z, speed);
    }

    private static void tickSleeping(final ServerLevel level, final LivingEntity target) {
        if (!BrewMarkerState.isActive(target, BrewMarkerKind.SLEEPING)) {
            return;
        }
        target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1, true, false, true));
        target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, true, false, true));
        if (target instanceof ServerPlayer player && !SpiritWorldRuntime.isDreaming(player)) {
            SpiritWorldRuntime.enterFromSleepingBrew(player);
        }
    }

    private static void tickSnowTrail(final ServerLevel level, final LivingEntity target) {
        for (int index = 0; index < 4; index++) {
            final BlockPos pos = BlockPos.containing(
                target.getX() + (index % 2 == 0 ? -0.25 : 0.25), target.getY(),
                target.getZ() + (index < 2 ? -0.25 : 0.25)
            );
            final var snow = Blocks.SNOW.defaultBlockState();
            if (level.isLoaded(pos) && level.isEmptyBlock(pos) && level.getBiome(pos).value().getBaseTemperature() < 1.6F
                && snow.canSurvive(level, pos) && MagicBlockProtection.mayReplace(level, pos, target)) {
                level.setBlockAndUpdate(pos, snow);
            }
        }
        if (target.getType() == EntityTypes.SNOW_GOLEM && level.getRandom().nextInt(20) == 0) {
            level.explode(target, target.getX(), target.getY(), target.getZ(), 3.0F, Level.ExplosionInteraction.NONE);
            BrewTerrainRuntime.coverWithSnow(level, target.blockPosition(), 8, target);
            target.discard();
        }
    }

    private static void tickDepths(final ServerLevel level, final LivingEntity target) {
        if (!BrewMarkerState.isActive(target, BrewMarkerKind.DEPTHS)) {
            return;
        }
        final var marker = BrewMarkerState.data(target, BrewMarkerKind.DEPTHS).orElseThrow();
        final boolean submerged = target.getFluidHeight(FluidTags.WATER) > target.getBbHeight() * 0.75;
        final int current = target.getAirSupply();
        final int remaining = submerged ? target.getMaxAirSupply()
            : Math.min(current, marker.getIntOr("depths_air", current)) - 40;
        final int air = submerged ? remaining : Math.max(0, remaining);
        marker.putInt("depths_air", air);
        target.setAirSupply(air);
        if (!submerged && remaining <= -20) {
            target.hurtServer(level, target.damageSources().drown(), 2.0F);
        }
    }

    private static void tickTint(final LivingEntity target) {
        final int ticks = BrewMarkerState.remainingTicks(target, BrewMarkerKind.TINT_SKIN);
        if (ticks > 0) {
            ModNetwork.broadcastBrewTint(target, BrewMarkerState.color(target, BrewMarkerKind.TINT_SKIN, 0x7FBAB4), ticks);
        }
    }

    private static void tickContagion(
        final ServerLevel level,
        final LivingEntity carrier,
        final BrewMarkerKind kind
    ) {
        final int remaining = BrewMarkerState.remainingTicks(carrier, kind);
        if (remaining <= 0) {
            return;
        }
        final int duration = Math.max(100, remaining / 2);
        final boolean disease = kind == BrewMarkerKind.DISEASE;
        BoundedEntityQuery.collect(
            level, LivingEntity.class, carrier.getBoundingBox().inflate(disease ? 3.5 : 2.5),
            target -> target != carrier && target.isAlive() && !BrewMarkerState.isActive(target, kind),
            disease ? 8 : 4
        ).forEach(target -> {
            BrewMarkerState.apply(target, kind, duration);
            target.addEffect(new MobEffectInstance(MobEffects.POISON, 240, disease ? 1 : 0));
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 400, disease ? 1 : 0));
        });
    }
}
