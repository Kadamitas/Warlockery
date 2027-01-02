package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.guard.VillageReputation;
import com.kadamitas.warlockery.magic.BranchDomination;
import java.util.Comparator;
import java.util.EnumSet;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ConversionParams;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/** A cauldron dose starts courtship. The courtship outlasts the original ten-second dose. */
final class BrewCourtship extends Goal {
    private final Mob adult;
    private @Nullable Mob mate;
    private boolean ready;
    private int remaining;

    private BrewCourtship(Mob adult) {
        this.adult = adult;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    static void encourage(ServerLevel level, LivingEntity target) {
        // Many Warlockery creatures inherit Zombie only to reuse the vanilla movement code.
        if (target instanceof ArcaneCreature && target instanceof Zombie) return;
        if (target instanceof Animal animal) {
            if (animal.getAge() >= 0 && !animal.isInLove()) {
                animal.setAge(0);
                animal.setInLove(null);
            }
        } else if ((target instanceof Zombie || target instanceof Villager) && !target.isBaby()) {
            Mob adult = (Mob) target;
            BrewCourtship goal = existing(adult);
            if (goal == null) {
                goal = new BrewCourtship(adult);
                adult.getGoalSelector().addGoal(1, goal);
            }
            if (goal.mate == null) goal.ready = true;
        } else if (target instanceof Player && level.getRandom().nextInt(2) == 0) {
            level.sendParticles(ParticleTypes.HEART, target.getX(), target.getY() + 1, target.getZ(), 16, 0.3, 1, 0.3, 0);
        }
    }

    private static @Nullable BrewCourtship existing(Mob mob) {
        for (var wrapped : mob.getGoalSelector().getAvailableGoals()) {
            if (wrapped.getGoal() instanceof BrewCourtship goal) return goal;
        }
        return null;
    }

    private static boolean available(Mob mob) {
        return mob.isAlive() && (mob instanceof Villager villager ? villager.getAge() == 0 : !mob.isBaby());
    }

    @Override
    public boolean canUse() {
        if (!ready || !available(adult) || !(adult.level() instanceof ServerLevel level)) return false;
        if (adult instanceof Villager && !level.isVillage(adult.blockPosition())
            && VillageReputation.villageAt(level, adult.blockPosition())
                .filter(v -> v.center().distSqr(adult.blockPosition()) <= v.radius() * v.radius()).isEmpty()) return false;
        var area = adult.getBoundingBox().inflate(8, 3, 8);
        Class<? extends Mob> type = adult instanceof Zombie ? Zombie.class : Villager.class;
        Mob nearest = level.getEntitiesOfClass(type, area, candidate -> candidate != adult && candidate.isAlive()
            && !(candidate instanceof ArcaneCreature))
            .stream().min(Comparator.comparingDouble(candidate -> adult.distanceToSqr(candidate))).orElse(null);
        if (nearest == null || !available(nearest)) return false;
        mate = nearest;
        return true;
    }

    @Override
    public void start() {
        remaining = adult instanceof Zombie ? 600 : 300;
        ready = false;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return remaining > 0 && mate != null && available(adult) && available(mate) && adult.level() == mate.level();
    }

    @Override
    public void stop() {
        mate = null;
        remaining = 0;
        adult.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (mate == null || !(adult.level() instanceof ServerLevel level)) return;
        --remaining;
        adult.getLookControl().setLookAt(mate, 10, 30);
        if (adult instanceof Villager && adult.getRandom().nextInt(35) == 0) {
            level.broadcastEntityEvent(adult, (byte) 12);
        }
        if (adult.distanceToSqr(mate) > 2.25) {
            adult.getNavigation().moveTo(mate, adult instanceof Zombie ? 1.4 : 0.25);
        } else if (remaining == 0 && available(adult) && available(mate)) {
            if (adult instanceof Villager first && mate instanceof Villager second) {
                BrewCourtship partner = existing(second);
                if (partner == null || partner.mate == null) return;
                Villager child = first.getBreedOffspring(level, second);
                if (child == null) return;
                child.setAge(-24_000);
                child.snapTo(first.getX(), first.getY(), first.getZ());
                if (level.addFreshEntity(child)) {
                    first.setAge(500);
                    second.setAge(500);
                    level.broadcastEntityEvent(child, (byte) 12);
                }
            } else if (adult instanceof Zombie first && mate instanceof Zombie second) {
                // Each affected zombie can complete its own goal. Modern conversion replaces
                // the parent, so finish a simultaneous reciprocal goal before replacing either.
                BrewCourtship partner = existing(second);
                if (partner != null && partner.mate == first && partner.remaining == 1) {
                    partner.remaining = 0;
                    newborn(level, first);
                }
                newborn(level, second);
                convertParent(first);
                convertParent(second);
            }
        }
    }

    private static void newborn(ServerLevel level, Zombie parent) {
        Zombie baby = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.BREEDING);
        if (baby == null) return;
        baby.setBaby(true);
        baby.snapTo(parent.getX(), parent.getY(), parent.getZ());
        level.addFreshEntity(baby);
        level.sendParticles(ParticleTypes.HEART, parent.getX(), parent.getY() + 1, parent.getZ(), 8, 0.5, 1, 0.5, 0);
    }

    static boolean enthralledBy(Zombie zombie, Entity owner) {
        return CreatureBehaviorState.isOwnedBy(zombie, owner.getUUID())
            || owner instanceof Player player && !(zombie instanceof ArcaneCreature) && BranchDomination.protects(zombie, player);
    }

    // Vanilla conversion carries the Dominate sign's entity tag. Only restore an actual ownership bond.
    static void convertParent(Zombie parent) {
        if (parent instanceof ZombieVillager) return;
        var owner = CreatureBehaviorState.owner(parent);
        parent.convertTo(EntityTypes.ZOMBIE_VILLAGER, ConversionParams.single(parent, true, true), converted -> {
            converted.setHealth(Math.min(parent.getHealth(), converted.getMaxHealth()));
            owner.ifPresent(id -> CreatureBehaviorState.bind(converted, id));
        });
    }
}
