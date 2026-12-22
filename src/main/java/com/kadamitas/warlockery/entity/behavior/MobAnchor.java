package com.kadamitas.warlockery.entity.behavior;

import java.util.Optional;
import net.minecraft.core.BlockPos;

/** A saved target needs both its block position and its dimension. */
public record MobAnchor(Optional<BlockPos> position, Optional<String> dimension) {
    private static final MobAnchor NONE = new MobAnchor(Optional.empty(), Optional.empty());

    public MobAnchor {
        if (position.isEmpty() || dimension.isEmpty() || dimension.get().isBlank()) {
            position = Optional.empty();
            dimension = Optional.empty();
        } else {
            position = position.map(BlockPos::immutable);
        }
    }

    public static MobAnchor none() {
        return NONE;
    }

    public static MobAnchor at(final BlockPos position, final String dimension) {
        return new MobAnchor(Optional.of(position), Optional.of(dimension));
    }

    public boolean present() {
        return position.isPresent();
    }
}
