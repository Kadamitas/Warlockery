package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.crafting.AltarPowerNetwork;
import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.item.SympatheticVialItem;
import com.kadamitas.warlockery.transformation.SupernaturalForm;
import com.kadamitas.warlockery.transformation.SupernaturalProgression;
import com.kadamitas.warlockery.transformation.SupernaturalState;
import com.kadamitas.warlockery.transformation.WerewolfShape;
import com.mojang.authlib.GameProfile;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import com.kadamitas.warlockery.registry.ModSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringUtil;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import org.jspecify.annotations.Nullable;

public final class MirrorDisguise {
    private static final int POWER = 4_000;
    private static final String LEGACY_NAME = "WarlockeryMirrorMasquerade";
    public static final ResolvableProfile NONE = ResolvableProfile.createUnresolved(Util.NIL_UUID);

    private MirrorDisguise() {}

    /** A reflection copies the visible face, not the wearer's identity or permissions. */
    public static ResolvableProfile appearance(final Player player) {
        final ResolvableProfile disguise = profile(player);
        return disguise == null ? ResolvableProfile.createResolved(player.getGameProfile()) : disguise;
    }

    public static boolean nameOnly(final GameProfile profile) {
        // Minecraft's offline profiles and name-only legacy saves use version 3 UUIDs.
        return (profile.id().version() == 3 || profile.id().equals(Util.NIL_UUID)) && validName(profile.name());
    }

    /** Tracked on the wearer so a late observer receives the same face as nearby players. */
    public interface Wearer {
        ResolvableProfile warlockery$mirrorProfile();
        void warlockery$setMirrorProfile(ResolvableProfile profile);
    }

    public static @Nullable ResolvableProfile profile(final Player player) {
        final var profile = ((Wearer) player).warlockery$mirrorProfile();
        return profile.name().isPresent() ? profile : null;
    }

    public static boolean clear(final Player player) {
        if (profile(player) == null) return false;
        ((Wearer) player).warlockery$setMirrorProfile(NONE);
        return true;
    }

    public static InteractionResult use(final Player player, final ItemStack stack,
                                        final @Nullable SympatheticBinding binding, final BlockPos pos) {
        if (!(stack.getItem() instanceof SympatheticVialItem)) return InteractionResult.PASS;
        if (!(player.level() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        final SupernaturalForm form = SupernaturalState.getForm(player);
        if (form == SupernaturalForm.WEREWOLF && SupernaturalProgression.werewolfShape(player) != WerewolfShape.HUMAN
            || form == SupernaturalForm.VAMPIRE && SupernaturalProgression.batSwarmUntil(player) > level.getGameTime()) {
            return refuse(level, player, "disguise_unavailable");
        }

        // The vial is a key. No binding or item is spent, including when removing a face.
        if (binding == null || binding.targetId().equals(player.getUUID())
            || binding.targetName().equals(player.getGameProfile().name())
            || !"minecraft:player".equals(binding.targetType()) || !validName(binding.targetName())) {
            if (!clear(player)) return refuse(level, player, "disguise_unavailable");
            player.sendOverlayMessage(Component.translatable("message.warlockery.mirror.masquerade_restored")
                .withStyle(ChatFormatting.GRAY));
        } else {
            final var players = level.getServer().getPlayerList();
            final var bound = new GameProfile(binding.targetId(), binding.targetName());
            var target = players.getPlayer(bound.id());
            if (target == null && nameOnly(bound)) target = players.getPlayerByName(bound.name());
            final GameProfile face = target == null ? bound : target.getGameProfile();
            if (!AltarPowerNetwork.consume(level, pos, POWER)) return refuse(level, player, "disguise_power");
            ((Wearer) player).warlockery$setMirrorProfile(ResolvableProfile.createResolved(face));
            player.sendOverlayMessage(Component.translatable("message.warlockery.mirror.masquerade_applied", face.name())
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        smoke(level, player);
        MirrorSounds.play(level, player.position(), ModSounds.MIRROR_SHIFT.get(), SoundSource.NEUTRAL);
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult refuse(final ServerLevel level, final Player player, final String reason) {
        smoke(level, player);
        MirrorSounds.refusal(level, player.position());
        player.sendOverlayMessage(Component.translatable("message.warlockery.mirror." + reason).withStyle(ChatFormatting.RED));
        return InteractionResult.FAIL;
    }

    private static void smoke(final ServerLevel level, final Player player) {
        level.sendParticles(ParticleTypes.SMOKE, player.getX(), player.getY(0.5), player.getZ(), 20, 0.25, 0.5, 0.25, 0.0);
    }

    private static boolean validName(final String name) {
        return !name.isBlank() && !name.equals("?") && StringUtil.isValidPlayerName(name);
    }

    public static ResolvableProfile migrate(final Player player) {
        final var data = WarlockeryEntityData.getIfPresent(player);
        if (data == null) return NONE;
        final String oldName = data.getStringOr(LEGACY_NAME, "");
        if (oldName.isEmpty()) return NONE;
        data.remove(LEGACY_NAME);
        if (player.hasCustomName() && oldName.equals(player.getCustomName().getString())) player.setCustomName(null);
        return validName(oldName) ? ResolvableProfile.createUnresolved(oldName) : NONE;
    }
}
