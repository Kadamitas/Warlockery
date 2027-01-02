package com.kadamitas.warlockery.entity.plant;

import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.entity.behavior.HaloReadCache;
import com.kadamitas.warlockery.entity.behavior.Ticks;
import java.util.List;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

public final class LivingRootsRules {
    public static final int ATTRIBUTION_FRESHNESS_TICKS = 40;
    public static final int MAX_CADENCE_SENTINEL = 20_000;
    static final List<BlockPos> SAFE_OFFSETS =
        List.of(new BlockPos(2, 0, 0), new BlockPos(-2, 0, 0), new BlockPos(0, 0, 2), new BlockPos(0, 0, -2),
            new BlockPos(2, 0, 2), new BlockPos(2, 0, -2), new BlockPos(-2, 0, 2), new BlockPos(-2, 0, -2),
            new BlockPos(3, 0, 0), new BlockPos(-3, 0, 0), new BlockPos(0, 0, 3), new BlockPos(0, 0, -3),
            new BlockPos(3, 0, 3), new BlockPos(3, 0, -3), new BlockPos(-3, 0, 3), new BlockPos(-3, 0, -3));
    private static final WeakHashMap<ServerLevel, Quota> QUOTAS = new WeakHashMap<>();

    private LivingRootsRules() {}

    static final int RAW_CANDIDATE_CAP = 8;
    static final int MELEE_CADENCE_TICKS = 20;
    static final int ROUTE_CADENCE_TICKS = 20;
    static final int ROUTE_BACKOFF_TICKS = 100;
    static final int MAX_ROUTE_FAILURES = 3;
    static final double ARRIVAL_DISTANCE_SQUARED = 2.25D;

    private static final double MAX_HEALTH = 20, FOLLOW_RANGE = 35, MOVEMENT_SPEED = .23,
                                ATTACK_DAMAGE = 3, ARMOR = 2;
    static final int XP_REWARD = 5;

