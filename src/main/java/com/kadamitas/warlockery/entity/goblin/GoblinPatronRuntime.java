package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.entity.behavior.Candidates;
import com.kadamitas.warlockery.entity.behavior.CreatureBehavior;
import com.kadamitas.warlockery.entity.behavior.RouteRequest;
import com.kadamitas.warlockery.entity.behavior.ScanEnvelope;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronRules.Action;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronRules.CombatFacts;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronRules.Decision;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronRules.OfferingEvent;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronRules.OfferingResult;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronRules.Reason;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronRules.ReleaseReason;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronRules.RouteFailure;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The only server-side F12 patron behavior controller and the sole owner of ordinary patron
 * navigation, shared by Stonebroker and Forgewarden.
 *
 * <p>One controller serves both bodies deliberately. The priority ladder, the perception budgets,
 * the navigation lease, the accord, the offering window, the trade guard, and the feedback cadence
 * are identical machinery; only the executors and the scanned subject differ. Two controllers would
 * have been the same fifteen members twice, and the same search defect twice.</p>
 *
 * <p>No method here enumerates a dimension's entity list, forces or creates a chunk ticket, calls a
 * chunk-loading accessor, retains a live entity beyond its own tick, edits a block, opens a
 * container, or writes another family's data. Patron physical world-edit count is always zero.</p>
 */
public final class GoblinPatronRuntime {
    private static final double APPROACH_SPEED = 1.0D;
    private static final double URGENT_SPEED = 1.25D;
    private static final double WITHDRAW_SPEED = 1.2D;
    private static final float SURGE_DAMAGE = 6.0F;
    /**
     * Declared test seam: package-private rather than private so the live fixture can assert that
     * exactly this much vertical impulse reaches the victim, and never twice this much. An
     * unasserted launch magnitude is how the 1.4 paired push composed with this one undetected.
     */
    static final float HAMMER_LAUNCH = 0.45F;
    private static final int HAMMER_FIRE_SECONDS = 4;

    /**
     * The enumerated reposition ring for {@code CLAIM_SHIFT}, ordered so a nearer safe stand is
     * always preferred. These are candidate offsets only: every one is charged and revalidated
     * against the loaded world before it can be chosen.
     */
    private static final List<BlockPos> SHIFT_OFFSETS = List.of(
        new BlockPos(7, 0, 0), new BlockPos(-7, 0, 0), new BlockPos(0, 0, 7), new BlockPos(0, 0, -7),
        new BlockPos(5, 0, 5), new BlockPos(-5, 0, 5), new BlockPos(5, 0, -5), new BlockPos(-5, 0, -5),
        new BlockPos(9, 0, 0), new BlockPos(-9, 0, 0), new BlockPos(0, 0, 9), new BlockPos(0, 0, -9),
        new BlockPos(11, 0, 0), new BlockPos(-11, 0, 0), new BlockPos(0, 0, 11), new BlockPos(0, 0, -11)
    );

    private GoblinPatronRuntime() {
    }

    /**
     * Execution scratch rebuilt after every load. Nothing here is meaning: losing it can delay a
     * scan by at most one cadence but can never replay an arrow, a surge, a trade, or an effect.
     */
    public static final class TransientState {
        boolean reconciled;
        int perceptionCooldownTicks;
        int counterpartCooldownTicks;
        int directiveCooldownTicks;
        int blockScanCooldownTicks;
        int hazardCooldownTicks;
        int actionCooldownTicks;
        int navigationCooldownTicks;
        int feedbackCooldownTicks;
        int tradeCooldownTicks;
        boolean hazardActive;
        boolean accordSubjectThreatened;
        int scanCursor = UNSEEDED_CURSOR;
        Optional<BlockPos> scannedContext = Optional.empty();

        public void resetForLoad() {
            reconciled = false;
            perceptionCooldownTicks = 0;
            counterpartCooldownTicks = 0;
            directiveCooldownTicks = 0;
            blockScanCooldownTicks = 0;
            hazardCooldownTicks = 0;
            actionCooldownTicks = 0;
            navigationCooldownTicks = 0;
            feedbackCooldownTicks = 0;
            tradeCooldownTicks = 0;
            hazardActive = false;
            accordSubjectThreatened = false;
            scannedContext = Optional.empty();
            // Not zero. A patron that unloads more often than one full rotation would restart the
            // far tail at index 0 every time and never reach the far envelope, which is a weaker
            // form of the search defect the envelope exists to prevent. The cursor is reseeded from
            // the stable identity offset on first use instead.
            scanCursor = UNSEEDED_CURSOR;
        }

        public boolean hazardActive() {
            return hazardActive;
        }

        public Optional<BlockPos> scannedContext() {
            return scannedContext;
        }

        /**
         * Declared fixture seam, package private on purpose.
         *
         * <p>{@link #resetForLoad} is deliberately not enough to make a fixture's next tick do any
         * work, and that is a real trap rather than a detail: it clears {@code reconciled}, so the
         * very next {@link GoblinPatronRuntime#reconcileOnLoad} reseeds every cadence from the
         * body's own UUID hash and the tick then does nothing at all. A fixture that reset and
         * ticked would observe an unscanned, unacquired, unaccorded patron and would assert against
         * stale state while looking perfectly correct.</p>
         */
        void makeEveryCadenceDue() {
            reconciled = true;
            perceptionCooldownTicks = 0;
            counterpartCooldownTicks = 0;
            directiveCooldownTicks = 0;
            blockScanCooldownTicks = 0;
            hazardCooldownTicks = 0;
            actionCooldownTicks = 0;
            navigationCooldownTicks = 0;
            feedbackCooldownTicks = 0;
            tradeCooldownTicks = 0;
        }
    }

    private static final int UNSEEDED_CURSOR = -1;

