package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.entity.goblin.AbstractGoblinMerchantEntity.PickStep;
import com.kadamitas.warlockery.entity.goblin.AbstractGoblinMerchantEntity.WorkGesture;
import com.kadamitas.warlockery.entity.goblin.AbstractGoblinMerchantEntity.WorkScan;
import com.kadamitas.warlockery.entity.goblin.GoblinConstruction.BlockPlacement;
import com.kadamitas.warlockery.entity.goblin.GoblinConstruction.HutBuild;
import com.kadamitas.warlockery.entity.goblin.GoblinConstruction.HutMaterials;
import com.kadamitas.warlockery.entity.goblin.GoblinEnclaveRules.CombatRole;
import com.kadamitas.warlockery.entity.goblin.GoblinEnclaveRules.Intent;
import com.kadamitas.warlockery.entity.goblin.GoblinEnclaveRules.Period;
import com.kadamitas.warlockery.entity.goblin.GoblinEnclaveRules.RelationEvent;
import com.kadamitas.warlockery.entity.goblin.GoblinEnclaveRules.Responder;
import com.kadamitas.warlockery.entity.goblin.GoblinEnclaveRules.RouteFailure;
import com.kadamitas.warlockery.entity.goblin.GoblinEnclaveRules.TargetClass;
import com.kadamitas.warlockery.entity.goblin.GoblinEnclaveRules.WorkAvailability;
import com.kadamitas.warlockery.entity.guard.VillageGuardEntity;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.world.GoblinEnclaveData;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.InventoryCarrier;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The only server-side F10 Goblin behavior controller and the sole owner of ordinary Goblin
 * navigation. The body's four executors declare LOOK only, so nothing here ever contends for MOVE.
 *
 * <p>Every scan, charged block read, entity visit, navigation request, claim, transaction, and
 * feedback pulse is counted against the declared hard budgets. No method here enumerates a
 * dimension's entity list, forces or creates a chunk ticket, calls a chunk-loading accessor, holds a
 * mutable block snapshot across ticks, retains a live entity, or writes another family's data.</p>
 *
 * <p>Every world-editing job runs the declared eight-stage transaction inside one server tick:
 * plan, claim, validate, reserve, revalidate, commit, settle, and - on any failure - rollback of the
 * exact prior block states and the exact reserved inventory before the claim is released.</p>
 */
public final class GoblinEnclaveRuntime {
    private static final double WORK_SPEED = 0.85D;
    private static final double URGENT_SPEED = 1.2D;
    private static final double REACH_SQUARED = 9.0D;
    private static final double PICKUP_SQUARED = 4.0D;

    private GoblinEnclaveRuntime() {
    }

    public static final class Counters {
        long entityVisits;
        long chargedBlockReads;
        long navigationRequests;
        long transactionsRolledBack;
        long editsApplied;
        long editsRestored;
        long feedbackPulses;
        long decisions;

        public long entityVisits() { return entityVisits; }
        public long chargedBlockReads() { return chargedBlockReads; }
        public long navigationRequests() { return navigationRequests; }
        public long transactionsRolledBack() { return transactionsRolledBack; }
        public long editsApplied() { return editsApplied; }
        public long editsRestored() { return editsRestored; }
        public long feedbackPulses() { return feedbackPulses; }
        public long decisions() { return decisions; }
    }

    /**
     * Execution scratch rebuilt after every load. Nothing here is meaning: losing it can delay work
     * by at most one cadence but can never replay a birth, block edit, trade, attack, or transfer.
     */
    public static final class TransientState {
        boolean reconciled;
        int decisionCooldownTicks;
        int perceptionCooldownTicks;
        int memberCooldownTicks;
        int workScanCooldownTicks;
        int siteScanCooldownTicks;
        int navigationCooldownTicks;
        int guardCheckCooldownTicks;
        int feedbackCooldownTicks;
        int miningCooldownTicks;
        boolean hazardActive;
        boolean evadingGuard;
        BlockPos defenseOrigin;
        boolean sheltered;
        /**
         * The overworld day this body last observed. Seeded from the live clock on load rather than
         * zeroed, so relogging can never hand a merchant a fresh restock quota.
         */
        long observedDay = UNSEEDED_DAY;
        WorkAvailability work = WorkAvailability.none();
        HutBuild hut;
        final Plan plan = new Plan();
        final int[] scanCursors = WorkScan.newCursors();

        public void resetForLoad() {
            reconciled = false;
            decisionCooldownTicks = 0;
            perceptionCooldownTicks = 0;
            memberCooldownTicks = 0;
            workScanCooldownTicks = 0;
            siteScanCooldownTicks = 0;
            navigationCooldownTicks = 0;
            guardCheckCooldownTicks = 0;
            feedbackCooldownTicks = 0;
            miningCooldownTicks = 0;
            hazardActive = false;
            evadingGuard = false;
            defenseOrigin = null;
            sheltered = false;
            observedDay = UNSEEDED_DAY;
            work = WorkAvailability.none();
            if (hut != null) {
                hut.clear();
                hut = null;
            }
            plan.clear();
            // Not zero: a Goblin that unloads more often than one full rotation would restart the
            // far tail at index 0 every time and never reach the far envelope at all. Unseeded
            // cursors are seeded from the stable identity offset on first use instead.
            java.util.Arrays.fill(scanCursors, -1);
        }

        public boolean hazardActive() {
            return hazardActive;
        }

        public Plan plan() {
            return plan;
        }
    }

    /**
     * The single surveyed plan. Scanning happens once per survey cadence and the concrete chosen
     * position is carried forward here; an executor never rescans, it only revalidates the exact
     * position it was handed. This is what makes BUILD_HUT reachable at all: the site survey and the
     * site execution can no longer race each other for the same cooldown.
     */
    public static final class Plan {
        Optional<BlockPos> mine = Optional.empty();
        Optional<BlockPos> log = Optional.empty();
        Optional<BlockPos> deposit = Optional.empty();
        Optional<BlockPos> hutSite = Optional.empty();
        Optional<BlockPos> tunnel = Optional.empty();
        Optional<BlockPos> flower = Optional.empty();
        boolean bed;

        void clear() {
            mine = Optional.empty();
            log = Optional.empty();
            deposit = Optional.empty();
            hutSite = Optional.empty();
            tunnel = Optional.empty();
            flower = Optional.empty();
            bed = false;
        }

        public Optional<BlockPos> hutSite() {
            return hutSite;
        }

        public Optional<BlockPos> mine() {
            return mine;
        }

        public boolean bed() {
            return bed;
        }
    }

    private static final long UNSEEDED_DAY = Long.MIN_VALUE;
    private static final long TICKS_PER_DAY = 24_000L;

    // ================================================================ entry point

    /** The one live entry point, called from {@code GoblinEntity.customServerAiStep} every tick. */
    public static void tick(final GoblinEntity goblin, final ServerLevel level) {
        if (!GoblinEnclaveRules.isExactGoblin(goblin.creatureKind())
            || goblin.isNoAi() || !goblin.isAlive()) {
            goblin.interruptMining();
            return;
        }
        reconcileOnLoad(goblin, level);
        advanceLoadedTimers(goblin, level);
        if (goblin.isTrading()) {
            if (goblin.goblinEnclaveState().action().intent() == Intent.BUILD_HUT) {
                cancelAction(goblin, level, "trading");
            }
            goblin.interruptMining();
            holdForTrade(goblin);
            return;
        }
        if (tickHazard(goblin, level)) {
            goblin.goblinTransient().evadingGuard = false;
            return;
        }
        if (goblin.colony().assigned()) {
            if (defendQuarry(goblin, level)) goblin.endPrayer();
            else goblin.colony().tick(goblin, level);
            return;
        }
        if (GoblinRescue.tick(goblin, level)) return;
        if (evadeGuard(goblin, level)) return;
        decide(goblin, level);
        execute(goblin, level);
        emitFeedback(goblin, level);
    }

    // ================================================================ lifecycle

    private static void reconcileOnLoad(final GoblinEntity goblin, final ServerLevel level) {
        final TransientState scratch = goblin.goblinTransient();
        if (scratch.reconciled) {
            return;
        }
        scratch.reconciled = true;
        // Stagger every cadence by a stable identity offset so a reloaded batch never spikes.
        final int offset = GoblinEnclaveRules.stableOffset(
            goblin.getUUID(), GoblinEnclaveRules.MAX_SCHEDULE_OFFSET_TICKS + 1
        );
        scratch.decisionCooldownTicks = offset % GoblinEnclaveRules.DECISION_INTERVAL_TICKS;
        scratch.guardCheckCooldownTicks = scratch.decisionCooldownTicks;
        scratch.perceptionCooldownTicks = offset % GoblinEnclaveRules.PERCEPTION_INTERVAL_TICKS;
        scratch.memberCooldownTicks = offset % GoblinEnclaveRules.MEMBER_INTERVAL_TICKS;
        scratch.observedDay = Math.floorDiv(level.getOverworldClockTime(), TICKS_PER_DAY);

        GoblinEnclaveState state = goblin.goblinEnclaveState();
        // The persisted anchor key is still intact here, so any lease this Goblin left behind is
        // released from the real record BEFORE the anchor can be invalidated below. Doing it after
        // would strand the lease in a record this Goblin never visits again and nothing ever ages.
        state.anchor().enclaveKey().ifPresent(key ->
            GoblinEnclaveData.get(level).releaseClaimsOf(key, goblin.getUUID())
        );
        // A committed action, claim, target, and material reservation never survive an unload: a
        // transaction cannot span a tick, so it cannot span a save either.
        state = state.releaseAction().withCombat(GoblinEnclaveState.Combat.none());
        final String dimension = dimensionOf(level);
        final boolean anchorInvalid = !state.anchor().present()
            || state.anchor().dimension().map(stored -> !stored.equals(dimension)).orElse(true)
            || state.anchor().position()
                .map(anchor -> !level.getWorldBorder().isWithinBounds(anchor)).orElse(true);
        if (anchorInvalid) {
            state = state.withAnchor(GoblinEnclaveState.Anchor.none());
        }
        if (state.patron().depositPreference()
            .map(position -> !level.getWorldBorder().isWithinBounds(position)).orElse(false)) {
            state = state.withPatron(state.patron().expirePreference());
        }
        goblin.setGoblinEnclaveState(state);
    }

