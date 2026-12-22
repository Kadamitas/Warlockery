package com.kadamitas.warlockery.crafting;

import com.kadamitas.warlockery.block.entity.AltarBlockEntity;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;

public final class AltarPowerNetwork {
    public static final int BASE_HORIZONTAL_RANGE = 32;
    static final int MAX_EXTENDERS = 2;
    private static final int MAX_RANGE = altarSearchRange(BASE_HORIZONTAL_RANGE, MAX_EXTENDERS);
    private static final int DOWN_RANGE = 4;
    private static final int UP_RANGE = 6;

    private AltarPowerNetwork() {
    }

    public static int altarSearchRange(final int baseRange, final int nearbyRangeExtenders) {
        if (baseRange < 1 || nearbyRangeExtenders < 0) {
            throw new IllegalArgumentException("Altar search range inputs must be valid");
        }
        return baseRange + Math.clamp(nearbyRangeExtenders, 0, 2) * 8;
    }

    /** Power available after the richest reachable altar has reserved its active ritual costs. */
    public static int available(final ServerLevel level, final BlockPos center) {
        return best(level, center).map(AltarBlockEntity::availablePower).orElse(0);
    }

    public static boolean consume(final ServerLevel level, final BlockPos center, final int amount) {
        return amount <= 0 || best(level, center).filter(altar -> altar.consumePower(amount)).isPresent();
    }

    public static Optional<AltarBlockEntity> best(final ServerLevel level, final BlockPos center) {
        AltarBlockEntity best = null;
        int extendedRange = 0;
        for (final var entry : AltarRangeIndex.snapshot(level).entrySet()) {
            final BlockPos pos = entry.getKey();
            final boolean indexedFocus = entry.getValue().focused();
            final int limit = extendedRange == 0 ? MAX_RANGE : extendedRange;
            if (!AltarRangeIndex.reaches(pos, center, limit, DOWN_RANGE, UP_RANGE, indexedFocus)
                || !level.hasChunkAt(pos)
                || !(level.getBlockEntity(pos) instanceof AltarBlockEntity altar)
                || altar.isRemoved() || !altar.isMultiblockValid()
                || (best != null && altar.availablePower() <= best.availablePower())) {
                continue;
            }
            // Both the index and the live altar must agree on a focus. Only scan for mobs
            // if a stronger candidate actually needs extra reach.
            final boolean focused = indexedFocus && altar.hasRangeFocus();
            if (!AltarRangeIndex.reaches(pos, center, BASE_HORIZONTAL_RANGE, DOWN_RANGE, UP_RANGE, focused)) {
                if (extendedRange == 0) {
                    extendedRange = altarSearchRange(
                        BASE_HORIZONTAL_RANGE, nearbyExtenders(level, center)
                    );
                }
                if (!AltarRangeIndex.reaches(pos, center, extendedRange, DOWN_RANGE, UP_RANGE, focused)) {
                    continue;
                }
            }
            best = altar.powerSource();
        }
        return Optional.ofNullable(best);
    }

    static int nearbyExtenders(final ServerLevel level, final BlockPos center) {
        return BoundedEntityQuery.collect(
            level, Mob.class, new AABB(center).inflate(32.0),
            creature -> creature.isAlive()
                && creature.typeHolder().is(WarlockeryTags.EntityTypes.CAULDRON_RANGE_EXTENDERS),
            MAX_EXTENDERS
        ).size();
    }
}
