package com.kadamitas.warlockery.entity.illusion;

import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.entity.behavior.Cadence;
import com.kadamitas.warlockery.entity.behavior.Candidates;
import com.kadamitas.warlockery.entity.behavior.ReadBudget;
import com.kadamitas.warlockery.entity.behavior.RouteRequest;
import com.kadamitas.warlockery.entity.behavior.ScanEnvelope;
import com.kadamitas.warlockery.entity.illusion.MimicryRules.Facts;
import com.kadamitas.warlockery.entity.illusion.MimicryRules.Phase;
import com.kadamitas.warlockery.entity.illusion.MimicryRules.Species;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Runs the four illusion species with shared navigation and per-level work limits. */
public final class MimicryRuntime {

    /** The escape destination envelope, evaluated centre out so the far shell is never skipped. */
    private static final ScanEnvelope ESCAPE_ENVELOPE = ScanEnvelope.of(
        MimicryRules.ESCAPE_HORIZONTAL_RADIUS, MimicryRules.ESCAPE_VERTICAL_RADIUS
    );

    private static final Map<ServerLevel, Quota> QUOTAS = new WeakHashMap<>();

    private MimicryRuntime() {
    }

    /** Loaded ticks after a released, non-committal episode before another may be attempted. */
    private static final int EPISODE_COOLDOWN_TICKS = 200;

    private static final String VERSION_KEY = "SchemaVersion";
    private static final String SPECIES_KEY = "Species";
    private static final String PRIMARY_KEY = "PrimaryCooldownRemaining";
    private static final String EPISODE_KEY = "EpisodeCooldownRemaining";

    static final class Core {
        final Species species;
        private long sightRays;
        private int primaryCooldown;
        private int episodeCooldown;

        Core(final Species species) {
            this.species = species;
            resetForLoad();
        }

        Phase phase = Phase.ESCAPE;
        int phaseTicks;
        int episodeTicks;
        @Nullable UUID bound;
        int unseenTicks;
        boolean boundVisible;
        int sightTestTicks;
        @Nullable UUID attacker;
        int attributionTicks;
        int acceptedHits;
        int facingDwellTicks;
        int recognition;
        boolean recognitionReached;
        boolean snareApplied;
        boolean presentationDerived;
        int attackRecoveryTicks;
        boolean hazardActive;
        int escapeCursor;
        boolean staggered;
        @Nullable ResourceKey<Level> lastDimension;
        @Nullable Vec3 lastPosition;
        Cadence check = MimicryRules.checkCadence();
        RouteRequest route = MimicryRules.routeRequest();

        void resetForLoad() {
            phase = species.routine();
            phaseTicks = 0;
            episodeTicks = 0;
            bound = null;
            unseenTicks = 0;
            boundVisible = false;
            sightTestTicks = 0;
            attacker = null;
            attributionTicks = 0;
            acceptedHits = 0;
            facingDwellTicks = 0;
            recognition = 0;
            recognitionReached = false;
            snareApplied = false;
            presentationDerived = false;
            attackRecoveryTicks = 0;
            hazardActive = false;
            escapeCursor = 0;
            staggered = false;
            lastDimension = null;
            lastPosition = null;
            check = MimicryRules.checkCadence();
            route = MimicryRules.routeRequest();
        }

        /**
         * The episode ledger reset. Every accumulator that belongs to one episode is cleared at the
         * episode boundary, so nothing accumulated while idle can be inherited and released by the
         * next episode before it has done anything. The open route backoff is deliberately
         * preserved: a fresh episode does not earn the right to re-request a route that has just
         * failed three times.
         */
        void beginEpisode() {
            episodeTicks = 0;
            unseenTicks = 0;
            sightTestTicks = 0;
            acceptedHits = 0;
            facingDwellTicks = 0;
            recognition = 0;
            recognitionReached = false;
            snareApplied = false;
            presentationDerived = false;
            attackRecoveryTicks = 0;
            route = new RouteRequest(
                route.cadence(), 0, route.backoffRemaining()
            );
        }

        /** The identity reconcile: no subject means nothing derived from a subject survives. */
        void reconcileBinding() {
            if (bound != null) {
                return;
            }
            unseenTicks = 0;
            boundVisible = false;
            facingDwellTicks = 0;
            recognition = 0;
            recognitionReached = false;
            presentationDerived = false;
        }

        void clearBinding() {
            bound = null;
            reconcileBinding();
        }

        public Phase phase() {
            return phase;
        }

        public int acceptedHits() {
            return acceptedHits;
        }

    }

    // ---------------------------------------------------------------- entry point