    /**
     * Advances every remaining-tick counter by exactly one loaded tick. Schedule catch-up on load
     * expires deadlines and recomputes the current period; it never replays missed work.
     */
    private static void advanceLoadedTimers(final GoblinEntity goblin, final ServerLevel level) {
        final TransientState scratch = goblin.goblinTransient();
        scratch.decisionCooldownTicks = Math.max(0, scratch.decisionCooldownTicks - 1);
        scratch.perceptionCooldownTicks = Math.max(0, scratch.perceptionCooldownTicks - 1);
        scratch.memberCooldownTicks = Math.max(0, scratch.memberCooldownTicks - 1);
        scratch.workScanCooldownTicks = Math.max(0, scratch.workScanCooldownTicks - 1);
        scratch.siteScanCooldownTicks = Math.max(0, scratch.siteScanCooldownTicks - 1);
        scratch.navigationCooldownTicks = Math.max(0, scratch.navigationCooldownTicks - 1);
        scratch.guardCheckCooldownTicks = Math.max(0, scratch.guardCheckCooldownTicks - 1);
        scratch.feedbackCooldownTicks = Math.max(0, scratch.feedbackCooldownTicks - 1);
        scratch.miningCooldownTicks = Math.max(0, scratch.miningCooldownTicks - 1);

        final GoblinEnclaveState state = goblin.goblinEnclaveState();
        final GoblinEnclaveState.Action action = state.action();
        final GoblinEnclaveState updated = state.tickTimers();
        goblin.setGoblinEnclaveState(updated);
        enclaveKey(goblin).ifPresent(key ->
            GoblinEnclaveData.get(level).advanceLoadedTick(key, level.getGameTime())
        );
        // Lease expiry is a tick transition, never a constructor side effect. The state record must
        // not silently end what this branch owns: if it cleared the claim itself, the action would
        // keep its intent, holdsClaim() would read false, the execute guard would be skipped, and
        // two expired Goblins could mutate the same worksite.
        if (action.commitRemainingTicks() > 0 && updated.action().leaseExpired()) {
            cancelAction(goblin, level, "lease expired");
        }
    }

    // ================================================================ hazard

    /**
     * Immediate entity-only hazard observation runs every tick; it reads the two blocks the body
     * already occupies and nothing else, so it costs no spatial query.
     */
    private static boolean tickHazard(final GoblinEntity goblin, final ServerLevel level) {
        final TransientState scratch = goblin.goblinTransient();
        final boolean exposed = goblin.isOnFire()
            || goblin.isInLava()
            || goblin.getAirSupply() <= 0
            || goblin.isFreezing();
        scratch.hazardActive = exposed;
        if (!exposed) {
            return false;
        }
        cancelAction(goblin, level, "hazard");
        final Optional<BlockPos> refuge = goblin.goblinEnclaveState().combat().shelter()
            .or(() -> goblin.goblinEnclaveState().anchor().position());
        refuge.ifPresent(position -> requestNavigation(goblin, level, position, URGENT_SPEED));
        return true;
    }

    /** A lone goblin or pair flees a visible guard. A group of three stands its ground. */
    private static boolean evadeGuard(final GoblinEntity goblin, final ServerLevel level) {
        final TransientState scratch = goblin.goblinTransient();
        if (scratch.evadingGuard && !goblin.getNavigation().isDone()) {
            goblin.setTarget(null);
            return true;
        }
        scratch.evadingGuard = false;
        if (!GoblinEnclaveRules.isDue(scratch.guardCheckCooldownTicks)
            || !GoblinEnclaveRules.isDue(scratch.navigationCooldownTicks)
            || !GoblinEnclaveRules.isDue(goblin.goblinEnclaveState().cadence().retryRemainingTicks())) return false;

        scratch.guardCheckCooldownTicks = GoblinEnclaveRules.DECISION_INTERVAL_TICKS;
        final var guards = BoundedEntityQuery.collect(level, VillageGuardEntity.class,
            goblin.getBoundingBox().inflate(12.0, 3.0, 12.0),
            guard -> guard.isAlive() && goblin.distanceToSqr(guard) <= 144.0 && !goblin.isAlliedTo(guard),
            GoblinEnclaveRules.MAX_ENTITY_RETAINED);
        goblin.goblinCounters().entityVisits += guards.size();
        if (guards.isEmpty()) return false;
        // The eight-block neighborhood includes this goblin. No further count is needed after three.
        final var group = BoundedEntityQuery.collect(level, GoblinEntity.class,
            AABB.ofSize(goblin.position(), 16.0, 16.0, 16.0), GoblinEntity::isAlive, 3);
        goblin.goblinCounters().entityVisits += group.size();
        if (group.size() >= 3) return false;

        final var guard = guards.stream().filter(goblin.getSensing()::hasLineOfSight)
            .min(Comparator.comparingDouble(goblin::distanceToSqr)).orElse(null);
        final BlockPos origin = goblin.blockPosition();
        if (guard == null || !level.hasChunksAt(origin.offset(-16, 0, -16), origin.offset(16, 0, 16))) return false;
        final Vec3 away = LandRandomPos.getPosAway(goblin, 16, 7, guard.position());
        if (away == null || guard.distanceToSqr(away) <= guard.distanceToSqr(goblin)) return false;

        cancelAction(goblin, level, "evading village guard");
        goblin.getNavigation().stop();
        goblin.setTarget(null);
        requestNavigation(goblin, level, BlockPos.containing(away), 0.8D);
        scratch.evadingGuard = !goblin.getNavigation().isDone();
        return scratch.evadingGuard;
    }

    // ================================================================ decision

    private static void decide(final GoblinEntity goblin, final ServerLevel level) {
        final TransientState scratch = goblin.goblinTransient();
        if (!GoblinEnclaveRules.isDue(scratch.decisionCooldownTicks)) {
            return;
        }
        scratch.decisionCooldownTicks = GoblinEnclaveRules.DECISION_INTERVAL_TICKS;
        goblin.goblinCounters().decisions++;

        reconcileEnclave(goblin, level);
        observe(goblin, level);
        reconcilePatron(goblin, level);
        reconcileMerchant(goblin, level);

        final GoblinEnclaveState state = goblin.goblinEnclaveState();
        final Period period = GoblinEnclaveRules.period(
            level.getOverworldClockTime(),
            GoblinEnclaveRules.stableOffset(goblin.getUUID(), GoblinEnclaveRules.MAX_SCHEDULE_OFFSET_TICKS + 1)
        );
        final Intent candidate = GoblinEnclaveRules.selectIntent(
            goblin.isBaby(),
            scratch.hazardActive,
            goblin.isAssaultMember(),
            state.combat().role(),
            goblin.isTrading(),
            period,
            scratch.sheltered,
            state.profession(),
            scratch.work
        );
        final Intent current = state.action().intent();
        if (candidate == current) {
            return;
        }
        if (state.action().holdsClaim() && !GoblinEnclaveRules.interrupts(current, candidate)) {
            return;
        }
        cancelAction(goblin, level, "reprioritized");
        commitIntent(goblin, level, candidate);
    }

    /** Grants at most one enclave claim for the newly selected intent, then commits it. */
    private static void commitIntent(
        final GoblinEntity goblin,
        final ServerLevel level,
        final Intent intent
    ) {
        final Optional<Long> key = enclaveKey(goblin);
        Optional<UUID> claim = Optional.empty();
        if (key.isPresent() && intent != Intent.IDLE && intent != Intent.SEEK_SHELTER) {
            final Optional<BlockPos> site = intent == Intent.BUILD_HUT
                ? goblin.goblinTransient().plan.hutSite : Optional.empty();
            claim = GoblinEnclaveData.get(level)
                .claim(key.orElseThrow(), intent, goblin.getUUID(), site);
        }
        final GoblinEnclaveState state = goblin.goblinEnclaveState();
        goblin.setGoblinEnclaveState(state.withAction(new GoblinEnclaveState.Action(
            intent, claim, state.action().targetId(), Optional.empty(), Optional.empty(),
            GoblinEnclaveRules.leaseTicks(), 0, 0, 0, 0
        )));
    }

    /** Releases the claim, target, destination, and every material reservation transactionally. */
    static void cancelAction(
        final GoblinEntity goblin,
        final ServerLevel level,
        final String reason
    ) {
        goblin.interruptMining();
        final TransientState scratch = goblin.goblinTransient();
        if (scratch.hut != null) {
            scratch.hut.clear();
            scratch.hut = null;
            goblin.showWork(WorkGesture.NONE, BlockPos.ZERO);
        }
        final GoblinEnclaveState state = goblin.goblinEnclaveState();
        if (state.action().intent() == Intent.IDLE && state.action().claimId().isEmpty()) {
            return;
        }
        enclaveKey(goblin).ifPresent(key -> state.action().claimId()
            .ifPresent(claim -> GoblinEnclaveData.get(level).releaseClaim(key, claim)));
        goblin.setGoblinEnclaveState(state.releaseAction());
        goblin.getNavigation().stop();
    }

    // ================================================================ observation

    /**
     * One bounded loaded-section perception pass. The current target and bound patron are preseeded
     * so a generic candidate crowd can never starve them out of the retained set.
     */
    private static void observe(final GoblinEntity goblin, final ServerLevel level) {
        final TransientState scratch = goblin.goblinTransient();
        if (GoblinEnclaveRules.isDue(scratch.perceptionCooldownTicks)) {
            scratch.perceptionCooldownTicks = GoblinEnclaveRules.PERCEPTION_INTERVAL_TICKS;
            acquireTarget(goblin, level, false);
        }
        scratch.sheltered = !level.canSeeSky(goblin.blockPosition())
            || level.getMaxLocalRawBrightness(goblin.blockPosition())
                <= GoblinEnclaveRules.MAX_NATURAL_SPAWN_LIGHT;
        if (!goblin.windingPick() && goblin.goblinEnclaveState().action().intent() != Intent.BUILD_HUT
            && GoblinEnclaveRules.isDue(scratch.workScanCooldownTicks)) {
            scratch.workScanCooldownTicks = GoblinEnclaveRules.WORK_SCAN_INTERVAL_TICKS;
            scratch.work = surveyWork(goblin, level);
        }
    }

    private static void acquireTarget(final GoblinEntity goblin, final ServerLevel level,
                                      final boolean quarry) {
        if (goblin.isBaby()) {
            goblin.setTarget(null);
            return;
        }
        final LivingEntity current = goblin.getTarget();
        final boolean raiding = goblin.isAssaultMember();
        if (current != null && current.isAlive() && goblin.canAttack(current)
            && (raiding || current.getType() != EntityTypes.VILLAGER)) return;

        final int radius = quarry ? GoblinEnclaveRules.DEFENSE_RADIUS : GoblinEnclaveRules.PERCEPTION_RADIUS;
        final List<Mob> visited = BoundedEntityQuery.collect(
            level, Mob.class, goblin.getBoundingBox().inflate(radius, 8.0D, radius),
            mob -> mob.isAlive() && ((!quarry && mob.getType() == EntityTypes.VILLAGER)
                || (!raiding && GoblinDefense.threat(mob))), GoblinEnclaveRules.MAX_ENTITY_VISITS
        );
        goblin.goblinCounters().entityVisits += visited.size();
        // A raid stays on its objective. A working Goblin never leaves the shaft for a villager.
        final Mob target = visited.stream()
            .filter(goblin::canAttack)
            .limit(GoblinEnclaveRules.MAX_ENTITY_RETAINED)
            .filter(mob -> mob.getType() == EntityTypes.VILLAGER ||
                (goblin.distanceToSqr(mob) <= GoblinEnclaveRules.DEFENSE_RADIUS * GoblinEnclaveRules.DEFENSE_RADIUS
                    && goblin.getSensing().hasLineOfSight(mob)))
            .min(Comparator.comparing((Mob mob) -> mob.getType() == EntityTypes.VILLAGER)
                .thenComparingDouble(goblin::distanceToSqr))
            .orElse(null);
        if (current != target) goblin.setTarget(target);
    }