    public static String dimensionOf(final ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    // ================================================================ entry point

    /**
     * The one live entry point, called from each patron body's {@code customServerAiStep} on every
     * loaded server tick.
     */
    public static void tick(final GoblinPatronEntity patron, final ServerLevel level) {
        if (!GoblinPatronRules.isPatron(patron.creatureKind()) || patron.isNoAi() || !patron.isAlive()) {
            return;
        }
        reconcileOnLoad(patron, level);
        advanceLoadedTimers(patron, level);
        updateBossBar(patron);
        if (patron.isTrading()) {
            patron.bossAction().cancel();
            holdForTrade(patron);
            return;
        }
        if (tickHazard(patron, level)) {
            patron.bossAction().cancel();
            return;
        }
        perceive(patron, level);
        if (!patron.special().advance(patron, level)) {
            decide(patron, level);
            if (!patron.bossAction().active()) execute(patron, level);
        }
        publishDirective(patron, level);
        emitFeedback(patron, level);
    }

    // ================================================================ lifecycle

    private static void reconcileOnLoad(final GoblinPatronEntity patron, final ServerLevel level) {
        final TransientState scratch = patron.patronTransient();
        if (scratch.reconciled) {
            return;
        }
        scratch.reconciled = true;
        // Stagger every cadence by a stable identity offset so a reloaded batch never spikes.
        final int offset = GoblinPatronRules.stableOffset(
            patron.getUUID(), GoblinPatronRules.MAX_SCHEDULE_OFFSET_TICKS + 1
        );
        scratch.perceptionCooldownTicks = offset % GoblinPatronRules.PERCEPTION_INTERVAL_TICKS;
        scratch.counterpartCooldownTicks = offset % GoblinPatronRules.COUNTERPART_INTERVAL_TICKS;
        scratch.blockScanCooldownTicks = offset % GoblinPatronRules.BLOCK_SCAN_INTERVAL_TICKS;
        scratch.directiveCooldownTicks = offset % GoblinPatronRules.DIRECTIVE_INTERVAL_TICKS;

        GoblinPatronState updated = patron.goblinPatronState();
        final String dimension = dimensionOf(level);
        // A committed action, its arrows, and its navigation lease never survive an unload: an
        // action cannot span a tick, so it cannot span a save either.
        updated = updated.withRoute(GoblinPatronState.Route.none());
        if (updated.anchor().present() && updated.anchor().dimension()
            .map(stored -> !stored.equals(dimension)).orElse(true)) {
            updated = updated.withAnchor(GoblinPatronState.Anchor.none());
        }
        if (updated.anchor().position()
            .map(anchor -> !level.getWorldBorder().isWithinBounds(anchor)).orElse(false)) {
            updated = updated.withAnchor(GoblinPatronState.Anchor.none());
        }
        if (updated.accord().counterpart().isPresent() && updated.accord().dimension()
            .map(stored -> !stored.equals(dimension)).orElse(true)) {
            updated = updated.withAccord(GoblinPatronState.Accord.none());
        }
        patron.updateState(updated);
        patron.getNavigation().stop();
    }

    /**
     * Advances every remaining-tick counter by exactly one loaded tick, then runs the transitions
     * those counters own.
     *
     * <p>This method is the single exit for every timed phase. The state records deliberately do
     * not end anything in their own constructors: if {@code Combat} cleared its action when the
     * commit timer reached zero, this branch would never see the transition, the recovery it must
     * arm would never be armed, and the completed action would never be recorded.</p>
     */
    private static void advanceLoadedTimers(final GoblinPatronEntity patron, final ServerLevel level) {
        final TransientState scratch = patron.patronTransient();
        scratch.perceptionCooldownTicks = Math.max(0, scratch.perceptionCooldownTicks - 1);
        scratch.counterpartCooldownTicks = Math.max(0, scratch.counterpartCooldownTicks - 1);
        scratch.directiveCooldownTicks = Math.max(0, scratch.directiveCooldownTicks - 1);
        scratch.blockScanCooldownTicks = Math.max(0, scratch.blockScanCooldownTicks - 1);
        scratch.hazardCooldownTicks = Math.max(0, scratch.hazardCooldownTicks - 1);
        scratch.actionCooldownTicks = Math.max(0, scratch.actionCooldownTicks - 1);
        scratch.navigationCooldownTicks = Math.max(0, scratch.navigationCooldownTicks - 1);
        scratch.feedbackCooldownTicks = Math.max(0, scratch.feedbackCooldownTicks - 1);
        scratch.tradeCooldownTicks = Math.max(0, scratch.tradeCooldownTicks - 1);

        final GoblinPatronState before = patron.goblinPatronState();
        final GoblinPatronState updated = before.tickTimers();
        patron.updateState(updated);

        // Every transition below is owned by this branch and by nothing else.
        if (before.combat().committed() && updated.combat().actionElapsed()) {
            completeAction(patron, level, before.combat().action());
        }
        if (before.engagement().player().isPresent() && updated.engagement().windowElapsed()) {
            closeEngagement(patron, Reason.WINDOW_EXPIRED);
        }
        if (before.anchor().present() && updated.anchor().expired()) {
            patron.updateState(patron.goblinPatronState().withAnchor(GoblinPatronState.Anchor.none()));
        }
        if (before.accord().counterpart().isPresent() && updated.accord().expired()) {
            releaseAccord(patron);
        }
        if (before.published().resultKind().isPresent() && updated.published().expired()) {
            patron.updateState(patron.goblinPatronState().withPublished(GoblinPatronState.Published.none()));
        }
    }

    private static void holdForTrade(final GoblinPatronEntity patron) {
        patron.getNavigation().stop();
        patron.setTarget(null);
        final GoblinPatronState current = patron.goblinPatronState();
        if (current.combat().committed()) {
            cancelAction(patron, Reason.TRADING);
        }
    }

    // ================================================================ hazard

    /**
     * Immediate entity-contact facts preempt in one tick. The charged local block observation runs
     * no faster than {@link GoblinPatronRules#HAZARD_INTERVAL_TICKS}, and a new explicit fluid or
     * fire contact marks the observation dirty rather than raising the cadence.
     */
    private static boolean tickHazard(final GoblinPatronEntity patron, final ServerLevel level) {
        final TransientState scratch = patron.patronTransient();
        final boolean fireImmune = GoblinPatronRules.immuneToFireHazard(patron.creatureKind());
        final boolean burning = !fireImmune && (patron.isOnFire() || patron.isInLava());
        final boolean contact = patron.getAirSupply() <= 0 || patron.isFreezing();
        final boolean exposed = burning || contact;
        if (!exposed) {
            scratch.hazardActive = false;
            return false;
        }
        scratch.hazardActive = true;
        if (!GoblinPatronRules.isDue(scratch.hazardCooldownTicks)) {
            return true;
        }
        scratch.hazardCooldownTicks = GoblinPatronRules.HAZARD_INTERVAL_TICKS;
        cancelAction(patron, Reason.HAZARD_PREEMPTS);
        patron.goblinPatronState().anchor().position().ifPresent(anchor ->
            requestNavigation(patron, level, anchor, URGENT_SPEED));
        return true;
    }

    // ================================================================ perception

    private static void perceive(final GoblinPatronEntity patron, final ServerLevel level) {
        acquireChallenger(patron, level);
        reconcileCounterpart(patron, level);
        scanContext(patron, level);
        reconcileMerchant(patron, level);
    }

    /** Recent and retained candidates outrank every neighbour, including a closer one. */
    private static <T extends LivingEntity> Optional<T> firstEligible(
        final GoblinPatronEntity patron,
        final ServerLevel level,
        final Class<T> type,
        final double radius,
        final Optional<UUID> recent,
        final Optional<UUID> current,
        final int cap,
        final Predicate<T> eligible
    ) {
        final AABB bounds = patron.getBoundingBox().inflate(radius);
        int remaining = cap;
        for (int i = 0; i < 2 && remaining > 0; i++) {
            final Optional<UUID> id = i == 0 ? recent : current;
            if (id.isEmpty() || (i == 1 && id.equals(recent))) {
                continue;
            }
            final Entity found = level.getEntity(id.orElseThrow());
            if (!type.isInstance(found) || found == patron || !bounds.intersects(found.getBoundingBox())) {
                continue;
            }
            // Rejected priority candidates still consume a slot and are excluded below.
            remaining--;
            final T candidate = type.cast(found);
            if (candidate.isAlive() && eligible.test(candidate)) {
                return Optional.of(candidate);
            }
        }
        if (remaining <= 0) {
            return Optional.empty();
        }
        final List<T> nearby = level.getEntitiesOfClass(type, bounds, entity -> entity != patron
            && !entity.getUUID().equals(recent.orElse(null)) && !entity.getUUID().equals(current.orElse(null)));
        if (nearby.size() > 1) {
            nearby.sort(Candidates.<T>byDistanceThenIdentity(patron::distanceToSqr, Entity::getUUID));
        }
        final int limit = Math.min(remaining, nearby.size());
        for (int i = 0; i < limit; i++) {
            final T entity = nearby.get(i);
            if (entity.isAlive() && eligible.test(entity)) {
                return Optional.of(entity);
            }
        }
        return Optional.empty();
    }

    private static void acquireChallenger(final GoblinPatronEntity patron, final ServerLevel level) {
        final TransientState scratch = patron.patronTransient();
        if (!GoblinPatronRules.isDue(scratch.perceptionCooldownTicks)) {
            return;
        }
        // Armed before anything can qualify or fail, so a pass that selects nobody still costs one
        // interval instead of retrying on every single tick forever.
        scratch.perceptionCooldownTicks = GoblinPatronRules.nextScanCadence(
            false, GoblinPatronRules.PERCEPTION_INTERVAL_TICKS
        );
        final GoblinPatronState current = patron.goblinPatronState();
        final Optional<UUID> engaged = current.engagement().open()
            ? current.engagement().player()
            : Optional.empty();
        final Optional<LivingEntity> chosen = firstEligible(
            patron, level, LivingEntity.class, GoblinPatronRules.CHALLENGER_RADIUS,
            current.combat().recentAttacker(), current.combat().challenger(),
            GoblinPatronRules.MAX_CHALLENGER_INSPECTIONS,
            living -> !isProtectedTarget(living) && !living.getUUID().equals(engaged.orElse(null))
        );
        if (chosen.isEmpty()) {
            if (current.combat().challenger().isPresent()) {
                patron.updateState(current.withCombat(current.combat()
                    .withChallenger(Optional.empty(), ReleaseReason.INVALID)));
                patron.setTarget(null);
            }
            return;
        }
        final LivingEntity target = chosen.orElseThrow();
        if (!target.getUUID().equals(current.combat().challenger().orElse(null))
            || current.combat().lastRelease() != ReleaseReason.NONE) {
            patron.updateState(current.withCombat(current.combat()
                .withChallenger(Optional.of(target.getUUID()), ReleaseReason.NONE)));
        }
        patron.setTarget(target);
    }

    private static boolean isProtectedTarget(final LivingEntity living) {
        if (living instanceof Player player) {
            return player.isCreative() || player.isSpectator();
        }
        return living.isInvulnerable()
            || (living instanceof ArcaneCreature arcane && GoblinPatronRules.isPatron(arcane.creatureKind()));
    }

    /**
     * Mutual, one-to-one accord maintenance. Each patron scans at most eight exact counterpart
     * candidates per cadence and forms an accord only when both loaded patrons choose each other.
     */
    private static void reconcileCounterpart(final GoblinPatronEntity patron, final ServerLevel level) {
        final TransientState scratch = patron.patronTransient();
        if (!GoblinPatronRules.isDue(scratch.counterpartCooldownTicks)) {
            return;
        }
        scratch.counterpartCooldownTicks = GoblinPatronRules.nextScanCadence(
            false, GoblinPatronRules.COUNTERPART_INTERVAL_TICKS
        );
        final GoblinPatronState current = patron.goblinPatronState();
        final Optional<UUID> previous = current.accord().counterpart();
        final double range = GoblinPatronRules.ACCORD_MAINTENANCE_DISTANCE;
        final Optional<GoblinPatronEntity> match = firstEligible(
            patron, level, GoblinPatronEntity.class, GoblinPatronRules.COUNTERPART_RADIUS,
            Optional.empty(), previous, GoblinPatronRules.MAX_COUNTERPART_INSPECTIONS,
            other -> GoblinPatronRules.areOppositeKinds(patron.creatureKind(), other.creatureKind())
                && patron.distanceToSqr(other) <= range * range
                && patron.getUUID().equals(other.goblinPatronState().accord().counterpart().orElse(patron.getUUID()))
        );
        if (match.isEmpty()) {
            if (previous.isPresent()) {
                releaseAccord(patron);
            }
            return;
        }
        final GoblinPatronEntity chosen = match.orElseThrow();
        if (chosen.getUUID().equals(previous.orElse(null))) {
            patron.updateState(current.withAccord(current.accord().refreshed()));
            return;
        }
        patron.updateState(current.withAccord(GoblinPatronState.Accord.formed(
            chosen.getUUID(), chosen.creatureKind(), dimensionOf(level),
            current.authorityEpoch(), current.authorityEpoch() + 1L
        )));
    }

    private static void releaseAccord(final GoblinPatronEntity patron) {
        patron.updateState(patron.goblinPatronState()
            .withAccord(GoblinPatronState.Accord.none())
            .withNextAuthorityEpoch());
    }

    // ================================================================ block perception

    private static void scanContext(final GoblinPatronEntity patron, final ServerLevel level) {
        final TransientState scratch = patron.patronTransient();
        if (!GoblinPatronRules.isDue(scratch.blockScanCooldownTicks)) {
            return;
        }
        final ScanEnvelope envelope = ScanEnvelope.of(
            GoblinPatronRules.SCAN_HORIZONTAL, GoblinPatronRules.SCAN_VERTICAL
        );
        final int readCap = GoblinPatronRules.scanReadCap();
        if (scratch.scanCursor == UNSEEDED_CURSOR) {
            scratch.scanCursor = envelope.seedCursor(patron.getUUID(), readCap);
        }
        final Optional<BlockPos> chosen = patron.nearestScannedBlock(
            level, envelope, scratch.scanCursor, readCap, GoblinPatronRules.retentionCap(),
            contextPredicate(patron, level));
        scratch.scanCursor = envelope.advanceCursor(readCap, scratch.scanCursor);
        scratch.scannedContext = chosen;
        // Armed for both outcomes. A scan that qualified nothing must still cost its cadence and
        // record the miss, or the patron retries the same failed scan on every tick forever.
        scratch.blockScanCooldownTicks = GoblinPatronRules.nextScanCadence(
            chosen.isPresent(), GoblinPatronRules.BLOCK_SCAN_INTERVAL_TICKS
        );
    }

    /**
     * The two patrons scan genuinely different subjects. Stonebroker appraises worked mineral and
     * storage contexts; Forgewarden inspects forge and workstation contexts. Neither opens a block
     * entity, reads arbitrary contents, or changes anything.
     */
    private static Predicate<BlockPos> contextPredicate(final GoblinPatronEntity patron, final ServerLevel level) {
        if (patron.creatureKind() == CreatureKind.STONEBROKER) {
            return position -> {
                final BlockState state = level.getBlockState(position);
                return state.is(WarlockeryTags.Blocks.HOBGOBLIN_MINEABLES)
                    || state.is(WarlockeryTags.Blocks.HOBGOBLIN_DEPOSIT_CONTAINERS);
            };
        }
        return position -> {
            final BlockState state = level.getBlockState(position);
            return state.is(BlockTags.ANVIL)
                || state.is(WarlockeryTags.Blocks.MACHINE_HEAT_SOURCES)
                || state.is(Blocks.BLAST_FURNACE)
                || state.is(Blocks.FURNACE)
                || state.is(Blocks.SMITHING_TABLE)
                || state.is(Blocks.GRINDSTONE);
        };
    }

    // ================================================================ merchant

    private static void reconcileMerchant(final GoblinPatronEntity patron, final ServerLevel level) {
        final TransientState scratch = patron.patronTransient();
        if (!GoblinPatronRules.isDue(scratch.tradeCooldownTicks)) {
            return;
        }
        scratch.tradeCooldownTicks = GoblinPatronRules.TRADE_INTERVAL_TICKS;
        final GoblinPatronState current = patron.goblinPatronState();
        // A new game day resets the restock counter without replaying every missed restock.
        final long day = level.getGameTime() / 24_000L;
        if (day != current.merchant().restockEpoch() / 8L && current.merchant().restocksToday() > 0) {
            patron.updateState(current.withMerchant(current.merchant().onNewDay()));
        }
        final GoblinPatronState refreshed = patron.goblinPatronState();
        final Reason eligibility = GoblinPatronRules.restockEligibility(
            refreshed.merchant().restocksToday(),
            refreshed.merchant().restockSpacingTicks(),
            !scratch.hazardActive(),
            patron.isTrading(),
            GoblinPatronRules.blocksTrade(refreshed.combat().action())
        );
        if (eligibility != Reason.OK || patron.getOffers().isEmpty()) {
            return;
        }
        patron.updateState(refreshed.withMerchant(refreshed.merchant().afterRestock()));
        patron.getOffers().forEach(offer -> offer.resetUses());
    }

    /** Consulted from each body's {@code safeToTrade}, itself reached from merchant interaction. */
    public static boolean safeToTrade(final GoblinPatronEntity patron) {
        if (patron.bossAction().active()) return false;
        final GoblinPatronState current = patron.goblinPatronState();
        return GoblinPatronRules.tradeEligibility(
            patron.isAlive(),
            false,
            patron.patronTransient().hazardActive(),
            GoblinPatronRules.blocksTrade(current.combat().action()),
            current.combat().withdrawing()
        ) == Reason.OK;
    }

    /** Called from each body's {@code mobInteract} the moment a trade window actually opens. */
    public static void onTradeOpened(final GoblinPatronEntity patron) {
        patron.bossAction().cancel();
        patron.getNavigation().stop();
        patron.setTarget(null);
        cancelAction(patron, Reason.TRADING);
        patron.updateState(patron.goblinPatronState().withCombat(
            patron.goblinPatronState().combat().withChallenger(Optional.empty(), ReleaseReason.TRADE)
        ));
    }

    // ================================================================ decision

    private static void decide(final GoblinPatronEntity patron, final ServerLevel level) {
        final TransientState scratch = patron.patronTransient();
        final GoblinPatronState current = patron.goblinPatronState();
        if (current.combat().committed()) return;
        if (current.combat().recovering()) {
            if (current.combat().lastCompleted() == Action.LEDGER_VOLLEY
                && current.combat().recoveryRemainingTicks() % GoblinPatronRules.NAVIGATION_INTERVAL_TICKS == 0) {
                resolveLiving(level, current.combat().challenger())
                    .filter(target -> PatronSpecial.eligible(patron, target))
                    .ifPresent(target -> positionArcher(patron, level, target));
            }
            return;
        }
        if (!GoblinPatronRules.isDue(scratch.actionCooldownTicks)) {
            return;
        }
        scratch.actionCooldownTicks = GoblinPatronRules.ACTION_INTERVAL_TICKS;
        final Optional<LivingEntity> challenger = resolveLiving(level, current.combat().challenger());
        final boolean safePoint = current.anchor().present();
        final boolean withdrawing = GoblinPatronRules.withdrawing(
            current.combat().withdrawing(), patron.getHealth(), patron.getMaxHealth(), safePoint
        );
        if (withdrawing != current.combat().withdrawing()) {
            patron.updateState(patron.goblinPatronState().withCombat(patron.goblinPatronState().combat().withWithdrawing(withdrawing)));
        }
        if (challenger.isEmpty()) {
            selectAmbient(patron, level);
            return;
        }
        final LivingEntity target = challenger.orElseThrow();
        // A merchant only uses the challenge attacks in an actual player duel. Do not
        // interrupt an accord's rescue, a retreat, work, a commission or an appraisal.
        if (target instanceof Player && current.combat().recentAttackerTicks() > 0
            && current.combat().recentAttacker().filter(target.getUUID()::equals).isPresent()
            && !withdrawing && !scratch.accordSubjectThreatened
            && !current.engagement().open() && patron.special().begin(patron, level, target)) {
            releaseNavigationLease(patron);
            return;
        }
        final Decision decision = GoblinPatronRules.nextAction(new CombatFacts(
            patron.creatureKind(),
            GoblinPatronRules.phase(patron.getHealth(), patron.getMaxHealth()),
            true,
            patron.getSensing().hasLineOfSight(target),
            patron.distanceToSqr(target),
            patron.isWithinMeleeAttackRange(target),
            patron.goblinPatronState().combat().signatureGapTicks(),
            patron.goblinPatronState().combat().secondaryGapTicks(),
            withdrawing,
            scratch.accordSubjectThreatened
        ));
        decision.action().ifPresent(action -> startAction(patron, action, Optional.of(target.getUUID())));
        if (decision.action().isEmpty()) {
            if (patron.creatureKind() == CreatureKind.STONEBROKER) {
                positionArcher(patron, level, target);
            } else {
                approach(patron, level, target);
            }
        }
    }

    /**
     * The ambient half of the ladder. Both patrons run one bounded vocation action derived from
     * their own scanned context, and neither ever runs the other's.
     */
    private static void selectAmbient(final GoblinPatronEntity patron, final ServerLevel level) {
        final GoblinPatronState current = patron.goblinPatronState();
        if (current.engagement().open()) {
            startAction(patron, GoblinPatronRules.windowAction(patron.creatureKind()), Optional.empty());
            return;
        }
        final Optional<BlockPos> context = patron.patronTransient().scannedContext;
        if (context.isPresent() && !current.anchor().present()) {
            startAction(
                patron,
                patron.creatureKind() == CreatureKind.STONEBROKER
                    ? Action.APPRAISE_CONTEXT
                    : Action.INSPECT_FORGE,
                Optional.empty()
            );
            return;
        }
        if (current.anchor().present()) {
            startAction(
                patron,
                patron.creatureKind() == CreatureKind.STONEBROKER ? Action.WATCH_CLAIM : Action.WARD_STANCE,
                Optional.empty()
            );
            return;
        }
        if (patron.creatureKind() == CreatureKind.STONEBROKER && current.empowerment().level() > 0) {
            startAction(patron, Action.QUIET_LEDGER, Optional.empty());
        }
    }

    private static void startAction(
        final GoblinPatronEntity patron,
        final Action action,
        final Optional<UUID> target
    ) {
        if (!GoblinPatronRules.permits(patron.creatureKind(), action)) {
            return;
        }
        final GoblinPatronState current = patron.goblinPatronState().withNextActionEpoch();
        final int tell = GoblinPatronRules.tellTicks(action);
        final int commit = tell + Math.max(20, GoblinPatronRules.recoveryTicks(action));
        final GoblinPatronState.Combat combat = current.combat();
        patron.updateState(current.withCombat(new GoblinPatronState.Combat(
            action, target, tell, commit, combat.recoveryRemainingTicks(), combat.lastCompleted(),
            combat.signatureGapTicks(), combat.secondaryGapTicks(),
            action == Action.WARD_STANCE ? GoblinPatronRules.WARD_STANCE_TICKS : combat.stanceRemainingTicks(),
            combat.challenger(), combat.recentAttacker(), combat.recentAttackerDimension(),
            combat.recentAttackerTicks(), combat.lastRelease(), combat.withdrawing(),
            action == Action.LEDGER_VOLLEY
                ? GoblinPatronRules.volleyArrows(GoblinPatronRules.phase(
                    patron.getHealth(), patron.getMaxHealth()))
                : 0
        )));
        emitTell(patron, action);
    }

    /** Ends a completed action and arms its recovery plus its own phase gap. Tick-owned only. */
    private static void completeAction(final GoblinPatronEntity patron, final ServerLevel level, final Action action) {
        final GoblinPatronState current = patron.goblinPatronState();
        final int signatureGap = isSignature(patron.creatureKind(), action)
            ? GoblinPatronRules.signatureGapTicks(
                patron.creatureKind(),
                GoblinPatronRules.phase(patron.getHealth(), patron.getMaxHealth()))
            : 0;
        patron.updateState(current.withCombat(current.combat().completed(
            action, GoblinPatronRules.recoveryTicks(action), signatureGap
        )));
        releaseNavigationLease(patron);
    }

    private static boolean isSignature(final CreatureKind kind, final Action action) {
        return kind == CreatureKind.STONEBROKER
            ? action == Action.LEDGER_VOLLEY
            : action == Action.FORGE_SURGE;
    }

    /**
     * Cancels the current action before any later commit. Cancellation clears navigation, the
     * pending arrows or surge, the tell state, and the action epoch, so no effect from the
     * cancelled epoch can ever land.
     */
    private static void cancelAction(final GoblinPatronEntity patron, final Reason reason) {
        final GoblinPatronState current = patron.goblinPatronState();
        if (!current.combat().committed()) {
            return;
        }
        patron.updateState(current
            .withCombat(current.combat().completed(Action.IDLE, 0, 0))
            .withNextActionEpoch());
        releaseNavigationLease(patron);
    }

    // ================================================================ execution

    private static void execute(final GoblinPatronEntity patron, final ServerLevel level) {
        final GoblinPatronState current = patron.goblinPatronState();
        final Action action = current.combat().action();
        if (action == Action.IDLE || action == Action.TRADE_HOLD) {
            return;
        }
        switch (action) {
            case LEDGER_VOLLEY -> executeVolley(patron, level);
            case CLAIM_SHIFT -> executeShift(patron, level);
            case ORDERLY_WITHDRAWAL -> executeWithdrawal(patron, level);
            case APPRAISE_CONTEXT, INSPECT_FORGE -> executeContextInspection(patron, level);
            case WATCH_CLAIM, REGROUP -> executeHoldAnchor(patron, level);
            case QUIET_LEDGER -> executeQuietLedger(patron, level);
            case PARLEY, COMMISSION -> executeWindow(patron, level);
            case WARD_STANCE -> executeWardStance(patron);
            case INTERPOSE -> executeInterpose(patron, level);
            case HAMMER_COMMIT -> executeHammer(patron, level);
            case FORGE_SURGE -> executeSurge(patron, level);
            default -> {
            }
        }
    }

    /**
     * The Stonebroker signature. The tell runs first and no arrow exists until it has elapsed;
     * every commit revalidates loaded state, eligibility, line of sight, and the action epoch.
     */
    private static void executeVolley(final GoblinPatronEntity patron, final ServerLevel level) {
        final GoblinPatronState current = patron.goblinPatronState();
        final Optional<LivingEntity> target = resolveLiving(level, current.combat().actionTarget());
        if (target.isEmpty() || !PatronSpecial.eligible(patron, target.orElseThrow())) {
            cancelAction(patron, Reason.TARGET_INVALID);
            return;
        }
        final LivingEntity victim = target.orElseThrow();
        if (!patron.getSensing().hasLineOfSight(victim)) {
            cancelAction(patron, Reason.NO_LINE_OF_SIGHT);
            return;
        }
        if (current.combat().arrowsRemaining() == 0) {
            completeAction(patron, level, Action.LEDGER_VOLLEY);
            return;
        }
        patron.aimBow(victim);
        if (current.combat().telling()
            || current.combat().commitRemainingTicks() % GoblinPatronRules.VOLLEY_ARROW_SPACING_TICKS != 0) {
            return;
        }
        StonebrokerArchery.shoot(level, patron, victim);
        if (current.combat().arrowsRemaining() == 1) {
            completeAction(patron, level, Action.LEDGER_VOLLEY);
            return;
        }
        final GoblinPatronState.Combat combat = patron.goblinPatronState().combat();
        patron.updateState(patron.goblinPatronState().withCombat(new GoblinPatronState.Combat(
            combat.action(), combat.actionTarget(), combat.tellRemainingTicks(),
            combat.commitRemainingTicks(), combat.recoveryRemainingTicks(), combat.lastCompleted(),
            combat.signatureGapTicks(), combat.secondaryGapTicks(), combat.stanceRemainingTicks(),
            combat.challenger(), combat.recentAttacker(), combat.recentAttackerDimension(),
            combat.recentAttackerTicks(), combat.lastRelease(), combat.withdrawing(),
            combat.arrowsRemaining() - 1
        )));
    }

    /**
     * Path movement, never teleportation. Every candidate stand is charged and validated against
     * the loaded world, and a rejected path releases the lease in the same tick.
     */
    private static void executeShift(final GoblinPatronEntity patron, final ServerLevel level) {
        if (patron.goblinPatronState().combat().telling()) {
            return;
        }
        final GoblinPatronState state = patron.goblinPatronState();
        if (state.route().held() && state.route().ownerActionEpoch() == state.actionEpoch()) {
            if (patron.getNavigation().isDone()) completeAction(patron, level, Action.CLAIM_SHIFT);
            return;
        }
        final Optional<BlockPos> stand = resolveLiving(level, state.combat().actionTarget())
            .filter(target -> PatronSpecial.eligible(patron, target))
            .flatMap(target -> safeShiftPosition(patron, level, target));
        if (stand.isEmpty()) {
            cancelAction(patron, Reason.NO_CANDIDATE);
            return;
        }
        requestNavigation(patron, level, stand.orElseThrow(), APPROACH_SPEED);
    }

    /** Hold whenever a shot is available. Reposition between draws if the opponent closes. */
    static void positionArcher(final GoblinPatronEntity patron, final ServerLevel level, final LivingEntity target) {
        patron.getLookControl().setLookAt(target, 30, 30);
        final double distance = patron.distanceToSqr(target);
        final double maxRange = patron.isStatueSummon()
            ? StatuePatronCombat.BOW_RANGE_SQUARED : GoblinPatronRules.VOLLEY_MAX_DISTANCE_SQUARED;
        if (distance > maxRange || !patron.hasLineOfSight(target)) {
            if (patron.isStatueSummon()) patron.getNavigation().moveTo(target, APPROACH_SPEED);
            else approach(patron, level, target);
            return;
        }
        final double minimum = GoblinPatronRules.SHIFT_MIN_DISTANCE * GoblinPatronRules.SHIFT_MIN_DISTANCE;
        if (distance >= minimum) {
            patron.holdCombatPosition();
            return;
        }
        // Finish a useful retreat instead of turning towards a different stand every few steps.
        final var navigation = patron.getNavigation();
        final BlockPos destination = navigation.getTargetPos();
        if (!navigation.isDone() && destination != null) {
            final Vec3 away = patron.position().subtract(target.position());
            final Vec3 end = Vec3.atBottomCenterOf(destination).subtract(target.position());
            if (end.horizontalDistanceSqr() >= minimum && end.x * away.x + end.z * away.z >= 0) return;
        }
        patron.holdCombatPosition();
        safeShiftPosition(patron, level, target).ifPresent(stand -> {
            if (patron.isStatueSummon()) {
                patron.getNavigation().moveTo(stand.getX() + 0.5D, stand.getY(), stand.getZ() + 0.5D, WITHDRAW_SPEED);
            } else {
                requestNavigation(patron, level, stand, WITHDRAW_SPEED);
            }
        });
    }

    private static Optional<BlockPos> safeShiftPosition(
        final GoblinPatronEntity patron, final ServerLevel level, final LivingEntity target
    ) {
        final BlockPos origin = patron.blockPosition();
        final Vec3 away = patron.position().subtract(target.position());
        final boolean rushed = away.horizontalDistanceSqr()
            < GoblinPatronRules.SHIFT_MIN_DISTANCE * GoblinPatronRules.SHIFT_MIN_DISTANCE;
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (final BlockPos offset : SHIFT_OFFSETS) {
            // Never run through a rushing opponent. Prefer the clearest separation at bow range.
            if (rushed && offset.getX() * away.x + offset.getZ() * away.z < 0) continue;
            final BlockPos candidate = origin.offset(offset);
            if (!level.isLoaded(candidate) || !level.getWorldBorder().isWithinBounds(candidate)) {
                continue;
            }
            if (!isSafeStand(level, patron, candidate)) {
                continue;
            }
            final double distance = Vec3.atBottomCenterOf(candidate).subtract(target.position()).horizontalDistance();
            final double score = Math.abs(distance - GoblinPatronRules.SHIFT_MAX_DISTANCE);
            if (distance >= GoblinPatronRules.SHIFT_MIN_DISTANCE && score < bestDistance) {
                best = candidate;
                bestDistance = score;
            }
        }
        return Optional.ofNullable(best);
    }

    private static boolean isSafeStand(
        final ServerLevel level,
        final AbstractGoblinMerchantEntity body,
        final BlockPos candidate
    ) {
        final BlockPos below = candidate.below();
        final BlockPos above = candidate.above();
        if (!level.isLoaded(below) || !level.isLoaded(above)) {
            return false;
        }
        if (!level.getFluidState(candidate).isEmpty()) {
            return false;
        }
        if (level.getBlockState(below).isAir()) {
            return false;
        }
        final AABB footprint = body.getBoundingBox().move(
            candidate.getX() + 0.5D - body.getX(),
            candidate.getY() - body.getY(),
            candidate.getZ() + 0.5D - body.getZ()
        );
        return level.noCollision(body, footprint);
    }

    private static void executeWithdrawal(final GoblinPatronEntity patron, final ServerLevel level) {
        final Optional<BlockPos> refuge = patron.goblinPatronState().anchor().position();
        if (refuge.isEmpty()) {
            cancelAction(patron, Reason.NO_CANDIDATE);
            return;
        }
        requestNavigation(patron, level, refuge.orElseThrow(), WITHDRAW_SPEED);
        if (patron.distanceToSqr(Vec3.atCenterOf(refuge.orElseThrow())) <= 9.0D) {
            completeAction(patron, level, Action.ORDERLY_WITHDRAWAL);
        }
    }

    /**
     * Identifies one loaded tagged context and stores an expiring anchor. It never opens the block
     * entity, reads arbitrary contents, withdraws items, mines, places, breaks, or claims anything.
     */
    private static void executeContextInspection(final GoblinPatronEntity patron, final ServerLevel level) {
        final Optional<BlockPos> context = patron.patronTransient().scannedContext;
        if (context.isEmpty() || !level.isLoaded(context.orElseThrow())) {
            cancelAction(patron, Reason.TARGET_INVALID);
            return;
        }
        final BlockPos position = context.orElseThrow();
        patron.getLookControl().setLookAt(Vec3.atCenterOf(position));
        patron.updateState(patron.goblinPatronState().withAnchor(
            GoblinPatronState.Anchor.at(position, dimensionOf(level))
        ));
        completeAction(patron, level, patron.goblinPatronState().combat().action());
    }

    private static void executeHoldAnchor(final GoblinPatronEntity patron, final ServerLevel level) {
        final Optional<BlockPos> anchor = patron.goblinPatronState().anchor().position();
        if (anchor.isEmpty()) {
            cancelAction(patron, Reason.TARGET_INVALID);
            return;
        }
        final BlockPos position = anchor.orElseThrow();
        if (patron.distanceToSqr(Vec3.atCenterOf(position))
            > GoblinPatronRules.WATCH_RADIUS * GoblinPatronRules.WATCH_RADIUS) {
            requestNavigation(patron, level, position, APPROACH_SPEED);
            return;
        }
        patron.getLookControl().setLookAt(Vec3.atCenterOf(position));
    }

    private static void executeQuietLedger(final GoblinPatronEntity patron, final ServerLevel level) {
        patron.goblinPatronState().engagement().player()
            .flatMap(id -> resolveLiving(level, Optional.of(id)))
            .ifPresent(counterparty -> patron.getLookControl()
                .setLookAt(counterparty, 30.0F, 30.0F));
    }

    private static void executeWindow(final GoblinPatronEntity patron, final ServerLevel level) {
        // The window suspends challenge movement against its holder and permits trade. It creates
        // no immunity, no ownership, no follow, and no permanent peace.
        patron.getNavigation().stop();
        patron.goblinPatronState().engagement().player()
            .flatMap(id -> resolveLiving(level, Optional.of(id)))
            .ifPresent(holder -> patron.getLookControl().setLookAt(holder, 30.0F, 30.0F));
        if (!patron.goblinPatronState().engagement().open()) {
            completeAction(patron, level, patron.goblinPatronState().combat().action());
        }
    }

    private static void executeWardStance(final GoblinPatronEntity patron) {
        patron.getNavigation().stop();
        if (!patron.goblinPatronState().combat().stanceActive()) {
            final GoblinPatronState current = patron.goblinPatronState();
            patron.updateState(current.withCombat(current.combat().completed(
                Action.WARD_STANCE, GoblinPatronRules.WARD_STANCE_GAP_TICKS, 0
            )));
        }
    }

    /**
     * Chooses only the loaded direct attacker of the accorded Stonebroker and requests a bounded
     * position between that attacker and the ward subject. It never inherits a remote target.
     */
    private static void executeInterpose(final GoblinPatronEntity patron, final ServerLevel level) {
        final Optional<LivingEntity> subject = resolveLiving(level, patron.goblinPatronState().accord().counterpart());
        final Optional<LivingEntity> attacker = resolveLiving(level, patron.goblinPatronState().combat().challenger());
        if (subject.isEmpty() || attacker.isEmpty()) {
            cancelAction(patron, Reason.TARGET_INVALID);
            return;
        }
        final Vec3 midpoint = subject.orElseThrow().position()
            .add(attacker.orElseThrow().position()).scale(0.5D);
        requestNavigation(patron, level, BlockPos.containing(midpoint), URGENT_SPEED);
    }

    /**
     * The Forgewarden signature melee. The runtime owns the approach until actual melee reach and
     * line of sight; the attack-only executor on the body commits the hit and the fire and launch
     * riders land only after accepted damage.
     */
    private static void executeHammer(final GoblinPatronEntity patron, final ServerLevel level) {
        if (patron.goblinPatronState().combat().telling()) {
            return;
        }
        final Optional<LivingEntity> target = resolveLiving(level, patron.goblinPatronState().combat().actionTarget());
        if (target.isEmpty() || isProtectedTarget(target.orElseThrow())) {
            cancelAction(patron, Reason.TARGET_INVALID);
            return;
        }
        final LivingEntity victim = target.orElseThrow();
        // Being geometrically inside attack range without line of sight is not a successful
        // handoff: the runtime keeps the approach rather than letting the executor stall.
        if (!patron.isWithinMeleeAttackRange(victim)
            || !patron.getSensing().hasLineOfSight(victim)) {
            approach(patron, level, victim);
            return;
        }
        patron.setTarget(victim);
        completeAction(patron, level, Action.HAMMER_COMMIT);
    }

    /**
     * The Forgewarden area signature. It inspects at most sixteen living candidates inside one
     * already-loaded radius-4 box at commit, attributes its damage, applies knockback and fire only
     * after accepted damage, and performs zero block ignition, break, placement, fluid, or
     * block-entity operations.
     */
    private static void executeSurge(final GoblinPatronEntity patron, final ServerLevel level) {
        if (patron.goblinPatronState().combat().telling()) {
            patron.getNavigation().stop();
            return;
        }
        for (final LivingEntity living : BoundedEntityQuery.collect(
            level,
            LivingEntity.class,
            patron.getBoundingBox().inflate(GoblinPatronRules.SURGE_RADIUS),
            living -> living != patron,
            GoblinPatronRules.MAX_SURGE_INSPECTIONS
        )) {
            // Charged before any eligibility filter can reject the candidate.
            if (!living.isAlive() || isProtectedTarget(living)
                || !patron.getSensing().hasLineOfSight(living)) {
                continue;
            }
            final DamageSource surge = patron.damageSources().mobAttack(patron);
            final boolean accepted = living.hurtServer(level, surge, SURGE_DAMAGE);
            if (accepted) {
                living.knockback(
                    0.4D, patron.getX() - living.getX(), patron.getZ() - living.getZ(), surge, SURGE_DAMAGE
                );
                living.igniteForSeconds(HAMMER_FIRE_SECONDS);
            }
        }
        level.sendParticles(ParticleTypes.LAVA, patron.getX(), patron.getY() + 1.0D, patron.getZ(),
            8, 0.4D, 0.4D, 0.4D, 0.02D);
        completeAction(patron, level, Action.FORGE_SURGE);
    }

    private static void approach(
        final GoblinPatronEntity patron,
        final ServerLevel level,
        final LivingEntity target
    ) {
        patron.getLookControl().setLookAt(target, 30.0F, 30.0F);
        requestNavigation(patron, level, target.blockPosition(), APPROACH_SPEED);
    }

    // ================================================================ navigation

    /**
     * The only place an ordinary patron path is created. One lease records the owning action epoch
     * and is released in the same tick on success, rejection, or the third classified failure.
     */
    private static void requestNavigation(
        final GoblinPatronEntity patron,
        final ServerLevel level,
        final BlockPos destination,
        final double speed
    ) {
        final TransientState scratch = patron.patronTransient();
        final GoblinPatronState current = patron.goblinPatronState();
        if (GoblinPatronRules.routeEligibility(
            scratch.navigationCooldownTicks, current.route().retryRemainingTicks()
        ) != Reason.OK) {
            return;
        }
        if (!level.getWorldBorder().isWithinBounds(destination) || !level.isLoaded(destination)) {
            recordRouteFailure(patron, RouteFailure.UNREACHABLE);
            return;
        }
        scratch.navigationCooldownTicks = GoblinPatronRules.NAVIGATION_INTERVAL_TICKS;
        if (!RouteRequest.continuePath(patron, destination, speed)) {
            final var navigation = patron.getNavigation();
            final var path = navigation.createPath(destination, 0);
            if (path == null || !path.canReach()) {
                recordRouteFailure(patron, RouteFailure.NO_PATH);
                return;
            }
            if (!navigation.moveTo(path, speed)) {
                recordRouteFailure(patron, RouteFailure.REJECTED);
                return;
            }
        }
        // A successful movement clears the prior classified failures before the action finishes.
        patron.updateState(patron.goblinPatronState().withRoute(new GoblinPatronState.Route(
            Optional.of(destination), Optional.of(dimensionOf(level)),
            patron.goblinPatronState().actionEpoch(), RouteFailure.NONE, 0, 0, false
        )));
    }

    private static void recordRouteFailure(final GoblinPatronEntity patron, final RouteFailure failure) {
        patron.updateState(patron.goblinPatronState().withRoute(patron.goblinPatronState().route().failed(failure)));
        if (patron.goblinPatronState().route().failureCount() >= GoblinPatronRules.MAX_ROUTE_FAILURES) {
            patron.getNavigation().stop();
            cancelAction(patron, Reason.ROUTE_BACKOFF);
        }
    }

    private static void releaseNavigationLease(final GoblinPatronEntity patron) {
        patron.getNavigation().stop();
        final GoblinPatronState.Route route = patron.goblinPatronState().route();
        patron.updateState(patron.goblinPatronState().withRoute(new GoblinPatronState.Route(
            Optional.empty(), Optional.empty(), 0L, route.lastFailure(), route.failureCount(),
            route.retryRemainingTicks(), route.stuck()
        )));
    }

    // ================================================================ directives

    /**
     * Publishes at most one current immutable local result. F10 and F11 query it on their own
     * cadence and are free to ignore it; nothing here reaches into their navigation or state.
     */
    private static void publishDirective(final GoblinPatronEntity patron, final ServerLevel level) {
        final TransientState scratch = patron.patronTransient();
        if (!GoblinPatronRules.isDue(scratch.directiveCooldownTicks)) {
            return;
        }
        scratch.directiveCooldownTicks = GoblinPatronRules.nextScanCadence(
            false, GoblinPatronRules.DIRECTIVE_INTERVAL_TICKS
        );
        final GoblinPatronState current = patron.goblinPatronState();
        if (!current.anchor().present()) {
            if (current.published().resultKind().isPresent()) {
                patron.updateState(current.withPublished(GoblinPatronState.Published.none()));
            }
            return;
        }
        patron.updateState(patron.goblinPatronState().withPublished(new GoblinPatronState.Published(
            current.published().resultEpoch() + 1L,
            Optional.of(GoblinPatronRules.directiveKind(patron.creatureKind())),
            current.anchor().position(),
            Optional.of(dimensionOf(level)),
            current.combat().challenger(),
            GoblinPatronRules.DIRECTIVE_EXPIRY_TICKS
        )));
    }

    // ================================================================ interaction

    /**
     * The server-authoritative heart offering, which precedes ordinary trade.
     *
     * <p>The shared contract behavior is still the empowerment mechanic, because its exact caps,
     * attribute deltas, item consumption, and localized messages are public surface. It runs inside
     * the contract-latch guard the two bodies own: {@code CreatureBehaviorRuntime.bindCompanion}
     * ends in the one-way {@code setPersistenceRequired()} and there is no clearing setter, so any
     * binding path reached from here has to refuse that one write or the unclearable latch returns
     * silently. It fails quietly rather than at compile time, so the guard is established here as
     * well as at the two call sites.</p>
     */
    public static InteractionResult interact(
        final GoblinPatronEntity patron,
        final CreatureBehavior contractBehavior,
        final Player player,
        final InteractionHand hand
    ) {
        if (!(patron.level() instanceof ServerLevel level)) {
            return InteractionResult.PASS;
        }
        final ItemStack held = player.getItemInHand(hand);
        if (!held.is(WarlockeryTags.Items.HEART_OFFERINGS)) {
            return InteractionResult.PASS;
        }
        final OfferingResult outcome = GoblinPatronRules.offerHeart(
            patron.creatureKind(), patron.goblinPatronState().empowerment().level()
        );
        final InteractionResult contractResult;
        patron.setContractLatchSuppressed(true);
        try {
            contractResult = contractBehavior.interact(patron, player, hand);
        } finally {
            patron.setContractLatchSuppressed(false);
        }
        if (!outcome.accepted() || contractResult == InteractionResult.PASS) {
            return contractResult;
        }
        final GoblinPatronState current = patron.goblinPatronState();
        patron.updateState(current
            .withEmpowerment(new GoblinPatronState.Empowerment(
                outcome.empowermentAfter(),
                GoblinPatronRules.recordFact(
                    current.empowerment().facts(), player.getUUID(), OfferingEvent.OFFERED
                )
            ))
            .withEngagement(GoblinPatronState.Engagement.opened(
                player.getUUID(), outcome.windowTicks()
            )));
        // A successful heart offering interrupts a hostile windup immediately.
        patron.bossAction().cancel();
        // The window holder stops being a challenge subject for as long as the window is open.
        if (current.combat().challenger().filter(player.getUUID()::equals).isPresent()) {
            patron.updateState(patron.goblinPatronState().withCombat(patron.goblinPatronState().combat()
                .withChallenger(Optional.empty(), ReleaseReason.PARLEY)));
            patron.setTarget(null);
        }
        startAction(patron, GoblinPatronRules.windowAction(patron.creatureKind()), Optional.empty());
        return contractResult;
    }

    private static void closeEngagement(final GoblinPatronEntity patron, final Reason reason) {
        patron.updateState(patron.goblinPatronState().withEngagement(GoblinPatronState.Engagement.none()));
        if (patron.goblinPatronState().combat().action() == GoblinPatronRules.windowAction(patron.creatureKind())) {
            cancelAction(patron, reason);
        }
    }

    // ================================================================ damage hooks

    /**
     * Records the direct attacker, breaches an open window in the same tick, and applies the ward
     * reduction when this patron is a protected Stonebroker.
     */
    public static void onAcceptedDamage(
        final GoblinPatronEntity patron,
        final ServerLevel level,
        final DamageSource source
    ) {
        if (!(source.getEntity() instanceof LivingEntity attacker)) {
            return;
        }
        final GoblinPatronState current = patron.goblinPatronState();
        patron.updateState(current.withCombat(new GoblinPatronState.Combat(
            current.combat().action(), current.combat().actionTarget(),
            current.combat().tellRemainingTicks(), current.combat().commitRemainingTicks(),
            current.combat().recoveryRemainingTicks(), current.combat().lastCompleted(),
            current.combat().signatureGapTicks(), current.combat().secondaryGapTicks(),
            current.combat().stanceRemainingTicks(), current.combat().challenger(),
            Optional.of(attacker.getUUID()), Optional.of(dimensionOf(level)),
            GoblinPatronRules.FACT_EXPIRY_TICKS / 10, current.combat().lastRelease(),
            current.combat().withdrawing(), current.combat().arrowsRemaining()
        )));
        if (GoblinPatronRules.breaches(current.engagement().player(), attacker.getUUID())) {
            patron.updateState(patron.goblinPatronState().withEmpowerment(new GoblinPatronState.Empowerment(
                patron.goblinPatronState().empowerment().level(),
                GoblinPatronRules.recordFact(
                    patron.goblinPatronState().empowerment().facts(), attacker.getUUID(), OfferingEvent.BREACHED
                )
            )));
            closeEngagement(patron, Reason.BREACHED);
            if (patron.isTrading()) {
                patron.setTradingPlayer(null);
            }
        }
        // Publishing the shared mark is a Stonebroker privilege; Forgewarden only consumes it.
        if (patron.creatureKind() == CreatureKind.STONEBROKER && patron.goblinPatronState().accord().present()) {
            patron.updateState(patron.goblinPatronState().withAccord(
                patron.goblinPatronState().accord().withSharedChallenger(Optional.of(attacker.getUUID()))
            ));
        }
        markAccordSubjectThreatened(patron, level, attacker);
    }

    /**
     * Tells an accorded Forgewarden that its ward subject is under attack. This is the only inbound
     * signal the accord carries, and it supplies no target, path, or effect by itself.
     */
    private static void markAccordSubjectThreatened(
        final GoblinPatronEntity patron,
        final ServerLevel level,
        final LivingEntity attacker
    ) {
        patron.goblinPatronState().accord().counterpart().ifPresent(counterpartId -> {
            final Entity counterpart = level.getEntity(counterpartId);
            if (counterpart instanceof GoblinPatronEntity other
                && other.creatureKind() == CreatureKind.FORGEWARDEN
                && other.goblinPatronState().accord().counterpart()
                    .filter(patron.getUUID()::equals).isPresent()) {
                other.patronTransient().accordSubjectThreatened = true;
                other.updateState(other.goblinPatronState().withAccord(
                    other.goblinPatronState().accord().withSharedChallenger(Optional.of(attacker.getUUID()))
                ));
            }
        });
    }

    /**
     * The exact damage a ward stance removes from an accorded Stonebroker. Reads only, so the
     * caller keeps ownership of the event it is adjusting.
     */
    public static float wardReductionFor(
        final GoblinPatronEntity subject,
        final ServerLevel level,
        final DamageSource source
    ) {
        final GoblinPatronState current = subject.goblinPatronState();
        final Optional<UUID> counterpartId = current.accord().counterpart();
        if (counterpartId.isEmpty() || !(source.getEntity() instanceof LivingEntity)) {
            return 0.0F;
        }
        final Entity counterpart = level.getEntity(counterpartId.orElseThrow());
        if (!(counterpart instanceof GoblinPatronEntity warden)
            || warden.creatureKind() != CreatureKind.FORGEWARDEN) {
            return 0.0F;
        }
        final Reason accordState = GoblinPatronRules.accordUsable(
            counterpart.isAlive() && subject.isAlive(),
            dimensionOf(level).equals(current.accord().dimension().orElse("")),
            warden.goblinPatronState().accord().counterpart().filter(subject.getUUID()::equals).isPresent(),
            current.accord().remainingTicks(),
            subject.distanceToSqr(counterpart),
            GoblinPatronRules.WARD_PROTECTION_DISTANCE
        );
        return GoblinPatronRules.wardReduction(
            subject.creatureKind(),
            warden.goblinPatronState().combat().stanceActive(),
            accordState,
            true
        );
    }

    /** The transient shared-challenger bonus, applied only through the primary attack modifier. */
    public static float attackDamageBonus(
        final GoblinPatronEntity patron,
        final ServerLevel level,
        final Entity target
    ) {
        final GoblinPatronState current = patron.goblinPatronState();
        if (!current.accord().present()) {
            return 0.0F;
        }
        final Optional<UUID> counterpartId = current.accord().counterpart();
        final Entity counterpart = counterpartId.map(level::getEntity).orElse(null);
        final Reason accordState = GoblinPatronRules.accordUsable(
            counterpart != null && counterpart.isAlive(),
            dimensionOf(level).equals(current.accord().dimension().orElse("")),
            counterpart instanceof GoblinPatronEntity other
                && other.goblinPatronState().accord().counterpart().filter(patron.getUUID()::equals).isPresent(),
            current.accord().remainingTicks(),
            counterpart == null ? Double.MAX_VALUE : patron.distanceToSqr(counterpart),
            GoblinPatronRules.ACCORD_EFFECT_DISTANCE
        );
        return GoblinPatronRules.sharedChallengerBonus(
            patron.creatureKind(), current.accord().sharedChallenger(), target.getUUID(), accordState
        );
    }

    /**
     * The Forgewarden hammer riders, applied only after the melee hit was actually accepted. A
     * rejected hit adds no fire and no launch.
     */
    public static void afterAttack(final GoblinPatronEntity patron, final Entity target) {
        if (patron.creatureKind() != CreatureKind.FORGEWARDEN || !(target instanceof LivingEntity living)) {
            return;
        }
        living.igniteForSeconds(HAMMER_FIRE_SECONDS);
        living.push(0.0D, HAMMER_LAUNCH, 0.0D);
    }

    /** Every patron refuses a target the rules classify as protected. */
    public static boolean canAttack(final GoblinPatronEntity patron, final LivingEntity target) {
        if (isProtectedTarget(target)) {
            return false;
        }
        return patron.goblinPatronState().engagement().player()
            .filter(target.getUUID()::equals)
            .isEmpty();
    }

    // ================================================================ lifecycle hooks

    /** Called from each body's {@code remove}: the local link never outlives the patron. */
    public static void onRemoved(final GoblinPatronEntity patron) {
        patron.updateState(patron.goblinPatronState().releasedLocalState());
        patron.bossEvent().removeAllPlayers();
    }

    private static void updateBossBar(final GoblinPatronEntity patron) {
        final ServerBossEvent event = patron.bossEvent();
        event.setProgress(Math.clamp(patron.getHealth() / Math.max(1.0F, patron.getMaxHealth()), 0.0F, 1.0F));
        event.setVisible(patron.isAlive());
    }

    // ================================================================ feedback

    private static void emitTell(final GoblinPatronEntity patron, final Action action) {
        if (!GoblinPatronRules.isTelegraphed(action) || !(patron.level() instanceof ServerLevel level)) {
            return;
        }
        if (patron.creatureKind() == CreatureKind.STONEBROKER) {
            patron.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 1.1F);
            level.sendParticles(ParticleTypes.ENCHANT, patron.getX(), patron.getY() + 1.6D, patron.getZ(),
                6, 0.3D, 0.3D, 0.3D, 0.01D);
            return;
        }
        patron.playSound(SoundEvents.ANVIL_LAND, 0.6F, 1.4F);
        level.sendParticles(ParticleTypes.CRIT, patron.getX(), patron.getY() + 1.6D, patron.getZ(),
            6, 0.3D, 0.3D, 0.3D, 0.01D);
    }