    /**
     * The one per-tick entry, reached from every dedicated mimic body's {@code customServerAiStep}.
     */
    public static void tick(final MimicEntity mimic, final ServerLevel level) {
        Objects.requireNonNull(mimic, "mimic");
        Objects.requireNonNull(level, "level");
        final Mob body = mimic;
        final Species species = mimic.mimicSpecies();
        final Core core = mimic.mimicCore();

        if (core.lastDimension != null && core.lastDimension != level.dimension()) {
            cancel(mimic);
        } else if (core.lastPosition != null
            && (MimicryRules.inEpisode(species, core.phase)
                || core.bound != null || core.attacker != null)
            && core.lastPosition.distanceToSqr(body.position()) > 64.0D) {
            cancel(mimic);
        }
        core.lastDimension = level.dimension();
        core.lastPosition = body.position();
        if (!body.isAlive() || body.isNoAi()) {
            return;
        }

        if (!core.staggered) {
            // DC6. Seeded once from the body's own identity so a group of mimics placed together
            // never checks on the same tick, and never from absolute world time.
            core.staggered = true;
            core.check = new Cadence(
                MimicryRules.CHECK_CADENCE_TICKS,
                MimicryRules.stagger(body.getUUID(), MimicryRules.CHECK_CADENCE_TICKS)
            );
        }
        advanceLoadedClocks(core);
        core.hazardActive = hazardous(body, level);

        final boolean checkDue = core.check.due()
            && MimicryRules.due(core.primaryCooldown) && MimicryRules.due(core.episodeCooldown)
            && !core.hazardActive
            && (species != Species.PRESENTED_LIKENESS
                || mimic.reflectedTargetIdentity().isPresent())
            && (core.phase == species.routine() || core.phase == Phase.STATION);
        boolean candidateFound = false;
        if (checkDue) {
            candidateFound = runBoundedCheck(mimic, level, species, core);
        }

        final Facts facts = observe(mimic, level, species, core, candidateFound);
        final Phase next = MimicryRules.next(facts);
        applyPhase(mimic, level, species, core, next == null ? species.routine() : next);
        if (next != null) {
            execute(mimic, level, core);
        }
    }

    private static void advanceLoadedClocks(final Core core) {
        core.primaryCooldown = MimicryRules.decrementLoaded(core.primaryCooldown);
        core.episodeCooldown = MimicryRules.decrementLoaded(core.episodeCooldown);
        core.phaseTicks++;
        core.episodeTicks++;
        core.check = core.check.step();
        core.route = core.route.step();
        core.attributionTicks = MimicryRules.decrementLoaded(core.attributionTicks);
        core.attackRecoveryTicks = MimicryRules.decrementLoaded(core.attackRecoveryTicks);
        core.sightTestTicks = MimicryRules.decrementLoaded(core.sightTestTicks);
        if (core.attributionTicks <= 0) {
            core.attacker = null;
        }
    }

    private static boolean hazardous(final Mob body, final ServerLevel level) {
        return body.isOnFire() || body.isInLava()
            || level.getBlockState(body.blockPosition()).is(WarlockeryTags.Blocks.CONTACT_HAZARDS);
    }

    // ---------------------------------------------------------------- perception

    /**
     * One bounded, charged check. Every raw entity visit spends the read allowance <em>before</em>
     * any eligibility or visibility filter may reject it, so a rejected candidate can never cost a
     * real world read and be charged nothing.
     *
     * <p>The cadence is armed whatever the check found, including nothing at all, so a check that
     * qualifies no candidate cannot repeat on the very next tick forever.</p>
     */
    private static boolean runBoundedCheck(
        final MimicEntity mimic,
        final ServerLevel level,
        final Species species,
        final Core core
    ) {
        final Mob body = mimic;
        core.check = core.check.arm();

        final Quota allowance = quota(level);
        if (allowance == null || allowance.checks == 0) {
            return false;
        }
        allowance.checks--;

        final AABB bounds = body.getBoundingBox().inflate(species.bindRadius());
        if (species == Species.PRESENTED_LIKENESS) {
            final Entity preferred = mimic.reflectedTargetIdentity().map(level::getEntity).orElse(null);
            if (preferred instanceof LivingEntity living && bounds.contains(living.position())
                && eligible(body, living, false)) {
                if (sight(mimic, core, living)) {
                    core.bound = living.getUUID();
                    core.boundVisible = true;
                    core.unseenTicks = 0;
                    return true;
                }
            }
            return false;
        }

        if (allowance.visits < MimicryRules.MAX_RAW_VISITS_PER_CHECK) {
            return false;
        }
        allowance.visits -= MimicryRules.MAX_RAW_VISITS_PER_CHECK;
        final boolean anchorSearch = species == Species.HOLLOW_DECOY && core.bound == null;
        UUID best = null;
        double bestDistance = species.bindRadiusSquared();
        // Limit raw visits before checking eligibility. Failed candidates still spend the allowance.
        for (final LivingEntity found : BoundedEntityQuery.collect(level, LivingEntity.class, bounds,
                _ -> true, MimicryRules.MAX_RAW_VISITS_PER_CHECK)) {
            final double distance = body.distanceToSqr(found);
            final boolean nearer = distance < bestDistance || distance == bestDistance
                && (best == null || Candidates.unsignedUuidOrder().compare(found.getUUID(), best) < 0);
            if (nearer && eligible(body, found, anchorSearch) && sight(mimic, core, found)) {
                bestDistance = distance;
                best = found.getUUID();
            }
        }
        if (best == null) {
            return false;
        }
        core.bound = best;
        core.boundVisible = true;
        core.unseenTicks = 0;
        return true;
    }

