package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.goblin.AbstractGoblinMerchantEntity.WorkGesture;
import java.util.Comparator;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

/** A free adult must walk to a captive and work the collar loose without interruption. */
final class GoblinRescue {
    private static final int RADIUS = 12;
    private static final int SCAN_TICKS = 40;
    private static final int CONTACT_TICKS = 60;
    private static final int APPROACH_TICKS = 120;
    private static final double REACH_SQUARED = 1.75 * 1.75;

    // Transient. Fighting, trading, fleeing or unloading interrupts the attempt.
    private @Nullable UUID captive;
    private int lastTick;
    private int walking;
    private int contact;

    static boolean tick(final AbstractGoblinMerchantEntity rescuer, final ServerLevel level) {
        final GoblinRescue rescue = rescuer.rescue();
        if (rescue.captive != null && rescuer.tickCount != rescue.lastTick + 1) rescue.reset();
        if (rescue.captive == null && (rescuer.tickCount + rescuer.getId()) % SCAN_TICKS != 0) return false;
        if (!free(rescuer)) {
            rescue.reset();
            return false;
        }
        rescue.lastTick = rescuer.tickCount;
        return rescue.attempt(rescuer, level);
    }

    private static boolean free(final AbstractGoblinMerchantEntity rescuer) {
        if (rescuer.isBaby() || rescuer.colony().assigned() || !GoblinFamily.calm(rescuer)
            || CreatureBehaviorState.owner(rescuer).isPresent()) return false;
        if (rescuer instanceof GoblinEntity goblin) return !goblin.goblinEnclaveState().patron().bound();
        return rescuer instanceof HobgoblinEntity traveler && !traveler.journeyState().contract().active();
    }

    private static @Nullable AbstractGoblinMerchantEntity notice(final AbstractGoblinMerchantEntity rescuer,
                                                               final ServerLevel level) {
        return BoundedEntityQuery.collect(level, AbstractGoblinMerchantEntity.class,
                rescuer.getBoundingBox().inflate(RADIUS, 6, RADIUS),
                worker -> worker.isAlive() && worker.colony().assigned(), 8).stream()
            .filter(worker -> rescuer.distanceToSqr(worker) <= RADIUS * RADIUS)
            .filter(rescuer.getSensing()::hasLineOfSight)
            .min(Comparator.comparingDouble(rescuer::distanceToSqr)).orElse(null);
    }

    private boolean attempt(final AbstractGoblinMerchantEntity rescuer, final ServerLevel level) {
        if (captive == null) {
            final var nearby = notice(rescuer, level);
            if (nearby == null) return false;
            captive = nearby.getUUID();
            rescuer.interruptMining();
            rescuer.getNavigation().stop();
        }
        if (!(level.getEntity(captive) instanceof AbstractGoblinMerchantEntity worker)
            || !worker.isAlive() || !worker.colony().assigned()
            || !level.getWorldBorder().isWithinBounds(worker.blockPosition())
            || rescuer.distanceToSqr(worker) > RADIUS * RADIUS) {
            return abandon(rescuer);
        }

        rescuer.getLookControl().setLookAt(worker, 30.0F, 30.0F);
        if (rescuer.distanceToSqr(worker) > REACH_SQUARED) {
            contact = 0;
            if (walking >= APPROACH_TICKS) return abandon(rescuer);
            if (walking++ % 20 == 0 && !GoblinDefense.walk(rescuer, level, worker.blockPosition(), .95)) {
                return abandon(rescuer);
            }
            return true;
        }
        if (!rescuer.getSensing().hasLineOfSight(worker)) return abandon(rescuer);
        rescuer.getNavigation().stop();
        if (contact % 10 == 0) rescuer.showWork(WorkGesture.FIT, worker.blockPosition().above());
        if (++contact >= CONTACT_TICKS) {
            worker.colony().release(worker);
            reset();
        }
        return true;
    }

    private boolean abandon(final AbstractGoblinMerchantEntity rescuer) {
        rescuer.getNavigation().stop();
        reset();
        return false;
    }

    private void reset() {
        captive = null;
        walking = 0;
        contact = 0;
    }
}
