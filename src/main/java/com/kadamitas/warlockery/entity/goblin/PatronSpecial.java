package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.entity.boss.BossAction;
import com.kadamitas.warlockery.entity.boss.BossMove;
import com.kadamitas.warlockery.entity.boss.BossTell;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The statue duel and hostile merchants use the same four commitments. Only the host
 * runtime can choose a target, interrupt work, or start a special between ordinary attacks. */
final class PatronSpecial {
    private static final double SLAM_RANGE = 8;
    private static final double SLAM_WIDTH = 1.15;
    private static final double SWEEP_RANGE = 3.8;
    private static final double SWEEP_ANGLE = 80;
    private static final double FAN_RANGE = 6;
    private static final double DEADEYE_RANGE = 16;
    private int nextSpecial;
    private BossMove last = BossMove.NONE;

    boolean begin(final GoblinPatronEntity patron, final ServerLevel level, final LivingEntity target) {
        if (patron.tickCount < nextSpecial || !eligible(patron, target)) return false;
        final boolean hammer = patron.creatureKind() == CreatureKind.FORGEWARDEN;
        final Vec3 delta = target.position().subtract(patron.position());
        final double range = delta.horizontalDistance();
        if (Math.abs(delta.y) > 1.5 || range > (hammer ? SLAM_RANGE : DEADEYE_RANGE)
            || !patron.hasLineOfSight(target)) return false;

        // Alternate the pair's commitments. The second patron winds up while the first
        // is recovering so a player never needs to guess which footprint resolves first.
        if (patron.isStatueSummon() && BoundedEntityQuery.any(level, GoblinPatronEntity.class,
            patron.getBoundingBox().inflate(16), other -> other != patron && other.isAlive()
                && other.isStatueSummon() && other.creatureKind() != patron.creatureKind()
                && other.bossAction().active() && !other.bossAction().recovering())) {
            nextSpecial = patron.tickCount + 5;
            return false;
        }

        final BossMove move;
        if (hammer) {
            move = range <= SWEEP_RANGE && last != BossMove.FORGE_SWEEP
                ? BossMove.FORGE_SWEEP : BossMove.FORGE_SLAM;
        } else {
            move = range <= FAN_RANGE && last != BossMove.BROKER_FAN
                ? BossMove.BROKER_FAN : BossMove.BROKER_DEADEYE;
        }
        final BossAction action = patron.bossAction();
        if (!action.start(move, target)) return false;
        patron.getNavigation().stop();
        action.faceTarget();
        last = move;
        final int gap = switch (GoblinPatronRules.phase(patron.getHealth(), patron.getMaxHealth())) {
            case PHASE_ONE -> 44;
            case PHASE_TWO -> 34;
            case PHASE_THREE -> 24;
        };
        nextSpecial = patron.tickCount + move.total() + gap;
        BossTell.sound(level, patron, hammer ? SoundEvents.ANVIL_LAND : SoundEvents.AMETHYST_BLOCK_CHIME,
            move == BossMove.FORGE_SWEEP || move == BossMove.BROKER_FAN ? 1.35F : 0.75F);
        outline(level, action);
        return true;
    }

    boolean advance(final GoblinPatronEntity patron, final ServerLevel level) {
        final BossAction action = patron.bossAction();
        if (!action.active()) return false;
        final int age = action.age();
        action.tick();
        if (!action.active() || action.age() == age) return true;
        patron.getNavigation().stop();
        action.faceTarget();
        if (action.age() > action.move().windup()) return true;
        if (action.targetId() == null || !(level.getEntity(action.targetId()) instanceof LivingEntity focus)
            || !eligible(patron, focus) || patron.position().distanceToSqr(action.origin()) > 4) {
            action.cancel();
            return true;
        }
        if (action.released()) {
            if (patron.creatureKind() == CreatureKind.STONEBROKER) {
                if (patron.hasLineOfSight(focus)) StonebrokerArchery.release(level, patron, action, focus);
                return true;
            }
            impact(level, patron, action);
            hit(level, patron, action, focus);
            // The summoned pair is hostile to the whole party. A merchant duel only
            // threatens the confirmed challenger, never another player at the counter.
            if (patron.isStatueSummon()) {
                final AABB area = AABB.ofSize(action.origin(), 18, 5, 18);
                for (final Player player : BoundedEntityQuery.collect(level, Player.class, area,
                    other -> other != focus && eligible(patron, other), GoblinPatronRules.MAX_SURGE_INSPECTIONS)) {
                    hit(level, patron, action, player);
                }
            }
        } else if (action.age() % 7 == 0) {
            outline(level, action);
        }
        return true;
    }

    static boolean eligible(final GoblinPatronEntity patron, final LivingEntity target) {
        return target.isAlive() && target.level() == patron.level() && !target.isSpectator()
            && !target.isSleeping() && !patron.isAlliedTo(target) && patron.canAttack(target);
    }

    private static void outline(final ServerLevel level, final BossAction action) {
        switch (action.move()) {
            case FORGE_SLAM -> BossTell.lane(level, ParticleTypes.FLAME,
                action.origin(), action.direction(), SLAM_RANGE, SLAM_WIDTH);
            case FORGE_SWEEP -> BossTell.arc(level, ParticleTypes.FLAME,
                action.origin(), action.direction(), SWEEP_RANGE, SWEEP_ANGLE);
            case BROKER_DEADEYE, BROKER_FAN -> StonebrokerArchery.mark(level, action);
            default -> {}
        }
    }

    private static void impact(final ServerLevel level, final GoblinPatronEntity patron, final BossAction action) {
        switch (action.move()) {
            case FORGE_SLAM -> {
                BossTell.sound(level, patron, SoundEvents.IRON_GOLEM_ATTACK, 0.65F);
                BossTell.line(level, ParticleTypes.LAVA, action.origin(),
                    action.origin().add(action.direction().scale(SLAM_RANGE)));
            }
            case FORGE_SWEEP -> {
                BossTell.sound(level, patron, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7F);
                BossTell.arc(level, ParticleTypes.CRIT, action.origin().add(0, 0.7, 0),
                    action.direction(), SWEEP_RANGE, SWEEP_ANGLE);
            }
            default -> {}
        }
    }

    private static void hit(final ServerLevel level, final GoblinPatronEntity patron,
                            final BossAction action, final LivingEntity victim) {
        final Vec3 feet = victim.position();
        if (Math.abs(feet.y - action.origin().y) > 1.5) return;
        final float damage = switch (action.move()) {
            case FORGE_SLAM -> action.inLane(feet, SLAM_RANGE, SLAM_WIDTH) ? 13 : 0;
            case FORGE_SWEEP -> action.inArc(feet, SWEEP_RANGE, SWEEP_ANGLE) ? 9 : 0;
            default -> 0;
        };
        if (damage == 0 || !patron.hasLineOfSight(victim)) return;
        final var source = patron.damageSources().mobAttack(patron);
        if (!victim.hurtServer(level, source, damage)) return;
        switch (action.move()) {
            case FORGE_SLAM -> victim.igniteForSeconds(2);
            case FORGE_SWEEP -> victim.knockback(0.92,
                action.origin().x - feet.x, action.origin().z - feet.z, source, damage);
            default -> {}
        }
    }
}