    /**
     * The shared exclusion list. No mimic ever binds another mimic, a creative or spectator player,
     * a sleeping player, a trading villager, a mob in love, or an entity on another level.
     */
    private static boolean eligible(final Mob body, final LivingEntity found, final boolean hostileAnchor) {
        if (found == body || !found.isAlive() || found.isRemoved() || found.level() != body.level()) {
            return false;
        }
        if (found instanceof MimicEntity) {
            return false;
        }
        if (found instanceof Player player
            && (player.isCreative() || player.isSpectator() || player.isSleeping())) {
            return false;
        }
        if (found instanceof AbstractVillager villager && villager.getTradingPlayer() != null) {
            return false;
        }
        if (found instanceof Villager villager
            && (villager.getBrain().hasMemoryValue(MemoryModuleType.BREED_TARGET)
                || villager.getBrain().hasMemoryValue(MemoryModuleType.IS_PANICKING)
                || villager.getBrain().isActive(Activity.PANIC))) {
            return false;
        }
        if (found instanceof Raider raider && raider.getCurrentRaid() != null) {
            return false;
        }
        if (found instanceof Animal animal && animal.isInLove()) {
            return false;
        }
        if (hostileAnchor) {
            // The Hollow Decoy stations beside an existing hostile mob and reads nothing else from
            // it. A player is never an anchor, and the anchor is never written to.
            return found instanceof Mob mob && mob.getType().getCategory() == MobCategory.MONSTER;
        }
        return true;
    }

    private static boolean sight(final MimicEntity mimic, final Core core, final LivingEntity target) {
        if (core.sightRays % MimicryRules.MAX_SIGHT_RAYS == 0
            && !spendRay(mimic.level())) {
            return false;
        }
        core.sightRays++;
        return mimic.getSensing().hasLineOfSight(target);
    }

    private static Facts observe(
        final MimicEntity mimic,
        final ServerLevel level,
        final Species species,
        final Core core,
        final boolean candidateFound
    ) {
        final Mob body = mimic;
        LivingEntity subject = resolveBound(level, core);
        if (subject != null && !eligible(body, subject, species == Species.HOLLOW_DECOY)) {
            // Keep the bound identity intact until the central cancellation has released any
            // guarded foreign effect owned by this episode. The teardown then clears every phase,
            // route, navigation and attribution field in one idempotent operation.
            cancel(mimic);
            subject = null;
        }
        boolean present = subject != null;
        double distanceSquared = Double.MAX_VALUE;
        if (present) {
            distanceSquared = body.distanceToSqr(subject);
            if (MimicryRules.due(core.sightTestTicks)) {
                // A new binding already passed this same sight check on this tick.
                core.boundVisible = candidateFound || sight(mimic, core, subject);
                core.sightTestTicks = MimicryRules.SIGHT_TEST_INTERVAL_TICKS;
            }
            core.unseenTicks = core.boundVisible ? 0 : core.unseenTicks + 1;
            if (core.unseenTicks >= species.sightGraceTicks()) {
                cancel(mimic);
                subject = null;
                present = false;
                distanceSquared = Double.MAX_VALUE;
            }
            if (present && (species == Species.HOLLOW_FUSE || species == Species.PRESENTED_LIKENESS)) {
                core.facingDwellTicks = facingUs(body, subject)
                    ? core.facingDwellTicks + 1
                    : 0;
                if (species == Species.PRESENTED_LIKENESS && core.phase == Phase.SHADOWING) {
                    core.recognition = MimicryRules.recognitionAfter(
                        core.recognition,
                        core.boundVisible && core.facingDwellTicks > 0,
                        false,
                        false
                    );
                }
            }
        } else {
            core.clearBinding();
        }
        // DC3 read on the subject's own clock. A deliberate act by the snared subject breaks the
        // snare, and this is a read of the subject's own field that mutates nothing.
        final boolean subjectActed = species == Species.THRESHOLD_WEAVER && subject != null
            && subject.getLastHurtMob() != null
            && subject.getLastHurtMobTimestamp() > 0
            && MimicryRules.attributionFresh(
                Math.max(0, subject.tickCount - subject.getLastHurtMobTimestamp())
            );
        return new Facts(
            species,
            core.phase,
            core.phaseTicks,
            core.episodeTicks,
            core.hazardActive,
            present,
            core.boundVisible,
            present ? distanceSquared : 0.0D,
            core.attacker != null && core.attributionTicks > 0,
            core.acceptedHits,
            core.facingDwellTicks,
            core.recognition,
            core.primaryCooldown,
            candidateFound,
            core.route.consecutiveFailures(),
            subjectActed
        );
    }