    /** Quarry assignments remain in place while the ordinary melee executor defends the crew. */
    static boolean defendQuarry(final GoblinEntity goblin, final ServerLevel level) {
        final TransientState scratch = goblin.goblinTransient();
        if (goblin.isBaby() || goblin.isAssaultMember() || goblin.isTrading() || scratch.hazardActive) return false;
        if (goblin.getTarget() instanceof Villager) goblin.setTarget(null);
        if (GoblinEnclaveRules.isDue(scratch.perceptionCooldownTicks)) {
            scratch.perceptionCooldownTicks = GoblinEnclaveRules.PERCEPTION_INTERVAL_TICKS;
            acquireTarget(goblin, level, true);
        }
        return defend(goblin, level);
    }

    private static boolean defend(final GoblinEntity goblin, final ServerLevel level) {
        final TransientState scratch = goblin.goblinTransient();
        final LivingEntity target = goblin.getTarget();
        if (target == null || target instanceof Villager || !goblin.canAttack(target)
            || !level.isLoaded(target.blockPosition()) || !level.getWorldBorder().isWithinBounds(target.blockPosition())
            || goblin.distanceToSqr(target) > GoblinEnclaveRules.PERCEPTION_RADIUS * GoblinEnclaveRules.PERCEPTION_RADIUS
            || (scratch.defenseOrigin != null
                && !scratch.defenseOrigin.closerThan(target.blockPosition(), GoblinEnclaveRules.PERCEPTION_RADIUS))) {
            if (target != null && !(target instanceof Villager)) goblin.setTarget(null);
            if (scratch.defenseOrigin != null) endDefense(goblin, level);
            return false;
        }
        if (scratch.defenseOrigin == null) {
            scratch.defenseOrigin = goblin.blockPosition();
            goblin.getNavigation().stop();
        }
        cancelAction(goblin, level, "defending crew");
        if (goblin.isWithinMeleeAttackRange(target)) {
            goblin.getNavigation().stop();
            return true;
        }
        if (!GoblinEnclaveRules.isDue(scratch.navigationCooldownTicks)) return true;
        if (GoblinEnclaveRules.isDue(goblin.goblinEnclaveState().cadence().retryRemainingTicks())) {
            scratch.navigationCooldownTicks = GoblinEnclaveRules.NAVIGATION_INTERVAL_TICKS;
            goblin.goblinCounters().navigationRequests++;
            if (GoblinDefense.approach(goblin, level, target, URGENT_SPEED)) return true;
        }
        goblin.setTarget(null);
        endDefense(goblin, level);
        return false;
    }

    private static void endDefense(final GoblinEntity goblin, final ServerLevel level) {
        goblin.goblinTransient().defenseOrigin = null;
        goblin.getNavigation().stop();
        releaseRole(goblin, level);
    }

    /**
     * One charged work survey per {@link GoblinEnclaveRules#WORK_SCAN_INTERVAL_TICKS}. Every branch
     * is bounded by its own read cap; a survey never reads an unloaded position.
     */
    private static WorkAvailability surveyWork(final GoblinEntity goblin, final ServerLevel level) {
        final Plan plan = goblin.goblinTransient().plan;
        if (goblin.isBaby()) {
            plan.flower = nearestFlower(goblin, level);
            return new WorkAvailability(false, false, false, false, false, false, false,
                plan.flower.isPresent(),
                GoblinEnclaveRules.canDance(sameEnclaveChildren(goblin, level)),
                GoblinEnclaveRules.giftReady(
                    goblin.getMainHandItem().is(net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags.FLOWERS),
                    goblin.goblinEnclaveState().childGiftCooldownTicks()
                ));
        }
        final boolean griefing = level.getGameRules().get(GameRules.MOB_GRIEFING);
        final boolean village = goblin.goblinEnclaveState().anchor().capturedVillage();
        final boolean miner = goblin.goblinProfession() == GoblinProfession.MINER
            && goblin.getMainHandItem().is(WarlockeryTags.Items.HOBGOBLIN_MINING_TOOLS);
        plan.mine = griefing && miner ? nearestMineable(goblin, level) : Optional.empty();
        plan.deposit = goblin.firstCollectibleSlot() >= 0
            ? nearestDeposit(goblin, level) : Optional.empty();
        plan.log = griefing && !village ? nearestNaturalLog(goblin, level) : Optional.empty();
        plan.bed = unclaimedBed(goblin, level);
        // The site survey owns its own 200-tick cadence and keeps the last valid site across the
        // 100-tick work surveys in between, so the executor always has a site to act on.
        if (griefing && !village && GoblinEnclaveRules.isDue(goblin.goblinTransient().siteScanCooldownTicks)) {
            goblin.goblinTransient().siteScanCooldownTicks = GoblinEnclaveRules.SITE_SCAN_INTERVAL_TICKS;
            plan.hutSite = GoblinConstruction.findHutSite(goblin, level);
            plan.tunnel = GoblinConstruction.findTunnelEntrance(goblin, level);
        }
        return new WorkAvailability(
            plan.mine.isPresent(),
            plan.deposit.isPresent(),
            nearestLooseItem(goblin, level).isPresent(),
            plan.log.isPresent(),
            griefing && plan.hutSite.isPresent()
                && GoblinConstruction.hutMaterials(goblin, level).isPresent(),
            griefing && plan.tunnel.isPresent(),
            familyReady(goblin, level),
            false, false, false
        );
    }

    // ================================================================ execution

    private static void execute(final GoblinEntity goblin, final ServerLevel level) {
        if (!goblin.isAssaultMember()
            && (goblin.goblinTransient().defenseOrigin != null
                || (goblin.getTarget() instanceof Mob mob && GoblinDefense.threat(mob)))
            && defend(goblin, level)) return;
        final GoblinEnclaveState state = goblin.goblinEnclaveState();
        // A claim-bearing intent may never execute without a live lease. Checking only when the
        // action still believes it holds one would let a lapsed Goblin keep mutating a worksite.
        if (requiresClaim(state.action().intent()) && !verifyClaim(goblin, level)) {
            cancelAction(goblin, level, "claim lost");
            return;
        }
        if (goblin.isBaby() && state.action().intent() != Intent.SEEK_SHELTER
            && GoblinFamily.followGuardian(goblin, level)) {
            return;
        }
        switch (state.action().intent()) {
            case SEEK_SHELTER -> executeShelter(goblin, level);
            case PATROL -> executePatrol(goblin, level);
            case GATHER_LOOSE -> executeGatherLoose(goblin, level);
            case GATHER_LOG -> executeGatherLog(goblin, level);
            case MINE -> executeMine(goblin, level);
            case DEPOSIT -> executeDeposit(goblin, level);
            case BUILD_HUT -> executeBuildHut(goblin, level);
            case DIG_TUNNEL -> executeDigTunnel(goblin, level);
            case FAMILY -> executeFamily(goblin, level);
            case CHILD_FLOWER -> executeChildFlower(goblin, level);
            case CHILD_DANCE -> executeChildDance(goblin, level);
            case CHILD_GIFT -> executeChildGift(goblin, level);
            case ALARM_WARD, ALARM_HARRY, ALARM_PRESS, ALARM_RESERVE -> executeAlarm(goblin, level);
            case ASSAULT -> executeAssault(goblin, level);
            case TRADE_HOLD -> holdForTrade(goblin);
            case IDLE -> {
            }
        }
    }

    /** Solitary Goblins hold no enclave, so only enclave-scoped work demands a live lease. */
    private static boolean requiresClaim(final Intent intent) {
        return intent.editsWorld() || intent == Intent.DEPOSIT || intent == Intent.FAMILY;
    }

    private static boolean verifyClaim(final GoblinEntity goblin, final ServerLevel level) {
        final Optional<Long> key = enclaveKey(goblin);
        if (key.isEmpty()) {
            return true;
        }
        final Optional<UUID> claim = goblin.goblinEnclaveState().action().claimId();
        return claim.isPresent()
            && GoblinEnclaveData.get(level).holdsClaim(key.orElseThrow(), claim.orElseThrow());
    }

    private static void executeShelter(final GoblinEntity goblin, final ServerLevel level) {
        if (goblin.goblinTransient().sheltered) {
            goblin.getNavigation().stop();
            return;
        }
        goblin.goblinEnclaveState().anchor().position()
            .or(() -> goblin.goblinEnclaveState().combat().shelter())
            .ifPresent(position -> requestNavigation(goblin, level, position, WORK_SPEED));
    }

    private static void executePatrol(final GoblinEntity goblin, final ServerLevel level) {
        goblin.goblinEnclaveState().anchor().position()
            .ifPresent(anchor -> requestNavigation(goblin, level, anchor, WORK_SPEED));
    }

    private static void executeGatherLoose(final GoblinEntity goblin, final ServerLevel level) {
        final Optional<ItemEntity> loose = nearestLooseItem(goblin, level);
        if (loose.isEmpty()) {
            cancelAction(goblin, level, "loose item lost");
            return;
        }
        final ItemEntity item = loose.orElseThrow();
        if (goblin.distanceToSqr(item) > PICKUP_SQUARED) {
            requestNavigation(goblin, level, item.blockPosition(), WORK_SPEED);
            return;
        }
        InventoryCarrier.pickUpItem(level, goblin, goblin, item);
        cancelAction(goblin, level, "gathered");
    }

