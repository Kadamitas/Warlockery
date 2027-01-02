package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/** Four opening pulses, then irregular volleys. The fourth pulse brings the rain. */
final class RitualStorm implements BooleanSupplier {
    private final ServerLevel level;
    private final BlockPos center;
    private final @Nullable Player caster;
    private final int inner;
    private final int radius;
    private final int stages;
    private int stage;

    private RitualStorm(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
                        final RitualDefinition definition) {
        this.level = level;
        this.center = center.immutable();
        this.caster = caster;
        radius = definition.radius();
        inner = Math.clamp(definition.amplifier(), 0, radius - 1);
        stages = definition.count();
    }

    static boolean begin(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
                         final RitualDefinition definition) {
        final var storm = new RitualStorm(level, center, caster, definition);
        if (storm.getAsBoolean()) RitualPulses.schedule(level, 30, storm);
        return true;
    }

    @Override
    public boolean getAsBoolean() {
        if (!level.isLoaded(center)) return false;
        switch (++stage) {
            case 1, 2 -> strike();
            case 3 -> {
                strike();
                strike();
            }
            case 4 -> {
                final var weather = level.getWeatherData();
                if (!weather.isThundering()) {
                    final int ticks = (300 + level.getRandom().nextInt(600)) * 20;
                    weather.setClearWeatherTime(0);
                    weather.setRainTime(ticks);
                    weather.setThunderTime(ticks);
                    weather.setRaining(true);
                    weather.setThundering(true);
                }
                strike();
            }
            default -> {
                for (int i = 0; i < level.getRandom().nextInt(4); ++i) {
                    strike();
                    if (i > 0) ++stage;
                }
            }
        }
        return stage < stages;
    }

    private int offset() {
        final int spread = radius - inner;
        final int n = level.getRandom().nextInt(2 * spread + 1);
        return n - radius + (n > spread ? 2 * inner : 0);
    }

    private void strike() {
        final var pos = center.offset(offset(), 0, offset());
        if (!MagicBlockProtection.accessible(level, pos, caster)) return;
        final var bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
        if (bolt != null) {
            bolt.setPos(pos.getX(), pos.getY(), pos.getZ());
            if (caster instanceof ServerPlayer player) bolt.setCause(player);
            level.addFreshEntity(bolt);
        }
    }
}