    private static @Nullable LivingEntity resolveBound(final ServerLevel level, final Core core) {
        if (core.bound == null) {
            return null;
        }
        final Entity found = level.getEntity(core.bound);
        return found instanceof LivingEntity living && living.isAlive() && !living.isRemoved()
            ? living
            : null;
    }

    private static boolean facingUs(final Mob body, final LivingEntity observer) {
        final Vec3 toward = body.getEyePosition().subtract(observer.getEyePosition());
        if (toward.lengthSqr() < 1.0E-6D) {
            return false;
        }
        return MimicryRules.facing(observer.getLookAngle().dot(toward.normalize()));
    }

    // ---------------------------------------------------------------- phase transitions

    private static void applyPhase(
        final MimicEntity mimic,
        final ServerLevel level,
        final Species species,
        final Core core,
        final Phase next
    ) {
        if (core.phase == next) {
            return;
        }
        final Phase previous = core.phase;
        final boolean wasEpisode = MimicryRules.inEpisode(species, previous);
        final boolean isEpisode = MimicryRules.inEpisode(species, next);

        if (wasEpisode && !isEpisode) {
            endEpisode(mimic, level, species, core, previous);
        }
        core.phase = next;
        core.phaseTicks = 0;
        if (!wasEpisode && isEpisode) {
            final int openingAcceptedHits = core.acceptedHits;
            core.beginEpisode();
            if (species == Species.HOLLOW_DECOY && next == Phase.ABSORB) {
                core.acceptedHits = openingAcceptedHits;
            }
        }
        if (next == species.routine() || next == species.spent() || next == Phase.ESCAPE) {
            teardown(mimic, core, next != Phase.ESCAPE);
        }
    }

    /**
     * The one place an episode ends. Every ending arms the species cooldown here, so no constructor
     * and no timer clamp anywhere can end an episode without the cooldown that ending implies.
     */
    private static void endEpisode(
        final MimicEntity mimic,
        final ServerLevel level,
        final Species species,
        final Core core,
        final Phase from
    ) {
        if (species == Species.THRESHOLD_WEAVER && core.snareApplied) {
            releaseSnare(mimic, level, core);
        }
        final boolean committed = switch (species) {
            case HOLLOW_FUSE -> from == Phase.COLLAPSE;
            case THRESHOLD_WEAVER -> from == Phase.RESOLVE || from == Phase.SNARE || from == Phase.BREAK;
            case HOLLOW_DECOY -> from == Phase.UNMASK;
            case PRESENTED_LIKENESS -> from == Phase.WITHDRAWING || from == Phase.RECOGNISED
                || from == Phase.CONFRONT;
        };
        if (committed) {
            core.primaryCooldown = species.primaryCooldownTicks();
        } else {
            core.episodeCooldown = EPISODE_COOLDOWN_TICKS;
        }
    }

    /** The single teardown. Navigation stops, velocity zeroes preserving Y, and nothing replays. */
    private static void teardown(final MimicEntity mimic, final Core core, final boolean clearBinding) {
        final Mob body = mimic;
        body.getNavigation().stop();
        body.getMoveControl().setWait();
        final Vec3 movement = body.getDeltaMovement();
        if (movement.x != 0.0D || movement.z != 0.0D) {
            body.setDeltaMovement(new Vec3(0.0D, movement.y, 0.0D));
        }
        body.setTarget(null);
        if (clearBinding) {
            core.clearBinding();
        }
    }

    /** Full idempotent teardown for removal and external-lifecycle cancellation. */
    public static void cancel(final MimicEntity mimic) {
        final Core core = mimic.mimicCore();
        final Mob body = mimic;
        if (core.snareApplied && body.level() instanceof ServerLevel serverLevel) {
            releaseSnare(mimic, serverLevel, core);
        }
        teardown(mimic, core, true);
        core.resetForLoad();
    }

