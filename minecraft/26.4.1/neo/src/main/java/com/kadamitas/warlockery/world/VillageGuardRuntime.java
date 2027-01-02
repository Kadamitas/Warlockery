package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.brew.BrewMarkerKind;
import com.kadamitas.warlockery.brew.BrewMarkerState;
import com.kadamitas.warlockery.entity.guard.VillageGuardEntity;
import com.kadamitas.warlockery.entity.guard.VillageReputation;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.goblin.GoblinEntity;
import com.kadamitas.warlockery.entity.guardian.IronboundSentinelEntity;
import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.world.SettlementFortificationRules.Offset;
import com.kadamitas.warlockery.world.VillageAssaultRules.SettlementKind;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class VillageGuardRuntime {
    private static final int TARGET_RADIUS = 32;
    private static final int RANGED_COOLDOWN_TICKS = 35;
    private static final double MAX_RANGED_DISTANCE_SQUARED = 30.0 * 30.0;
    private static final ConcurrentHashMap<UUID, Long> LAST_SHOT = new ConcurrentHashMap<>();

    private VillageGuardRuntime() {
    }

    public static void registerEvents() {
        NeoForge.EVENT_BUS.addListener(
            (PlayerInteractEvent.EntityInteract event) -> handleInteract(event)
        );
        NeoForge.EVENT_BUS.addListener(
            (LivingDamageEvent.Pre event) -> handleSettlementAttack(event)
        );
    }

    public static void tick(final ServerLevel level) {
        if (level.getGameTime() % 5L != 0L || level.players().isEmpty()) {
            return;
        }
        VillageReputation.tick(level);
        final Set<UUID> visited = new HashSet<>();
        level.players().forEach(player -> level.getEntitiesOfClass(
            Mob.class,
            new AABB(player.blockPosition()).inflate(96.0, 48.0, 96.0),
            mob -> isSettlementGuard(mob) || mob instanceof IronGolem golem && golem.getTarget() instanceof VillageGuardEntity
        ).stream()
            .filter(guard -> visited.add(guard.getUUID()))
            .forEach(guard -> {
                if (guard instanceof VillageGuardEntity human) {
                    if (human.getTarget() == null && !BrewMarkerState.isActive(human, BrewMarkerKind.PARALYSIS)) {
                        patrol(level, human);
                    }
                } else if (guard instanceof IronGolem golem) {
                    if (golem.getTarget() instanceof VillageGuardEntity) golem.stopBeingAngry();
                    if (isHumanSettlementGuard(golem)) {
                        VillageGuardDuty.migrate(level, golem, guardCenter(golem), guardRadius(golem).orElse(32));
                    } else if (isHobgoblinSettlementGuard(golem)) {
                        tickGuard(level, golem);
                    }
                }
            }));
        if (level.getGameTime() % 1_200L == 0L) {
            LAST_SHOT.keySet().retainAll(visited);
        }
    }

    public static boolean isSettlementGuard(final Entity entity) {
        return entity instanceof VillageGuardEntity || entity.entityTags().contains(SettlementFortificationRuntime.GUARD_TAG);
    }

    public static boolean isHumanSettlementGuard(final Entity entity) {
        return entity instanceof VillageGuardEntity || isSettlementGuard(entity)
            && entity.entityTags().contains(SettlementFortificationRuntime.HUMAN_GUARD_TAG);
    }

    public static boolean isHobgoblinSettlementGuard(final Entity entity) {
        return isSettlementGuard(entity)
            && entity.entityTags().contains(SettlementFortificationRuntime.HOBGOBLIN_GUARD_TAG);
    }

    private static boolean handleInteract(final PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
            || !(event.getTarget() instanceof Villager villager)
            || !isCommissionableTarget(villager)) {
            return false;
        }
        if (!VillageGuardDuty.recruit(player, villager, event.getItemStack())) return false;
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        return true;
    }

    private static void handleSettlementAttack(final LivingDamageEvent.Pre event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        LivingEntity victim = event.getEntity();
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker)
            || event.getSource().getDirectEntity() == victim || event.getNewDamage() <= 0.0F) return;

        if (victim instanceof VillageGuardEntity && attacker instanceof IronGolem golem) {
            if (golem.getTarget() instanceof VillageGuardEntity) golem.stopBeingAngry();
            event.setNewDamage(0.0F);
            return;
        }

        // Guard retaliation uses HurtByTargetGoal. Bites have their own narrower witness check.
        if (victim instanceof VillageGuardEntity guard && guard.isBeingBitten()) return;
        if (attacker instanceof ServerPlayer player && !player.isCreative() && !player.isSpectator()
            && (victim instanceof ArcaneCreature resident && resident.creatureKind() == CreatureKind.HOBGOBLIN
                || isHobgoblinSettlementGuard(victim))) {
            level.getEntitiesOfClass(Mob.class, new AABB(victim.blockPosition()).inflate(48.0, 24.0, 48.0),
                VillageGuardRuntime::isHobgoblinSettlementGuard).stream().filter(guard -> guard.canAttack(attacker)
                && !BrewMarkerState.isActive(guard, BrewMarkerKind.PARALYSIS)).forEach(guard -> guard.setTarget(attacker));
        }
    }

    private static void tickGuard(final ServerLevel level, final IronGolem guard) {
        LivingEntity target = guard.getTarget();
        if (target == null || !target.isAlive() || guard.distanceToSqr(target) > 48.0 * 48.0
            || VillageGuardEntity.isProtectedMage(target)
            || target instanceof IronboundSentinelEntity sentinel && sentinel.isRitualGuard()) {
            target = nearestThreat(level, guard).orElse(null);
            guard.setTarget(target);
        }
        if (target == null) {
            patrol(level, guard);
            return;
        }
        final long lastShot = LAST_SHOT.getOrDefault(guard.getUUID(), Long.MIN_VALUE / 2L);
        final long elapsed = level.getGameTime() - lastShot;
        if (elapsed >= RANGED_COOLDOWN_TICKS
            && target.isAlive()
            && guard.distanceToSqr(target) <= MAX_RANGED_DISTANCE_SQUARED) {
            fireSilverBolt(level, guard, target);
            LAST_SHOT.put(guard.getUUID(), level.getGameTime());
        }
    }

    private static Optional<LivingEntity> nearestThreat(final ServerLevel level, final IronGolem guard) {
        return level.getEntitiesOfClass(
                LivingEntity.class,
                guard.getBoundingBox().inflate(TARGET_RADIUS),
                candidate -> candidate != guard && isThreat(candidate)
            ).stream()
            .min(Comparator.comparingDouble(guard::distanceToSqr));
    }

    static boolean isThreat(final LivingEntity candidate) {
        // The dedicated F10 body is the exact Goblin; a human settlement guard treats every one of
        // them as hostile, marked assault member or not, exactly as it did in 1.4.
        if (candidate instanceof GoblinEntity) {
            return true;
        }
        return candidate instanceof Monster && !VillageGuardEntity.isProtectedMage(candidate)
            && !(candidate instanceof IronboundSentinelEntity sentinel && sentinel.isRitualGuard());
    }

    private static void fireSilverBolt(
        final ServerLevel level,
        final IronGolem guard,
        final LivingEntity target
    ) {
        final ItemStack bolt = new ItemStack(ModItems.ALL.get("ingredient_bolt_silver").get());
        final Arrow arrow = new Arrow(level, guard, bolt, null);
        arrow.setBaseDamage(4.0);
        final double x = target.getX() - guard.getX();
        final double z = target.getZ() - guard.getZ();
        final double arc = Math.sqrt(x * x + z * z) * 0.12;
        Projectile.spawnProjectile(arrow, level, bolt, projectile -> projectile.shoot(
            x,
            target.getEyeY() - projectile.getY() + arc,
            z,
            1.8F,
            2.0F
        ));
        guard.playSound(SoundEvents.CROSSBOW_SHOOT, 0.9F, 0.9F + guard.getRandom().nextFloat() * 0.2F);
    }

    private static void patrol(final ServerLevel level, final Mob guard) {
        if (!guard.getNavigation().isDone() && guard.tickCount % 80 != 0) {
            return;
        }
        final Optional<BlockPos> center = guardCenter(guard);
        if (center.isEmpty()) {
            return;
        }
        final SettlementKind kind = isHumanSettlementGuard(guard)
            ? SettlementKind.HUMAN
            : SettlementKind.HOBGOBLIN;
        final List<BlockPos> route = SettlementFortificationRuntime.registeredLayout(level, center.orElseThrow())
            .map(SettlementFortificationData.Layout::patrol).orElse(List.of());
        if (!route.isEmpty()) {
            int nearest = 0;
            for (int i = 1; i < route.size(); i++) {
                if (guard.blockPosition().distSqr(route.get(i)) < guard.blockPosition().distSqr(route.get(nearest))) {
                    nearest = i;
                }
            }
            final int stride = (guard.getUUID().hashCode() & 1) == 0 ? 1 : -1;
            final BlockPos next = route.get(Math.floorMod(nearest + stride, route.size()));
            if (level.hasChunkAt(next) && guard.blockPosition().distSqr(next) <= 32 * 32) {
                guard.getNavigation().moveTo(next.getX() + 0.5, next.getY(), next.getZ() + 0.5, 0.8);
            }
            return;
        }
        final int radius = guardRadius(guard).orElse(SettlementFortificationRules.defaultRadius(kind));
        final List<Offset> waypoints = radius == 1
            ? SettlementFortificationRules.compactPlan(kind).patrolWaypoints()
            : SettlementFortificationRules.patrolWaypoints(SettlementFortificationRules.boundedRadius(kind, radius));
        final int index = Math.floorMod(guard.getUUID().hashCode() + guard.tickCount / 80, waypoints.size());
        final Offset offset = waypoints.get(index);
        final BlockPos horizontal = center.orElseThrow().offset(offset.x(), 0, offset.z());
        if (!level.hasChunkAt(horizontal)) return;
        final BlockPos destination = new BlockPos(
            horizontal.getX(),
            level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, horizontal.getX(), horizontal.getZ()),
            horizontal.getZ()
        );
        guard.getNavigation().moveTo(
            destination.getX() + 0.5,
            destination.getY(),
            destination.getZ() + 0.5,
            0.8
        );
    }

    private static Optional<BlockPos> guardCenter(final Entity guard) {
        return guard.entityTags().stream()
            .filter(tag -> tag.startsWith(SettlementFortificationRuntime.GUARD_CENTER_PREFIX))
            .map(tag -> tag.substring(SettlementFortificationRuntime.GUARD_CENTER_PREFIX.length()))
            .mapToLong(VillageGuardRuntime::parseLongOrSentinel)
            .filter(value -> value != Long.MIN_VALUE)
            .mapToObj(BlockPos::of)
            .findFirst();
    }

    private static Optional<Integer> guardRadius(final Entity guard) {
        return guard.entityTags().stream()
            .filter(tag -> tag.startsWith(SettlementFortificationRuntime.GUARD_RADIUS_PREFIX))
            .map(tag -> tag.substring(SettlementFortificationRuntime.GUARD_RADIUS_PREFIX.length()))
            .map(VillageGuardRuntime::parseIntOrSentinel)
            .filter(value -> value >= 0)
            .findFirst();
    }

    private static long parseLongOrSentinel(final String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ignored) {
            return Long.MIN_VALUE;
        }
    }

    private static int parseIntOrSentinel(final String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    static boolean isCommissionableTarget(final Villager villager) {
        return villager.getType() == EntityTypes.VILLAGER;
    }
}
