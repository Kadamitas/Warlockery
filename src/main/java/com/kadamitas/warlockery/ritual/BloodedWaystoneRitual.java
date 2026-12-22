package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.block.StatueWardData;
import com.kadamitas.warlockery.block.fetish.FetishRuntime;
import com.kadamitas.warlockery.brew.BrewMarkerState;
import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import com.kadamitas.warlockery.item.AbyssalBanishment;
import com.kadamitas.warlockery.item.DollItem;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.item.WaystoneState;
import com.kadamitas.warlockery.magic.MagicPathRuntime;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.transformation.SupernaturalProgressionRuntime;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class BloodedWaystoneRitual {
    static final String TARGET = "warlockery:ingredient_waystone_creature_bound";
    private static final String BLOODED_STONE = "ingredient_waystone_creature_bound";
    private static final String VIAL = "sympathetic_vial";

    private BloodedWaystoneRitual() {}

    private static Optional<ItemEntity> imprint(final ServerLevel level, final BlockPos center, final String item) {
        return RitualTargets.nearbyItems(level, center).stream()
            .filter(entity -> entity.getItem().is(ModItems.ALL.get(item).get()))
            .filter(entity -> SympatheticBinding.read(entity.getItem()).isPresent())
            .findFirst();
    }

    static Optional<ItemEntity> positionStone(final ServerLevel level, final BlockPos center) {
        return RitualTargets.nearbyItems(level, center).stream()
            .filter(entity -> entity.getItem().is(ModItems.ALL.get("ingredient_waystone_bound").get()))
            .filter(entity -> WaystoneState.read(entity.getItem()).isPresent())
            .findFirst();
    }

    static boolean hasOffering(final ServerLevel level, final BlockPos center) {
        return imprint(level, center, BLOODED_STONE).map(item -> resolve(level, item)).isPresent();
    }

    static boolean hasVial(final ServerLevel level, final BlockPos center) {
        return imprint(level, center, VIAL).map(item -> resolve(level, item)).isPresent();
    }

    static boolean summon(final ServerLevel level, final BlockPos center, final @Nullable Player caster) {
        final ItemEntity vial = imprint(level, center, VIAL).orElse(null);
        if (vial == null) {
            return false;
        }
        final LivingEntity target = resolve(level, vial);
        if (target == null || !(target.level() instanceof ServerLevel source) || restricted(source) || restricted(level)
            || SupernaturalProgressionRuntime.protectedByHunterArmor(target)
            || StatueWardData.get(source).protectsHex(target.blockPosition())
            || FetishRuntime.protects(target) || DollItem.tryBlockHex(target, caster, 1)
            || BrewMarkerState.inhibitsTeleport(target, 3)) {
            return false;
        }
        if (!move(target, level, Vec3.atLowerCornerOf(center))) {
            return false;
        }
        spend(vial);
        return true;
    }

    static boolean cast(final ServerLevel level, final BlockPos center, final @Nullable Player caster) {
        final ItemEntity offering = imprint(level, center, BLOODED_STONE).orElse(null);
        if (offering == null) {
            return false;
        }
        final LivingEntity target = resolve(level, offering);
        return target != null && target.level() instanceof ServerLevel destination && !FetishRuntime.protects(target)
            && travel(level, center, caster, offering, destination, target.position(), target);
    }

    static boolean toPosition(final ServerLevel level, final BlockPos center, final @Nullable Player caster) {
        final ItemEntity offering = positionStone(level, center).orElse(null);
        if (offering == null) {
            return false;
        }
        final WaystoneState.Location binding = WaystoneState.read(offering.getItem()).orElseThrow();
        final ServerLevel destination = level.getServer().getLevel(
            ResourceKey.create(Registries.DIMENSION, binding.dimension()));
        return destination != null && travel(level, center, caster, offering, destination,
            Vec3.atLowerCornerOf(binding.position()), null);
    }

    private static @Nullable LivingEntity resolve(final ServerLevel level, final ItemEntity offering) {
        return SympatheticBinding.read(offering.getItem())
            .flatMap(binding -> binding.resolve(level.getServer()))
            .filter(entity -> entity.isAlive() && !entity.isSpectator()).orElse(null);
    }

    private static boolean travel(
        final ServerLevel level, final BlockPos center, final @Nullable Player caster, final ItemEntity offering,
        final ServerLevel destination, final Vec3 arrival, final @Nullable LivingEntity target
    ) {
        if (destination != level && (caster == null || !MagicPathRuntime.hasOtherwhere(caster)
            || restricted(level) || restricted(destination))) {
            return false;
        }
        final BlockPos anchor = BlockPos.containing(arrival);
        if (!destination.isInWorldBounds(anchor) || !destination.getWorldBorder().isWithinBounds(anchor)) {
            return false;
        }
        if (target == null) {
            destination.getChunkAt(anchor);
        }
        boolean moved = false;
        for (final Entity traveller : level.getEntitiesOfClass(Entity.class, new AABB(center).inflate(3))) {
            if (traveller == offering || traveller == target || !traveller.isAlive() || traveller.isSpectator()
                || traveller.distanceToSqr(center.getX(), center.getY(), center.getZ()) >= 9.0
                || traveller instanceof LivingEntity living
                    && (FetishRuntime.protects(living) || BrewMarkerState.inhibitsTeleport(living, 1))
                || traveller instanceof Player player && destination != level && !MagicPathRuntime.hasOtherwhere(player)) {
                continue;
            }
            if (target != null) {
                moved |= move(traveller, destination, arrival);
            } else {
                // Each traveller lands independently within three blocks along both axes.
                // Try the rest of the square if terrain obstructs the first landing.
                final int start = level.getRandom().nextInt(49);
                for (int i = 0; i < 49; i++) {
                    final int offset = (start + i) % 49;
                    if (move(traveller, destination, arrival.add(offset % 7 - 3, 0, offset / 7 - 3))) {
                        moved = true;
                        break;
                    }
                }
            }
        }
        if (moved) {
            spend(offering);
        }
        return moved;
    }

    private static boolean move(final Entity traveller, final ServerLevel destination, final Vec3 arrival) {
        // A creature can occupy the destination. Check terrain separately from entity collisions.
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

    private static void spend(final ItemEntity offering) {
        if (offering.getItem().getCount() == 1) {
            offering.discard();
        } else {
            offering.setItem(offering.getItem().copyWithCount(offering.getItem().getCount() - 1));
        }
    }

    private static boolean restricted(final ServerLevel level) {
        return SpiritWorldRuntime.isSpiritWorld(level) || level.dimension().equals(AbyssalBanishment.DIMENSION);
    }
}