    // ---------------------------------------------------------------- execution

    private static void execute(final MimicEntity mimic, final ServerLevel level, final Core core) {
        final Mob body = mimic;
        final LivingEntity subject = resolveBound(level, core);
        switch (core.phase) {
            case SPENT, SLACK, FADED, UNBOUND, WITHDRAWN -> standStill(body);
            case ESCAPE -> escape(mimic, level, core);
            case LATENT, HIDDEN, BLENDED, LURE, HOLD, ABSORB, DRAW, BINDING -> {
                standStill(body);
                if (subject != null) {
                    body.getLookControl().setLookAt(subject, 30.0F, 30.0F);
                }
            }
            case APPROACH -> {
                if (subject != null) {
                    route(mimic, level, core, subject.blockPosition(), MimicryRules.ROUTE_SPEED);
                }
            }
            case TELL -> {
                standStill(body);
                if (core.phaseTicks == 0) {
                    feedback(level, body, SoundEvents.CREEPER_PRIMED, ParticleTypes.SMOKE);
                }
            }
            case COLLAPSE -> {
                standStill(body);
                if (core.phaseTicks == 0) {
                    if (subject != null && core.boundVisible) {
                        feedback(level, body, SoundEvents.FIRE_EXTINGUISH, ParticleTypes.SMOKE);
                    }
                }
            }
            case RESOLVE -> {
                standStill(body);
                if (core.phaseTicks == 0) {
                    feedback(level, body, SoundEvents.SPIDER_AMBIENT, ParticleTypes.CRIT);
                }
            }
            case SNARE -> {
                standStill(body);
                if (!core.snareApplied && subject != null) {
                    applySnare(core, subject);
                }
            }
            case BREAK -> {
                standStill(body);
                if (core.snareApplied) {
                    releaseSnare(mimic, level, core);
                }
            }
            case STATION -> {
                if (subject != null) {
                    final BlockPos station = stationPoint(body, subject);
                    if (body.blockPosition().distSqr(station) <= MimicryRules.DECOY_STATION_ARRIVAL_SQUARED) {
                        standStill(body);
                    } else {
                        route(mimic, level, core, station, MimicryRules.ROUTE_SPEED);
                    }
                }
            }
            case UNMASK -> {
                standStill(body);
                if (core.phaseTicks == 0) {
                    feedback(level, body, SoundEvents.ZOMBIE_AMBIENT, ParticleTypes.SMOKE);
                }
            }
            case PRESENTING -> {
                standStill(body);
                if (!core.presentationDerived) {
                    core.presentationDerived = true;
                    if (subject != null && !body.hasCustomName()) {
                        body.setCustomName(Component.translatable(
                            "entity.warlockery.reflection_of", subject.getDisplayName()));
                    }
                }
            }
            case SHADOWING -> holdBand(mimic, level, core, subject);
            case RECOGNISED, WITHDRAWING -> {
                if (core.phase == Phase.RECOGNISED && core.phaseTicks == 0) {
                    if (!core.recognitionReached && core.recognition >= MimicryRules.RECOGNITION_CERTAIN) {
                        core.recognitionReached = true;
                        feedback(level, body, SoundEvents.GLASS.breakSound().orElseThrow().value(), ParticleTypes.CRIT);
                    }
                }
                withdraw(mimic, level, core, subject);
            }
            case CONFRONT -> confront(mimic, level, core, subject);
        }
    }

    private static void standStill(final Mob body) {
        body.getNavigation().stop();
        body.getMoveControl().setWait();
        final Vec3 movement = body.getDeltaMovement();
        if (movement.x != 0.0D || movement.z != 0.0D) {
            body.setDeltaMovement(new Vec3(0.0D, movement.y, 0.0D));
        }
    }

    private static void holdBand(
        final MimicEntity mimic,
        final ServerLevel level,
        final Core core,
        final @Nullable LivingEntity subject
    ) {
        final Mob body = mimic;
        if (subject == null) {
            standStill(body);
            return;
        }
        body.getLookControl().setLookAt(subject, 30.0F, 30.0F);
        final double distanceSquared = body.distanceToSqr(subject);
        final double distance = Math.sqrt(distanceSquared);
        final MimicryRules.LikenessBand band = MimicryRules.likenessBand(distance);
        if (band == MimicryRules.LikenessBand.HOLD) {
            standStill(body);
            return;
        }
        final Vec3 displacement = body.position().subtract(subject.position());
        final Vec3 away = displacement.lengthSqr() < 1.0E-6D
            ? new Vec3(1.0D, 0.0D, 0.0D) : displacement.normalize();
        final boolean tooFar = band == MimicryRules.LikenessBand.APPROACH
            || band == MimicryRules.LikenessBand.OUTER;
        final Vec3 direction = away;
        final double target = tooFar ? MimicryRules.LIKENESS_BAND_OUTER - 1.0D
            : MimicryRules.LIKENESS_BAND_INNER + 1.0D;
        final Vec3 point = subject.position().add(direction.scale(target));
        route(mimic, level, core, BlockPos.containing(point), MimicryRules.ROUTE_SPEED);
    }

