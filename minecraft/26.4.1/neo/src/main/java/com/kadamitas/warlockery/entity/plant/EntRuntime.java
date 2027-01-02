package com.kadamitas.warlockery.entity.plant;

import com.kadamitas.warlockery.registry.ModSounds;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.entity.behavior.Ticks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;

public final class EntRuntime {
    private static boolean registered;
    private static final WeakHashMap<ServerLevel, EntRules.Quota> QUOTAS = new WeakHashMap<>();

    private EntRuntime() {}

    public static void registerEvents() {
        if (registered) {
            return;
        }
        registered = true;
        NeoForge.EVENT_BUS.addListener((BreakBlockEvent event) -> handleLogBreak(event));
    }

    public static void handleLogBreak(final BreakBlockEvent event) {
        if (MagicBlockProtection.checking(event.getPlayer(), event.getPos())) return;
        if (!(event.getLevel() instanceof ServerLevel level)
            || !(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        if (event.getState().is(BlockTags.LOGS))
            notifyFelling(level, player, event.getPos());
        if (!event.getState().is(WarlockeryTags.Blocks.ENT_SPAWNING_LOGS))
            return;
        final int neighboringLogs = neighboringLogCount(level, event.getPos());
        if (!EntRules.shouldSpawn(neighboringLogs, level.getRandom().nextDouble())) {
            return;
        }
        findSpawnPosition(level, event.getPos())
            .ifPresent(position -> spawn(level, player, event.getPos(), position));
    }

    static int neighboringLogCount(final ServerLevel level, final BlockPos brokenLog) {
        return (int) BlockPos.betweenClosedStream(brokenLog.offset(-1, -1, -1), brokenLog.offset(1, 1, 1))
            .filter(position -> !position.equals(brokenLog))
            .filter(position -> level.getBlockState(position).is(WarlockeryTags.Blocks.ENT_SPAWNING_LOGS))
            .count();
    }

    private static Optional<BlockPos> findSpawnPosition(final ServerLevel level, final BlockPos origin) {
        for (int attempt = 0; attempt < 12; attempt++) {
            final int x = EntRules.horizontalOffset(level.getRandom().nextInt(9), level.getRandom().nextBoolean());
            final int z = EntRules.horizontalOffset(level.getRandom().nextInt(9), level.getRandom().nextBoolean());
            for (int y = 0; y <= EntRules.MAX_VERTICAL_SPAWN_OFFSET; y++) {
                final BlockPos candidate = origin.offset(x, EntRules.verticalOffset(y), z);
                if (canSpawnAt(level, candidate)) {
                    return Optional.of(candidate);
                }
            }
        }
        return Optional.empty();
    }

    private static boolean canSpawnAt(final ServerLevel level, final BlockPos position) {
        if (!level.getWorldBorder().isWithinBounds(position)
            || !level.getBlockState(position.below()).isFaceSturdy(level, position.below(), Direction.UP)) {
            return false;
        }
        for (int height = 0; height < 4; height++) {
            if (!level.getBlockState(position.above(height))
                    .getCollisionShape(level, position.above(height))
                    .isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static void spawn(
        final ServerLevel level, final ServerPlayer player, final BlockPos origin, final BlockPos position) {
        final EntEntity ent = ModEntities.ENT.get().spawn(level, position, EntitySpawnReason.EVENT);
        if (ent == null) {
            return;
        }
        ent.setPersistenceRequired();
        seedFromFelling(ent, player, origin);
        level.sendParticles(ParticleTypes.WITCH, position.getX() + 0.5D, position.getY() + 1.5D,
            position.getZ() + 0.5D, 36, 1.2D, 1.5D, 1.2D, 0.04D);
        level.sendParticles(ParticleTypes.SMOKE, origin.getX() + 0.5D, origin.getY() + 0.5D, origin.getZ() + 0.5D,
            18, 0.5D, 0.8D, 0.5D, 0.02D);
        level.playSound(null, position, ModSounds.voice(CreatureKind.ENT).ambient().get(), SoundSource.HOSTILE, 0.9F, 0.88F);
    }

    public static void tick(final EntEntity ent, final ServerLevel level) {
        final TransientState scratch = ent.entTransient();
        ent.reconcileAnchor();
        ent.warnCooldown = Ticks.decrementLoaded(ent.warnCooldown);
        ent.tendCooldown = Ticks.decrementLoaded(ent.tendCooldown);
        int grievance = ent.grievance;
        scratch.age++;
        if (scratch.evidenceRemaining > 0)
            scratch.evidenceRemaining--;
        if (scratch.routeBackoff > 0)
            scratch.routeBackoff--;

        boolean teleported = scratch.initialized && ent.position().distanceToSqr(scratch.lastPosition) > 64;
        String dimension = level.dimension().identifier().toString();
        boolean dimensionChanged = scratch.dimension != null && !scratch.dimension.equals(dimension);
        scratch.initialized = true;
        scratch.lastPosition = ent.position();
        scratch.dimension = dimension;
        if (teleported)
            cancel(ent, EntRules.Phase.SETTLE);
        if (dimensionChanged) {
            ent.setAnchor(ent.blockPosition());
            cancel(ent, EntRules.Phase.WARDING);
        }
        if (ent.isOnFire() || ent.isInLava() || footprintHazard(ent, level)) {
            if (scratch.phase != EntRules.Phase.ESCAPE)
                cancel(ent, EntRules.Phase.ESCAPE);
            escapeHazard(ent, level, scratch);
            ent.grievance = grievance;
            return;
        } else if (scratch.phase == EntRules.Phase.ESCAPE) {
            cancel(ent, EntRules.Phase.SETTLE);
        }
        if (scratch.phase == EntRules.Phase.ROUSED && scratch.age >= EntRules.ORIENTATION_TICKS) {
            LivingEntity offender = resolve(ent, scratch.pending);
            boolean visible = offender != null && scratch.evidenceRemaining > 0
                && subjectLegal(ent, offender) && sight(ent, offender, level);
            EntRules.Phase oriented =
                EntRules.afterOrientation(grievance, ent.warnCooldown, visible);
            if (oriented == EntRules.Phase.WARN) {
                if (quota(level).tryWarning(level.getServer().isSameThread())) {
                    scratch.phase = EntRules.Phase.WARN;
                    scratch.age = 0;
                    ent.warnCooldown = EntRules.WARN_COOLDOWN_TICKS;
                    feedback(ent, level);
                }
            } else {
                scratch.phase = oriented;
                scratch.age = 0;
            }
            if (scratch.phase == EntRules.Phase.STRIKE) {
                scratch.subject = scratch.pending;
            }
        } else if (scratch.phase == EntRules.Phase.WARN && EntRules.warningExpired(scratch.age)) {
            cancel(ent, EntRules.Phase.SETTLE);
        } else if (scratch.phase == EntRules.Phase.STRIKE) {
            LivingEntity subject = resolve(ent, scratch.subject);
            boolean legal = subjectLegal(ent, subject);
            if (subject != null && EntRules.staggeredDue(ent.tickCount, ent.getId(), 10)) {
                if (sight(ent, subject, level))
                    scratch.sightLoss = 0;
                else
                    scratch.sightLoss += 10;
            }
            if (!legal || scratch.sightLoss >= 40 || EntRules.strikeExpired(scratch.age))
                cancel(ent, EntRules.Phase.SETTLE);
            else if (ent.distanceToSqr(subject) <= ent.getBbWidth() * ent.getBbWidth() + subject.getBbWidth()
                && sight(ent, subject, level) && EntRules.pathDue(ent.tickCount, ent.getId())
                && quota(level).tryMelee(level.getServer().isSameThread())) {
                ent.doHurtTarget(level, subject);
            } else if (EntRules.pathDue(ent.tickCount, ent.getId()) && scratch.routeBackoff == 0
                && quota(level).tryPath(level.getServer().isSameThread())) {
                int route = requestPath(ent, subject.getX(), subject.getY(), subject.getZ(), scratch, false);
                if (route == 2) {
                    cancel(ent, EntRules.Phase.SETTLE);
                    scratch.routeBackoff = EntRules.ROUTE_BACKOFF_TICKS;
                }
            }
        } else if (scratch.phase == EntRules.Phase.SETTLE) {
            if (ent.distanceToSqr(ent.anchor().getX() + .5, ent.anchor().getY(), ent.anchor().getZ() + .5) <= 4)
                cancel(ent, EntRules.Phase.WARDING);
            else if (EntRules.settleExpired(scratch.age)) {
                ent.setAnchor(ent.blockPosition());
                cancel(ent, EntRules.Phase.WARDING);
            } else if (EntRules.pathDue(ent.tickCount, ent.getId()) && scratch.routeBackoff == 0
                && quota(level).tryPath(level.getServer().isSameThread())) {
                int route =
                    requestPath(ent, ent.anchor().getX() + .5, ent.anchor().getY(), ent.anchor().getZ() + .5, scratch, true);
                if (route == 1)
                    ent.setAnchor(ent.blockPosition());
            }
        } else if (scratch.phase == EntRules.Phase.TEND) {
            if (tendGrove(ent, level)) {
                ent.tendCooldown = EntRules.TEND_COOLDOWN;
            }
            scratch.phase = EntRules.Phase.WARDING;
            cancel(ent, EntRules.Phase.WARDING);
        } else if (scratch.phase == EntRules.Phase.WARDING
            && EntRules.staggeredDue(ent.tickCount, ent.getId(), 100))
            grievance = EntRules.decayGrievance(grievance, 100);
        if (scratch.phase == EntRules.Phase.WARDING && ent.tendCooldown == 0) {
            if (EntRules.staggeredDue(ent.tickCount, ent.getId(), EntRules.TEND_INTERVAL)
                && ent.getRandom().nextInt(EntRules.TEND_CHANCE) == 0
                && quota(level).tryTendJob(level.getServer().isSameThread())) {
                scratch.phase = EntRules.Phase.TEND;
                scratch.age = 0;
            }
        }
        ent.grievance = grievance;
    }

    private static boolean tendGrove(final EntEntity ent, final ServerLevel level) {
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return false;
        }

        final BlockPos origin = ent.blockPosition();
        final HaloReadCache cache =
            new HaloReadCache(level, origin.offset(-13, -4, -13), origin.offset(13, 5, 13), 896);
        if (!cache.admit() || !cache.haloLoaded() || !cache.admit()
            || !level.getWorldBorder().isWithinBounds(new AABB(cache.min.getX(), cache.min.getY(), cache.min.getZ(),
                cache.max.getX() + 1, cache.max.getY() + 1, cache.max.getZ() + 1))) {
            return false;
        }
        int saplings = 0;
        for (final BlockPos pos : BlockPos.betweenClosed(origin.offset(-4, -2, -4), origin.offset(4, 2, 4))) {
            final BlockState state = cache.getBlockState(pos);
            if (!cache.withinContract()) {
                return false;
            }
            if (!state.isAir() && state.getBlock().asItem().builtInRegistryHolder().is(ItemTags.SAPLINGS)
                && ++saplings >= 12) {
                return false;
            }
        }

        if (!cache.admit()) {
            return false;
        }
        // The cap and quota count all dropped items, including rejected candidates.
        ItemEntity sapling = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (final ItemEntity item :
            BoundedEntityQuery.collect(level, ItemEntity.class, ent.getBoundingBox().inflate(8.0), _ -> true, 8)) {
            if (!chargeRawVisit(level)) {
                return false;
            }

            if (!item.isAlive() || !item.getItem().is(ItemTags.SAPLINGS)
                || !(item.getItem().getItem() instanceof BlockItem)) {
                continue;
            }
            final double distance = ent.distanceToSqr(item);
            if (distance < nearest) {
                sapling = item;
                nearest = distance;
            }
        }
        if (sapling == null) {
            return false;
        }
        final BlockState planted = ((BlockItem) sapling.getItem().getItem()).getBlock().defaultBlockState();
        final BlockPos center = sapling.blockPosition();
        final var reader = cache.levelReader();
        BlockPos chosen = null;
        nearest = Double.POSITIVE_INFINITY;
        for (final BlockPos pos : BlockPos.betweenClosed(center.offset(-4, -2, -4), center.offset(4, 2, 4))) {
            if (cache.getBlockState(pos).isAir() && planted.canSurvive(reader, pos) && cache.withinContract()) {
                final double distance = center.distSqr(pos);
                if (distance < nearest) {
                    chosen = pos.immutable();
                    nearest = distance;
                }
            }
            if (!cache.withinContract()) {
                return false;
            }
        }
        if (chosen == null || !cache.admit() || !chargeBlockEdit(level)
            || !level.setBlockAndUpdate(chosen, planted)) {
            return false;
        }
        sapling.getItem().shrink(1);
        if (sapling.getItem().isEmpty()) {
            sapling.discard();
        }
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, chosen.getX() + 0.5, chosen.getY() + 0.6,
            chosen.getZ() + 0.5, 6, 0.25, 0.25, 0.25, 0.0);
        return true;
    }

    public static void afterHurt(final EntEntity ent, final LivingEntity attacker) {
        if (!(ent.level() instanceof ServerLevel level))
            return;
        preemptTending(ent);
        if (!EntRules.reactionAllowed(
                true, 0, subjectCandidateLegal(ent, attacker), sight(ent, attacker, level)))
            return;
        ent.grievance = EntRules.addDamageGrievance(ent.grievance);
        if (ent.entTransient().phase == EntRules.Phase.WARN
            && attacker.getUUID().equals(ent.entTransient().pending)) {
            ent.entTransient().phase = EntRules.Phase.STRIKE;
            ent.entTransient().subject = attacker.getUUID();
            ent.entTransient().age = 0;
        } else
            rouse(ent, attacker);
    }

    public static void confront(final EntEntity ent, final ServerPlayer player) {
        ent.setAnchor(ent.blockPosition());
        ent.grievance = EntRules.MAX_GRIEVANCE;
        final TransientState scratch = ent.entTransient();
        scratch.phase = EntRules.Phase.STRIKE;
        scratch.subject = player.getUUID();
        scratch.age = 0;
        ent.setTarget(player);
    }

    public static void seedFromFelling(final EntEntity ent, final ServerPlayer player, final BlockPos origin) {
        ent.setAnchor(origin);
        ent.grievance = 20;
        rouse(ent, player);
    }

    private static void notifyFelling(ServerLevel level, ServerPlayer player, BlockPos broken) {
        EntRules.Quota quota = quota(level);
        boolean thread = level.getServer().isSameThread();
        if (!quota.tryNoticeScan(thread))
            return;
        java.util.ArrayList<EntEntity> raw = new java.util.ArrayList<>();
        level.getEntities(EntityTypeTest.forClass(EntEntity.class),
            new net.minecraft.world.phys.AABB(broken).inflate(16), _ -> true, raw, 4);
        for (int index = 0; index < raw.size(); index++)
            if (!quota.tryRawEntityVisit(thread))
                return;
        raw.stream()
            .filter(ent
                -> EntRules.insideClaim(ent.anchor().getX(), ent.anchor().getY(),
                    ent.anchor().getZ(), broken.getX(), broken.getY(), broken.getZ()))
            .sorted(java.util.Comparator
                    .comparingDouble(
                        (EntEntity ent) -> ent.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(broken)))
                    .thenComparing(EntEntity::getUUID))
            .limit(2)
            .forEach(ent -> {
                if (!quota.tryNotice(thread))
                    return;
                ent.grievance = EntRules.addFellingGrievance(ent.grievance);
                rouse(ent, player);
            });
    }

    private static void rouse(EntEntity ent, LivingEntity offender) {
        preemptTending(ent);
        TransientState s = ent.entTransient();
        if (s.phase == EntRules.Phase.WARN && offender.getUUID().equals(s.pending)) {
            if (ent.level() instanceof ServerLevel level
                && EntRules.reactionAllowed(
                    true, 0, subjectLegal(ent, offender), sight(ent, offender, level))) {
                s.phase = EntRules.Phase.STRIKE;
                s.subject = s.pending;
                s.age = 0;
            } else
                cancel(ent, EntRules.Phase.SETTLE);
            return;
        }
        s.phase = EntRules.Phase.ROUSED;
        s.pending = offender.getUUID();
        s.evidenceRemaining = 40;
        s.age = 0;
    }

    private static void preemptTending(EntEntity ent) {
        if (ent.entTransient().phase == EntRules.Phase.TEND)
            cancel(ent, EntRules.Phase.WARDING);
    }

    private static LivingEntity resolve(EntEntity ent, UUID id) {
        if (id == null)
            return null;
        var entity = ((ServerLevel) ent.level()).getEntity(id);
        return entity instanceof LivingEntity living && living.isAlive() && !living.isInvulnerable() ? living
                                                                                                     : null;
    }

    public static void cancel(EntEntity ent, EntRules.Phase next) {
        TransientState s = ent.entTransient();
        s.clear();
        s.phase = next;
        ent.setTarget(null);
        ent.getNavigation().stop();
        ent.getMoveControl().setWait();
        var d = ent.getDeltaMovement();
        ent.setDeltaMovement(0, d.y, 0);
    }

    private static boolean sight(EntEntity ent, LivingEntity target, ServerLevel level) {
        return quota(level).trySightRay(level.getServer().isSameThread()) && ent.hasLineOfSight(target);
    }

    private static boolean subjectCandidateLegal(EntEntity ent, LivingEntity subject) {
        if (subject == null)
            return false;
        var brain = subject.getBrain();
        boolean special = subject.isSleeping() || subject instanceof Villager villager && villager.isTrading();
        boolean playerLegal = !(subject instanceof Player p) || !p.isCreative() && !p.isSpectator();
        boolean raid = !brain.isActive(Activity.RAID) && !brain.isActive(Activity.PRE_RAID);
        boolean panic = !brain.isActive(Activity.PANIC) && !brain.hasMemoryValue(MemoryModuleType.IS_PANICKING);
        boolean breeding = !(subject instanceof Animal animal && animal.isInLove())
            && !brain.hasMemoryValue(MemoryModuleType.BREED_TARGET);
        return EntRules.subjectLegal(subject.isAlive() && !subject.isRemoved(), subject.level() == ent.level(),
                   subject != ent && !(subject instanceof EntEntity), !special, playerLegal,
                   !subject.isInvulnerable(), raid, panic, breeding)
            && EntRules.insideLeash(
                ent.anchor().getX(), ent.anchor().getY(), ent.anchor().getZ(), subject.getX(), subject.getY(), subject.getZ())
            && ent.distanceToSqr(subject) <= 576;
    }

    private static boolean subjectLegal(EntEntity ent, LivingEntity subject) {
        return subjectCandidateLegal(ent, subject) && ent.grievance >= 20;
    }

    private static int requestPath(
        EntEntity ent, double x, double y, double z, TransientState s, boolean allowReanchor) {
        var path = ent.getNavigation().createPath(x, y, z, 0);
        if (path != null && path.canReach() && ent.getNavigation().moveTo(path, 1)) {
            s.routeFailures = 0;
            return 0;
        }
        EntRules.RouteResolution failure = allowReanchor ? EntRules.settleRouteFailure(s.routeFailures)
                                                         : EntRules.strikeRouteFailure(s.routeFailures);
        s.routeFailures = failure.failures();
        s.routeBackoff = failure.backoff();
        if (failure.reanchor()) {
            ent.getNavigation().stop();
            return 1;
        }
        return failure.phase() == EntRules.Phase.SETTLE ? 2 : 0;
    }

    private static boolean footprintHazard(EntEntity ent, ServerLevel level) {
        if (!EntRules.staggeredDue(ent.tickCount, ent.getId(), 20))
            return false;
        var halo = ent.getBoundingBox().inflate(1);
        HaloReadCache cache = new HaloReadCache(level, halo, 128);
        if (!cache.admit() || !cache.haloLoaded())
            return false;
        for (BlockPos p : BlockPos.betweenClosed(cache.min, cache.max)) {
            var state = cache.getBlockState(p);
            if (!cache.withinContract())
                return false;
            if (contactHazard(state))
                return true;
        }
        return false;
    }

    private static void escapeHazard(EntEntity ent, ServerLevel level, TransientState s) {
        boolean thread = level.getServer().isSameThread();
        EntRules.Quota quota = quota(level);
        if (s.routeBackoff > 0 || !EntRules.pathDue(ent.tickCount, ent.getId()) || !quota.tryExpensive(thread))
            return;
        int[][] offsets = {{6, 0, 0}, {-6, 0, 0}, {0, 0, 6}, {0, 0, -6}, {4, 0, 4}, {-4, 0, 4}, {4, 0, -4},
            {-4, 0, -4}, {3, 1, 0}, {-3, 1, 0}, {0, 1, 3}, {0, 1, -3}, {2, 2, 2}, {-2, 2, 2}, {2, 2, -2},
            {-2, 2, -2}};
        int occupancyVisits = 0, safeCandidates = 0, safeActualReads = 0;
        for (int[] o : offsets) {
            if (safeCandidates >= 16 || !quota.trySafeDestinationVisit(thread))
                break;
            safeCandidates++;
            BlockPos p = ent.blockPosition().offset(o[0], o[1], o[2]);
            var box = ent.getBoundingBox().move(
                p.getX() + .5 - ent.getX(), p.getY() - ent.getY(), p.getZ() + .5 - ent.getZ());
            var cache = new HaloReadCache(level, box.inflate(1), 128 - safeActualReads);

            if (!level.getWorldBorder().isWithinBounds(box))
                continue;

            if (!cache.haloLoaded())
                continue;
            if (!safeBody(ent, box, cache)) {
                safeActualReads += cache.actualReads();
                continue;
            }
            safeActualReads += cache.actualReads();
            ArrayList<Entity> occupants = new ArrayList<>();
            int remaining = Math.min(8, 32 - occupancyVisits);
            if (remaining <= 0)
                break;

            level.getEntities(EntityTypeTest.forClass(Entity.class), box, e -> e != ent, occupants, remaining);
            occupancyVisits += occupants.size();
            for (int index = 0; index < occupants.size(); index++)
                if (!chargeRawVisit(level))
                    return;
            if (occupants.stream().anyMatch(entity -> entity.canBeCollidedWith(ent)))
                continue;
            if (quota.tryPath(thread)) {
                requestPath(ent, p.getX() + .5, p.getY(), p.getZ() + .5, s, false);
                return;
            }
        }
        s.routeFailures = EntRules.routeFailuresAfter(s.routeFailures);
        if (EntRules.routeExhausted(s.routeFailures)) {
            s.routeBackoff = 100;
            s.routeFailures = 0;
        }
    }

    private static boolean safeBody(EntEntity ent, net.minecraft.world.phys.AABB box, HaloReadCache cache) {
        boolean supported = false;
        int floorY = net.minecraft.util.Mth.floor(box.minY - 1.0E-6D);
        for (int x = net.minecraft.util.Mth.floor(box.minX); x <= net.minecraft.util.Mth.floor(box.maxX - 1.0E-6D);
            x++)
            for (int z = net.minecraft.util.Mth.floor(box.minZ);
                z <= net.minecraft.util.Mth.floor(box.maxZ - 1.0E-6D); z++) {
                BlockPos floor = new BlockPos(x, floorY, z);
                var state = cache.getBlockState(floor);
                if (!cache.withinContract())
                    return false;
                if (!state.getFluidState().isEmpty() || contactHazard(state))
                    return false;
                supported |= state.isFaceSturdy(cache, floor, Direction.UP);
            }
        if (!supported)
            return false;
        var bodyShape = net.minecraft.world.phys.shapes.Shapes.create(box);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                 BlockPos.containing(box.maxX - 1.0E-6D, box.maxY - 1.0E-6D, box.maxZ - 1.0E-6D))) {
            var state = cache.getBlockState(pos);
            if (!cache.withinContract() || !state.getFluidState().isEmpty() || contactHazard(state))
                return false;
            var collision = state.getCollisionShape(cache, pos);
            if (!collision.isEmpty()
                && net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(
                    collision.move(pos.getX(), pos.getY(), pos.getZ()), bodyShape,
                    net.minecraft.world.phys.shapes.BooleanOp.AND))
                return false;
        }
        return cache.withinContract();
    }

