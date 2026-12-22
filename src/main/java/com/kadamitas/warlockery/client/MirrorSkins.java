package com.kadamitas.warlockery.client;

import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import com.kadamitas.warlockery.block.MirrorDisguise;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.component.ResolvableProfile;

/** Resolve the same face for wearers, reflections and followers without waiting on a network request. */
public final class MirrorSkins {
    // Cache only the choice of lookup key. Minecraft owns the asynchronous texture cache and refreshes.
    private static final LoadingCache<ResolvableProfile, ResolvableProfile> LOOKUPS =
        CacheBuilder.newBuilder().maximumSize(256).build(CacheLoader.from(MirrorSkins::lookupKey));

    private MirrorSkins() {}

    public static PlayerSkin resolve(final ResolvableProfile face) {
        final Minecraft client = Minecraft.getInstance();
        final GameProfile profile = face.partialProfile();
        final var connection = client.getConnection();
        var online = connection == null ? null : connection.getPlayerInfo(profile.id());
        if (online == null && connection != null && MirrorDisguise.nameOnly(profile)) {
            online = connection.getPlayerInfoIgnoreCase(profile.name());
        }
        // Read PlayerInfo on every frame so a join, skin change or completed download is visible.
        // Calling the other player's getSkin here would recurse for two players wearing each other's face.
        if (online != null && online.getProfile().properties().containsKey("textures")) return online.getSkin();

        final PlayerSkin fallback = online == null ? DefaultPlayerSkin.get(profile) : online.getSkin();
        final var request = client.playerSkinRenderCache().lookup(LOOKUPS.getUnchecked(face));
        if (!request.isDone() || request.isCompletedExceptionally()) return fallback;
        return request.getNow(Optional.empty()).map(info -> info.playerSkin()).filter(PlayerSkin::secure).orElse(fallback);
    }

    private static ResolvableProfile lookupKey(final ResolvableProfile face) {
        final GameProfile profile = face.partialProfile();
        // Authenticated snapshots already contain the texture property, including its signature.
        if (profile.properties().get("textures").stream().anyMatch(Property::hasSignature)) return face;
        // An offline-mode UUID has no session-service record. Resolve its name just like a player head.
        return MirrorDisguise.nameOnly(profile)
            ? ResolvableProfile.createUnresolved(profile.name()) : ResolvableProfile.createUnresolved(profile.id());
    }
}