    private static void withdraw(
        final MimicEntity mimic,
        final ServerLevel level,
        final Core core,
        final @Nullable LivingEntity subject
    ) {
        final Mob body = mimic;
        if (subject == null) {
            standStill(body);
            return;
        }
        final Vec3 away = body.position().subtract(subject.position());
        final Vec3 direction = away.lengthSqr() < 1.0E-6D ? new Vec3(1.0D, 0.0D, 0.0D) : away.normalize();
        route(
            mimic, level, core,
            BlockPos.containing(body.position().add(direction.scale(6.0D))),
            MimicryRules.ESCAPE_SPEED
        );
    }

    /**
     * Only the Presented Likeness reaches this attack. The three Illusion Copies never select a target.
     */
    private static void confront(
        final MimicEntity mimic,
        final ServerLevel level,
        final Core core,
        final @Nullable LivingEntity subject
    ) {
        final Mob body = mimic;
        final Entity attacker = core.attacker == null ? null : level.getEntity(core.attacker);
        final LivingEntity target = attacker instanceof LivingEntity living && living.isAlive()
            ? living
            : subject;
        if (target == null) {
            standStill(body);
            return;
        }
        body.getLookControl().setLookAt(target, 30.0F, 30.0F);
        final double reach = body.getBbWidth() * 2.0D + target.getBbWidth();
        if (body.distanceToSqr(target) > reach * reach) {
            route(mimic, level, core, target.blockPosition(), MimicryRules.ROUTE_SPEED);
            return;
        }
        standStill(body);
        if (MimicryRules.due(core.attackRecoveryTicks)) {
            core.attackRecoveryTicks = MimicryRules.LIKENESS_ATTACK_RECOVERY_TICKS;
            body.setTarget(target);
            body.doHurtTarget(level, target);
            body.setTarget(null);
        }
    }

    // ---------------------------------------------------------------- the one foreign mutation

    private static void applySnare(final Core core, final LivingEntity subject) {
        if (subject.hasEffect(MobEffects.SLOWNESS)) {
            return;
        }
        core.snareApplied = true;
        subject.addEffect(new MobEffectInstance(
            MobEffects.SLOWNESS,
            MimicryRules.WEAVER_SNARE_DURATION_TICKS,
            MimicryRules.WEAVER_SNARE_AMPLIFIER
        ));
    }

    /**
     * The guarded removal. The weaver removes only an instance it can prove is the one it applied
     * or a weaker one: amplifier zero and at most the duration it wrote. Anything stronger or
     * longer belongs to someone else and is left completely untouched.
     */
    private static void releaseSnare(final MimicEntity mimic, final ServerLevel level, final Core core) {
        core.snareApplied = false;
        final LivingEntity subject = resolveBound(level, core);
        if (subject == null) {
            return;
        }
        final MobEffectInstance instance = subject.getEffect(MobEffects.SLOWNESS);
        if (instance == null
            || instance.getAmplifier() != MimicryRules.WEAVER_SNARE_AMPLIFIER
            || instance.getDuration() > MimicryRules.WEAVER_SNARE_DURATION_TICKS) {
            return;
        }
        subject.removeEffect(MobEffects.SLOWNESS);
    }

    private static BlockPos stationPoint(final Mob body, final LivingEntity anchor) {
        final BlockPos origin = anchor.blockPosition();
        final int offset = MimicryRules.DECOY_STATION_OFFSET;
        return switch (Math.floorMod(body.getId(), MimicryRules.DECOY_STATION_SLOTS)) {
            case 0 -> origin.east(offset);
            case 1 -> origin.south(offset);
            case 2 -> origin.west(offset);
            default -> origin.north(offset);
        };
    }

    // Ground navigation projects a station onto the terrain. A shift of two blocks
    // already exceeds the 1.5-block arrival radius, even at the exact target X and Z.
    private static boolean stationInReach(final ServerLevel level, final BlockPos destination) {
        if (!level.hasChunkAt(destination)) {
            return false;
        }
        final var state = level.getBlockState(destination);
        if (state.isAir()) {
            return !level.isEmptyBlock(destination.below()) || !level.isEmptyBlock(destination.below(2));
        }
        if (!state.isCollisionShapeFullBlock(level, destination)) {
            return true;
        }
        final BlockPos above = destination.above();
        return !level.getBlockState(above).isCollisionShapeFullBlock(level, above);
    }

