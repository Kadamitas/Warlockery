package com.kadamitas.warlockery.brew;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;

/** Live cauldron context. A bottled formula never inherits a prior ritual's targets. */
record BrewCast(BlockPos cauldron, GlobalPos destination, boolean waypoint, int covenSize, int pulse, boolean ritualCallback) {
    int maxStrength() {
        return 1 + Math.min(6, covenSize) / 2;
    }
}