    private static void emitFeedback(final GoblinPatronEntity patron, final ServerLevel level) {
        final TransientState scratch = patron.patronTransient();
        if (!GoblinPatronRules.isDue(scratch.feedbackCooldownTicks)) {
            return;
        }
        scratch.feedbackCooldownTicks = GoblinPatronRules.FEEDBACK_INTERVAL_TICKS;
        if (!patron.goblinPatronState().anchor().present()) {
            return;
        }
        level.sendParticles(
            patron.creatureKind() == CreatureKind.STONEBROKER ? ParticleTypes.ENCHANT : ParticleTypes.SMOKE,
            patron.getX(), patron.getY() + 2.0D, patron.getZ(), 2, 0.2D, 0.2D, 0.2D, 0.0D
        );
    }

    // ================================================================ shared helpers

    private static Optional<LivingEntity> resolveLiving(final ServerLevel level, final Optional<UUID> id) {
        return id.map(level::getEntity)
            .filter(LivingEntity.class::isInstance)
            .map(LivingEntity.class::cast)
            .filter(Entity::isAlive);
    }

    /** The exact patron offer list: a kind-specific catalog seeded from identity, kind, and level. */
    public static List<net.minecraft.world.item.trading.MerchantOffer> createOffers(final GoblinPatronEntity patron) {
        final GoblinPatronState current = patron.goblinPatronState();
        return GoblinTradeCatalog.createPatronOffers(
            patron.creatureKind(),
            GoblinPatronRules.offerSeed(
                patron.getUUID(),
                patron.creatureKind(),
                current.merchant().level(),
                current.merchant().restockEpoch()
            ),
            current.merchant().level()
        );
    }

    public static void awardMerchantXp(final GoblinPatronEntity patron, final int xp) {
        final GoblinPatronState current = patron.goblinPatronState();
        patron.updateState(current.withMerchant(
            current.merchant().withXp(current.merchant().xp() + Math.max(0, xp))
        ));
    }
}
