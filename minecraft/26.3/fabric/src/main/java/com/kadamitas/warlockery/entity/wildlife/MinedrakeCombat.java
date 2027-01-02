package com.kadamitas.warlockery.entity.wildlife;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;

public final class MinedrakeCombat {
    private static final String LAST_BLAST = "WarlockeryMinedrakeLastBlast";
    private static final ThreadLocal<Boolean> DETONATING = ThreadLocal.withInitial(() -> false);

    private MinedrakeCombat() {
    }

    public static boolean detonate(final Mob minedrake, final ServerLevel level) {
        final CompoundTag data = WarlockeryEntityData.get(minedrake);
        final long gameTime = level.getGameTime();
        if (DETONATING.get() || !blastReady(
            data.contains(LAST_BLAST),
            data.getLongOr(LAST_BLAST, Long.MIN_VALUE),
            gameTime
        )) {
            return false;
        }
        data.putLong(LAST_BLAST, gameTime);
        DETONATING.set(true);
        try {
            level.explode(
                minedrake,
                minedrake.getX(),
                minedrake.getY() + minedrake.getBbHeight() * 0.5,
                minedrake.getZ(),
                BLAST_RADIUS,
                EXPLOSION_INTERACTION
            );
            return true;
        } finally {
            DETONATING.set(false);
        }
    }

    public static final int BULB_WAKE_TICKS = 60;
    public static final int BLAST_COOLDOWN_TICKS = 20;
    public static final float BLAST_RADIUS = 1.75F;
    public static final Level.ExplosionInteraction EXPLOSION_INTERACTION = Level.ExplosionInteraction.NONE;

    public static boolean bulbReady(final int age, final int count, final boolean serverSide) {
        return serverSide && age >= BULB_WAKE_TICKS && count > 0;
    }

    private static boolean blastReady(
        final boolean hasPreviousBlast,
        final long previousBlast,
        final long gameTime
    ) {
        return !hasPreviousBlast || gameTime - previousBlast >= BLAST_COOLDOWN_TICKS;
    }
}
