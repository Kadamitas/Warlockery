package com.kadamitas.warlockery.entity.guardian;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.entity.behavior.HaloReadCache;
import com.kadamitas.warlockery.entity.boss.BossAction;
import com.kadamitas.warlockery.entity.boss.BossMove;
import com.kadamitas.warlockery.entity.boss.BossTell;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.world.item.Items;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.animal.wolf.WolfVariants;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;

public final class ThornedPursuerRuntime {
    private static final int[][] HAZARD_OFFSETS = {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}};
    private static final String ESCORT_OWNER = "WarlockeryHuntEscort";
    private static final net.minecraft.resources.Identifier COURSE_MODIFIER =
        net.minecraft.resources.Identifier.fromNamespaceAndPath("warlockery", "thorned_pursuer_course");
    private static final WeakHashMap<ServerLevel, ThornedPursuerRules.LevelBudget> LEVEL_BUDGETS = new WeakHashMap<>();

    private ThornedPursuerRuntime() {}

    private static boolean claim(ServerLevel level, ThornedPursuerRules.Work work) {
        if (!level.getServer().isSameThread()) return false;
        int serverTick = level.getServer().getTickCount();
        synchronized (LEVEL_BUDGETS) {
            ThornedPursuerRules.LevelBudget current = LEVEL_BUDGETS.get(level);
            if (current == null || current.serverTick() != serverTick) current = ThornedPursuerRules.LevelBudget.empty(serverTick);
            var next = current.take(work);
            if (next.isEmpty()) return false;
            LEVEL_BUDGETS.put(level, next.orElseThrow());
            return true;
        }
    }

    public static void tick(ThornedPursuerEntity pursuer, ServerLevel level) {
        Transient state = pursuer.pursuerRuntime();
        if (state.anchor == null) {
            state.anchor = pursuer.blockPosition().immutable();
            String owner = WarlockeryEntityData.get(pursuer).getStringOr("WarlockerySummoningOwner", "");
            try { state.ownerHint = owner.isBlank() ? null : UUID.fromString(owner); }
            catch (IllegalArgumentException ignored) { state.ownerHint = null; }
            state.ownerHintRemaining = state.ownerHint == null ? 0 : ThornedPursuerRules.OWNER_HINT_TICKS;
        }
        state.phaseTicks++;
        if (state.restTicks > 0) state.restTicks--;
        state.ownerHintRemaining = Math.max(0, state.ownerHintRemaining - 1);
        if (state.ownerHintRemaining == 0) {
            state.ownerHint = null;
        }
        state.episodeTicks += episode(state.phase) ? 1 : 0;
        boolean constantHazard = pursuer.isOnFire() || pursuer.isInLava();
        if (!constantHazard && ThornedPursuerRules.cadenceDue(pursuer.tickCount, pursuer.getId(), 20))
            state.contactHazardCached = observeHazard(pursuer, level) > 0;
        boolean observedHazard = state.contactHazardCached;
        if (constantHazard || observedHazard) {
            if (state.phase != ThornedPursuerRules.Phase.ESCAPE) {
                breakEpisode(pursuer, level, ThornedPursuerRules.BreakReason.HAZARD);
                state.phase = ThornedPursuerRules.Phase.ESCAPE;
                state.phaseTicks = 0;
            }
            escape(pursuer, level);
            return;
        }
        if (ThornedPursuerRules.episodeBudgetReached(state.phase, state.episodeTicks)) {
            breakEpisode(pursuer, level, ThornedPursuerRules.BreakReason.BUDGET);
            return;
        }
        if (pursuer.bossAction().active()) {
            advanceStrike(pursuer, level);
            return;
        }
        switch (state.phase) {
            case ANCHORED -> anchored(pursuer, level);
            case BAY -> bay(pursuer, level);
            case COURSE -> course(pursuer, level);
            case SET -> set(pursuer, level);
            case PRESS -> press(pursuer, level);
            case BREAK -> breakEpisode(pursuer, level, ThornedPursuerRules.BreakReason.CANCELLED);
            case RECOVER -> recover(pursuer, level);
            case ESCAPE -> {
                state.phase = ThornedPursuerRules.Phase.ANCHORED;
                state.anchor = pursuer.blockPosition().immutable();
            }
        }
    }

    private static int observeHazard(ThornedPursuerEntity pursuer, ServerLevel level) {
        BlockPos base = pursuer.blockPosition();
        int hazards = 0;
        int reads = 0;
        for (int y = 0; y <= 2 && reads < 18; y++) {
            for (int[] offset : HAZARD_OFFSETS) {
                if (reads++ >= 18 || !claim(level, ThornedPursuerRules.Work.READ)) return hazards;
                var state = level.getBlockState(base.offset(offset[0], y, offset[1]));
                if (hazard(state)) hazards++;
            }
        }
        return hazards;
    }

    private static boolean hazard(net.minecraft.world.level.block.state.BlockState state) {
        return state.is(WarlockeryTags.Blocks.CONTACT_HAZARDS) || state.is(net.minecraft.world.level.block.Blocks.FIRE)
            || state.is(net.minecraft.world.level.block.Blocks.SOUL_FIRE)
            || state.getFluidState().is(net.minecraft.tags.FluidTags.LAVA);
    }

    private static void escape(ThornedPursuerEntity pursuer, ServerLevel level) {
        Transient runtime = pursuer.pursuerRuntime();
        if (runtime.routeBackoff > 0) { runtime.routeBackoff--; return; }
        if (!ThornedPursuerRules.cadenceDue(pursuer.tickCount, pursuer.getId(), 20)
            || !claim(level, ThornedPursuerRules.Work.EXPENSIVE)) return;
        int currentHazards = Math.max(1, observeHazard(pursuer, level));
        int totalEntityVisits = 0;
        int totalReads = 0;
        for (var offset : ThornedPursuerRules.safeOffsets()) {
            BlockPos candidate = pursuer.blockPosition().offset(offset.x(), offset.y(), offset.z());
            AABB moved = pursuer.getBoundingBox().move(candidate.getX() + 0.5D - pursuer.getX(),
                candidate.getY() - pursuer.getY(), candidate.getZ() + 0.5D - pursuer.getZ());
            if (!level.getWorldBorder().isWithinBounds(candidate)) continue;
            int remainingReads = ThornedPursuerRules.MAX_SAFE_READS - totalReads;
            if (remainingReads <= 0) break;
            HaloReadCache blocks = collisionReads(level, moved, remainingReads);
            if (!blocks.ready()) continue;
            var below = blocks.getBlockState(candidate.below());
            var feet = blocks.getBlockState(candidate);
            var head = blocks.getBlockState(candidate.above());
            boolean support = below.isFaceSturdy(blocks, candidate.below(), net.minecraft.core.Direction.UP);
            boolean collisionFree = feet.getCollisionShape(blocks, candidate).isEmpty()
                && head.getCollisionShape(blocks, candidate.above()).isEmpty();
            int candidateHazards = (hazard(feet) ? 1 : 0) + (hazard(head) ? 1 : 0);
            totalReads += blocks.actualReads();
            if (!blocks.withinContract()) break;
            final boolean[] occupied = {false};
            final int[] candidateVisits = {0};
            com.kadamitas.warlockery.entity.BoundedEntityQuery.visit(level, EntityTypeTest.forClass(Entity.class), moved, entity -> {
                if (!claim(level, ThornedPursuerRules.Work.SAFE_ENTITY_VISIT)) return AbortableIterationConsumer.Continuation.ABORT;
                candidateVisits[0]++;
                if (entity != pursuer) occupied[0] = true;
                return occupied[0] || candidateVisits[0] >= 8
                    ? AbortableIterationConsumer.Continuation.ABORT : AbortableIterationConsumer.Continuation.CONTINUE;
            });
            totalEntityVisits += candidateVisits[0];
            if (totalEntityVisits > 32) break;
            if (!ThornedPursuerRules.safeDestination(new ThornedPursuerRules.SafeFacts(
                true, true, collisionFree, support, !occupied[0], currentHazards, candidateHazards))) continue;
            if (path(pursuer, level, candidate)) {
                runtime.routeFailures = 0;
                return;
            }
        }
        runtime.routeFailures = ThornedPursuerRules.recordRouteFailure(runtime.routeFailures);
        if (ThornedPursuerRules.routeBackoffRequired(runtime.routeFailures)) {
            runtime.routeBackoff = ThornedPursuerRules.ROUTE_BACKOFF_TICKS;
            runtime.routeFailures = 0;
        }
    }

    private static HaloReadCache collisionReads(ServerLevel level, AABB bounds, int budget) {
        return new HaloReadCache(level, bounds.inflate(1.0D), budget,
            world -> claim(world, ThornedPursuerRules.Work.READ));
    }

    private static void anchored(ThornedPursuerEntity pursuer, ServerLevel level) {
        Transient state = pursuer.pursuerRuntime();
        pursuer.getNavigation().stop();
        pursuer.setTarget(null);
        if (!ThornedPursuerRules.cooldownDue(pursuer.episodeCooldown)
            || !ThornedPursuerRules.cadenceDue(pursuer.tickCount, pursuer.getId(), ThornedPursuerRules.QUARRY_SCAN_CADENCE)) return;
        if (!claim(level, ThornedPursuerRules.Work.EXPENSIVE)) return;
        // A nearby sheep must not steal the opening horn call from a quest challenger.
        final Player challenger = level.getNearestPlayer(pursuer.getX(), pursuer.getY(), pursuer.getZ(),
            ThornedPursuerRules.QUARRY_SCAN_RADIUS, e -> e instanceof Player player && legal(pursuer, player));
        if (challenger != null && claim(level, ThornedPursuerRules.Work.SIGHT_RAY)
            && pursuer.getSensing().hasLineOfSight(challenger)) {
            openEpisode(pursuer, level, challenger);
            return;
        }
        List<LivingEntity> candidates = new ArrayList<>(ThornedPursuerRules.MAX_SCAN_VISITS);
        level.getEntities(EntityTypeTest.forClass(LivingEntity.class),
            pursuer.getBoundingBox().inflate(ThornedPursuerRules.QUARRY_SCAN_RADIUS),
            candidate -> candidate != challenger, candidates, ThornedPursuerRules.MAX_SCAN_VISITS);
        candidates.stream().filter(candidate -> claim(level, ThornedPursuerRules.Work.ENTITY_VISIT))
            .filter(candidate -> legal(pursuer, candidate)
                && ThornedPursuerRules.withinQuarryScan(pursuer.distanceToSqr(candidate)))
            .sorted(java.util.Comparator.comparingDouble((LivingEntity candidate) -> pursuer.distanceToSqr(candidate))
                .thenComparing(candidate -> !candidate.getUUID().equals(state.ownerHint))
                .thenComparing(Entity::getUUID))
            .limit(ThornedPursuerRules.MAX_SCAN_SIGHT_RAYS - (challenger == null ? 0 : 1))
            .filter(candidate -> claim(level, ThornedPursuerRules.Work.SIGHT_RAY)
                && pursuer.getSensing().hasLineOfSight(candidate))
            .findFirst().ifPresent(candidate -> openEpisode(pursuer, level, candidate));
    }

    private static void openEpisode(ThornedPursuerEntity pursuer, ServerLevel level, LivingEntity quarry) {
        Transient state = pursuer.pursuerRuntime();
        state.dueling = quarry instanceof Player;
        state.quarry = quarry.getUUID(); state.quarryDimension = level.dimension();
        state.phase = ThornedPursuerRules.Phase.BAY;
        state.phaseTicks = 0;
        state.episodeTicks = 0;
        BossTell.sound(level, pursuer, SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(2).value(), 0.84F);
    }

    private static void bay(ThornedPursuerEntity pursuer, ServerLevel level) {
        pursuer.getNavigation().stop();
        QuarryResolution resolution = quarryResolution(pursuer, level);
        if (resolution.reason != null) { breakEpisode(pursuer, level, resolution.reason); return; }
        LivingEntity quarry = resolution.quarry;
        pursuer.getLookControl().setLookAt(quarry, 30, 24);
        if (pursuer.pursuerRuntime().phaseTicks == 20) createEscorts(pursuer, level, quarry);
        if (ThornedPursuerRules.bayElapsed(pursuer.pursuerRuntime().phaseTicks)) {
            enterCourse(pursuer);
            if (claim(level, ThornedPursuerRules.Work.SIGHT_RAY)) {
                pursuer.pursuerRuntime().lastSight = pursuer.getSensing().hasLineOfSight(quarry);
            }
            path(pursuer, level, quarry.blockPosition());
        }
    }

    private static void enterCourse(ThornedPursuerEntity pursuer) {
        Transient state = pursuer.pursuerRuntime();
        state.phase = ThornedPursuerRules.Phase.COURSE;
        state.phaseTicks = 0;
        var speed = pursuer.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && speed.getModifier(COURSE_MODIFIER) == null) {
            speed.addTransientModifier(new AttributeModifier(COURSE_MODIFIER, 0.03D, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    private static boolean beginStrike(final ThornedPursuerEntity pursuer, final ServerLevel level,
                                       final LivingEntity quarry) {
        final Transient state = pursuer.pursuerRuntime();
        if (state.restTicks > 0 || Math.abs(quarry.getY() - pursuer.getY()) > 2.0D) return false;
        final BossMove move = ThornedPursuerRules.selectMove(
            quarry.position().subtract(pursuer.position()).horizontalDistanceSqr(),
            pursuer.getHealth() <= pursuer.getMaxHealth() * 0.5F, state.strikes, pursuer.snareCooldown);
        if (move == BossMove.NONE || !claim(level, ThornedPursuerRules.Work.SIGHT_RAY)
            || !pursuer.getSensing().hasLineOfSight(quarry)) return false;
        final BossAction action = pursuer.bossAction();
        if (!action.start(move, quarry)) return false;
        state.strikes++;
        stopMotion(pursuer);
        action.faceTarget();
        BossTell.sound(level, pursuer, switch (move) {
            case HUNT_CLEAVE -> SoundEvents.IRON_GOLEM_REPAIR;
            case HUNT_THROW -> SoundEvents.TRIDENT_RETURN;
            default -> SoundEvents.CROSSBOW_LOADING_START.value();
        }, 0.69F);
        outline(level, action, false);
        return true;
    }

    private static void advanceStrike(final ThornedPursuerEntity pursuer, final ServerLevel level) {
        final BossAction action = pursuer.bossAction();
        final Transient state = pursuer.pursuerRuntime();
        final QuarryResolution resolution = quarryResolution(pursuer, level);
        if (resolution.reason != null) {
            breakEpisode(pursuer, level, resolution.reason);
            return;
        }
        final LivingEntity quarry = resolution.quarry;
        if (!quarry.getUUID().equals(action.targetId())
            || !ThornedPursuerRules.withinRetention(pursuer.distanceToSqr(quarry))) {
            breakEpisode(pursuer, level, ThornedPursuerRules.BreakReason.CANCELLED);
            return;
        }
        stopMotion(pursuer);
        action.tick();
        if (!action.active()) {
            state.restTicks = pursuer.getHealth() <= pursuer.getMaxHealth() * 0.5F ? 6 : 13;
            state.lastSight = false;
            enterCourse(pursuer);
            if (claim(level, ThornedPursuerRules.Work.SIGHT_RAY)) {
                state.lastSight = pursuer.getSensing().hasLineOfSight(quarry);
                if (state.lastSight) path(pursuer, level, quarry.blockPosition());
            }
            return;
        }
        action.faceTarget();
        if (action.age() < action.move().windup()) {
            if (action.age() % 5 == 0 || action.move().windup() - action.age() == 2) {
                outline(level, action, false);
            }
            return;
        }
        if (!action.released()) return;
        outline(level, action, true);
        final boolean net = action.move() == BossMove.HUNT_SNARE;
        if (net) pursuer.snareCooldown = 135;
        BossTell.sound(level, pursuer, switch (action.move()) {
            case HUNT_CLEAVE -> SoundEvents.PLAYER_ATTACK_SWEEP;
            case HUNT_THROW -> SoundEvents.TRIDENT_THROW.value();
            default -> SoundEvents.FISHING_BOBBER_THROW;
        }, net ? 1.65F : 0.72F);
        if (action.move() == BossMove.HUNT_THROW) {
            HuntSpear.throwAt(level, pursuer, quarry, action);
            return;
        }
        final var point = quarry.position();
        final boolean caught = switch (action.move()) {
            case HUNT_CLEAVE -> action.inArc(point, ThornedPursuerRules.CLEAVE_REACH, ThornedPursuerRules.HALF_SWEEP);
            case HUNT_SNARE -> point.distanceToSqr(action.aim())
                <= ThornedPursuerRules.ROOT_RADIUS * ThornedPursuerRules.ROOT_RADIUS;
            default -> false;
        };
        if (!caught || Math.abs(point.y - action.origin().y) > 2 || !claim(level, ThornedPursuerRules.Work.SIGHT_RAY)
            || !pursuer.getSensing().hasLineOfSight(quarry) || !claim(level, ThornedPursuerRules.Work.MELEE)) return;
        if (net) {
            if (quarry.hurtServer(level, level.damageSources().mobAttack(pursuer), 5.0F)) {
                quarry.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ThornedPursuerRules.HOLD_EFFECT_TICKS, 0));
            }
        } else {
            pursuer.doHurtTarget(level, quarry);
        }
    }

    private static void outline(final ServerLevel level, final BossAction action, final boolean impact) {
        if (!claim(level, ThornedPursuerRules.Work.FEEDBACK)) return;
        switch (action.move()) {
            case HUNT_CLEAVE -> {
                BossTell.arc(level, impact ? ParticleTypes.CRIT : ParticleTypes.WAX_ON,
                    action.origin(), action.direction(), ThornedPursuerRules.CLEAVE_REACH, ThornedPursuerRules.HALF_SWEEP);
                if (!impact) {
                    // A player inside the reach can't see the outer arc without looking down.
                    BossTell.arc(level, ParticleTypes.WAX_ON, action.origin().add(0, 0.93D, 0),
                        action.direction(), 1.45D, ThornedPursuerRules.HALF_SWEEP);
                }
                if (impact) level.sendParticles(ParticleTypes.SWEEP_ATTACK, action.origin().x + 1.7D * action.direction().x,
                    action.origin().y + 1.1D, action.origin().z + 1.7D * action.direction().z, 1, 0, 0, 0, 0);
            }
            case HUNT_THROW -> {
                if (!impact) {
                    BossTell.lane(level, ParticleTypes.ELECTRIC_SPARK, action.origin(), action.direction(),
                        ThornedPursuerRules.THROW_REACH, ThornedPursuerRules.HALF_LANE);
                }
            }
            case HUNT_SNARE -> {
                BossTell.ring(level, impact ? ParticleTypes.CRIT : ParticleTypes.ENCHANTED_HIT,
                    action.aim(), ThornedPursuerRules.ROOT_RADIUS);
                if (!impact) {
                    // Raise the rim into view as the cord tightens around the original mark.
                    final double height = 0.62D + 0.56D * action.age() / action.move().windup();
                    BossTell.ring(level, new DustParticleOptions(0xFFD072, 0.56F), action.aim().add(0, height, 0),
                        ThornedPursuerRules.ROOT_RADIUS);
                } else {
                    final var net = new ItemParticleOption(ParticleTypes.ITEM, Items.STRING);
                    for (int i = -1; i <= 1; i++) {
                        BossTell.line(level, net, action.aim().add(i, 0.36D, -1.65D), action.aim().add(i, 0.36D, 1.65D));
                        BossTell.line(level, net, action.aim().add(-1.65D, 0.36D, i), action.aim().add(1.65D, 0.36D, i));
                    }
                }
            }
            default -> { }
        }
    }

    private static void course(ThornedPursuerEntity pursuer, ServerLevel level) {
        Transient state = pursuer.pursuerRuntime(); QuarryResolution resolution = quarryResolution(pursuer, level);
        if (resolution.reason != null) { breakEpisode(pursuer, level, resolution.reason); return; }
        LivingEntity quarry = resolution.quarry;
        boolean breakDue = ThornedPursuerRules.cadenceDue(
            pursuer.tickCount, pursuer.getId(), ThornedPursuerRules.BREAK_CADENCE);
        if (breakDue) {
            var reason = ThornedPursuerRules.scheduledBreakReason(new ThornedPursuerRules.BreakFacts(
                state.episodeTicks >= ThornedPursuerRules.EPISODE_BUDGET,
                !ThornedPursuerRules.withinLeash(pursuer.distanceToSqr(
                    state.anchor.getX() + 0.5D, state.anchor.getY(), state.anchor.getZ() + 0.5D)),
                !ThornedPursuerRules.withinRetention(pursuer.distanceToSqr(quarry)),
                !state.lastSight && state.trail.isEmpty(),
                ThornedPursuerRules.routeBackoffRequired(state.routeFailures)));
            if (reason.isPresent()) { breakEpisode(pursuer, level, reason.orElseThrow()); return; }
        }
        if (ThornedPursuerRules.cadenceDue(pursuer.tickCount, pursuer.getId(), ThornedPursuerRules.SIGHT_CADENCE)) {
            if (claim(level, ThornedPursuerRules.Work.SIGHT_RAY)) {
                state.lastSight = pursuer.getSensing().hasLineOfSight(quarry);
            }
        }
        boolean sight = state.lastSight;
        if (sight && ThornedPursuerRules.cadenceDue(pursuer.tickCount, pursuer.getId(), ThornedPursuerRules.TRAIL_CADENCE)) {
            if (state.trail.size() == ThornedPursuerRules.TRAIL_CAPACITY) state.trail.removeFirst();
            state.trail.addLast(new TrailPoint(quarry.blockPosition().immutable(), 0));
        }
        ageTrail(state);
        // Duels replace both the old automatic snare and the repeated contact hit.
        if (state.dueling && sight && beginStrike(pursuer, level, quarry)) return;
        if (!state.dueling && ThornedPursuerRules.mayEnterSet(pursuer.distanceToSqr(quarry), sight,
            pursuer.snareCooldown, false)) {
            removeCourse(pursuer);
            pursuer.getNavigation().stop();
            state.phase = ThornedPursuerRules.Phase.SET;
            state.phaseTicks = 0;
            return;
        }
        if (!state.dueling && pursuer.isWithinMeleeAttackRange(quarry) && sight) {
            removeCourse(pursuer);
            state.phase = ThornedPursuerRules.Phase.PRESS;
            state.phaseTicks = 0;
            return;
        }
        if (ThornedPursuerRules.cadenceDue(pursuer.tickCount, pursuer.getId(), ThornedPursuerRules.PATH_CADENCE)) {
            BlockPos destination = sight ? quarry.blockPosition() : state.trail.isEmpty() ? null : state.trail.getLast().position();
            if (destination == null || !path(pursuer, level, destination)) {
                if (recordRouteFailure(pursuer)) {
                    breakEpisode(pursuer, level, ThornedPursuerRules.BreakReason.ROUTE_FAILED);
                }
            } else state.routeFailures = 0;
        }
    }

    private static void set(ThornedPursuerEntity pursuer, ServerLevel level) {
        QuarryResolution resolution = quarryResolution(pursuer, level); Transient state = pursuer.pursuerRuntime();
        if (resolution.reason != null) { breakEpisode(pursuer, level, resolution.reason); return; }
        LivingEntity quarry = resolution.quarry;
        if (state.phaseTicks < ThornedPursuerRules.HOLD_TELEGRAPH_TICKS) return;
        boolean sight = claim(level, ThornedPursuerRules.Work.SIGHT_RAY)
            && pursuer.getSensing().hasLineOfSight(quarry);
        if (!ThornedPursuerRules.holdMayCommit(state.phaseTicks, legal(pursuer, quarry),
            sight, pursuer.distanceToSqr(quarry))) {
            enterCourse(pursuer);
            return;
        }
        if (!claim(level, ThornedPursuerRules.Work.HOLD)) return;
        commitHold(pursuer, level, quarry);
    }
    private static void commitHold(ThornedPursuerEntity pursuer, ServerLevel level, LivingEntity quarry) {
        Transient state = pursuer.pursuerRuntime();
        if (!quarry.hasEffect(MobEffects.SLOWNESS)) {
            quarry.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ThornedPursuerRules.HOLD_EFFECT_TICKS, 0));
        }
        pursuer.snareCooldown = ThornedPursuerRules.SNARE_COOLDOWN;
        pursuer.syncPresentationFromRuntime();
        state.phase = ThornedPursuerRules.Phase.PRESS;
        state.phaseTicks = 0;
        feedback(pursuer, level, net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_SWEEP);
    }
    private static void press(ThornedPursuerEntity pursuer, ServerLevel level) {
        QuarryResolution resolution = quarryResolution(pursuer, level); Transient state = pursuer.pursuerRuntime();
        if (resolution.reason != null) { breakEpisode(pursuer, level, resolution.reason); return; }
        LivingEntity quarry = resolution.quarry;
        if (ThornedPursuerRules.cadenceDue(pursuer.tickCount, pursuer.getId(), ThornedPursuerRules.BREAK_CADENCE)) {
            var reason = ThornedPursuerRules.scheduledBreakReason(new ThornedPursuerRules.BreakFacts(
                state.episodeTicks >= ThornedPursuerRules.EPISODE_BUDGET || state.phaseTicks >= ThornedPursuerRules.PRESS_TIMEOUT,
                !ThornedPursuerRules.withinLeash(pursuer.distanceToSqr(
                    state.anchor.getX() + 0.5D, state.anchor.getY(), state.anchor.getZ() + 0.5D)),
                !ThornedPursuerRules.withinRetention(pursuer.distanceToSqr(quarry)),
                false, ThornedPursuerRules.routeBackoffRequired(state.routeFailures)));
            if (reason.isPresent()) {
                breakEpisode(pursuer, level, reason.orElseThrow()); return;
            }
        }
        if (pursuer.isWithinMeleeAttackRange(quarry)
            && ThornedPursuerRules.cadenceDue(pursuer.tickCount, pursuer.getId(), ThornedPursuerRules.PRESS_CADENCE)
            && claim(level, ThornedPursuerRules.Work.SIGHT_RAY)
            && pursuer.getSensing().hasLineOfSight(quarry)) {
            if (!claim(level, ThornedPursuerRules.Work.MELEE)) return;
            pursuer.doHurtTarget(level, quarry);
        }
        if (!pursuer.isWithinMeleeAttackRange(quarry)) enterCourse(pursuer);
    }

    private static void recover(ThornedPursuerEntity pursuer, ServerLevel level) {
        Transient state = pursuer.pursuerRuntime();
        if (ThornedPursuerRules.routeAttemptDeferred(state.routeBackoff)) {
            state.routeBackoff = ThornedPursuerRules.tickRouteBackoff(state.routeBackoff);
            stopMotion(pursuer);
            return;
        }
        if (ThornedPursuerRules.recoverComplete(pursuer.distanceToSqr(
            state.anchor.getX() + 0.5D, state.anchor.getY(), state.anchor.getZ() + 0.5D), state.routeFailures, state.phaseTicks)) {
            state.reset(pursuer);
            return;
        }
        if (ThornedPursuerRules.cadenceDue(pursuer.tickCount, pursuer.getId(), ThornedPursuerRules.PATH_CADENCE)) {
            if (path(pursuer, level, state.anchor)) state.routeFailures = 0;
            else if (recordRouteFailure(pursuer)) stopMotion(pursuer);
        }
    }

    private static boolean recordRouteFailure(ThornedPursuerEntity pursuer) {
        Transient state = pursuer.pursuerRuntime();
        ThornedPursuerRules.RouteFailure next = ThornedPursuerRules.recordRouteFailure(
            state.routeFailures, state.routeBackoff);
        state.routeFailures = next.failures();
        state.routeBackoff = next.backoffTicks();
        return state.routeBackoff > 0;
    }

    public static void afterAcceptedDamage(ThornedPursuerEntity pursuer, ServerLevel level,
                                           LivingEntity attacker) {
        if (!legal(pursuer, attacker) || pursuer.bossAction().recovering()) return;
        Transient state = pursuer.pursuerRuntime();
        UUID attackerId = attacker.getUUID();
        if (state.dueling && !(attacker instanceof Player)) return;
        if (!episode(state.phase)) openEpisode(pursuer, level, attacker);
        else if (!pursuer.bossAction().active() && !attackerId.equals(state.quarry)) replaceQuarry(pursuer, level, attacker);
    }

    private static void replaceQuarry(ThornedPursuerEntity pursuer, ServerLevel level, LivingEntity attacker) {
        Transient state = pursuer.pursuerRuntime();
        state.dueling = attacker instanceof Player;
        if (state.dueling && (state.phase == ThornedPursuerRules.Phase.PRESS || state.phase == ThornedPursuerRules.Phase.SET)) {
            enterCourse(pursuer);
        }
        state.quarry = attacker.getUUID();
        state.quarryDimension = level.dimension();
        state.trail.clear();
        state.lastSight = false;
    }

    private static void createEscorts(ThornedPursuerEntity pursuer, ServerLevel level, LivingEntity quarry) {
        Transient state = pursuer.pursuerRuntime();
        if (!ThornedPursuerRules.cooldownDue(pursuer.escortCooldown) || !state.escorts.isEmpty()) return;
        final var heading = quarry.position().subtract(pursuer.position()).multiply(1, 0, 1).normalize();
        final double forwardX = heading.x;
        final double forwardZ = heading.lengthSqr() < 0.5D ? 1.0D : heading.z;
        final float yaw = (float) Math.toDegrees(Math.atan2(-forwardX, forwardZ));
        for (int i = 0; i < ThornedPursuerRules.MAX_ESCORTS; i++) {
            if (!claim(level, ThornedPursuerRules.Work.ESCORT)) break;
            Wolf wolf = EntityTypes.WOLF.create(level, EntitySpawnReason.EVENT);
            if (wolf == null) continue;
            // Three staggered pairs across the line of pursuit. Keep a blocked slot on its own flank.
            int pair = i / 2;
            int side = (i % 2 == 0 ? 2 : -2) * (pair + 1);
            boolean placed = false;
            for (int attempt = 0; attempt < 2 && !placed; attempt++) {
                int back = pair % 2 + 2 * attempt;
                BlockPos pos = pursuer.blockPosition().offset(
                    (int) Math.round(forwardZ * side - forwardX * back), 0,
                    (int) Math.round(-forwardX * side - forwardZ * back));
                placed = placeEscort(level, wolf, pos, yaw)
                    || placeEscort(level, wolf, pos.above(), yaw)
                    || placeEscort(level, wolf, pos.below(), yaw);
            }
            if (!placed) continue;
            level.registryAccess().lookupOrThrow(Registries.WOLF_VARIANT).get(WolfVariants.BLACK)
                .ifPresent(variant -> wolf.setComponent(DataComponents.WOLF_VARIANT, variant));
            WarlockeryEntityData.get(wolf).putString(ESCORT_OWNER, pursuer.getUUID().toString());
            wolf.setTarget(quarry);
            if (level.addFreshEntity(wolf)) state.escorts.add(wolf.getUUID());
        }
        if (!state.escorts.isEmpty()) {
            pursuer.escortCooldown = ThornedPursuerRules.ESCORT_COOLDOWN;
            pursuer.syncPresentationFromRuntime();
        }
    }

    private static boolean placeEscort(ServerLevel level, Wolf wolf, BlockPos pos, float yaw) {
        if (!level.getWorldBorder().isWithinBounds(pos)) return false;
        wolf.snapTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, yaw, 0);
        HaloReadCache blocks = collisionReads(level, wolf.getBoundingBox(), 16);
        if (!blocks.ready()) return false;
        var floor = blocks.getBlockState(pos.below());
        var feet = blocks.getBlockState(pos);
        var head = blocks.getBlockState(pos.above());
        if (hazard(floor) || hazard(feet) || hazard(head)
            || !floor.isFaceSturdy(blocks, pos.below(), net.minecraft.core.Direction.UP)
            || !feet.getCollisionShape(blocks, pos).isEmpty()
            || !head.getCollisionShape(blocks, pos.above()).isEmpty()
            || !blocks.withinContract()) return false;

        final boolean[] occupied = {false};
        final int[] visits = {0};
        com.kadamitas.warlockery.entity.BoundedEntityQuery.visit(level, EntityTypeTest.forClass(Entity.class), wolf.getBoundingBox(), entity -> {
            if (!claim(level, ThornedPursuerRules.Work.SAFE_ENTITY_VISIT) || ++visits[0] > 8
                || (!entity.isSpectator() && (entity instanceof LivingEntity || entity.canBeCollidedWith(wolf)))) {
                occupied[0] = true;
                return AbortableIterationConsumer.Continuation.ABORT;
            }
            return AbortableIterationConsumer.Continuation.CONTINUE;
        });
        return !occupied[0];
    }

    private static void breakEpisode(ThornedPursuerEntity pursuer, ServerLevel level, ThornedPursuerRules.BreakReason reason) {
        Transient state = pursuer.pursuerRuntime(); releaseEscorts(pursuer, level); removeCourse(pursuer);
        clearEpisodeAuthority(pursuer);
        if (reason != ThornedPursuerRules.BreakReason.ROUTE_FAILED) state.routeBackoff = 0;
        state.phase = ThornedPursuerRules.Phase.RECOVER;
        state.phaseTicks = 0;
        pursuer.episodeCooldown = ThornedPursuerRules.EPISODE_COOLDOWN;
        pursuer.syncPresentationFromRuntime();
    }

    private static void releaseEscorts(ThornedPursuerEntity pursuer, ServerLevel level) {
        for (UUID id : pursuer.pursuerRuntime().escorts) if (level.getEntity(id) instanceof Wolf wolf
            && pursuer.getUUID().toString().equals(WarlockeryEntityData.get(wolf).getStringOr(ESCORT_OWNER, ""))) {
            wolf.discard();
        }
        pursuer.pursuerRuntime().escorts.clear();
    }
    static void onRemoved(ThornedPursuerEntity pursuer, ServerLevel level) {
        releaseEscorts(pursuer, level);
        pursuer.pursuerRuntime().reset(pursuer);
    }
    private static void clearEpisodeAuthority(ThornedPursuerEntity pursuer) {
        Transient state = pursuer.pursuerRuntime();
        pursuer.bossAction().cancel();
        state.dueling = false;
        state.strikes = 0;
        state.restTicks = 0;
        state.quarry = null;
        state.quarryDimension = null;
        state.trail.clear();
        state.escorts.clear();
        state.lastSight = false;
        state.ownerHint = null;
        state.ownerHintRemaining = 0;
        state.episodeTicks = 0;
        state.routeFailures = 0;
        pursuer.setTarget(null);
        stopMotion(pursuer);
    }
    private static void stopMotion(ThornedPursuerEntity pursuer) {
        pursuer.getNavigation().stop();
        pursuer.getMoveControl().setWait();
        pursuer.setDeltaMovement(0.0D, pursuer.getDeltaMovement().y, 0.0D);
    }
    private static void removeCourse(ThornedPursuerEntity pursuer) {
        var speed = pursuer.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && speed.getModifier(COURSE_MODIFIER) != null) {
            speed.removeModifier(COURSE_MODIFIER);
        }
    }
    private static boolean path(ThornedPursuerEntity pursuer, ServerLevel level, BlockPos destination) {
        if (!claim(level, ThornedPursuerRules.Work.PATH)) return false;
        PathNavigation navigation = pursuer.getNavigation(); var path = navigation.createPath(destination, 0);
        return path != null && path.canReach() && navigation.moveTo(path, 1.0D);
    }
    private static void feedback(ThornedPursuerEntity pursuer, ServerLevel level,
                                 net.minecraft.sounds.SoundEvent sound) {
        if (!claim(level, ThornedPursuerRules.Work.FEEDBACK)) {
            return;
        }
        pursuer.playSound(sound, 1.0F, 0.8F + level.getRandom().nextFloat() * 0.2F);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT,
            pursuer.getX(), pursuer.getY() + 1.0D, pursuer.getZ(), 8, 0.35D, 0.5D, 0.35D, 0.02D);
    }
    private static QuarryResolution quarryResolution(ThornedPursuerEntity pursuer, ServerLevel level) {
        Transient state = pursuer.pursuerRuntime();
        boolean sameDimension = state.quarryDimension == null || state.quarryDimension.equals(level.dimension());
        Entity resolved = sameDimension && state.quarry != null ? level.getEntity(state.quarry) : null;
        LivingEntity living = resolved instanceof LivingEntity candidate ? candidate : null;
        var reason = ThornedPursuerRules.immediateReleaseReason(new ThornedPursuerRules.ReleaseFacts(
            sameDimension, living != null, living != null && living.isAlive(),
            living != null && living.isRemoved(), living != null && legal(pursuer, living))).orElse(null);
        return new QuarryResolution(living, reason);
    }
    private record QuarryResolution(LivingEntity quarry, ThornedPursuerRules.BreakReason reason) {}
    private static boolean legal(ThornedPursuerEntity pursuer, LivingEntity candidate) {
        boolean protectedPlayer = candidate instanceof net.minecraft.world.entity.player.Player player
            && (player.isCreative() || player.isSpectator());
        boolean sleeping = candidate instanceof net.minecraft.world.entity.player.Player player && player.isSleeping();
        boolean trading = candidate instanceof net.minecraft.world.entity.npc.villager.Villager villager && villager.isTrading();
        boolean raid = candidate instanceof net.minecraft.world.entity.raid.Raider raider && raider.getCurrentRaid() != null;
        boolean breeding = candidate instanceof net.minecraft.world.entity.animal.Animal animal && animal.isInLove();
        boolean panic = candidate.getBrain().isActive(net.minecraft.world.entity.schedule.Activity.PANIC);
        boolean ownedEscort = pursuer.getUUID().toString().equals(
            WarlockeryEntityData.get(candidate).getStringOr(ESCORT_OWNER, ""));
        return !candidate.isRemoved() && ThornedPursuerRules.eligibleQuarry(new ThornedPursuerRules.QuarryFacts(
            candidate.isAlive(), candidate == pursuer, candidate instanceof ThornedPursuerEntity,
            protectedPlayer, sleeping, trading, raid, panic, breeding,
            !ownedEscort && pursuer.canAttack(candidate)));
    }
    private static boolean episode(ThornedPursuerRules.Phase phase) { return phase == ThornedPursuerRules.Phase.BAY || phase == ThornedPursuerRules.Phase.COURSE || phase == ThornedPursuerRules.Phase.SET || phase == ThornedPursuerRules.Phase.PRESS; }
    private static void ageTrail(Transient state) {
        if (!state.trail.isEmpty()) {
            List<TrailPoint> kept = state.trail.stream().map(p -> new TrailPoint(p.position, p.age + 1))
                .filter(p -> !ThornedPursuerRules.trailExpired(p.age)).toList();
            state.trail.clear(); state.trail.addAll(kept);
        }
    }

    public record TrailPoint(BlockPos position, int age) {}
    public static final class Transient {
        private ThornedPursuerRules.Phase phase = ThornedPursuerRules.Phase.ANCHORED;
        private BlockPos anchor; private UUID quarry;
        private net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> quarryDimension;
        private int phaseTicks; private int episodeTicks;
        private int routeFailures; private final Deque<TrailPoint> trail = new ArrayDeque<>();
        private int routeBackoff;
        private final List<UUID> escorts = new ArrayList<>(ThornedPursuerRules.MAX_ESCORTS);
        private boolean lastSight;
        private UUID ownerHint; private int ownerHintRemaining;
        private boolean dueling;
        private int strikes;
        private int restTicks;
        boolean dueling() { return dueling; }
        private boolean contactHazardCached;
        public ThornedPursuerRules.Phase phase() { return phase; }
        public List<UUID> escortIds() { return List.copyOf(escorts); }
        void resetForLoad(ThornedPursuerEntity pursuer) { reset(pursuer); anchor = null; }
        public void reset(ThornedPursuerEntity pursuer) { phase = ThornedPursuerRules.Phase.ANCHORED; anchor = pursuer.blockPosition().immutable(); phaseTicks = 0; routeBackoff = 0; contactHazardCached = false; clearEpisodeAuthority(pursuer); removeCourse(pursuer); }
    }
}
