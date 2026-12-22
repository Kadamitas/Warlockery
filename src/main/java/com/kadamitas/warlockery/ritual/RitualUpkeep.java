package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.ritual.hex.BlightHex;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/**
 * Progress after the initial ritual has already been paid for. The saved radius and duration
 * include the helpers present at casting. Only loaded ticks at the circle count toward a step.
 */
record RitualUpkeep(BlockPos center, Optional<UUID> caster, Optional<Identifier> sapling, int radius,
                    int duration, boolean blindness, int stage, int delay) {
    static final Codec<RitualUpkeep> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        BlockPos.CODEC.fieldOf("center").forGetter(RitualUpkeep::center),
        UUIDUtil.CODEC.optionalFieldOf("caster").forGetter(RitualUpkeep::caster),
        Identifier.CODEC.optionalFieldOf("sapling").forGetter(RitualUpkeep::sapling),
        Codec.INT.fieldOf("radius").forGetter(RitualUpkeep::radius),
        Codec.INT.fieldOf("duration").forGetter(RitualUpkeep::duration),
        Codec.BOOL.fieldOf("blindness").forGetter(RitualUpkeep::blindness),
        Codec.INT.fieldOf("stage").forGetter(RitualUpkeep::stage),
        Codec.intRange(1, 20).fieldOf("delay").forGetter(RitualUpkeep::delay)
    ).apply(instance, RitualUpkeep::new));

    static void start(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
                      final @Nullable Identifier sapling, final int radius, final int duration,
                      final boolean blindness) {
        final var rite = new RitualUpkeep(center.immutable(), Optional.ofNullable(caster).map(Player::getUUID),
            Optional.ofNullable(sapling), radius, duration, blindness, 0, 1);
        final var next = rite.advance(level, caster);
        if (next != null) RitualSessionData.get(level).continueRite(next);
    }

    @Nullable RitualUpkeep tick(final ServerLevel level) {
        if (!level.isLoaded(center)) return this;
        if (!RitualManager.isCircleCenter(level, center)) return null;
        if (delay > 1) return progress(stage, delay - 1);
        return advance(level, caster.map(level::getPlayerByUUID).orElse(null));
    }

    private @Nullable RitualUpkeep advance(final ServerLevel level, final @Nullable Player player) {
        final int next = stage + 1;
        if (sapling.isPresent()) {
            if (next >= duration || !RitualTerrainRuntime.plantTree(level, center, player, sapling.get(), radius)) {
                return null;
            }
            return progress(next, 20);
        }
        // A familiar must still be present when this shell reaches its target.
        final var wave = new BlightHex(level, center, player, radius, duration, blindness, CurseRites.cat(player));
        return wave.crossShell(next + 3) && next <= 250 ? progress(next, 5) : null;
    }

    private RitualUpkeep progress(final int next, final int ticks) {
        return new RitualUpkeep(center, caster, sapling, radius, duration, blindness, next, ticks);
    }
}
