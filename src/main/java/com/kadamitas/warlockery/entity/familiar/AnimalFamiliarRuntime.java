package com.kadamitas.warlockery.entity.familiar;

import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.behavior.Candidates;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.behavior.ReadBudget;
import com.kadamitas.warlockery.entity.behavior.RouteRequest;
import com.kadamitas.warlockery.entity.behavior.ScanEnvelope;
import com.kadamitas.warlockery.entity.familiar.AnimalFamiliarRules.Action;
import com.kadamitas.warlockery.entity.familiar.AnimalFamiliarRules.HomeCandidate;
import com.kadamitas.warlockery.entity.familiar.AnimalFamiliarRules.Profile;
import com.kadamitas.warlockery.entity.familiar.AnimalFamiliarState.Phase;
import com.kadamitas.warlockery.entity.familiar.AnimalFamiliarState.Signature;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Controls familiar targeting, home searches and movement on the server. Timers use absolute game time. */
public final class AnimalFamiliarRuntime {

    static final double MELEE_REACH_SQUARED = 4.0;
    static final double AT_HOME_DISTANCE_SQUARED = 4.0;
    static final double PREY_RADIUS = 10.0;
    /** The toad's herb landmark must be this close to a candidate insect. */
    static final double LANDMARK_PROXIMITY_SQUARED = 36.0;
    /** The owl launches only from a perch with this much clear air beneath it. */
    static final int PERCH_MINIMUM_CLEARANCE = 1;
    static final int HOME_VALIDATION_INTERVAL_TICKS = 40;
    static final double IDLE_DRIFT_RADIUS = 4.0;
    static final double IDLE_DRIFT_VERTICAL = 2.0;
    static final double IDLE_DRIFT_SPEED = 0.7;
    // A (4, 2, 4) offset spans at most six blocks. Allow a small detour for idle flight.
    private static final int IDLE_FLIGHT_RANGE = 8;

    private AnimalFamiliarRuntime() {
    }

    /** Per-familiar counts used to verify owner isolation and single defensive strikes. */
    public static final class Counters {
        long meleeOpportunities;
        long defenceLeases;
        long auraPulses;

        public long meleeOpportunities() { return meleeOpportunities; }
        public long defenceLeases() { return defenceLeases; }
        public long auraPulses() { return auraPulses; }
    }

    public static void tick(final AnimalFamiliarMob body, final ServerLevel level) {
        final long now = level.getGameTime();
        advanceLoadedPhases(body, level, now);
        final Optional<LivingEntity> owner = resolveOwner(body, level);
        pulseOwnerAura(body, owner, now);
        final Action action = chooseAction(body, level, owner, now);
        execute(body, level, owner, action, now);
    }

    /** Expiry also releases targets, arms cooldowns and records missed owl attacks. */
    private static void advanceLoadedPhases(
        final AnimalFamiliarMob body,
        final ServerLevel level,
        final long now
    ) {
        AnimalFamiliarState state = body.familiarState();
        if (state.defenceElapsed(now)) {
            // A failed intercept consumes the same defence window as a hit.
            state = state
                .withDefence(Optional.empty(), 0L)
                .withDefenceCooldown(AnimalFamiliarRules.saturatingAdd(
                    now, AnimalFamiliarRules.DEFENSE_LEASE_TICKS));
            body.setTarget(null);
        }
        if (state.phaseElapsed(now)) {
            final Profile profile = AnimalFamiliarRules.profile(state.species());
            state = switch (state.phase()) {
                case TELEGRAPH -> state.withPhase(
                    Phase.COMMIT,
                    state.phaseTargetId(),
                    AnimalFamiliarRules.saturatingAdd(now, profile.telegraphTicks() * 2L)
                );
                case COMMIT -> endSignature(body, state, now, false);
                case NONE -> state;
            };
        }
        if (state.phase() == Phase.COMMIT && !targetStillValid(level, state.phaseTargetId())) {
            state = endSignature(body, state, now, false);
        }
        body.setFamiliarState(state);
    }

