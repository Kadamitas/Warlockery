package com.kadamitas.warlockery.block.entity;

import net.minecraft.world.level.block.entity.BlockEntity;

/** A cached capability can survive both a chunk unload and replacement by the same kind of machine. */
final class MachineOwnership {
    private MachineOwnership() {}

    static boolean isCurrent(final BlockEntity machine) {
        final var level = machine.getLevel();
        final var pos = machine.getBlockPos();
        if (machine.isRemoved() || level == null) return false;
        final var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk != null && chunk.getBlockEntities().get(pos) == machine;
    }
}
