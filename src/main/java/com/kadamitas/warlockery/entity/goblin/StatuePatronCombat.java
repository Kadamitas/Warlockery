package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronRules.Action;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Statue summons fight as a pair. Other patrons retain their merchant and accord behavior. */
final class StatuePatronCombat {
    static final double BOW_RANGE_SQUARED = 30 * 30;
    private static final int HAMMER_TELL = 6;
    private int attackDelay = 11;
    private int hammerTarget;
    private Vec3 hammerAim = Vec3.ZERO;
    private int lastTeleport;
    private Action ordinary = Action.IDLE;

    Action presentation() {
        return ordinary;
    }

    private static double partnerDistance(final GoblinPatronEntity patron, final ServerLevel level) {
        return level.getEntitiesOfClass(GoblinPatronEntity.class, patron.getBoundingBox().inflate(16),
            other -> other.creatureKind() != patron.creatureKind() && other.isAlive())
            .stream().mapToDouble(patron::distanceToSqr).min().orElse(Double.POSITIVE_INFINITY);
    }

    float damage(final GoblinPatronEntity patron, final ServerLevel level, final float incoming) {
        final double distance = partnerDistance(patron, level);
        if (distance <= 9) return 0;
        return Math.min(15, incoming * GoblinPatronRules.pairedDamageMultiplier(distance));
    }

    boolean strike(final GoblinPatronEntity patron, final ServerLevel level, final Entity victim) {
        if (patron.creatureKind() != CreatureKind.FORGEWARDEN) return false;
        final double d = partnerDistance(patron, level);
        final int force = d <= 9 ? 20 : d <= 36 ? 15 : d <= 81 ? 10 : d <= 256 ? 6 : 4;
        final double lift = d <= 9 ? 1.0 : d <= 36 ? 0.8 : d <= 81 ? 0.5 : d <= 256 ? 0.2 : 0;
        final int hit = 6 + patron.getRandom().nextInt(force);
        final boolean hurt = victim.hurtServer(level, patron.damageSources().mobAttack(patron), hit);
        if (hurt) victim.push(0, 0.5 + lift, 0);
        patron.playSound(SoundEvents.IRON_GOLEM_ATTACK, 1, 1);
        return hurt;
    }

    private static boolean inHammerReach(final GoblinPatronEntity patron, final LivingEntity target) {
        return patron.distanceToSqr(target) <= Math.pow(patron.getBbWidth() * 2, 2) + target.getBbWidth()
            && patron.hasLineOfSight(target);
    }

    // A dodge leaves a full swing and recovery. Never transfer a committed blow to a new target.
    private void finishHammer(final GoblinPatronEntity patron, final ServerLevel level) {
        patron.aimWeapon(hammerAim);
        if (--attackDelay > 0) {
            ordinary = Action.HAMMER_COMMIT;
            return;
        }
        attackDelay = 20;
        patron.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
        final LivingEntity target = patron.getTarget();
        if (target == null || target.getId() != hammerTarget || !PatronSpecial.eligible(patron, target)
            || !inHammerReach(patron, target)) return;
        final Vec3 delta = target.position().subtract(patron.position());
        if (delta.x * hammerAim.x + delta.z * hammerAim.z >= 0) patron.doHurtTarget(level, target);
    }

    void tick(final GoblinPatronEntity patron, final ServerLevel level) {
        final boolean archer = patron.creatureKind() == CreatureKind.STONEBROKER;
        if (patron.tickCount % 20 == 0) patron.heal(archer ? 1 : 2);
        patron.bossEvent().setProgress(patron.getHealth() / patron.getMaxHealth());
        patron.bossEvent().setVisible(true);
        final boolean windingUp = ordinary != Action.IDLE;
        final boolean swinging = ordinary == Action.HAMMER_COMMIT;
        ordinary = Action.IDLE;
        if (patron.special().advance(patron, level)) return;
        if (swinging) {
            finishHammer(patron, level);
            return;
        }
        LivingEntity target = patron.getTarget();
        if (target == null || !PatronSpecial.eligible(patron, target) || patron.distanceToSqr(target) > 2500) {
            target = level.getNearestPlayer(patron.getX(), patron.getY(), patron.getZ(), 50,
                candidate -> candidate instanceof Player player && PatronSpecial.eligible(patron, player));
            patron.setTarget(target);
            attackDelay = archer ? GoblinPatronRules.VOLLEY_TELL_TICKS + 1 : HAMMER_TELL + 1;
        }
        if (target == null) return;
        if (!windingUp && patron.special().begin(patron, level, target)) {
            attackDelay = archer ? GoblinPatronRules.VOLLEY_TELL_TICKS + 9 : 10;
            return;
        }
        final var navigation = patron.getNavigation();
        if (!windingUp && navigation.isDone() && patron.distanceToSqr(target) > (archer ? BOW_RANGE_SQUARED : 100)
            && patron.tickCount - lastTeleport > (archer ? 300 : 200)) {
            lastTeleport = patron.tickCount;
            final Vec3 direction = new Vec3(patron.getX() - target.getX(),
                patron.getY() + patron.getBbHeight() / 2 - target.getY() + target.getEyeHeight(),
                patron.getZ() - target.getZ()).normalize();
            final var rng = patron.getRandom();
            patron.randomTeleport(patron.getX() + rng.nextDouble() * 8 - 4 - direction.x * 16,
                patron.getY() + rng.nextInt(16) - 8 - direction.y * 16,
                patron.getZ() + rng.nextDouble() * 8 - 4 - direction.z * 16, true,
                com.kadamitas.warlockery.util.BlockSupport.NO_ADDITIONAL_TELEPORT_AVOIDANCE);
        }
        patron.getLookControl().setLookAt(target, 30, 30);
        if (!archer) {
            if (!inHammerReach(patron, target)) {
                if (navigation.isDone() || patron.tickCount % 5 == 0) navigation.moveTo(target, 1);
                attackDelay = Math.max(HAMMER_TELL + 1, attackDelay - 1);
                return;
            }
            patron.holdCombatPosition();
            if (--attackDelay <= HAMMER_TELL) {
                hammerTarget = target.getId();
                hammerAim = target.getEyePosition().subtract(patron.getEyePosition());
                if (hammerAim.horizontalDistanceSqr() < 1.0E-4D) {
                    hammerAim = Vec3.directionFromRotation(0, patron.getYRot());
                }
                patron.aimWeapon(hammerAim);
                ordinary = Action.HAMMER_COMMIT;
            }
            return;
        }
        final double d = patron.distanceToSqr(target);
        final int draw = GoblinPatronRules.VOLLEY_TELL_TICKS;
        if (!patron.hasLineOfSight(target) || d > BOW_RANGE_SQUARED) {
            attackDelay = Math.max(draw + 1, attackDelay - 1);
            if (navigation.isDone() || patron.tickCount % 10 == 0) navigation.moveTo(target, 1);
        } else if (--attackDelay <= 0) {
            patron.aimBow(target);
            StonebrokerArchery.shoot(level, patron, target);
            attackDelay = (int) (40 + Math.sqrt(d) * 40 / 30);
        } else if (attackDelay <= draw) {
            patron.aimBow(target);
            ordinary = Action.LEDGER_VOLLEY;
        } else if (d >= GoblinPatronRules.SHIFT_MIN_DISTANCE * GoblinPatronRules.SHIFT_MIN_DISTANCE) {
            patron.aimBow(target);
        } else if (attackDelay == draw + 8 || patron.tickCount % 10 == 0) {
            GoblinPatronRuntime.positionArcher(patron, level, target);
        }
    }
}