    // ---------------------------------------------------------------- routing and hazard

    private static void route(
        final MimicEntity mimic,
        final ServerLevel level,
        final Core core,
        final BlockPos destination,
        final double speed
    ) {
        final Mob body = mimic;
        if (!core.route.mayRequest()) {
            return;
        }
        final Quota allowance = quota(level);
        if (allowance == null || allowance.paths == 0) {
            core.route = core.route.failed(MimicryRules.ROUTE_BACKOFF);
            return;
        }
        allowance.paths--;
        final boolean accepted = (core.phase != Phase.STATION || stationInReach(level, destination))
            && RouteRequest.moveToReachable(body, destination, speed);
        core.route = core.route.afterAttempt(accepted, MimicryRules.ROUTE_BACKOFF);
        if (!accepted) {
            body.getNavigation().stop();
        }
    }

    /**
     * Hazard escape. The destination envelope is evaluated centre out with a fixed near anchor and
     * a rotating page, so the far shell is reached within a bounded number of successive sweeps and
     * the mimic's own block is never skipped. Every candidate is charged before it can be rejected.
     */
    private static void escape(final MimicEntity mimic, final ServerLevel level, final Core core) {
        final Mob body = mimic;
        if (!core.route.mayRequest()) {
            return;
        }
        final int candidateCap = MimicryRules.destinationCandidateCap();
        final ReadBudget budget = ReadBudget.of(MimicryRules.MAX_DESTINATION_READS);
        final List<BlockPos> window = ESCAPE_ENVELOPE.window(candidateCap, core.escapeCursor);
        core.escapeCursor = ESCAPE_ENVELOPE.advanceCursor(candidateCap, core.escapeCursor);
        final Optional<BlockPos> best = chooseEscapeDestination(
            level, body, budget, body.blockPosition(), window
        );
        best.ifPresentOrElse(
            destination -> route(mimic, level, core, destination, MimicryRules.ESCAPE_SPEED),
            () -> core.route = core.route.failed(MimicryRules.ROUTE_BACKOFF)
        );
    }

