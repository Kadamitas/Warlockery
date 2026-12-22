package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.Warlockery;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.animal.wolf.WolfVariant;
import net.minecraft.world.entity.animal.wolf.WolfVariants;

/** The player and mob renderers use the same coat atlas for the same wolf variant. */
enum LycanTextures {
    WEREWOLF("werewolf", "lycan/"),
    FERAL("feral_lycan", "lycan/"),
    VILLAGER("lycan_villager", "lycan/villager_");

    private final Identifier pale;
    private final Map<ResourceKey<WolfVariant>, Identifier> coats;

    LycanTextures(final String base, final String prefix) {
        pale = texture(base);
        final Map<ResourceKey<WolfVariant>, Identifier> variants = new HashMap<>();
        for (final ResourceKey<WolfVariant> key : List.of(
            WolfVariants.SPOTTED, WolfVariants.SNOWY, WolfVariants.BLACK, WolfVariants.ASHEN,
            WolfVariants.RUSTY, WolfVariants.WOODS, WolfVariants.CHESTNUT, WolfVariants.STRIPED
        )) {
            variants.put(key, texture(prefix + key.identifier().getPath()));
        }
        coats = Map.copyOf(variants);
    }

    Identifier textureFor(final ResourceKey<WolfVariant> variant) {
        return coats.getOrDefault(variant, pale);
    }

    private static Identifier texture(final String name) {
        return Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "textures/entity/" + name + ".png");
    }
}