    static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, MAX_HEALTH)
            .add(Attributes.FOLLOW_RANGE, FOLLOW_RANGE)
            .add(Attributes.MOVEMENT_SPEED, MOVEMENT_SPEED)
            .add(Attributes.ATTACK_DAMAGE, ATTACK_DAMAGE)
            .add(Attributes.ARMOR, ARMOR)
            .add(Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0);
    }

    static void normalizeLifecycle(Monster root) {
        root.setCanPickUpLoot(false);
        for (var slot : EquipmentSlot.values()) root.setItemSlot(slot, ItemStack.EMPTY);
        restore(root, Attributes.MAX_HEALTH, MAX_HEALTH);
        restore(root, Attributes.FOLLOW_RANGE, FOLLOW_RANGE);
        restore(root, Attributes.MOVEMENT_SPEED, MOVEMENT_SPEED);
        restore(root, Attributes.ATTACK_DAMAGE, ATTACK_DAMAGE);
        restore(root, Attributes.ARMOR, ARMOR);
        restore(root, Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0);
        root.setHealth(Math.min(root.getHealth(), root.getMaxHealth()));
    }

    private static void restore(Monster root,
        net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> key, double base) {
        var attribute = root.getAttribute(key);
        if (attribute == null) return;
        for (String id : List.of("baby", "random_spawn_bonus", "zombie_random_spawn_bonus",
                "leader_zombie_bonus", "reinforcement_caller_charge", "reinforcement_callee_charge")) {
            attribute.removeModifier(net.minecraft.resources.Identifier.withDefaultNamespace(id));
        }
        attribute.setBaseValue(base);
    }

    static CompoundTag saveCooldowns(String actionKey, int actionCooldown, int episodeCooldown) {
        var tag = new CompoundTag();
        tag.putInt("Version", 1);
        tag.putInt(actionKey, actionCooldown);
        tag.putInt("EpisodeCooldownRemaining", episodeCooldown);
        return tag;
    }

    static int readTimer(CompoundTag tag, String key, int maximum) {
        return tag.getIntOr("Version", 0) == 1 ? Ticks.clampRemaining(tag.getIntOr(key, 0), maximum) : 0;
    }

    public static boolean fresh(final long age) { return age >= 0L && age <= ATTRIBUTION_FRESHNESS_TICKS; }
    public static boolean staggeredDue(final int tickCount, final int entityId, final int cadence) {
        return cadence > 0 && Math.floorMod(tickCount + entityId, cadence) == 0;
    }

    public static Quota quota(final ServerLevel level) {
        if (!level.getServer().isSameThread()) return Quota.denied();
        final int tick = level.getServer().getTickCount();
        final Quota quota = QUOTAS.computeIfAbsent(level, ignored -> new Quota());
        quota.reset(tick);
        return quota;
    }

    static boolean hazardActive(Mob mob, ServerLevel level) {
        if (mob.isOnFire() || mob.isInLava()) {
            return true;
        }
        if (mob.hurtTime <= 0 || !staggeredDue(mob.tickCount, mob.getId(), 20)) {
            return false;
        }
        final SafeObservation hazard = observeHazard(level, mob, 18, LivingRootsRules::unsafe);
        return quota(level).reads(hazard.actualReads()) && hazard.safe();
    }

    private static boolean unsafe(BlockState state) {
        return state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.CAMPFIRE)
            || state.is(Blocks.SOUL_CAMPFIRE) || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CACTUS)
            || state.is(Blocks.SWEET_BERRY_BUSH);
    }

    /** One search shares a read and occupancy budget across all escape candidates. */
    static final class EscapeSearch {
        private int remainingReads = 128;
        private int visitsLeft = 32;

        boolean safe(Mob mob, ServerLevel level, BlockPos pos) {
            if (remainingReads <= 0) {
                return false;
            }
            final Quota quota = quota(level);
            final SafeObservation result = observeSafeDestination(level, mob, pos, remainingReads, LivingRootsRules::unsafe);
            if (!quota.reads(result.actualReads())) {
                return false;
            }
            remainingReads -= result.actualReads();
            if (!result.safe() || visitsLeft <= 0) {
                return false;
            }
            final AABB box = mob.getBoundingBox().move(
                pos.getX() + 0.5 - mob.getX(), pos.getY() - mob.getY(), pos.getZ() + 0.5 - mob.getZ());
            final List<Entity> occupants = BoundedEntityQuery.collect(
                level, Entity.class, box, _ -> true, Math.min(8, visitsLeft));
            if (!quota.occupancy(occupants.size())) {
                return false;
            }
            visitsLeft -= occupants.size();
            for (final Entity occupant : occupants) {
                if (occupant != mob && occupant.isAlive() && occupant.canBeCollidedWith(mob)) {
                    return false;
                }
            }
            return true;
        }
    }

    static LivingEntity subject(ServerLevel level, UUID id, ResourceKey<Level> dimension) {
        if (id == null || (dimension != null && dimension != level.dimension())) {
            return null;
        }
        return level.getEntity(id) instanceof LivingEntity living && living.isAlive() ? living : null;
    }

    static boolean shouldCancel(LivingEntity actor) {
        if (actor instanceof Villager villager && (villager.getBrain().hasMemoryValue(MemoryModuleType.BREED_TARGET)
            || villager.getBrain().hasMemoryValue(MemoryModuleType.IS_PANICKING)
            || villager.getBrain().isActive(Activity.PANIC))) {
            return true;
        }
        return actor instanceof Player player && player.isSleeping()
            || actor instanceof AbstractVillager trader && trader.getTradingPlayer() != null
            || actor instanceof Animal animal && animal.isInLove()
            || actor instanceof Raider raider && raider.getCurrentRaid() != null;
    }

    static void stop(Mob mob) {
        mob.getNavigation().stop();
        mob.getMoveControl().setWait();
        mob.setDeltaMovement(0, mob.getDeltaMovement().y, 0);
        mob.setTarget(null);
    }

    public record SafeObservation(boolean safe, int actualReads) {}

    public static SafeObservation observeSafeDestination(final ServerLevel level, final Entity body,
            final BlockPos destination, final int readBudget, final Predicate<BlockState> contactHazard) {
        final AABB moved = body.getBoundingBox().move(destination.getX() + 0.5D - body.getX(),
            destination.getY() - body.getY(), destination.getZ() + 0.5D - body.getZ());
        final HaloReadCache reads = HaloReadCache.forFullScan(level, moved.inflate(1.0D), readBudget);
        if (!reads.ready() || !level.getWorldBorder().isWithinBounds(destination)) return new SafeObservation(false, 0);
        final BlockPos supportPos = destination.below();
        final BlockState support = reads.getBlockState(supportPos);
        final BlockState feet = reads.getBlockState(destination);
        final BlockState head = reads.getBlockState(destination.above());
        boolean clear = !support.hasBlockEntity() && !feet.hasBlockEntity() && !head.hasBlockEntity()
            && support.isFaceSturdy(reads, supportPos, net.minecraft.core.Direction.UP)
            && feet.getFluidState().isEmpty() && head.getFluidState().isEmpty()
            && !contactHazard.test(support) && !contactHazard.test(feet) && !contactHazard.test(head);
        final AABB collisionBox = moved.move(0, 1.0E-3, 0).deflate(1.0E-4);
        final net.minecraft.world.phys.shapes.CollisionContext context =
            net.minecraft.world.phys.shapes.CollisionContext.of(body);
        for (final BlockPos position : BlockPos.betweenClosed(
                BlockPos.containing(collisionBox.minX, collisionBox.minY, collisionBox.minZ),
                BlockPos.containing(collisionBox.maxX, collisionBox.maxY, collisionBox.maxZ))) {
            final BlockState state = reads.getBlockState(position);
            if (state.hasBlockEntity()) clear = false;
            for (final AABB shape : state.getCollisionShape(reads, position, context).toAabbs()) {
                if (shape.move(position).intersects(collisionBox)) clear = false;
            }
        }
        return new SafeObservation(clear && reads.withinContract(), reads.actualReads());
    }

    public static SafeObservation observeHazard(final ServerLevel level, final Entity body, final int readBudget,
            final Predicate<BlockState> contactHazard) {
        final BlockPos min = body.blockPosition().offset(-1, 0, -1);
        final BlockPos max = body.blockPosition().offset(1, 1, 1);
        final HaloReadCache reads = HaloReadCache.forFullScan(level, min, max, readBudget);
        if (!reads.ready()) return new SafeObservation(false, 0);
        boolean hazard = false;
        for (final BlockPos position : BlockPos.betweenClosed(min, max)) {
            final BlockState state = reads.getBlockState(position);
            if (contactHazard.test(state) || state.getFluidState().is(net.minecraft.tags.FluidTags.LAVA)) hazard = true;
        }
        return new SafeObservation(hazard && reads.withinContract(), reads.actualReads());
    }

    public static final class Quota {
        private int tick = Integer.MIN_VALUE;
        private int expensive, paths, entities, sights, reads, occupancy, wails, dreams, melee, bulbs, feedback;
        private boolean allowed = true;
        private static Quota denied() { var q = new Quota(); q.allowed = false; return q; }
        private void reset(final int current) {
            if (tick == current) return;
            tick = current; expensive = paths = entities = sights = reads = occupancy = 0;
            wails = dreams = melee = bulbs = feedback = 0;
        }
        private boolean take(final int amount, final int used, final int cap) { return allowed && amount >= 0 && used + amount <= cap; }
        public boolean expensive() { if (!take(1, expensive, 16)) return false; expensive++; return true; }
        public boolean path() { if (!take(1, paths, 8)) return false; paths++; return true; }
        public boolean entities(int n) { if (!take(n, entities, 128)) return false; entities += n; return true; }
        public boolean sight() { if (!take(1, sights, 32)) return false; sights++; return true; }
        public boolean reads(int n) { if (!take(n, reads, 512)) return false; reads += n; return true; }
        public boolean occupancy(int n) { if (!take(n, occupancy, 128)) return false; occupancy += n; return true; }
        public boolean wail() { if (!take(1, wails, 4)) return false; wails++; return true; }
        public boolean dream() { if (!take(1, dreams, 4)) return false; dreams++; return true; }
        public boolean melee() { if (!take(1, melee, 8)) return false; melee++; return true; }
        public boolean bulb() { if (!take(1, bulbs, 64)) return false; bulbs++; return true; }
        public boolean feedback() { if (!take(1, feedback, 8)) return false; feedback++; return true; }
    }
}