    /**
     * The charged destination sweep. The first candidate that qualifies wins and the sweep stops
     * there; an exhausted budget stops it too.
     *
     * <p>The whole worst case of a candidate must be affordable <em>before</em> any of that
     * candidate's reads run, so no candidate is ever half evaluated against a budget that ran out
     * underneath it and then reported as unsafe on the strength of reads that never happened.</p>
     */
    static Optional<BlockPos> chooseEscapeDestination(
        final ServerLevel level,
        final Mob body,
        final ReadBudget budget,
        final BlockPos origin,
        final List<BlockPos> window
    ) {
        for (int index = 0; index < window.size(); index++) {
            if (budget.remaining() < MimicryRules.READS_PER_DESTINATION_CANDIDATE) {
                // Break, never continue. An exhausted budget is not replenished by the next
                // candidate, so continuing only spins the rest of the window doing nothing.
                break;
            }
            final BlockPos candidate = origin.offset(window.get(index));
            if (safe(level, body, budget, candidate)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    /**
     * The destination test, and the filter it is. Every one of its reads is charged before its
     * value may reject the candidate, which is the property the sweep previously lacked: it charged
     * once per candidate and then performed four more reads for free, so its declared cap of one
     * hundred and twenty eight bounded a real cost it never saw.
     */
    private static boolean safe(
        final ServerLevel level,
        final Mob body,
        final ReadBudget budget,
        final BlockPos candidate
    ) {
        if (!budget.charge() || !level.hasChunkAt(candidate)) {
            return false;
        }
        if (!budget.charge() || !level.getWorldBorder().isWithinBounds(candidate)) {
            return false;
        }
        if (!budget.charge() || !level.getBlockState(candidate).isAir()) {
            return false;
        }
        if (!budget.charge() || !level.getBlockState(candidate.above()).isAir()) {
            return false;
        }
        if (!budget.charge() || !level.getFluidState(candidate).isEmpty()) {
            return false;
        }
        final BlockPos below = candidate.below();
        if (!budget.charge() || level.getBlockState(below).isAir()) {
            return false;
        }
        if (!budget.charge() || !level.getFluidState(below).isEmpty()) {
            return false;
        }
        return budget.charge() && !BoundedEntityQuery.any(
            level, Entity.class, new AABB(candidate), entity -> entity != body && entity.isAlive()
        );
    }

    // ---------------------------------------------------------------- quota

    /** Shared per level. Only the server thread can spend these allowances. */
    private static final class Quota {
        int tick;
        int checks;
        int paths;
        int visits;
        int rays;
        int feedback;

        void reset(int now) {
            tick = now;
            checks = 16;
            paths = 8;
            visits = 64;
            rays = 32;
            feedback = 8;
        }
    }

    private static @Nullable Quota quota(final ServerLevel level) {
        final var server = level.getServer();
        if (server == null || !server.isSameThread()) {
            return null;
        }
        final int now = server.getTickCount();
        Quota current = QUOTAS.get(level);
        if (current == null) {
            current = new Quota();
            current.reset(now);
            QUOTAS.put(level, current);
        } else if (current.tick != now) {
            current.reset(now);
        }
        return current;
    }

    private static boolean spendRay(final net.minecraft.world.level.Level level) {
        if (!(level instanceof ServerLevel server)) {
            return false;
        }
        final Quota current = quota(server);
        if (current == null || current.rays == 0) {
            return false;
        }
        current.rays--;
        return true;
    }

    /**
     * Bounded semantic feedback: at most one existing registered sound and at most eight existing
     * particles, and only while the per-level quota allows it.
     */
    private static void feedback(
        final ServerLevel level,
        final Mob body,
        final net.minecraft.sounds.SoundEvent sound,
        final net.minecraft.core.particles.SimpleParticleType particle
    ) {
        final Quota current = quota(level);
        if (current == null || current.feedback == 0) {
            return;
        }
        current.feedback--;
        level.playSound(null, body.getX(), body.getY(), body.getZ(), sound, SoundSource.HOSTILE, 0.6F, 1.0F);
        level.sendParticles(
            particle, body.getX(), body.getY() + 0.8D, body.getZ(), 8, 0.25D, 0.25D, 0.25D, 0.0D
        );
    }

    // ---------------------------------------------------------------- damage attribution

    /**
     * DC3. Only a causing {@link LivingEntity} mints an attribution, and only for the next forty
     * loaded ticks. A projectile object, a dispenser, anonymous magic, fall, fire and every other
     * environmental source mint nothing and change no phase.
     */
    public static void onAcceptedDamage(final MimicEntity mimic, final @Nullable LivingEntity attacker) {
        Objects.requireNonNull(mimic, "mimic");
        final Core core = mimic.mimicCore();
        if (attacker == null || attacker == mimic || attacker instanceof MimicEntity
            || attacker instanceof ServerPlayer player && (player.isCreative() || player.isSpectator())) {
            return;
        }
        core.attacker = attacker.getUUID();
        core.attributionTicks = MimicryRules.ATTRIBUTION_FRESHNESS_TICKS;
        if (mimic.mimicSpecies() == Species.HOLLOW_DECOY
            && core.acceptedHits < MimicryRules.DECOY_DECISIVE_HITS) {
            core.acceptedHits++;
        }
        if (mimic.mimicSpecies() == Species.PRESENTED_LIKENESS) {
            core.recognition = MimicryRules.recognitionAfter(core.recognition, false, false, true);
        }
    }

    // ---------------------------------------------------------------- persistence

    public static void writeSaveData(final MimicEntity mimic, final ValueOutput output, final String key) {
        final Core core = mimic.mimicCore();
        final CompoundTag tag = new CompoundTag();
        tag.putInt(VERSION_KEY, MimicryRules.STATE_SCHEMA_VERSION);
        tag.putString(SPECIES_KEY, core.species.name());
        tag.putInt(PRIMARY_KEY, core.primaryCooldown);
        tag.putInt(EPISODE_KEY, core.episodeCooldown);
        output.store(key, CompoundTag.CODEC, tag);
    }

    public static void readSaveData(final MimicEntity mimic, final ValueInput input, final String key) {
        final Core core = mimic.mimicCore();
        core.resetForLoad();
        core.primaryCooldown = 0;
        core.episodeCooldown = 0;
        input.read(key, CompoundTag.CODEC).ifPresent(tag -> {
            if (tag.getIntOr(VERSION_KEY, 0) == MimicryRules.STATE_SCHEMA_VERSION
                && core.species.name().equals(tag.getStringOr(SPECIES_KEY, ""))) {
                core.primaryCooldown = MimicryRules.clampRemaining(
                    tag.getIntOr(PRIMARY_KEY, 0), core.species.primaryCooldownTicks());
                core.episodeCooldown = MimicryRules.clampRemaining(
                    tag.getIntOr(EPISODE_KEY, 0), EPISODE_COOLDOWN_TICKS);
            }
        });
    }
}
