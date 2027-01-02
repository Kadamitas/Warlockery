package com.kadamitas.warlockery.entity.behavior;

import com.kadamitas.warlockery.block.fetish.FetishRuntime;
import com.kadamitas.warlockery.brew.BrewMarkerState;
import com.kadamitas.warlockery.item.SympatheticBinding;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Same-world travel for a bound Simian with no parcel. The recipient stays where it is. */
final class StormSimianTravel {
    private StormSimianTravel() {}

    static boolean toCreature(final ServerLevel level, final Player owner, final Mob simian, final ItemStack stone) {
        // Look up the live recipient in this level only. A lost binding must not fall back to old coordinates.
        final var binding = SympatheticBinding.read(stone).orElse(null);
        if (binding == null || !(level.getEntity(binding.targetId()) instanceof LivingEntity target)
            || !binding.targets(target) || target == owner || target == simian || !target.isAlive()
            || target.isRemoved() || target.isSpectator() || target.isInvisibleTo(owner)
            || target instanceof ServerPlayer player && level.getServer().getPlayerList().getPlayer(player.getUUID()) != player
            || !level.isLoaded(target.blockPosition()) || !level.getWorldBorder().isWithinBounds(target.blockPosition())
            || !canTravel(owner, level) || !canTravel(simian, level) || FetishRuntime.protects(target)) return false;

        // Reserve two distinct, supported footprints before moving either traveller.
        final var people = landings(level, owner, target);
        if (people.isEmpty()) return false;
        final var companions = landings(level, simian, target);
        for (final var person : people) {
            for (final var companion : companions) {
                if (person.bounds().intersects(companion.bounds())) continue;
                final var origin = simian.position();
                final var velocity = simian.getDeltaMovement();
                if (!companion.move(level, simian)) return false;
                if (!person.move(level, owner)) {
                    simian.snapTo(origin);
                    simian.setDeltaMovement(velocity);
                    return false;
                }
                simian.getNavigation().stop();
                simian.resetFallDistance();
                owner.resetFallDistance();
                return true;
            }
        }
        return false;
    }

    private static boolean canTravel(final LivingEntity traveller, final ServerLevel level) {
        return traveller.level() == level && traveller.isAlive() && !traveller.isRemoved() && !traveller.isSpectator()
            && !traveller.isPassenger() && !traveller.isVehicle() && !traveller.isSleeping()
            && !BrewMarkerState.inhibitsTeleport(traveller, 1) && !FetishRuntime.protects(traveller);
    }

    private static List<Landing> landings(final ServerLevel level, final LivingEntity traveller, final LivingEntity target) {
        final var center = target.blockPosition();
        final var type = traveller.getType();
        final var options = new ArrayList<Landing>();
        for (final var pos : BlockPos.withinBoxByManhattanDistance(center, 2, 1, 2)) {
            if (!level.isInWorldBounds(pos) || !level.isInWorldBounds(pos.above())
                || !level.hasChunksAt(pos.offset(-1, -1, -1), pos.offset(1, 2, 1))
                || !level.getFluidState(pos).isEmpty()) continue;
            final var spot = DismountHelper.findSafeDismountLocation(type, level, pos, true);
            if (spot == null || type.isBlockDangerous(level.getBlockState(pos.above()))) continue;
            final var bounds = type.getDimensions().makeBoundingBox(spot);
            // A recipient may have just moved between sections. Always reserve its actual footprint.
            if (bounds.intersects(target.getBoundingBox()) || level.containsAnyLiquid(bounds) || !level.noCollision(traveller, bounds)
                || !level.getEntitiesOfClass(LivingEntity.class, bounds, entity -> entity.isAlive() && !entity.isSpectator()).isEmpty()) {
                continue;
            }
            options.add(new Landing(spot, bounds));
        }
        return options;
    }

    private record Landing(Vec3 position, AABB bounds) {
        boolean move(final ServerLevel level, final LivingEntity traveller) {
            return traveller.teleportTo(level, position.x, position.y, position.z, Set.of(),
                traveller.getYRot(), traveller.getXRot(), true);
        }
    }
}
