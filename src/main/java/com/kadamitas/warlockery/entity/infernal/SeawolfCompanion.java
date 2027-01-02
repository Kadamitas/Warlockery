package com.kadamitas.warlockery.entity.infernal;

import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import com.kadamitas.warlockery.registry.ModSounds;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Owns movement and combat only after a successful cure. Never ticks alongside the pack controller. */
final class SeawolfCompanion {
    private static final int DECISION_INTERVAL = 10;
    private static final int ATTACK_INTERVAL = 20;
    private static final int AID_COOLDOWN = 200;
    private static final int DEFENSE_MEMORY = 100;
    private static final double REGROUP_DISTANCE = 12.0;
    private final HellhoundEntity hound;
    private boolean sitting;
    private boolean following;
    private int nextDecision;
    private int nextBite;
    private int nextAid;

    SeawolfCompanion(final HellhoundEntity hound, final boolean sitting) {
        this.hound = hound;
        setSitting(sitting);
    }

    boolean sitting() {
        return sitting;
    }

    boolean biting() {
        return !sitting && hound.tickCount < nextBite - ATTACK_INTERVAL + 7;
    }

    void setSitting(final boolean sit) {
        sitting = sit;
        following = false;
        nextDecision = 0;
        stop();
        hound.setDeltaMovement(Vec3.ZERO);
    }

    private void stop() {
        if (hound.getTarget() != null) {
            hound.setTarget(null);
        }
        hound.getNavigation().stop();
        hound.getMoveControl().setWait();
        hound.setXxa(0.0F);
        hound.setYya(0.0F);
        hound.setZza(0.0F);
        hound.setSpeed(0.0F);
    }

    boolean allowsAttack(final LivingEntity target) {
        return !sitting && target instanceof Mob && target.isAlive() && !target.isSpectator()
            && !hound.isAlliedTo(target) && !target.is(EntityTypes.CREEPER)
            && !(target instanceof OwnableEntity pet && pet.getOwnerReference() != null);
    }

    void tick(final ServerLevel level) {
        if (sitting || hound.isPassenger() || hound.isLeashed()) {
            if (hound.getTarget() != null || !hound.getNavigation().isDone()) {
                stop();
            }
            return;
        }
        if (!(hound.getOwner() instanceof Player owner) || !owner.isAlive() || owner.isSpectator()
            || owner.level() != level) {
            stop();
            return;
        }

        final int now = hound.tickCount;
        if (now < nextDecision) {
            return;
        }
        nextDecision = now + DECISION_INTERVAL;
        final double distance = hound.distanceToSqr(owner);
        if (distance >= REGROUP_DISTANCE * REGROUP_DISTANCE) {
            stop();
            if (!regroup(level, owner)) {
                hound.getNavigation().moveTo(owner, 1.2D);
            }
            return;
        }

        final LivingEntity threat = findThreat(level, owner);
        if (threat != null) {
            following = false;
            hound.setTarget(threat);
            hound.getLookControl().setLookAt(threat, 30.0F, 30.0F);
            if (!hound.isWithinMeleeAttackRange(threat) || !hound.getSensing().hasLineOfSight(threat)) {
                hound.getNavigation().moveTo(threat, 1.25D);
            } else {
                hound.getNavigation().stop();
                if (now >= nextBite) {
                    nextBite = now + ATTACK_INTERVAL;
                    if (hound.doHurtTarget(level, threat)) {
                        aidSwimmer(level, owner, threat);
                    }
                }
            }
            return;
        }

        if (hound.getTarget() != null) {
            stop();
        }
        // Hysteresis keeps the animal beside a swimming player without repeatedly bumping them.
        following = distance > (following ? 4.0D : 9.0D);
        if (following) {
            hound.getNavigation().moveTo(owner, 1.15D);
        } else {
            hound.getNavigation().stop();
        }
    }