    /** Every outcome starts the same cooldown. Repeated misses also ground an owl. */
    private static AnimalFamiliarState endSignature(
        final AnimalFamiliarMob body,
        final AnimalFamiliarState state,
        final long now,
        final boolean connected
    ) {
        final Profile profile = AnimalFamiliarRules.profile(state.species());
        body.setTarget(null);
        final Signature signature = switch (state.signature()) {
            case Signature.Hunt hunt -> connected ? hunt.connected() : hunt.missed();
            case Signature.Territory territory -> territory.advanced();
            case Signature.Forage forage -> forage;
        };
        return state
            .withPhase(Phase.NONE, Optional.empty(), 0L)
            .withSignature(signature)
            .withSignatureCooldown(
                AnimalFamiliarRules.saturatingAdd(now, profile.signatureCooldownTicks()))
            .withActionEpoch(now);
    }

    private static boolean targetStillValid(final ServerLevel level, final Optional<UUID> target) {
        if (target.isEmpty()) {
            return false;
        }
        return level.getEntity(target.orElseThrow()) instanceof LivingEntity living && living.isAlive();
    }

    private static Optional<LivingEntity> resolveOwner(
        final AnimalFamiliarMob body,
        final ServerLevel level
    ) {
        final Optional<UUID> owner = CreatureBehaviorState.owner(body);
        if (owner.isEmpty()) {
            return Optional.empty();
        }
        final Entity resolved = level.getEntity(owner.orElseThrow());
        return resolved instanceof LivingEntity living && living.isAlive()
            ? Optional.of(living)
            : Optional.empty();
    }

