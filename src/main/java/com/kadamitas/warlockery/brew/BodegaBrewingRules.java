package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.entity.EntityPresence;
import com.kadamitas.warlockery.registry.ModEntities;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;

public final class BodegaBrewingRules {
    private static final Map<Identifier, String> REQUIRED_FAMILIARS = Map.of(
        Identifier.fromNamespaceAndPath("warlockery", "kettle_brew_bodega"), "owl",
        Identifier.fromNamespaceAndPath("warlockery", "kettle_ingredient_brew_hitchcock"), "owl",
        Identifier.fromNamespaceAndPath("warlockery", "kettle_brew_cursed_leaping"), "familiar_cat",
        Identifier.fromNamespaceAndPath("warlockery", "kettle_ingredient_brew_hexed_leaping"), "familiar_cat",
        Identifier.fromNamespaceAndPath("warlockery", "kettle_brew_frogs_tongue"), "toad"
    );

    private BodegaBrewingRules() {
    }

    public static boolean allows(
        final ServerLevel level,
        final BlockPos pos,
        final Identifier recipe,
        final Optional<UUID> brewer
    ) {
        return requiredFamiliar(recipe)
            .map(id -> brewer.filter(owner -> hasBoundFamiliar(level, pos, id, owner)).isPresent())
            .orElse(true);
    }

    public static boolean hasBoundFamiliar(
        final ServerLevel level,
        final BlockPos pos,
        final String id,
        final UUID brewer
    ) {
        return EntityPresence.hasActiveFamiliar(level, brewer, ModEntities.ALL.get(id).get());
    }

    static boolean ownedByBrewer(final boolean alive, final Optional<UUID> owner, final UUID brewer) {
        return alive && owner.filter(brewer::equals).isPresent();
    }

    static boolean requiresFamiliar(final Identifier recipe) {
        return REQUIRED_FAMILIARS.containsKey(recipe);
    }

    static Optional<String> requiredFamiliar(final Identifier recipe) {
        return Optional.ofNullable(REQUIRED_FAMILIARS.get(recipe));
    }

    static boolean ready(final boolean required, final boolean familiarPresent) {
        return !required || familiarPresent;
    }
}
