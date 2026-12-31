package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import com.kadamitas.warlockery.magic.MagicPath;
import com.kadamitas.warlockery.magic.MagicPathRuntime;
import com.kadamitas.warlockery.magic.MagicPathState;
import com.kadamitas.warlockery.registry.ModItems;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.List;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;

public final class HomewardSlippersItem extends Item {
    private static final String WAYSTONE_TIME = "WarlockerySlipperWaystoneTime";
    private static final String HOME_TIME = "WarlockerySlipperHomeTime";

    // Accept the original localized chants on multilingual servers as well as English.
    private static final List<String> CHANTS = List.of(
        "theres no place like home", "es gibt keinen besseren ort als daheim", "no hay ningún lugar como el hogar",
        "non cè posto come casa", "нет места лучше, чем дом", "无处如家", "無處如家",
        "on nest nulle part aussi bien que chez soi", "我が家が一番", "집만 한 곳은 없다",
        "nie ma jak w domu", "não há lugar como o lar", "ev gibisi yok"
    );

    public HomewardSlippersItem(final Properties properties) {
        super(properties);
    }

    public static void registerCommand(final CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("chant").then(Commands.argument("words", StringArgumentType.greedyString())
            .executes(context -> {
                final var player = context.getSource().getPlayerOrException();
                if (chant(player, StringArgumentType.getString(context, "words"))) return 1;
                player.sendOverlayMessage(Component.translatable("message.warlockery.slippers.unknown_chant"));
                return 0;
            })));
    }

    static boolean matchesChant(final String message) {
        final String words = message.toLowerCase(Locale.ROOT).replace("'", "").replace("’", "");
        return CHANTS.stream().anyMatch(words::startsWith);
    }

    public static boolean chant(final ServerPlayer player, final String message) {
        if (!(player.getItemBySlot(EquipmentSlot.FEET).getItem() instanceof HomewardSlippersItem)
            || player.isSpectator() || !player.isAlive() || SpiritWorldRuntime.isSpiritWorld(player.level())
            || player.level().dimension().equals(AbyssalBanishment.DIMENSION)
            || !matchesChant(message)) {
            return false;
        }
        travel(player);
        return true;
    }

    private static void travel(final ServerPlayer player) {
        final var path = MagicPathState.selected(player).orElse(null);
        final var data = WarlockeryEntityData.get(player);
        final long now = System.currentTimeMillis();
        for (final ItemEntity entity : player.level().getEntitiesOfClass(ItemEntity.class,
            AABB.ofSize(player.position(), 6, 6, 6), item -> item.isAlive()
                && item.getItem().is(ModItems.ALL.get("ingredient_waystone_bound").get()))) {
            final var location = WaystoneState.read(entity.getItem()).orElse(null);
            if (location == null) continue;
            if (cooling(player, data.getLongOr(WAYSTONE_TIME, 0L) + 60_000L - now)) return;
            final int cost = player.level().dimension().identifier().equals(location.dimension()) ? 40 : 80;
            if (!pay(player, path, cost)) return;
            if (MagicPathRuntime.teleportToBoundPosition(player, location.dimension(), location.position())) {
                entity.discard();
                data.putLong(WAYSTONE_TIME, now);
            } else if (!player.hasInfiniteMaterials()) {
                MagicPathState.recharge(player, path, cost);
            }
            return;
        }
        if (!player.hasInfiniteMaterials() && cooling(player, data.getLongOr(HOME_TIME, 0L) + 1_800_000L - now)) return;
        final TeleportTransition home = player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING);
        final int cost = home.newLevel() == player.level() ? 80 : 120;
        if (!pay(player, path, cost)) return;
        if (player.teleport(home) != null) {
            data.putLong(HOME_TIME, now);
        } else if (!player.hasInfiniteMaterials()) {
            MagicPathState.recharge(player, path, cost);
        }
    }

    private static boolean cooling(final ServerPlayer player, final long remaining) {
        if (remaining <= 0) return false;
        player.sendOverlayMessage(Component.translatable("overlay.warlockery.resource.cooldown_short",
            player.getItemBySlot(EquipmentSlot.FEET).getHoverName(), (remaining + 999L) / 1000L));
        return true;
    }

    private static boolean pay(final ServerPlayer player, final MagicPath path, final int amount) {
        if (path == null) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.magic.not_attuned"));
            return false;
        }
        if (player.hasInfiniteMaterials() || MagicPathState.spend(player, path, amount)) return true;
        player.sendOverlayMessage(Component.translatable("message.warlockery.magic.insufficient_reserve",
            path.id(), MagicPathState.reserve(player, path), amount));
        return false;
    }
}