    private static void pulseOwnerAura(
        final AnimalFamiliarMob body,
        final Optional<LivingEntity> owner,
        final long now
    ) {
        if (owner.isEmpty() || body.tickCount % AnimalFamiliarRules.AURA_PULSE_INTERVAL_TICKS != 0) {
            return;
        }
        final LivingEntity target = owner.orElseThrow();
        switch (body.creatureKind()) {
            case CAT -> target.addEffect(new MobEffectInstance(MobEffects.LUCK, 60, 0, true, false));
            case OWL -> {
                if (target instanceof Player player
                    && inventoryContains(player, WarlockeryTags.Items.BROOMS)) {
                    target.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 60, 0, true, false));
                    target.addEffect(new MobEffectInstance(MobEffects.SPEED, 60, 0, true, false));
                }
            }
            case TOAD -> {
                target.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 60, 0, true, false));
                target.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 60, 0, true, false));
            }
        }
        body.familiarCounters().auraPulses++;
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

    private static Action chooseAction(
        final AnimalFamiliarMob body,
        final ServerLevel level,
        final Optional<LivingEntity> owner,
        final long now
    ) {
        final AnimalFamiliarState entry = body.familiarState();
        final boolean ownerLoaded = owner.isPresent();
        final double ownerDistanceSquared = ownerLoaded ? body.distanceToSqr(owner.orElseThrow()) : 0.0;
        final boolean defending = holdOrAcquireDefence(body, level, threat(body, owner), now);
        final boolean homeClaimed = entry.home().isPresent();
        final boolean homeValid = homeClaimed && cachedHomeValidity(body, level, now);
        final boolean signatureRunning = entry.phase() != Phase.NONE;
        final boolean preyQualified = !signatureRunning
            && entry.signatureOffCooldown(now)
            && entry.preySearchDue(now)
            && searchPrey(body, level, owner, now);
        if (!body.isAlive() || body.isRemoved()) {
            return Action.STOP;
        }
        if (defending) {
            return Action.DEFEND_OWNER;
        }
        if (AnimalFamiliarRules.beyondTether(body.creatureKind(), ownerLoaded, ownerDistanceSquared)) {
            return Action.TETHER_RETURN;
        }
        final boolean awake = AnimalFamiliarRules.awake(body.creatureKind(), level.getDefaultClockTime(), level.isRaining());
        if (signatureRunning || awake && preyQualified) {
            return Action.PURSUE;
        }
        if (homeClaimed ? !homeValid : body.familiarState().homeSearchDue(now)) {
            return Action.HOME_SEARCH;
        }
        if (awake) {
            return AnimalFamiliarRules.profile(body.creatureKind()).activeAction();
        }
        if (!homeClaimed) {
            return Action.IDLE;
        }
        return body.distanceToSqr(Vec3.atCenterOf(entry.home().orElseThrow())) <= AT_HOME_DISTANCE_SQUARED
            ? Action.REST : Action.HOME_RETURN;
    }

    /** Prefer an attributed attacker. A summoned owl can also intercept its assigned target once. */
    private static LivingEntity threat(
        final AnimalFamiliarMob body,
        final Optional<LivingEntity> owner
    ) {
        final LivingEntity attacker = owner.isPresent()
            ? owner.orElseThrow().getLastHurtByMob()
            : body.getLastHurtByMob();
        return attacker != null ? attacker : body.getTarget();
    }

    /** Cache home validity between scheduled world checks. */
    private static boolean cachedHomeValidity(
        final AnimalFamiliarMob body,
        final ServerLevel level,
        final long now
    ) {
        if (now - body.homeValidityCheckedAt() >= HOME_VALIDATION_INTERVAL_TICKS
            || body.homeValidityCheckedAt() == 0L) {
            final BlockPos home = body.familiarState().home().orElseThrow();
            body.setHomeValidity(homeStillValid(body, level, home), now);
        }
        return body.homeValidity();
    }

    private static boolean holdOrAcquireDefence(
        final AnimalFamiliarMob body,
        final ServerLevel level,
        final LivingEntity candidate,
        final long now
    ) {
        AnimalFamiliarState state = body.familiarState();
        if (state.defenceTargetId().isPresent()) {
            return targetStillValid(level, state.defenceTargetId());
        }
        if (candidate == null || !state.defenceReady(now)) {
            // Keep a nearby attacker from renewing the lease on every tick.
            return false;
        }
        final boolean invulnerable = candidate instanceof Player player
            && (player.isCreative() || player.isSpectator());
        if (!AnimalFamiliarRules.mayDefendAgainst(
            CreatureBehaviorState.owner(body),
            candidate.getUUID(),
            CreatureBehaviorState.owner(candidate),
            candidate.isAlive(),
            candidate == body,
            invulnerable,
            true
        )) {
            return false;
        }
        state = state.withDefence(
            Optional.of(candidate.getUUID()),
            AnimalFamiliarRules.saturatingAdd(now, AnimalFamiliarRules.DEFENSE_LEASE_TICKS)
        );
        body.setFamiliarState(state);
        body.familiarCounters().defenceLeases++;
        return true;
    }

    /**
     * Each scan checks nearby positions and rotates through the rest of the envelope.
     * Size the read budget for the worst case per position and charge before each world read.
     */
    private static boolean searchHome(
        final AnimalFamiliarMob body,
        final ServerLevel level,
        final long now
    ) {
        final AnimalFamiliarState state = body.familiarState();
        final Profile profile = AnimalFamiliarRules.profile(state.species());
        final ScanEnvelope envelope =
            ScanEnvelope.of(profile.homeRadiusHorizontal(), profile.homeRadiusVertical());
        final int positions = profile.homePositionsPerScan();
        if (body.homeScanCursor() == AnimalFamiliarMob.UNSEEDED_CURSOR) {
            body.setHomeScanCursor(envelope.seedCursor(body.getUUID(), positions));
        }
        final ReadBudget budget = ReadBudget.of(profile.homeReadCap());
        final List<BlockPos> window = envelope.window(positions, body.homeScanCursor());
        final BlockPos origin = body.blockPosition();
        final List<HomeCandidate> candidates = new ArrayList<>(window.size());
        for (int index = 0; index < window.size(); index++) {
            if (!budget.charge()) {
                break;
            }
            final BlockPos position = origin.offset(window.get(index));
            if (!level.isLoaded(position)) {
                continue;
            }
            final BlockState here = level.getBlockState(position);
            final boolean clear = here.isAir() || here.getCollisionShape(level, position).isEmpty();
            final boolean supported = footing(body.creatureKind(), level, position, budget);
            if (clear && supported && qualifiesAsHome(body.creatureKind(), level, position, budget)) {
                candidates.add(new HomeCandidate(position.asLong(),
                    body.distanceToSqr(Vec3.atCenterOf(position)), true, true, true));
            }
        }
        body.setHomeScanCursor(envelope.advanceCursor(positions, body.homeScanCursor()));
        final var selection = AnimalFamiliarRules.selectHome(candidates, positions);
        final boolean qualified = selection.isPresent();
        AnimalFamiliarState next = body.familiarState().withHomeSearch(
            AnimalFamiliarRules.recordSearch(
                now,
                profile.homeSearchIntervalTicks(),
                qualified,
                body.familiarState().homeSearch().consecutiveFailures()
            )
        );
        if (qualified) {
            next = next.withHome(
                Optional.of(BlockPos.of(selection.orElseThrow())),
                Optional.of(level.dimension().identifier().toString())
            );
        }
        body.setFamiliarState(next);
        return qualified;
    }

    private static boolean footing(
        final CreatureKind species,
        final ServerLevel level,
        final BlockPos position,
        final ReadBudget budget
    ) {
        if (!budget.charge()) {
            return false;
        }
        final BlockPos support = species == CreatureKind.OWL ? position.above() : position.below();
        return level.isLoaded(support) && level.getBlockState(support).isSolidRender();
    }

    private static boolean qualifiesAsHome(
        final CreatureKind species,
        final ServerLevel level,
        final BlockPos position,
        final ReadBudget budget
    ) {
        if (!budget.charge()) {
            return false;
        }
        return switch (species) {
            case CAT -> adjacentTo(level, position, budget, BlockTags.BEDS,
                WarlockeryTags.Blocks.FAMILIAR_CAT_HOMES);
            // Owls launch downward from a supported perch.
            case OWL -> taggedAt(level, position.above(), budget,
                WarlockeryTags.Blocks.OWL_PERCHES)
                && clearBelow(level, position, budget);
            case TOAD -> waterWithinReach(level, position, budget)
                && taggedAt(level, position.above(), budget,
                    WarlockeryTags.Blocks.TOAD_SHELTERS);
            default -> throw new IllegalArgumentException("Unsupported familiar " + species);
        };
    }

    private static boolean adjacentTo(
        final ServerLevel level,
        final BlockPos position,
        final ReadBudget budget,
        final net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> first,
        final net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> second
    ) {
        for (final var direction : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            if (!budget.charge()) {
                return false;
            }
            final BlockPos neighbour = position.relative(direction);
            if (!level.isLoaded(neighbour)) {
                continue;
            }
            final BlockState state = level.getBlockState(neighbour);
            if (state.is(first) || state.is(second)) {
                return true;
            }
        }
        return false;
    }

    private static boolean taggedAt(
        final ServerLevel level,
        final BlockPos position,
        final ReadBudget budget,
        final net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> tag
    ) {
        if (!budget.charge()) {
            return false;
        }
        return level.isLoaded(position) && level.getBlockState(position).is(tag);
    }

    private static boolean clearBelow(
        final ServerLevel level,
        final BlockPos position,
        final ReadBudget budget
    ) {
        for (int drop = 1; drop <= PERCH_MINIMUM_CLEARANCE; drop++) {
            if (!budget.charge()) {
                return false;
            }
            final BlockPos below = position.below(drop);
            if (!level.isLoaded(below) || !level.getBlockState(below).isAir()) {
                return false;
            }
        }
        return true;
    }

    private static boolean waterWithinReach(
        final ServerLevel level,
        final BlockPos position,
        final ReadBudget budget
    ) {
        for (final var direction : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            for (int distance = 1; distance <= 4; distance++) {
                if (!budget.charge()) {
                    return false;
                }
                final BlockPos probe = position.relative(direction, distance);
                if (level.isLoaded(probe) && level.getFluidState(probe).is(net.minecraft.tags.FluidTags.WATER)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean homeStillValid(
        final AnimalFamiliarMob body,
        final ServerLevel level,
        final BlockPos home
    ) {
        final Optional<String> dimension = body.familiarState().homeDimension();
        if (dimension.isEmpty()
            || !dimension.orElseThrow().equals(level.dimension().identifier().toString())
            || !level.isLoaded(home)) {
            return false;
        }
        // Revalidate with the same allowance as a single search position.
        final ReadBudget budget =
            ReadBudget.of(AnimalFamiliarRules.profile(body.creatureKind()).homeReadsPerPosition());
        return footing(body.creatureKind(), level, home, budget)
            && qualifiesAsHome(body.creatureKind(), level, home, budget);
    }

    private static boolean searchPrey(
        final AnimalFamiliarMob body,
        final ServerLevel level,
        final Optional<LivingEntity> owner,
        final long now
    ) {
        final AnimalFamiliarState state = body.familiarState();
        final Profile profile = AnimalFamiliarRules.profile(state.species());
        final boolean inactiveOwl = state.species() == CreatureKind.OWL && (state.home().isEmpty()
            || state.signature() instanceof Signature.Hunt hunt && hunt.discouraged());
        final LivingEntity best = inactiveOwl ? null : findPrey(body, level, owner, profile);
        final boolean qualified = best != null;
        AnimalFamiliarState next = body.familiarState().withPreySearch(
            AnimalFamiliarRules.recordSearch(
                now,
                profile.signatureCooldownTicks(),
                qualified,
                body.familiarState().preySearch().consecutiveFailures()
            )
        );
        if (qualified) {
            next = next.withPhase(
                Phase.TELEGRAPH,
                Optional.of(best.getUUID()),
                AnimalFamiliarRules.saturatingAdd(now, profile.telegraphTicks())
            );
            next = retainLandmark(body, next, level, best);
        }
        body.setFamiliarState(next);
        return qualified;
    }

    private static @Nullable LivingEntity findPrey(
        final AnimalFamiliarMob body,
        final ServerLevel level,
        final Optional<LivingEntity> owner,
        final Profile profile
    ) {
        final AABB envelope = body.getBoundingBox().inflate(PREY_RADIUS);
        final List<LivingEntity> found = level.getEntitiesOfClass(LivingEntity.class, envelope, _ -> true);
        final var tag = preyTag(body.creatureKind());
        // Keep non-prey in the distance ranking so they still count against the raw cap.
        // Avoid sorting the crowd when none of it is prey.
        boolean anyPrey = false;
        for (final LivingEntity entity : found) {
            if (entity.typeHolder().is(tag)) {
                anyPrey = true;
                break;
            }
        }
        if (!anyPrey) {
            return null;
        }
        found.sort((left, right) -> {
            final int byDistance = Double.compare(body.distanceToSqr(left), body.distanceToSqr(right));
            return byDistance != 0 ? byDistance : left.getUUID().compareTo(right.getUUID());
        });
        final Optional<UUID> ownerId = CreatureBehaviorState.owner(body);
        // Charge rejected candidates against the search cap too.
        final int described = Math.min(found.size(), profile.preyCandidateCap());
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        int traces = 0;
        for (int index = 0; index < described; index++) {
            final LivingEntity entity = found.get(index);
            final double distance = body.distanceToSqr(entity);
            if (distance > bestDistance) {
                break;
            }
            if (!entity.typeHolder().is(tag) || !entity.isAlive() || entity == body
                || entity instanceof Player || entity instanceof ArcaneCreature
                || ownerId.isPresent() && CreatureBehaviorState.owner(entity).equals(ownerId)) {
                continue;
            }
            // Sight checks are charged before the species-specific range and landmark checks.
            if (profile.preyLineOfSightCap() > 0) {
                if (traces >= profile.preyLineOfSightCap()) {
                    break;
                }
                traces++;
                if (!body.getSensing().hasLineOfSight(entity)) {
                    continue;
                }
            }
            if (insideSignatureEnvelope(body, level, entity, owner)
                && (distance < bestDistance || distance == bestDistance && best != null
                    && Candidates.unsignedUuidOrder().compare(entity.getUUID(), best.getUUID()) < 0)) {
                bestDistance = distance;
                best = entity;
            }
        }
        return best;
    }

    /** Only the selected insect can establish a new forage landmark for a toad. */
    private static AnimalFamiliarState retainLandmark(
        final AnimalFamiliarMob body,
        final AnimalFamiliarState state,
        final ServerLevel level,
        final LivingEntity prey
    ) {
        if (state.species() != CreatureKind.TOAD || retainedLandmark(body, level).isPresent()) {
            return state;
        }
        return discoverLandmark(level, prey)
            .map(landmark -> state.withSignature(new Signature.Forage(
                Optional.of(landmark), Optional.of(level.dimension().identifier().toString()))))
            .orElse(state);
    }

    private static net.minecraft.tags.TagKey<net.minecraft.world.entity.EntityType<?>> preyTag(
        final CreatureKind species
    ) {
        return switch (species) {
            case CAT -> WarlockeryTags.EntityTypes.FAMILIAR_CAT_VERMIN;
            case OWL -> WarlockeryTags.EntityTypes.OWL_HUNT_TARGETS;
            case TOAD -> WarlockeryTags.EntityTypes.TOAD_INSECT_TARGETS;
            default -> throw new IllegalArgumentException("Unsupported familiar " + species);
        };
    }

    private static boolean insideSignatureEnvelope(
        final AnimalFamiliarMob body,
        final ServerLevel level,
        final LivingEntity candidate,
        final Optional<LivingEntity> owner
    ) {
        final AnimalFamiliarState state = body.familiarState();
        if (owner.isPresent()
            && candidate.distanceToSqr(owner.orElseThrow())
                > AnimalFamiliarRules.profile(state.species()).tetherRadiusSquared()) {
            return false;
        }
        return switch (state.species()) {
            case CAT -> state.home().isPresent()
                && candidate.distanceToSqr(Vec3.atCenterOf(state.home().orElseThrow())) <= 144.0;
            case OWL -> state.home().isPresent()
                && candidate.getY() < state.home().orElseThrow().getY();
            case TOAD -> landmarkNear(body, level, candidate);
            default -> throw new IllegalArgumentException("Unsupported familiar " + state.species());
        };
    }

    /** Check the landmark without persisting it while candidates are still being ranked. */
    private static boolean landmarkNear(
        final AnimalFamiliarMob body,
        final ServerLevel level,
        final LivingEntity candidate
    ) {
        final Optional<BlockPos> retained = retainedLandmark(body, level);
        if (retained.isPresent()) {
            return candidate.distanceToSqr(Vec3.atCenterOf(retained.orElseThrow()))
                <= LANDMARK_PROXIMITY_SQUARED;
        }
        return discoverLandmark(level, candidate).isPresent();
    }

    /** The persisted landmark, but only while the world still agrees it is one. Pure. */
    private static Optional<BlockPos> retainedLandmark(
        final AnimalFamiliarMob body,
        final ServerLevel level
    ) {
        if (!(body.familiarState().signature() instanceof Signature.Forage forage)) {
            return Optional.empty();
        }
        return forage.landmark().filter(position -> level.isLoaded(position)
            && level.getBlockState(position).is(WarlockeryTags.Blocks.TOAD_HERB_LANDMARKS));
    }

    /** The nearest herb landmark on the candidate's own level, inside a 5x5 footprint. Pure. */
    private static Optional<BlockPos> discoverLandmark(
        final ServerLevel level,
        final LivingEntity candidate
    ) {
        final BlockPos near = candidate.blockPosition();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                final BlockPos probe = near.offset(dx, 0, dz);
                if (level.isLoaded(probe)
                    && level.getBlockState(probe).is(WarlockeryTags.Blocks.TOAD_HERB_LANDMARKS)) {
                    return Optional.of(probe.immutable());
                }
            }
        }
        return Optional.empty();
    }

    private static void execute(
        final AnimalFamiliarMob body,
        final ServerLevel level,
        final Optional<LivingEntity> owner,
        final Action action,
        final long now
    ) {
        final AnimalFamiliarState state = body.familiarState();
        switch (action) {
            case STOP -> body.getNavigation().stop();
            case IDLE -> drift(body, now);
            case DEFEND_OWNER -> defend(body, level, now);
            case TETHER_RETURN -> returnToOwner(body, owner, now);
            case HOME_SEARCH -> {
                if (state.homeSearchDue(now)) {
                    searchHome(body, level, now);
                } else if (state.home().isPresent()) {
                    body.setFamiliarState(state.withHome(Optional.empty(), Optional.empty()));
                    body.setHomeValidity(false, 0L);
                }
            }
            case HOME_RETURN -> state.home().ifPresent(home ->
                requestNavigation(body, Vec3.atCenterOf(home), 1.0, now));
            case PATROL_TERRITORY -> patrol(body, now);
            case PURSUE -> pursue(body, level, now);
            case REST -> rest(body, owner);
            case GLIDE_SURVEY -> survey(body, now);
            case HOP_TO_LANDMARK -> hopToLandmark(body, now);
        }
    }

    /** Idle movement shares the normal request interval and failure backoff. */
    private static void drift(final AnimalFamiliarMob body, final long now) {
        final AnimalFamiliarState state = body.familiarState();
        if (!AnimalFamiliarRules.mayRoute(now, state.nextNavigationAt(), state.routeBackoffUntil())) {
            return;
        }
        // Finish a healthy idle path before sampling another destination.
        final var navigation = body.getNavigation();
        if (navigation.isInProgress() && !navigation.isStuck()) {
            return;
        }
        final var random = body.getRandom();
        final double dx = (random.nextDouble() - 0.5) * 2.0 * IDLE_DRIFT_RADIUS;
        final double dz = (random.nextDouble() - 0.5) * 2.0 * IDLE_DRIFT_RADIUS;
        final boolean flying = body.creatureKind() == CreatureKind.OWL;
        final double dy = flying ? (random.nextDouble() - 0.5) * 2.0 * IDLE_DRIFT_VERTICAL : 0.0;
        final BlockPos target = BlockPos.containing(body.getX() + dx, body.getY() + dy, body.getZ() + dz);
        recordRoute(body, now, startDrift(body, target, flying));
        if (body.creatureKind() == CreatureKind.TOAD && body.onGround()) {
            impulseHop(body);
        }
    }

    /** Aim short idle trips at the near side of walls and floors. Ground mobs can still step up. */
    private static boolean startDrift(final AnimalFamiliarMob body, final BlockPos target, final boolean flying) {
        final BlockPos origin = body.blockPosition();
        final var level = body.level();
        if (!level.hasChunksAt(BlockPos.min(origin, target), BlockPos.max(origin, target))) {
            return false;
        }
        final double height = flying ? 0.5 : 1.5;
        final var hit = level.clip(new ClipContext(
            new Vec3(body.getX(), origin.getY() + height, body.getZ()),
            Vec3.atBottomCenterOf(target).add(0.0, height, 0.0),
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, body));
        BlockPos destination = target;
        if (hit.getType() == HitResult.Type.BLOCK) {
            final BlockPos outside = hit.getBlockPos().relative(hit.getDirection());
            destination = flying ? outside : outside.atY(origin.getY());
        }
        if (origin.equals(destination)) {
            return true;
        }
        final var navigation = body.getNavigation();
        final var path = flying
            ? navigation.createPath(destination, 1, IDLE_FLIGHT_RANGE)
            : navigation.createPath(destination, 1);
        return navigation.moveTo(path, IDLE_DRIFT_SPEED);
    }

    private static void defend(
        final AnimalFamiliarMob body,
        final ServerLevel level,
        final long now
    ) {
        final Optional<UUID> target = body.familiarState().defenceTargetId();
        if (target.isEmpty()
            || !(level.getEntity(target.orElseThrow()) instanceof LivingEntity attacker)) {
            return;
        }
        body.setTarget(attacker);
        if (body.distanceToSqr(attacker) <= MELEE_REACH_SQUARED) {
            strike(body, level, attacker);
            body.setFamiliarState(body.familiarState()
                .withDefence(Optional.empty(), 0L)
                .withDefenceCooldown(AnimalFamiliarRules.saturatingAdd(
                    now, AnimalFamiliarRules.DEFENSE_LEASE_TICKS))
                .withActionEpoch(now));
            body.setTarget(null);
            return;
        }
        requestNavigation(body, attacker.position(), 1.2, now);
    }

    private static void returnToOwner(
        final AnimalFamiliarMob body,
        final Optional<LivingEntity> owner,
        final long now
    ) {
        if (owner.isEmpty()) {
            return;
        }
        final LivingEntity target = owner.orElseThrow();
        if (AnimalFamiliarRules.recallRequired(true, body.distanceToSqr(target))) {
            body.teleportTo(target.getX() + 1.0, target.getY(), target.getZ() + 1.0);
            return;
        }
        requestNavigation(body, target.position(), 1.1, now);
    }

    private static void patrol(final AnimalFamiliarMob body, final long now) {
        final AnimalFamiliarState state = body.familiarState();
        if (!(state.signature() instanceof Signature.Territory territory) || state.home().isEmpty()) {
            body.getNavigation().stop();
            return;
        }
        final BlockPos home = state.home().orElseThrow();
        final int index = territory.patrolIndex();
        final int dx = switch (index) {
            case 0 -> 4;
            case 1 -> 0;
            case 2 -> -4;
            default -> 0;
        };
        final int dz = switch (index) {
            case 0 -> 0;
            case 1 -> 4;
            case 2 -> 0;
            default -> -4;
        };
        final Vec3 point = Vec3.atCenterOf(home.offset(dx, 0, dz));
        if (body.distanceToSqr(point) <= AT_HOME_DISTANCE_SQUARED) {
            body.setFamiliarState(state.withSignature(territory.advanced()).withActionEpoch(now));
            return;
        }
        requestNavigation(body, point, 0.9, now);
    }

    private static void survey(final AnimalFamiliarMob body, final long now) {
        final AnimalFamiliarState state = body.familiarState();
        if (state.home().isEmpty()) {
            return;
        }
        // An owl surveys in the air, above its own perch. It never lands to do this.
        final Vec3 point = Vec3.atCenterOf(state.home().orElseThrow()).add(0.0, 2.0, 0.0);
        requestNavigation(body, point, 1.0, now);
    }

    private static void hopToLandmark(final AnimalFamiliarMob body, final long now) {
        final AnimalFamiliarState state = body.familiarState();
        if (!(state.signature() instanceof Signature.Forage forage) || forage.landmark().isEmpty()) {
            body.getNavigation().stop();
            return;
        }
        final Vec3 point = Vec3.atCenterOf(forage.landmark().orElseThrow());
        if (requestNavigation(body, point, 0.8, now)) {
            impulseHop(body);
        }
    }

    private static void rest(final AnimalFamiliarMob body, final Optional<LivingEntity> owner) {
        body.getNavigation().stop();
        owner.ifPresent(target -> body.getLookControl().setLookAt(target, 10.0F, 10.0F));
    }

    private static void pursue(
        final AnimalFamiliarMob body,
        final ServerLevel level,
        final long now
    ) {
        final AnimalFamiliarState state = body.familiarState();
        if (state.phaseTargetId().isEmpty()
            || !(level.getEntity(state.phaseTargetId().orElseThrow()) instanceof LivingEntity prey)) {
            return;
        }
        body.getLookControl().setLookAt(prey, 30.0F, 30.0F);
        if (state.phase() == Phase.TELEGRAPH) {
            // The visible wind-up. Nothing has committed and nothing may move.
            body.getNavigation().stop();
            return;
        }
        if (body.distanceToSqr(prey) <= MELEE_REACH_SQUARED) {
            strike(body, level, prey);
            body.setFamiliarState(endSignature(body, body.familiarState(), now, true));
            return;
        }
        if (body.creatureKind() == CreatureKind.OWL && body.onGround()) {
            impulseHop(body);
        }
        requestNavigation(body, prey.position(), 1.15, now);
    }

    private static void strike(
        final AnimalFamiliarMob body,
        final ServerLevel level,
        final LivingEntity target
    ) {
        body.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
        body.familiarCounters().meleeOpportunities++;
        body.doHurtTarget(level, target);
    }

    private static void impulseHop(final AnimalFamiliarMob body) {
        final Vec3 movement = body.getDeltaMovement();
        body.setDeltaMovement(movement.x, 0.42, movement.z);
    }

    /** A failed request also consumes its interval. Three failures trigger a longer backoff. */
    private static boolean requestNavigation(
        final AnimalFamiliarMob body,
        final Vec3 destination,
        final double speed,
        final long now
    ) {
        final AnimalFamiliarState state = body.familiarState();
        if (!AnimalFamiliarRules.mayRoute(now, state.nextNavigationAt(), state.routeBackoffUntil())) {
            return false;
        }
        final boolean accepted = RouteRequest.continuePath(body, BlockPos.containing(destination), speed)
            || body.getNavigation().moveTo(destination.x, destination.y, destination.z, speed);
        recordRoute(body, now, accepted);
        return accepted;
    }

    private static void recordRoute(final AnimalFamiliarMob body, final long now, final boolean accepted) {
        final AnimalFamiliarState state = body.familiarState();
        final int failures = accepted ? 0 : state.routeFailures() + 1;
        final int backoff = AnimalFamiliarRules.backoffTicks(failures);
        body.setFamiliarState(state.withRoute(
            AnimalFamiliarRules.saturatingAdd(now, AnimalFamiliarRules.NAVIGATION_INTERVAL_TICKS),
            backoff > 0 ? AnimalFamiliarRules.saturatingAdd(now, backoff) : state.routeBackoffUntil(),
            backoff > 0 ? 0 : failures
        ));
    }

    /**
     * Shared target legality. A familiar never attacks its owner, a creature bound to its owner, or
     * anything it has not been given a lease against.
     */
    public static boolean canAttack(final AnimalFamiliarMob body, final LivingEntity target) {
        final Optional<UUID> owner = CreatureBehaviorState.owner(body);
        if (owner.isEmpty()) {
            return true;
        }
        if (owner.orElseThrow().equals(target.getUUID())) {
            return false;
        }
        return !CreatureBehaviorState.owner(target).equals(owner);
    }

    /** A direct attributed attacker of the familiar itself opens the same one defensive lease. */
    public static void onAcceptedDamage(
        final AnimalFamiliarMob body,
        final ServerLevel level,
        final DamageSource source
    ) {
        if (!(source.getEntity() instanceof LivingEntity attacker)) {
            return;
        }
        holdOrAcquireDefence(body, level, attacker, level.getGameTime());
    }
}