    private static boolean contactHazard(net.minecraft.world.level.block.state.BlockState state) {
        return state.is(net.minecraft.tags.BlockTags.FIRE)
            || state.getFluidState().is(net.minecraft.tags.FluidTags.LAVA)
            || state.is(net.minecraft.world.level.block.Blocks.CACTUS)
            || state.is(net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH);
    }

    private static void feedback(EntEntity ent, ServerLevel level) {
        if (!quota(level).tryFeedback(level.getServer().isSameThread()))
            return;
        level.playSound(null, ent.blockPosition(), ModSounds.voice(CreatureKind.ENT).ambient().get(), SoundSource.HOSTILE, .5f, 1.04f);
        level.sendParticles(ParticleTypes.SMOKE, ent.getX(), ent.getY() + 1, ent.getZ(), 8, .4, .5, .4, 0);
    }

    public static final class TransientState {
        EntRules.Phase phase = EntRules.Phase.WARDING;
        UUID pending;
        UUID subject;
        int age, evidenceRemaining, sightLoss, routeFailures, routeBackoff;
        boolean initialized;
        net.minecraft.world.phys.Vec3 lastPosition = net.minecraft.world.phys.Vec3.ZERO;
        String dimension;
        void clear() {
            phase = EntRules.Phase.WARDING;
            pending = null;
            subject = null;
            age = evidenceRemaining = sightLoss = routeFailures = routeBackoff = 0;
        }
        public EntRules.Phase phase() {
            return phase;
        }
    }

