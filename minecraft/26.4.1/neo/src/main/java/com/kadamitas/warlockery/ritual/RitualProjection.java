package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.item.WaystoneState;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/** Only a rite with an optional location offering can be moved away from its power source. */
record RitualProjection(BlockPos destination, @Nullable ItemEntity offering) {
    static Optional<RitualProjection> resolve(
        final ServerLevel level, final BlockPos center, final @Nullable Player caster, final RitualDefinition definition
    ) {
        if (definition.relocatable()) {
            for (final ItemEntity entity : RitualTargets.nearbyItems(level, center)) {
                if (!entity.getItem().is(ModItems.ALL.get("ingredient_waystone_bound").get())) continue;
                final double range = 50.0 * (1 + RitualManager.helpers(level, center, caster));
                return WaystoneState.read(entity.getItem())
                    .filter(marker -> marker.dimension().equals(level.dimension().identifier()))
                    .map(WaystoneState.Location::position)
                    .filter(pos -> center.distSqr(pos) <= range * range)
                    .filter(pos -> MagicBlockProtection.accessible(level, pos, caster))
                    .map(pos -> new RitualProjection(pos, entity));
            }
        }
        return Optional.of(new RitualProjection(center, null));
    }

    void spend() {
        if (offering == null) return;
        final var stack = offering.getItem();
        if (stack.getCount() <= 1) offering.discard();
        else offering.setItem(stack.copyWithCount(stack.getCount() - 1));
    }
}