    private @Nullable LivingEntity findThreat(final ServerLevel level, final Player owner) {
        if (owner.tickCount - owner.getLastHurtByMobTimestamp() <= DEFENSE_MEMORY
            && inReach(owner, owner.getLastHurtByMob())) {
            return owner.getLastHurtByMob();
        }
        if (hound.tickCount - hound.getLastHurtByMobTimestamp() <= DEFENSE_MEMORY
            && inReach(owner, hound.getLastHurtByMob())) {
            return hound.getLastHurtByMob();
        }
        if (owner.tickCount - owner.getLastHurtMobTimestamp() <= DEFENSE_MEMORY
            && owner.getLastHurtMob() instanceof Enemy && inReach(owner, owner.getLastHurtMob())) {
            return owner.getLastHurtMob();
        }
        if (!owner.isInWater() && !hound.isInWater()) {
            return null;
        }
        // Vanilla's axolotl hostile tag includes drowned and both guardian sizes, never passive fish.
        return BoundedEntityQuery.collect(level, Mob.class, owner.getBoundingBox().inflate(8.0D),
                mob -> aquaticHostile(mob) && inReach(owner, mob) && hound.getSensing().hasLineOfSight(mob), 8)
            .stream().min(Comparator.comparingDouble(owner::distanceToSqr)).orElse(null);
    }

    private boolean inReach(final Player owner, final @Nullable LivingEntity target) {
        return target != null && target.level() == owner.level() && target.distanceToSqr(owner) < 100.0D
            && hound.canAttack(target);
    }

    private static boolean aquaticHostile(final LivingEntity target) {
        return target.isInWater() && target.typeHolder().is(EntityTypeTags.AXOLOTL_ALWAYS_HOSTILES);
    }

    private void aidSwimmer(final ServerLevel level, final Player owner, final LivingEntity target) {
        hound.playSound(ModSounds.SEAWOLF_GROWL.get(), 0.8F, 0.85F);
        if (hound.tickCount < nextAid || !hound.isInWater() || !owner.isInWater()
            || !aquaticHostile(target)) {
            return;
        }
        nextAid = hound.tickCount + AID_COOLDOWN;
        owner.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0), hound);
        level.sendParticles(ParticleTypes.BUBBLE, owner.getX(), owner.getY() + 0.5D, owner.getZ(),
            12, 0.3D, 0.3D, 0.3D, 0.03D);
    }

    /** Long-distance catch-up must never force-load terrain, land inside a wall or put a pet in lava. */
    private boolean regroup(final ServerLevel level, final Player owner) {
        final BlockPos origin = owner.blockPosition();
        for (final Direction side : Direction.Plane.HORIZONTAL) {
            for (int dy = -1; dy <= 1; dy++) {
                final BlockPos feet = origin.relative(side, 2).above(dy);
                if (!level.isInWorldBounds(feet) || !level.hasChunksAt(feet.offset(-1, -1, -1), feet.offset(1, 2, 1))) {
                    continue;
                }
                final BlockPos floor = feet.below();
                final var ground = level.getBlockState(floor);
                if (!level.isWaterAt(feet) && (!level.getFluidState(feet).isEmpty()
                    || !ground.isFaceSturdy(level, floor, Direction.UP) || hound.getType().isBlockDangerous(ground))) {
                    continue;
                }
                final Vec3 destination = Vec3.atBottomCenterOf(feet);
                final var bounds = hound.getBoundingBox().move(destination.subtract(hound.position()));
                if (level.getWorldBorder().isWithinBounds(bounds) && level.noCollision(hound, bounds)
                    && level.getBlockStatesIfLoaded(bounds).noneMatch(hound.getType()::isBlockDangerous)) {
                    hound.teleportTo(destination.x, destination.y, destination.z);
                    hound.setDeltaMovement(Vec3.ZERO);
                    hound.resetFallDistance();
                    return true;
                }
            }
        }
        return false;
    }
}
