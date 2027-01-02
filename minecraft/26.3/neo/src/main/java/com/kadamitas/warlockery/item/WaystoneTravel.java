package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.MirrorWorld;
import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Destination checks shared by the small Veil rings and the full passage rites. */
public final class WaystoneTravel {
    private WaystoneTravel() {}

    public static boolean allowsCrossing(final Identifier source, final Identifier destination) {
        return source.equals(destination) || !restricted(source) && !restricted(destination);
    }

    private static boolean restricted(final Identifier id) {
        return id.equals(SpiritWorldRuntime.SPIRIT_WORLD.identifier()) || id.equals(MirrorWorld.DIMENSION.identifier())
            || id.equals(AbyssalBanishment.DIMENSION.identifier());
    }

    public static boolean move(final Entity traveller, final ServerLevel destination, final Vec3 arrival) {
        // A creature may be standing here. Validate terrain separately from entity collisions.
        final AABB bounds = traveller.getBoundingBox().move(arrival.subtract(traveller.position()));
        return destination.getWorldBorder().isWithinBounds(bounds)
            && bounds.minY >= destination.getMinY() && bounds.maxY <= destination.getMaxY() + 1
            && destination.hasChunksAt(BlockPos.containing(bounds.getMinPosition()), BlockPos.containing(bounds.getMaxPosition()))
            && !destination.getBlockCollisions(traveller, bounds).iterator().hasNext()
            && destination.getBlockCollisions(traveller, bounds.move(0, -0.125, 0)).iterator().hasNext()
            && !destination.containsAnyLiquid(bounds)
            && traveller.teleportTo(destination, arrival.x, arrival.y, arrival.z, Set.of(),
                traveller.getYRot(), traveller.getXRot(), true);
    }
}