    /**
     * One tagged natural log at a time, explicitly gated on {@code mobGriefing}, with the exact
     * prior state restored when the edit record cannot be settled.
     */
    private static void executeGatherLog(final GoblinEntity goblin, final ServerLevel level) {
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            cancelAction(goblin, level, "mobGriefing disabled");
            return;
        }
        final Optional<BlockPos> plan = goblin.goblinTransient().plan.log;
        if (plan.isEmpty()) {
            cancelAction(goblin, level, "no log");
            return;
        }
        final BlockPos position = plan.orElseThrow();
        if (goblin.distanceToSqr(Vec3.atCenterOf(position)) > REACH_SQUARED) {
            requestNavigation(goblin, level, position, WORK_SPEED);
            return;
        }
        final Optional<Long> key = enclaveKey(goblin);
        if (key.isEmpty()) {
            cancelAction(goblin, level, "solitary");
            return;
        }
        // Revalidate the exact carried position immediately before the first mutation.
        if (!isHarvestableLog(goblin, level, position)) {
            goblin.goblinTransient().plan.log = Optional.empty();
            cancelAction(goblin, level, "log lost");
            return;
        }
        final long enclave = key.orElseThrow();
        if (!GoblinEnclaveData.get(level).recordEdits(enclave, 1)) {
            cancelAction(goblin, level, "edit budget exhausted");
            return;
        }
        final BlockState original = level.getBlockState(position);
        final ItemStack log = new ItemStack(original.getBlock().asItem());
        final InventorySnapshot snapshot = InventorySnapshot.of(goblin);
        if (log.isEmpty() || !level.destroyBlock(position, false, goblin)) {
            rollback(goblin, level, Map.of(), snapshot,
                () -> GoblinEnclaveData.get(level).releaseEdits(enclave, 1));
            return;
        }
        goblin.goblinCounters().editsApplied++;
        final ItemStack remainder = goblin.getInventory().addItem(log);
        if (!remainder.isEmpty()) {
            Block.popResource(level, position, remainder);
        }
        goblin.goblinTransient().plan.log = Optional.empty();
        settle(goblin, level);
    }

    private static void executeMine(final GoblinEntity goblin, final ServerLevel level) {
        final ItemStack tool = goblin.getMainHandItem();
        if (goblin.isBaby() || goblin.isAssaultMember() || goblin.getTarget() != null
            || goblin.goblinEnclaveState().combat().role() != CombatRole.NONE
            || goblin.goblinProfession() != GoblinProfession.MINER
            || !tool.is(WarlockeryTags.Items.HOBGOBLIN_MINING_TOOLS)
            || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            cancelAction(goblin, level, "no mining authority");
            return;
        }
        if (!GoblinEnclaveRules.isDue(goblin.goblinTransient().miningCooldownTicks)) {
            goblin.interruptMining();
            return;
        }
        final Optional<BlockPos> plan = goblin.goblinTransient().plan.mine;
        if (plan.isEmpty()) {
            cancelAction(goblin, level, "no ore");
            return;
        }
        final BlockPos position = plan.orElseThrow();
        if (goblin.distanceToSqr(Vec3.atCenterOf(position)) > REACH_SQUARED) {
            goblin.interruptMining();
            requestNavigation(goblin, level, position, WORK_SPEED);
            return;
        }
        // Revalidate the exact carried position throughout the swing, before reserving any edits.
        if (!level.isLoaded(position) || !isMineable(goblin, level, position, tool)) {
            goblin.goblinTransient().plan.mine = Optional.empty();
            cancelAction(goblin, level, "ore lost");
            return;
        }
        if (goblin.approachMiningTarget(position, goblin.goblinEnclaveState().action().commitRemainingTicks())) {
            requestNavigation(goblin, level, position, WORK_SPEED);
            return;
        }
        final BlockState original = level.getBlockState(position);
        if (GoblinQuarryDig.supportingWorker(level, position)) {
            cancelAction(goblin, level, "occupied footing");
            return;
        }
        final PickStep step = goblin.advancePick(level, position, original);
        if (step == PickStep.CANCEL) {
            cancelAction(goblin, level, "mining interrupted");
            return;
        }
        if (step == PickStep.WINDUP) {
            return;
        }
        final Optional<Long> key = enclaveKey(goblin);
        if (key.isPresent() && !GoblinEnclaveData.get(level).recordEdits(key.orElseThrow(), 1)) {
            cancelAction(goblin, level, "edit budget exhausted");
            return;
        }
        final boolean enhancedTool = tool.is(WarlockeryTags.Items.ENHANCED_HOBGOBLIN_MINING_TOOLS);
        final List<ItemStack> drops = Block.getDrops(
            original, level, position, level.getBlockEntity(position), goblin, tool
        );
        final InventorySnapshot snapshot = InventorySnapshot.of(goblin);
        if (!level.destroyBlock(position, false, goblin)) {
            rollback(goblin, level, Map.of(), snapshot, () -> key.ifPresent(enclave ->
                GoblinEnclaveData.get(level).releaseEdits(enclave, 1)));
            return;
        }
        goblin.goblinCounters().editsApplied++;
        goblin.confirmPickHit();
        goblin.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
        original.spawnAfterBreak(level, position, tool, false);
        drops.forEach(stack -> {
            final ItemStack remainder = goblin.getInventory().addItem(stack);
            if (!remainder.isEmpty()) {
                Block.popResource(level, position, remainder);
            }
        });
        goblin.goblinTransient().miningCooldownTicks = AbstractGoblinMerchantEntity.miningCooldown(enhancedTool);
        goblin.goblinTransient().plan.mine = Optional.empty();
        settle(goblin, level);
    }

    /** Simulates the insertion before mutating, so a full container can never duplicate a stack. */
    private static void executeDeposit(final GoblinEntity goblin, final ServerLevel level) {
        final Optional<BlockPos> plan = goblin.goblinTransient().plan.deposit;
        if (plan.isEmpty()) {
            cancelAction(goblin, level, "no deposit");
            return;
        }
        final BlockPos position = plan.orElseThrow();
        if (goblin.distanceToSqr(Vec3.atCenterOf(position)) > REACH_SQUARED) {
            requestNavigation(goblin, level, position, WORK_SPEED);
            return;
        }
        final Container container = HopperBlockEntity.getContainerAt(level, position);
        if (container == null) {
            cancelAction(goblin, level, "container lost");
            return;
        }
        final int slot = goblin.firstCollectibleSlot();
        if (slot < 0) {
            cancelAction(goblin, level, "nothing to deposit");
            return;
        }
        final ItemStack source = goblin.getInventory().getItem(slot);
        final ItemStack reserved = source.copy();
        final ItemStack remainder = HopperBlockEntity.addItem(
            goblin.getInventory(), container, source.copy(), null
        );
        if (remainder.getCount() == reserved.getCount()) {
            cancelAction(goblin, level, "deposit rejected");
            return;
        }
        goblin.getInventory().setItem(slot, remainder);
        goblin.goblinTransient().plan.deposit = Optional.empty();
        settle(goblin, level);
    }

    /**
     * The complete eight-stage hut transaction. The 32-edit plan is derived without mutation, the
     * site and material lease are reserved, every mutable world guard is revalidated immediately
     * before commit, and any failure restores the exact prior block states and the exact reserved
     * inventory before the claim is released.
     */
    private static void executeBuildHut(final GoblinEntity goblin, final ServerLevel level) {
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING) || goblin.isBaby() || goblin.isAssaultMember()
            || goblin.hurtTime > 0 || goblin.getTarget() != null || goblin.isWorshipping()
            || goblin.goblinEnclaveState().combat().role() != CombatRole.NONE) {
            cancelAction(goblin, level, "building interrupted");
            return;
        }
        final Optional<Long> key = enclaveKey(goblin);
        // The site was surveyed on the site cadence and carried forward; the executor never rescans,
        // so the survey and the execution can no longer consume the same cooldown against each other.
        final TransientState scratch = goblin.goblinTransient();
        final Optional<BlockPos> site = scratch.plan.hutSite;
        if (key.isEmpty() || site.isEmpty()) {
            cancelAction(goblin, level, "hut plan invalid");
            return;
        }
        final BlockPos center = site.orElseThrow();
        if (goblin.distanceToSqr(Vec3.atCenterOf(center)) > REACH_SQUARED
            || GoblinConstruction.hutInterior(center).intersects(goblin.getBoundingBox())) {
            if (scratch.hut != null) {
                cancelAction(goblin, level, "left construction site");
                return;
            }
            requestNavigation(goblin, level, center.south(2), WORK_SPEED);
            return;
        }
        goblin.getNavigation().stop();
        final GoblinEnclaveData data = GoblinEnclaveData.get(level);
        final long enclave = key.orElseThrow();
        if (scratch.hut == null) {
            final Optional<HutMaterials> materials = GoblinConstruction.hutMaterials(goblin, level);
            if (materials.isEmpty() || !data.canSiteHut(enclave, center)
                || !GoblinConstruction.clearHutFootprint(goblin, level, center)) {
                scratch.plan.hutSite = Optional.empty();
                cancelAction(goblin, level, "hut no longer possible");
                return;
            }
            // Navigation already submitted a move this tick. Cancel that last step
            // and brake only on arrival, so a later push can still interrupt work.
            goblin.getMoveControl().setWantedPosition(goblin.getX(), goblin.getY(), goblin.getZ(), 0);
            goblin.setDeltaMovement(0, goblin.getDeltaMovement().y, 0);
            scratch.hut = new HutBuild(center, materials.orElseThrow());
        }
        final HutBuild build = scratch.hut;
        if (build.interrupted(level) || !build.center.equals(center)
            || build.atContact() && (!GoblinConstruction.clearHutFootprint(goblin, level, center)
                || GoblinConstruction.hutMaterials(goblin, level).filter(build.materials::equals).isEmpty())) {
            scratch.plan.hutSite = Optional.empty();
            cancelAction(goblin, level, "site or materials changed");
            return;
        }
        if (!build.advance(goblin, level)) {
            return;
        }
        // Nothing persisted while the builder worked. The final contact owns all
        // permanent edits, the bed claim and the material debit in this tick alone.
        build.clear();
        scratch.hut = null;
        if (!data.reserveHut(enclave, center)) {
            goblin.goblinTransient().plan.hutSite = Optional.empty();
            cancelAction(goblin, level, "hut cap reached");
            return;
        }
        // The reservation is now live in saved data, so every failure path below must un-reserve it
        // as well as restore the world; otherwise a rolled-back hut permanently burns a hut slot and
        // thirty-two edits of the lifetime budget for a hut that never existed.
        final Runnable unreserve = () -> data.releaseHut(enclave, center);
        final HutMaterials chosen = build.materials;
        final InventorySnapshot snapshot = InventorySnapshot.of(goblin);
        reserveMaterials(goblin, GoblinEnclaveRules.HUT_DIRT_COST, GoblinEnclaveRules.HUT_LOG_COST,
            GoblinEnclaveRules.HUT_MIN_PLANKS);
        // Revalidate the mutable footprint immediately before the first mutation.
        if (!GoblinConstruction.clearHutFootprint(goblin, level, center)) {
            goblin.goblinTransient().plan.hutSite = Optional.empty();
            rollback(goblin, level, Map.of(), snapshot, unreserve);
            return;
        }
        final Map<BlockPos, BlockState> journal = new LinkedHashMap<>();
        for (final BlockPlacement placement : build.placements) {
            journal.putIfAbsent(placement.position(), level.getBlockState(placement.position()));
            if (!level.setBlockAndUpdate(placement.position(), placement.state())) {
                rollback(goblin, level, journal, snapshot, unreserve);
                return;
            }
            goblin.goblinCounters().editsApplied++;
        }
        chosen.consume(goblin);
        goblin.goblinTransient().plan.hutSite = Optional.empty();
        settle(goblin, level);
    }

    private static void executeDigTunnel(final GoblinEntity goblin, final ServerLevel level) {
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            cancelAction(goblin, level, "mobGriefing disabled");
            return;
        }
        final Optional<Long> key = enclaveKey(goblin);
        final Optional<BlockPos> entrance = goblin.goblinTransient().plan.tunnel;
        if (key.isEmpty() || entrance.isEmpty()) {
            cancelAction(goblin, level, "tunnel plan invalid");
            return;
        }
        final BlockPos start = entrance.orElseThrow();
        if (goblin.distanceToSqr(Vec3.atCenterOf(start)) > REACH_SQUARED * 4.0D) {
            requestNavigation(goblin, level, start, WORK_SPEED);
            return;
        }
        final Optional<List<BlockPos>> excavation = GoblinConstruction.tunnelBlocks(goblin, level, start);
        if (excavation.isEmpty()) {
            cancelAction(goblin, level, "tunnel footprint unsafe");
            return;
        }
        final List<BlockPos> solid = excavation.orElseThrow();
        if (!GoblinEnclaveRules.canReserveTunnel(0, 0, solid.size())) {
            cancelAction(goblin, level, "tunnel size outside bounds");
            return;
        }
        final GoblinEnclaveData data = GoblinEnclaveData.get(level);
        final long enclave = key.orElseThrow();
        final int edits = solid.size();
        if (!data.reserveTunnel(enclave, start, edits)) {
            goblin.goblinTransient().plan.tunnel = Optional.empty();
            cancelAction(goblin, level, "tunnel cap reached");
            return;
        }
        final Runnable unreserve = () -> data.releaseTunnel(enclave, start, edits);
        final InventorySnapshot snapshot = InventorySnapshot.of(goblin);
        final Map<BlockPos, BlockState> journal = new LinkedHashMap<>();
        for (final BlockPos position : solid) {
            journal.putIfAbsent(position, level.getBlockState(position));
            if (!level.destroyBlock(position, false, goblin)) {
                rollback(goblin, level, journal, snapshot, unreserve);
                return;
            }
            goblin.goblinCounters().editsApplied++;
        }
        // A tunnel previously voided its excavated soil. Keep only ordinary dirt
        // from successful edits, up to one hut's worth, without digging extra cells.
        final int room = GoblinEnclaveRules.HUT_DIRT_COST
            - goblin.countInventory(stack -> stack.is(Blocks.DIRT.asItem()));
        final int soil = (int) journal.values().stream()
            .filter(state -> state.is(Blocks.DIRT) || state.is(Blocks.GRASS_BLOCK)).count();
        if (room > 0 && soil > 0) {
            goblin.getInventory().addItem(new ItemStack(Blocks.DIRT, Math.min(room, soil)));
        }
        goblin.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
        goblin.goblinTransient().plan.tunnel = Optional.empty();
        settle(goblin, level);
    }

    /**
     * Explicit conception. Both parents must be living loaded adult exact Goblins in the same
     * enclave, idle, fed, under the population cap, with one unclaimed bed and exactly one family
     * claim; nothing is inherited from a human Villager willingness system.
     */
    private static void executeFamily(final GoblinEntity goblin, final ServerLevel level) {
        final Optional<Long> key = enclaveKey(goblin);
        final Optional<GoblinEntity> partner = nearestPartner(goblin, level);
        if (key.isEmpty() || partner.isEmpty() || !availableParent(goblin)) {
            cancelAction(goblin, level, "no partner");
            return;
        }
        final GoblinEntity other = partner.orElseThrow();
        if (goblin.distanceToSqr(other) > REACH_SQUARED) {
            requestNavigation(goblin, level, other.blockPosition(), WORK_SPEED);
            return;
        }
        final GoblinEnclaveData data = GoblinEnclaveData.get(level);
        if (!GoblinEnclaveRules.canConceive(
            true, true, true, data.population(key.orElseThrow()),
            unclaimedBed(goblin, level),
            goblin.goblinEnclaveState().foodPoints(), other.goblinEnclaveState().foodPoints(), true
        )) {
            cancelAction(goblin, level, "family conditions unmet");
            return;
        }
        final net.minecraft.world.entity.AgeableMob child = goblin.getBreedOffspring(level, other);
        if (!(child instanceof GoblinEntity offspring)) {
            cancelAction(goblin, level, "offspring rejected");
            return;
        }
        offspring.setBaby(true);
        offspring.snapTo(goblin.getX(), goblin.getY(), goblin.getZ(), goblin.getYRot(), 0.0F);
        if (!level.addFreshEntity(offspring)) {
            cancelAction(goblin, level, "offspring not added");
            return;
        }
        spendFood(goblin, GoblinEnclaveRules.BREEDING_FOOD_COST);
        spendFood(other, GoblinEnclaveRules.BREEDING_FOOD_COST);
        data.joinEnclave(key.orElseThrow(), offspring.getUUID());
        goblin.showWork(WorkGesture.GREET, other.blockPosition());
        other.showWork(WorkGesture.GREET, goblin.blockPosition());
        settle(goblin, level);
    }

    private static void executeChildFlower(final GoblinEntity child, final ServerLevel level) {
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING) || !child.getMainHandItem().isEmpty()) {
            cancelAction(child, level, "flower unavailable");
            return;
        }
        final Optional<BlockPos> plan = child.goblinTransient().plan.flower;
        if (plan.isEmpty()) {
            cancelAction(child, level, "no flower");
            return;
        }
        final BlockPos position = plan.orElseThrow();
        if (child.distanceToSqr(Vec3.atCenterOf(position)) > PICKUP_SQUARED) {
            requestNavigation(child, level, position, WORK_SPEED);
            return;
        }
        if (!level.isLoaded(position) || !level.getWorldBorder().isWithinBounds(position)) {
            cancelAction(child, level, "flower out of reach");
            return;
        }
        final BlockState state = level.getBlockState(position);
        final ItemStack flower = new ItemStack(state.getBlock().asItem());
        if (flower.isEmpty() || !isGatherableFlower(state) || level.getBlockEntity(position) != null
            || !level.getFluidState(position).isEmpty()) {
            cancelAction(child, level, "flower invalid");
            return;
        }
        final Map<BlockPos, BlockState> journal = Map.of(position.immutable(), state);
        final InventorySnapshot snapshot = InventorySnapshot.of(child);
        if (!level.setBlockAndUpdate(position, Blocks.AIR.defaultBlockState())) {
            rollback(child, level, journal, snapshot, () -> {
            });
            return;
        }
        child.goblinCounters().editsApplied++;
        child.setItemSlot(EquipmentSlot.MAINHAND, flower);
        child.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
        child.goblinTransient().plan.flower = Optional.empty();
        settle(child, level);
    }

    private static void executeChildDance(final GoblinEntity child, final ServerLevel level) {
        final List<GoblinEntity> children = sameEnclaveChildList(child, level);
        if (!GoblinEnclaveRules.canDance(children.size())) {
            cancelAction(child, level, "dance dissolved");
            return;
        }
        final Vec3 center = children.stream()
            .map(Entity::position)
            .reduce(Vec3.ZERO, Vec3::add)
            .scale(1.0D / children.size());
        final int index = children.stream()
            .sorted(Comparator.comparing(Entity::getUUID))
            .toList()
            .indexOf(child);
        final double angle = child.tickCount * 0.08D + Math.PI * 2.0D * index / children.size();
        final Vec3 step = center.add(
            Math.cos(angle) * GoblinEnclaveRules.DANCE_RADIUS,
            0.0D,
            Math.sin(angle) * GoblinEnclaveRules.DANCE_RADIUS
        );
        requestNavigation(child, level, BlockPos.containing(step), WORK_SPEED);
    }

    private static void executeChildGift(final GoblinEntity child, final ServerLevel level) {
        final ItemStack flower = child.getMainHandItem();
        if (!GoblinEnclaveRules.giftReady(
            flower.is(net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags.FLOWERS),
            child.goblinEnclaveState().childGiftCooldownTicks()
        )) {
            cancelAction(child, level, "gift not ready");
            return;
        }
        final Optional<ServerPlayer> recipient = level.getEntitiesOfClass(
                ServerPlayer.class,
                child.getBoundingBox().inflate(GoblinEnclaveRules.CHILD_GIFT_RADIUS),
                player -> player.isAlive() && !player.isSpectator()
            ).stream()
            .min(Comparator.comparingDouble(child::distanceToSqr));
        if (recipient.isEmpty()) {
            cancelAction(child, level, "no recipient");
            return;
        }
        final ServerPlayer player = recipient.orElseThrow();
        if (child.distanceToSqr(player) > REACH_SQUARED) {
            requestNavigation(child, level, player.blockPosition(), WORK_SPEED);
            return;
        }
        final ItemStack gift = flower.copyWithCount(1);
        if (!player.addItem(gift)) {
            player.drop(gift, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
        child.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        child.setGoblinEnclaveState(child.goblinEnclaveState()
            .withChildGiftCooldown(GoblinEnclaveRules.CHILD_GIFT_COOLDOWN_TICKS));
        enclaveKey(child).ifPresent(key -> GoblinEnclaveData.get(level)
            .recordRelation(key, player.getUUID(), RelationEvent.GIFT_RECEIVED));
        child.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
        settle(child, level);
    }

    /** Bounded body-level defender execution. No projectile, spell, summon, or combat block edit. */
    private static void executeAlarm(final GoblinEntity goblin, final ServerLevel level) {
        final GoblinEnclaveState state = goblin.goblinEnclaveState();
        final float fraction = goblin.getHealth() / Math.max(1.0F, goblin.getMaxHealth());
        final LivingEntity target = goblin.getTarget();
        final boolean inReach = target != null && goblin.isWithinMeleeAttackRange(target);
        final boolean retreat = GoblinEnclaveRules.shouldRetreat(
            state.combat().retreating(), fraction, inReach, state.combat().role() != CombatRole.NONE
        );
        if (retreat != state.combat().retreating()) {
            goblin.setGoblinEnclaveState(state.withCombat(new GoblinEnclaveState.Combat(
                state.combat().role(), state.combat().alarmEpoch(), retreat,
                state.combat().shelter(), state.combat().retreat()
            )));
        }
        if (retreat) {
            goblin.setTarget(null);
            state.combat().retreat()
                .or(() -> state.anchor().position())
                .ifPresent(position -> requestNavigation(goblin, level, position, URGENT_SPEED));
            return;
        }
        if (target == null
            || GoblinEnclaveRules.needsRelief(fraction, state.combat().role())) {
            // Relief: a wounded defender releases its lease so a reserve can replace it rather
            // than leaving the role occupied but ineffective.
            releaseRole(goblin, level);
            return;
        }
        switch (state.combat().role()) {
            case PRESS, HARRIER -> requestNavigation(goblin, level, target.blockPosition(), URGENT_SPEED);
            case WARDER, RESERVE -> state.anchor().position()
                .ifPresent(anchor -> requestNavigation(goblin, level, anchor, WORK_SPEED));
            case NONE -> releaseRole(goblin, level);
        }
    }

    private static void executeAssault(final GoblinEntity goblin, final ServerLevel level) {
        final Optional<BlockPos> center = goblin.assaultCenter();
        if (center.isEmpty()) {
            cancelAction(goblin, level, "assault ended");
            return;
        }
        final LivingEntity target = goblin.getTarget();
        if (target != null && target.isAlive()) {
            requestNavigation(goblin, level, target.blockPosition(), URGENT_SPEED);
            return;
        }
        requestNavigation(goblin, level, center.orElseThrow(), WORK_SPEED);
    }

    private static void holdForTrade(final GoblinEntity goblin) {
        goblin.getNavigation().stop();
        goblin.setTarget(null);
    }

    private static void releaseRole(final GoblinEntity goblin, final ServerLevel level) {
        final GoblinEnclaveState state = goblin.goblinEnclaveState();
        goblin.setGoblinEnclaveState(state.withCombat(GoblinEnclaveState.Combat.none()));
        cancelAction(goblin, level, "alarm ended");
    }

    // ================================================================ transaction helpers

    private static void settle(final GoblinEntity goblin, final ServerLevel level) {
        clearReservation(goblin);
        cancelAction(goblin, level, "settled");
    }

    /**
     * Restores the exact prior block states in reverse application order, restores the exact
     * reserved inventory, un-reserves whatever the transaction already committed into saved data,
     * and only then releases the claim. If any of those three cannot be completed the package is a
     * correctness defect rather than something to silently compensate with drops.
     */
    private static void rollback(
        final GoblinEntity goblin,
        final ServerLevel level,
        final Map<BlockPos, BlockState> journal,
        final InventorySnapshot snapshot,
        final Runnable unreserve
    ) {
        final List<Map.Entry<BlockPos, BlockState>> ordered = new ArrayList<>(journal.entrySet());
        for (int index = ordered.size() - 1; index >= 0; index--) {
            level.setBlockAndUpdate(ordered.get(index).getKey(), ordered.get(index).getValue());
            goblin.goblinCounters().editsRestored++;
        }
        snapshot.restore(goblin);
        unreserve.run();
        clearReservation(goblin);
        goblin.goblinCounters().transactionsRolledBack++;
        cancelAction(goblin, level, "rolled back");
    }

    /**
     * The exact source inventory snapshot taken before any mutation in a transaction. Eight merchant
     * slots is a fixed, tiny cost and it is what makes the rollback contract literally true rather
     * than merely claimed.
     */
    private record InventorySnapshot(List<ItemStack> slots) {
        static InventorySnapshot of(final GoblinEntity goblin) {
            return new InventorySnapshot(IntStream.range(0, goblin.getInventory().getContainerSize())
                .mapToObj(slot -> goblin.getInventory().getItem(slot).copy())
                .toList());
        }

        void restore(final GoblinEntity goblin) {
            for (int slot = 0; slot < slots.size(); slot++) {
                goblin.getInventory().setItem(slot, slots.get(slot).copy());
            }
        }
    }

    /** Records the exact material reservation backing the current transaction in semantic state. */
    private static void reserveMaterials(
        final GoblinEntity goblin,
        final int dirt,
        final int logs,
        final int planks
    ) {
        final GoblinEnclaveState.Action action = goblin.goblinEnclaveState().action();
        goblin.setGoblinEnclaveState(goblin.goblinEnclaveState().withAction(
            new GoblinEnclaveState.Action(
                action.intent(), action.claimId(), action.targetId(), action.destination(),
                action.destinationDimension(), action.commitRemainingTicks(),
                action.recoveryRemainingTicks(), dirt, logs, planks
            )
        ));
    }

    private static void clearReservation(final GoblinEntity goblin) {
        final GoblinEnclaveState.Action action = goblin.goblinEnclaveState().action();
        if (action.reservedDirt() == 0 && action.reservedLogs() == 0 && action.reservedPlanks() == 0) {
            return;
        }
        goblin.setGoblinEnclaveState(goblin.goblinEnclaveState().withAction(
            new GoblinEnclaveState.Action(
                action.intent(), action.claimId(), action.targetId(), action.destination(),
                action.destinationDimension(), action.commitRemainingTicks(),
                action.recoveryRemainingTicks(), 0, 0, 0
            )
        ));
    }

    // ================================================================ navigation

    static void guideChild(final GoblinEntity child, final ServerLevel level, final BlockPos target) {
        requestNavigation(child, level, target, WORK_SPEED);
    }

    /**
     * The only navigation writer. Requests are rate limited to at most one per
     * {@link GoblinEnclaveRules#NAVIGATION_INTERVAL_TICKS}, destinations outside the world border
     * are refused, and three classified failures clear the destination and impose the declared
     * backoff before an expensive retry.
     */
    private static void requestNavigation(
        final GoblinEntity goblin,
        final ServerLevel level,
        final BlockPos destination,
        final double speed
    ) {
        final TransientState scratch = goblin.goblinTransient();
        final GoblinEnclaveState state = goblin.goblinEnclaveState();
        if (!GoblinEnclaveRules.isDue(state.cadence().retryRemainingTicks())) {
            return;
        }
        if (!GoblinEnclaveRules.isDue(scratch.navigationCooldownTicks)) {
            return;
        }
        if (!level.getWorldBorder().isWithinBounds(destination)) {
            recordRouteFailure(goblin, RouteFailure.UNREACHABLE);
            return;
        }
        scratch.navigationCooldownTicks = GoblinEnclaveRules.NAVIGATION_INTERVAL_TICKS;
        goblin.goblinCounters().navigationRequests++;
        final BlockPos approach = state.anchor().capturedVillage()
            && state.anchor().position().filter(destination::equals).isPresent()
            ? GoblinVillageHomes.besideBed(goblin, level, destination) : destination;
        if (!goblin.navigateToBlock(approach, speed)) {
            recordRouteFailure(goblin, RouteFailure.NO_PATH);
        } else if (goblin.goblinEnclaveState().cadence().routeFailures() != 0) {
            goblin.setGoblinEnclaveState(goblin.goblinEnclaveState().withCadence(GoblinEnclaveState.Cadence.none()));
        }
    }

    private static void recordRouteFailure(final GoblinEntity goblin, final RouteFailure failure) {
        final GoblinEnclaveState.Cadence cadence = goblin.goblinEnclaveState().cadence();
        final int failures = GoblinEnclaveRules.nextRouteFailure(cadence.routeFailures(), failure);
        goblin.setGoblinEnclaveState(goblin.goblinEnclaveState().withCadence(
            new GoblinEnclaveState.Cadence(
                failure, failures, GoblinEnclaveRules.backoffTicks(failures),
                failure == RouteFailure.STUCK
            )
        ));
    }

    // ================================================================ reconciliation

    /** Called only by natural adult spawn finalization, never on load, breeding or commands. */
    static void prepareFoundingSupplies(final GoblinEntity goblin, final ServerLevel level) {
        goblin.family.naturalArrival = level.getGameRules().get(GameRules.MOB_GRIEFING);
    }

    private static void provisionFounders(
        final GoblinEntity goblin,
        final ServerLevel level,
        final GoblinEnclaveData data,
        final long key,
        final List<GoblinEntity> neighbours
    ) {
        if (!goblin.family.naturalArrival || goblin.isBaby() || goblin.tickCount > 200
            || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            goblin.family.naturalArrival = false;
            return;
        }
        final var members = data.record(key);
        final List<GoblinEntity> founders = neighbours.stream()
            .filter(other -> other.family.naturalArrival && other.tickCount <= 200
                && !other.isBaby() && members.hasMember(other.getUUID()))
            .toList();
        if (founders.size() < 2) {
            return;
        }
        final GoblinEntity builder = founders.stream()
            .min(Comparator.comparing((GoblinEntity other) -> other.goblinProfession() != GoblinProfession.SMITH)
                .thenComparing(Entity::getUUID)).orElseThrow();
        if (builder.inventoryStacks().count() <= builder.getInventory().getContainerSize() - 2
            && data.claimStarterKit(key)) {
            final int soil = GoblinEnclaveRules.HUT_DIRT_COST
                - builder.countInventory(stack -> stack.is(Blocks.DIRT.asItem()));
            final int timber = GoblinEnclaveRules.HUT_LOG_COST
                - builder.countInventory(stack -> stack.is(Blocks.OAK_LOG.asItem()));
            if (soil > 0) {
                builder.getInventory().addItem(new ItemStack(Blocks.DIRT, soil));
            }
            if (timber > 0) {
                builder.getInventory().addItem(new ItemStack(Blocks.OAK_LOG, timber));
            }
        }
        founders.forEach(founder -> founder.family.naturalArrival = false);
    }

    private static void reconcileEnclave(final GoblinEntity goblin, final ServerLevel level) {
        final TransientState scratch = goblin.goblinTransient();
        if (!GoblinEnclaveRules.isDue(scratch.memberCooldownTicks)) {
            return;
        }
        scratch.memberCooldownTicks = GoblinEnclaveRules.MEMBER_INTERVAL_TICKS;
        final GoblinEnclaveData data = GoblinEnclaveData.get(level);
        // The membership heartbeat runs first and unconditionally. Putting it behind the
        // neighbour-count precondition or the assault guard would let a live loaded resident lose
        // its seat, and then its claim, simply because its neighbours wandered out of range or an
        // assault was in progress.
        enclaveKey(goblin).ifPresent(existing -> data.joinEnclave(existing, goblin.getUUID()));
        if (goblin.isAssaultMember()) {
            return;
        }
        // Crossing a region line on the way to a nearby hut must not switch the
        // builder's claim or detach children from their household.
        final var home = goblin.goblinEnclaveState().anchor();
        final long key = home.enclaveKey()
            .filter(ignored -> home.capturedVillage() || home.position().filter(position ->
                position.closerThan(goblin.blockPosition(), GoblinEnclaveRules.MEMBER_RADIUS)).isPresent())
            .orElseGet(() -> GoblinEnclaveRules.enclaveKey(
                goblin.blockPosition().getX(), goblin.blockPosition().getZ(), CreatureKind.GOBLIN
            ));
        final List<GoblinEntity> neighbours = BoundedEntityQuery.collect(
            level, GoblinEntity.class,
            goblin.getBoundingBox().inflate(GoblinEnclaveRules.MEMBER_RADIUS, 12.0D,
                GoblinEnclaveRules.MEMBER_RADIUS),
            candidate -> candidate.isAlive() && !candidate.isAssaultMember(), GoblinEnclaveRules.MAX_MEMBER_VISITS
        );
        if (neighbours.size() < 2 || !data.joinEnclave(key, goblin.getUUID())) {
            return;
        }
        provisionFounders(goblin, level, data, key, neighbours);
        final GoblinEnclaveState state = goblin.goblinEnclaveState();
        if (state.anchor().enclaveKey().map(stored -> stored == key).orElse(false)) {
            return;
        }
        goblin.setGoblinEnclaveState(state.withAnchor(GoblinEnclaveState.Anchor.at(
            key, goblin.blockPosition(), dimensionOf(level)
        )));
    }

    /**
     * A patron who logs out, dies, or changes dimension expires only the active work preference.
     * The saved patron UUID deliberately survives, so returning restores finite loaded behavior.
     */
    private static void reconcilePatron(final GoblinEntity goblin, final ServerLevel level) {
        final GoblinEnclaveState state = goblin.goblinEnclaveState();
        if (state.patron().depositPreference().isPresent()) {
            final boolean patronPresent = state.patron().id()
                .map(level::getPlayerByUUID)
                .filter(Player::isAlive)
                .isPresent();
            if (!patronPresent) {
                goblin.setGoblinEnclaveState(state.withPatron(state.patron().expirePreference()));
            }
            return;
        }
        adoptLocalPatronDirective(goblin, level);
    }

    /** A bound goblin accepts the first valid work hint from the bounded local patron query. */
    private static void adoptLocalPatronDirective(final GoblinEntity goblin, final ServerLevel level) {
        final GoblinEnclaveState current = goblin.goblinEnclaveState();
        if (!current.patron().bound()) {
            return;
        }
        final String dimension = dimensionOf(level);
        for (final GoblinPatronEntity patron : BoundedEntityQuery.collect(
            level, GoblinPatronEntity.class,
            goblin.getBoundingBox().inflate(GoblinPatronRules.DIRECTIVE_RADIUS),
            ignored -> true, GoblinPatronRules.MAX_DIRECTIVE_INSPECTIONS
        )) {
            if (!patron.isAlive()) {
                continue;
            }
            final GoblinPatronState.Published work = patron.goblinPatronState().published();
            if (work.present() && work.resultKind().orElseThrow() == GoblinPatronRules.DirectiveKind.BROKERED_WORK
                && dimension.equals(work.dimension().orElseThrow())
                && level.getWorldBorder().isWithinBounds(work.anchor().orElseThrow())) {
                goblin.setGoblinEnclaveState(current.withPatron(new GoblinEnclaveState.Patron(
                    current.patron().id(), work.anchor(), work.dimension(), work.remainingTicks()
                )));
                return;
            }
        }
    }

    private static void reconcileMerchant(final GoblinEntity goblin, final ServerLevel level) {
        rollMerchantDay(goblin, level);
        final GoblinEnclaveState state = goblin.goblinEnclaveState();
        final boolean needsRestock = goblin.getOffers().stream()
            .anyMatch(offer -> !GoblinExchange.fixedPrice(offer) && offer.needsRestock());
        if (!GoblinEnclaveRules.canRestock(
            state.merchant().restocksToday(), state.merchant().restockSpacingTicks(),
            needsRestock, safeToTrade(goblin)
        )) {
            return;
        }
        goblin.getOffers().stream().filter(offer -> !GoblinExchange.fixedPrice(offer))
            .forEach(offer -> offer.resetUses());
        goblin.setGoblinEnclaveState(state.withMerchant(state.merchant().afterRestock()));
    }

    /** Seed on load so a relog cannot refresh the daily quota. */
    private static void rollMerchantDay(final GoblinEntity goblin, final ServerLevel level) {
        final TransientState scratch = goblin.goblinTransient();
        final long today = Math.floorDiv(level.getOverworldClockTime(), TICKS_PER_DAY);
        if (scratch.observedDay == UNSEEDED_DAY) {
            scratch.observedDay = today;
            return;
        }
        if (scratch.observedDay == today) {
            return;
        }
        scratch.observedDay = today;
        goblin.setGoblinEnclaveState(goblin.goblinEnclaveState()
            .withMerchant(goblin.goblinEnclaveState().merchant().onNewDay()));
    }

    // ================================================================ feedback

    /**
     * Server-authoritative, range-checked, and rate limited. Feedback never exposes a hidden
     * inventory, unloaded target, relation score, enclave key, claim id, or protected block state.
     */
    private static void emitFeedback(final GoblinEntity goblin, final ServerLevel level) {
        final TransientState scratch = goblin.goblinTransient();
        if (!GoblinEnclaveRules.isDue(scratch.feedbackCooldownTicks)) {
            return;
        }
        scratch.feedbackCooldownTicks = GoblinEnclaveRules.FEEDBACK_INTERVAL_TICKS;
        if (goblin.goblinEnclaveState().action().intent() == Intent.IDLE) {
            return;
        }
        goblin.goblinCounters().feedbackPulses++;
        goblin.playWorkSound();
    }

    // ================================================================ public body hooks

    /** Called from the merchant base before any trade may open or continue. */
    public static boolean safeToTrade(final GoblinEntity goblin) {
        return !goblin.isBaby()
            && !goblin.isAssaultMember()
            && goblin.getTarget() == null
            && !goblin.goblinTransient().hazardActive();
    }

    /** Called from {@code GoblinEntity.canAttack} for every eligibility question. */
    public static boolean canAttack(final GoblinEntity goblin, final LivingEntity target) {
        if (target == null || goblin.isBaby()) {
            return false;
        }
        final GoblinEnclaveState state = goblin.goblinEnclaveState();
        if (goblin.colony().owner().filter(target.getUUID()::equals).isPresent()
            || state.patron().id().map(patron -> patron.equals(target.getUUID())).orElse(false)) {
            return false;
        }
        // Every goblinfolk body is non-prey: the exact Goblin and the exact Hobgoblin. Both
        // dedicated bodies must stay named here or Goblins turn hostile to their own kin.
        if (target instanceof GoblinEntity || target instanceof HobgoblinEntity
            || target instanceof GoblinPatronEntity || goblin.isAlliedTo(target)) {
            return false;
        }
        final boolean sameOwner = target instanceof Player player
            && state.patron().id().map(patron -> patron.equals(player.getUUID())).orElse(false);
        final TargetClass classification = classify(goblin, target);
        return !sameOwner && GoblinEnclaveRules.canTarget(
            !goblin.isBaby(),
            classification,
            target.isAlive(),
            target.level() == goblin.level(),
            target.level().dimension().equals(goblin.level().dimension()),
            target instanceof Player player && (player.isCreative() || player.isSpectator()),
            target.isInvulnerable()
        );
    }

    private static TargetClass classify(final GoblinEntity goblin, final LivingEntity target) {
        if (target.getType() == EntityTypes.VILLAGER) {
            return TargetClass.HUMAN_VILLAGER;
        }
        final LivingEntity attacker = goblin.getLastHurtByMob();
        if (attacker == target
            && GoblinEnclaveRules.isFreshAttribution(goblin.getLastHurtByMobTimestamp() >= 0
                ? goblin.tickCount - goblin.getLastHurtByMobTimestamp()
                : Integer.MAX_VALUE)) {
            return TargetClass.DIRECT_ATTACKER;
        }
        if (target instanceof Player) {
            return TargetClass.PLAYER;
        }
        return GoblinDefense.threat(target) ? TargetClass.HOSTILE_MOB : TargetClass.OTHER_FAMILY;
    }

    /** Called from {@code GoblinEntity.hurtServer} for every accepted damage event. */
    public static void onAcceptedDamage(
        final GoblinEntity goblin,
        final ServerLevel level,
        final DamageSource source
    ) {
        goblin.interruptMining();
        if (!(source.getEntity() instanceof LivingEntity attacker)) {
            return;
        }
        if (attacker instanceof Player player) {
            enclaveKey(goblin).ifPresent(key -> GoblinEnclaveData.get(level)
                .recordRelation(key, player.getUUID(), RelationEvent.DIRECT_ATTACK));
        }
        if (goblin.canAttack(attacker)) {
            goblin.setTarget(attacker);
            raiseAlarm(goblin, level, attacker);
        }
        // Direct damage closes an open trade so self-defense may begin.
        if (goblin.isTrading()) {
            goblin.setTradingPlayer(null);
        }
    }

    /**
     * One alarm, at most four threat facts, at most four loaded same-enclave adult responders within
     * the declared radius, depth one, and never rebroadcast.
     */
    private static void raiseAlarm(
        final GoblinEntity goblin,
        final ServerLevel level,
        final LivingEntity threat
    ) {
        final Optional<Long> key = enclaveKey(goblin);
        if (key.isEmpty() || !GoblinEnclaveRules.canRelayAlarm(0)) {
            return;
        }
        final GoblinEnclaveData data = GoblinEnclaveData.get(level);
        data.rememberThreat(key.orElseThrow(), threat.getUUID(), 2);
        final List<GoblinEntity> responders = BoundedEntityQuery.collect(
            level,
            GoblinEntity.class,
            goblin.getBoundingBox().inflate(GoblinEnclaveRules.ALARM_RECRUIT_RADIUS),
            candidate -> candidate.isAlive() && !candidate.isBaby()
                && enclaveKey(candidate).equals(key),
            GoblinEnclaveRules.recruitCap(GoblinEnclaveRules.MAX_DEFENDERS)
        );
        final long epoch = level.getGameTime();
        GoblinEnclaveRules.assignRoles(responders.stream()
            .map(responder -> new Responder(
                responder.getUUID(), responder.goblinProfession(), 2,
                responder.distanceToSqr(threat)
            ))
            .toList()
        ).forEach(assignment -> responders.stream()
            .filter(responder -> responder.getUUID().equals(assignment.id()))
            .findFirst()
            .ifPresent(responder -> {
                final GoblinEnclaveState state = responder.goblinEnclaveState();
                responder.setGoblinEnclaveState(state.withCombat(new GoblinEnclaveState.Combat(
                    assignment.role(), epoch, false,
                    state.combat().shelter().or(() -> state.anchor().position()),
                    state.anchor().position()
                )));
                if (assignment.role() != CombatRole.NONE && responder.canAttack(threat)) {
                    responder.setTarget(threat);
                }
            }));
    }

    /** Called from {@code GoblinEntity.mobInteract} the moment a contract binds a patron. */
    public static void onContractAccepted(final GoblinEntity goblin, final Player player) {
        if (!(goblin.level() instanceof ServerLevel level)) {
            return;
        }
        final GoblinEnclaveState state = goblin.goblinEnclaveState();
        if (state.patron().bound()) {
            return;
        }
        goblin.setGoblinEnclaveState(state.withPatron(GoblinEnclaveState.Patron.bound(player.getUUID())));
        enclaveKey(goblin).ifPresent(key -> GoblinEnclaveData.get(level)
            .recordRelation(key, player.getUUID(), RelationEvent.CONTRACT_ACCEPTED));
        goblin.setTarget(null);
    }

    /** Called from {@code GoblinEntity.mobInteract} once a trading screen has actually opened. */
    public static void onTradeOpened(final GoblinEntity goblin) {
        goblin.interruptMining();
        goblin.getNavigation().stop();
        goblin.setTarget(null);
    }

    static void onTradeCompleted(final GoblinEntity goblin, final Player buyer) {
        if (goblin.level() instanceof ServerLevel level) {
            final UUID customer = buyer.getUUID();
            enclaveKey(goblin).ifPresent(key -> GoblinEnclaveData.get(level)
                .recordRelation(key, customer, RelationEvent.TRADE_COMPLETED));
        }
    }

    /** Called from {@code GoblinEntity.mobInteract} when a player supplies a tagged mining tool. */
    public static InteractionResult equipMiningTool(
        final GoblinEntity goblin,
        final ServerLevel level,
        final Player player,
        final ItemStack supplied
    ) {
        if (!goblin.canAcceptMiningTool() || supplied.isEmpty()
            || !supplied.is(WarlockeryTags.Items.HOBGOBLIN_MINING_TOOLS)) {
            return InteractionResult.PASS;
        }
        final ItemStack previous = goblin.getMainHandItem().copy();
        final ItemStack equipped = supplied.copyWithCount(1);
        if (!player.hasInfiniteMaterials()) {
            supplied.shrink(1);
        }
        goblin.interruptMining();
        goblin.equipToolSlot(equipped);
        goblin.goblinTransient().miningCooldownTicks = 0;
        goblin.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
        if (!previous.isEmpty()) {
            goblin.spawnAtLocation(level, previous);
        }
        return InteractionResult.SUCCESS;
    }

    /** Called from {@code GoblinEntity.joinVillageAssault}; suspends every enclave-initiated job. */
    public static void onAssaultJoined(final GoblinEntity goblin) {
        if (!(goblin.level() instanceof ServerLevel level)) {
            return;
        }
        final GoblinEnclaveState state = goblin.goblinEnclaveState();
        if (GoblinEnclaveRules.assaultSuspends(state.action().intent())) {
            cancelAction(goblin, level, "assault marked");
        }
        enclaveKey(goblin).ifPresent(key ->
            GoblinEnclaveData.get(level).releaseClaimsOf(key, goblin.getUUID()));
        goblin.setGoblinEnclaveState(goblin.goblinEnclaveState()
            .withCombat(GoblinEnclaveState.Combat.none()));
    }

    /** Called from {@code GoblinEntity.leaveVillageAssault}; releases target, role, and claims. */
    public static void onAssaultLeft(final GoblinEntity goblin) {
        if (!(goblin.level() instanceof ServerLevel level)) {
            return;
        }
        goblin.setTarget(null);
        enclaveKey(goblin).ifPresent(key ->
            GoblinEnclaveData.get(level).releaseClaimsOf(key, goblin.getUUID()));
        goblin.setGoblinEnclaveState(goblin.goblinEnclaveState()
            .releaseAction().withCombat(GoblinEnclaveState.Combat.none()));
    }

    /**
     * Bounded local population count used by the natural-spawn predicate. It queries one loaded AABB
     * and never touches an unloaded chunk or a dimension-wide entity list.
     */
    public static int countLoadedGoblinsNear(final ServerLevel level, final BlockPos position) {
        return level.getEntitiesOfClass(
            GoblinEntity.class,
            new AABB(position).inflate(GoblinEnclaveRules.LOCAL_SPAWN_CAP_RADIUS),
            GoblinEntity::isAlive
        ).size();
    }

    public static String dimensionOf(final ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    public static Optional<Long> enclaveKey(final GoblinEntity goblin) {
        return goblin.goblinEnclaveState().anchor().enclaveKey();
    }

    // ================================================================ bounded scans

    private static Optional<ItemEntity> nearestLooseItem(
        final GoblinEntity goblin,
        final ServerLevel level
    ) {
        return goblin.nearestLooseItem(level, GoblinEnclaveRules.LOOSE_ITEM_RADIUS, GoblinEnclaveRules.LOOSE_ITEM_RADIUS,
            Math.min(GoblinEnclaveRules.MAX_LOOSE_VISITS, GoblinEnclaveRules.MAX_LOOSE_RETAINED));
    }

    private static Optional<BlockPos> nearestMineable(
        final GoblinEntity goblin,
        final ServerLevel level
    ) {
        final ItemStack tool = goblin.getMainHandItem();
        return WorkScan.MINING.find(goblin, level, goblin.goblinTransient().scanCursors,
            GoblinEnclaveRules.MAX_MINING_BLOCK_READS,
            position -> isMineable(goblin, level, position, tool));
    }

    /** The single mineable predicate, shared by the survey and by the pre-commit revalidation. */
    private static boolean isMineable(
        final GoblinEntity goblin,
        final ServerLevel level,
        final BlockPos position,
        final ItemStack tool
    ) {
        final BlockState state = level.getBlockState(position);
        return GoblinEnclaveRules.canEditBlock(
            true,
            level.getWorldBorder().isWithinBounds(position),
            level.getGameRules().get(GameRules.MOB_GRIEFING),
            state.is(WarlockeryTags.Blocks.HOBGOBLIN_MINEABLES),
            !level.getFluidState(position).isEmpty(),
            level.getBlockEntity(position) != null,
            state.getDestroySpeed(level, position)
        ) && tool.isCorrectToolForDrops(state);
    }

    private static Optional<BlockPos> nearestNaturalLog(
        final GoblinEntity goblin,
        final ServerLevel level
    ) {
        return WorkScan.LOG.find(goblin, level, goblin.goblinTransient().scanCursors,
            GoblinEnclaveRules.MAX_WORK_BLOCK_READS,
            position -> isHarvestableLog(goblin, level, position));
    }

    /** The single log predicate, shared by the survey and by the pre-commit revalidation. */
    private static boolean isHarvestableLog(
        final GoblinEntity goblin,
        final ServerLevel level,
        final BlockPos position
    ) {
        final BlockState state = level.getBlockState(position);
        return (state.is(net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags.NATURAL_LOGS)
            || state.is(BlockTags.LOGS))
            && level.getWorldBorder().isWithinBounds(position)
            && level.getBlockEntity(position) == null
            && level.getFluidState(position).isEmpty()
            && state.getDestroySpeed(level, position) >= 0.0F;
    }

    private static Optional<BlockPos> nearestDeposit(final GoblinEntity goblin, final ServerLevel level) {
        return WorkScan.DEPOSIT.find(goblin, level, goblin.goblinTransient().scanCursors,
            GoblinEnclaveRules.MAX_WORK_BLOCK_READS, position ->
                level.getBlockState(position).is(WarlockeryTags.Blocks.HOBGOBLIN_DEPOSIT_CONTAINERS)
                    && HopperBlockEntity.getContainerAt(level, position) != null);
    }

    private static Optional<BlockPos> nearestFlower(final GoblinEntity child, final ServerLevel level) {
        return WorkScan.FLOWER.find(child, level, child.goblinTransient().scanCursors,
            GoblinEnclaveRules.MAX_CHILD_BLOCK_READS, position ->
                isGatherableFlower(level.getBlockState(position))
                    && level.getBlockEntity(position) == null);
    }

    // ================================================================ family helpers

    private static boolean availableParent(final GoblinEntity adult) {
        return adult.isAlive() && !adult.isBaby() && !adult.isNoAi() && adult.getTarget() == null
            && !adult.isTrading() && !adult.isAssaultMember() && !adult.isWorshipping()
            && adult.hurtTime <= 0 && !adult.goblinTransient().hazardActive
            && adult.goblinEnclaveState().combat().role() == CombatRole.NONE
            && switch (adult.goblinEnclaveState().action().intent()) {
                case IDLE, PATROL, FAMILY -> true;
                default -> false;
            };
    }

    private static Optional<GoblinEntity> nearestPartner(
        final GoblinEntity goblin,
        final ServerLevel level
    ) {
        final Optional<Long> key = enclaveKey(goblin);
        if (key.isEmpty()) {
            return Optional.empty();
        }
        return BoundedEntityQuery.collect(
                level,
                GoblinEntity.class,
                goblin.getBoundingBox().inflate(GoblinEnclaveRules.MEMBER_RADIUS),
                candidate -> candidate != goblin && availableParent(candidate)
                    && enclaveKey(candidate).equals(key)
                    && candidate.goblinEnclaveState().foodPoints()
                        >= GoblinEnclaveRules.BREEDING_FOOD_COST,
                GoblinEnclaveRules.MAX_MEMBER_VISITS
            ).stream()
            .min(Comparator.comparing(Entity::getUUID));
    }

    private static boolean familyReady(final GoblinEntity goblin, final ServerLevel level) {
        return goblin.goblinEnclaveState().foodPoints() >= GoblinEnclaveRules.BREEDING_FOOD_COST
            && enclaveKey(goblin)
                .map(key -> GoblinEnclaveData.get(level).population(key) < GoblinEnclaveRules.MAX_MEMBERS)
                .orElse(false)
            && nearestPartner(goblin, level).isPresent()
            && goblin.goblinTransient().plan.bed;
    }

    private static boolean unclaimedBed(final GoblinEntity goblin, final ServerLevel level) {
        // Verify the actual bed again at conception. Captured houses can face any direction.
        final var home = goblin.goblinEnclaveState().anchor();
        if (home.capturedVillage()) {
            goblin.goblinCounters().chargedBlockReads += 3;
            return home.position()
                .filter(head -> head.closerThan(goblin.blockPosition(), GoblinEnclaveRules.MEMBER_RADIUS))
                .filter(head -> GoblinVillageHomes.freeBed(level, head)).isPresent();
        }
        return enclaveKey(goblin).stream()
            .flatMap(key -> GoblinEnclaveData.get(level).record(key).huts().stream())
            .map(BlockPos::of)
            .filter(foot -> foot.closerThan(goblin.blockPosition(), GoblinEnclaveRules.MEMBER_RADIUS)
                && level.hasChunksAt(foot.north(), foot.above()))
            .anyMatch(foot -> {
                final BlockPos head = foot.north();
                final BlockState state = level.getBlockState(head);
                goblin.goblinCounters().chargedBlockReads += 3;
                return state.getBlock() instanceof BedBlock
                    && state.getValue(BedBlock.PART) == BedPart.HEAD
                    && state.getValue(BedBlock.FACING) == Direction.NORTH
                    && !state.getValue(BedBlock.OCCUPIED)
                    && level.getBlockState(foot) == state.setValue(BedBlock.PART, BedPart.FOOT)
                    && level.getBlockState(head.above()).getCollisionShape(level, head.above()).isEmpty();
            });
    }

    private static void spendFood(final GoblinEntity goblin, final int amount) {
        goblin.setGoblinEnclaveState(goblin.goblinEnclaveState()
            .withFoodPoints(goblin.goblinEnclaveState().foodPoints() - amount));
    }

    private static int sameEnclaveChildren(final GoblinEntity child, final ServerLevel level) {
        return sameEnclaveChildList(child, level).size();
    }

    private static List<GoblinEntity> sameEnclaveChildList(
        final GoblinEntity child,
        final ServerLevel level
    ) {
        final Optional<Long> key = enclaveKey(child);
        return BoundedEntityQuery.collect(
            level,
            GoblinEntity.class,
            child.getBoundingBox().inflate(8.0D, 3.0D, 8.0D),
            candidate -> candidate.isAlive() && candidate.isBaby() && enclaveKey(candidate).equals(key),
            GoblinEnclaveRules.MAX_DANCE_PARTICIPANTS
        );
    }

    private static boolean isGatherableFlower(final BlockState state) {
        return (state.is(BlockTags.SMALL_FLOWERS)
            || state.is(net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags.FLOWERS))
            && !(state.getBlock() instanceof DoublePlantBlock);
    }
}