    static EntRules.Quota quota(ServerLevel level) {
        int tick = level.getServer().getTickCount();
        EntRules.Quota q = QUOTAS.get(level);
        if (q == null || q.serverTick() != tick) {
            q = EntRules.Quota.fresh(tick);
            QUOTAS.put(level, q);
        }
        return q;
    }

    static boolean chargeReads(ServerLevel level, int amount) {
        return quota(level).tryChargedReads(amount, level.getServer().isSameThread());
    }

    static boolean chargeRawVisit(ServerLevel level) {
        return quota(level).tryRawEntityVisit(level.getServer().isSameThread());
    }

    static boolean chargeBlockEdit(ServerLevel level) {
        return quota(level).tryBlockEdit(level.getServer().isSameThread());
    }

    static final class HaloReadCache implements net.minecraft.world.level.BlockGetter {
        private final ServerLevel level;
        final BlockPos min, max;
        private final int budget;
        private final Map<BlockPos, net.minecraft.world.level.block.state.BlockState> cache = new HashMap<>();
        private int reads, admissions;
        private boolean rejected;
        HaloReadCache(ServerLevel level, net.minecraft.world.phys.AABB halo, int budget) {
            this(level, BlockPos.containing(halo.minX, halo.minY, halo.minZ),
                BlockPos.containing(halo.maxX, halo.maxY, halo.maxZ), budget);
        }
        HaloReadCache(ServerLevel level, BlockPos min, BlockPos max, int budget) {
            this.level = level;
            this.min = min.immutable();
            this.max = max.immutable();
            this.budget = Math.max(0, budget);
        }
        boolean admit() {
            if (admissions >= 64) {
                rejected = true;
                return false;
            }
            admissions++;
            return true;
        }
        boolean haloLoaded() {
            for (int x = min.getX() >> 4; x <= max.getX() >> 4; x++)
                for (int z = min.getZ() >> 4; z <= max.getZ() >> 4; z++)
                    if (!level.getChunkSource().hasChunk(x, z))
                        return false;
            return true;
        }
        boolean withinContract() {
            return !rejected;
        }
        int actualReads() {
            return reads;
        }
        @Override
        public net.minecraft.world.level.block.state.BlockState getBlockState(BlockPos position) {
            if (position.getX() < min.getX() || position.getX() > max.getX() || position.getY() < min.getY()
                || position.getY() > max.getY() || position.getZ() < min.getZ() || position.getZ() > max.getZ()) {
                rejected = true;
                return net.minecraft.world.level.block.Blocks.VOID_AIR.defaultBlockState();
            }
            BlockPos key = position.immutable();
            var found = cache.get(key);
            if (found != null)
                return found;
            if (reads >= budget || !chargeReads(level, 1)) {
                rejected = true;
                return net.minecraft.world.level.block.Blocks.VOID_AIR.defaultBlockState();
            }
            reads++;
            var state = level.getBlockState(key);
            cache.put(key, state);
            return state;
        }
        @Override
        public net.minecraft.world.level.material.FluidState getFluidState(BlockPos position) {
            return getBlockState(position).getFluidState();
        }
        @Override
        public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(BlockPos position) {
            rejected = true;
            return null;
        }
        @Override
        public int getHeight() {
            return level.getHeight();
        }
        @Override
        public int getMinY() {
            return level.getMinY();
        }
        net.minecraft.world.level.LevelReader levelReader() {
            return (net.minecraft.world.level.LevelReader) java.lang.reflect.Proxy.newProxyInstance(
                net.minecraft.world.level.LevelReader.class.getClassLoader(),
                new Class<?>[] {net.minecraft.world.level.LevelReader.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getBlockState" -> getBlockState((BlockPos) args[0]);
                    case "getFluidState" -> getFluidState((BlockPos) args[0]);
                    case "getBlockEntity" -> getBlockEntity((BlockPos) args[0]);
                    case "getHeight" ->
                        args == null || args.length == 0 ? getHeight() : reject(method.getReturnType());
                    case "getMinY" -> getMinY();
                    case "toString" -> "HaloReadCache.LevelReader";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> reject(method.getReturnType());
                });
        }
        private Object reject(Class<?> type) {
            rejected = true;
            if (!type.isPrimitive())
                return null;
            if (type == boolean.class)
                return false;
            if (type == int.class)
                return 0;
            if (type == long.class)
                return 0L;
            if (type == double.class)
                return 0D;
            if (type == float.class)
                return 0F;
            if (type == short.class)
                return (short) 0;
            if (type == byte.class)
                return (byte) 0;
            if (type == char.class)
                return (char) 0;
            return null;
        }
    }
}
