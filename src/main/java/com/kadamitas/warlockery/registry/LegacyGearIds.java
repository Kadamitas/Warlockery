package com.kadamitas.warlockery.registry;

import com.kadamitas.warlockery.Warlockery;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** Shared by Forge world remapping and the item holder codec, which can run without a world snapshot. */
public final class LegacyGearIds {
    private LegacyGearIds() {}

    public static @Nullable Identifier replacement(final Identifier id) {
        if (!Warlockery.MOD_ID.equals(id.getNamespace())) return null;
        return switch (id.getPath()) {
            case "witchhat" -> Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "warlockhat");
            case "witchrobe" -> Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "warlockrobe");
            default -> null;
        };
    }
}
