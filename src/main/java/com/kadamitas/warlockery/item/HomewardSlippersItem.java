package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import com.kadamitas.warlockery.magic.MagicPath;
import com.kadamitas.warlockery.magic.MagicPathRuntime;
import com.kadamitas.warlockery.magic.MagicPathState;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.Locale;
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

    public HomewardSlippersItem(final Properties properties) {
        super(properties);
    }

    public static void chant(final ServerPlayer player, final String message) {
        if (!(player.getItemBySlot(EquipmentSlot.FEET).getItem() instanceof HomewardSlippersItem)
            || player.isSpectator() || !player.isAlive() || SpiritWorldRuntime.isSpiritWorld(player.level())
            || player.level().dimension().equals(AbyssalBanishment.DIMENSION)
            || !message.toLowerCase(Locale.ROOT).replace("'", "").replace("’", "").startsWith("theres no place like home")) {
            return;
        }
        final var path = MagicPathState.selected(player).orElse(null);
        if (path == null) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.magic.not_attuned"));
            return;
        }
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
                entity.getItem().shrink(1);
                if (entity.getItem().isEmpty()) entity.discard();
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
        if (player.teleport(home) != null) data.putLong(HOME_TIME, now);
        else if (!player.hasInfiniteMaterials()) MagicPathState.recharge(player, path, cost);
    }

    private static boolean cooling(final ServerPlayer player, final long remaining) {
        if (remaining <= 0) return false;
        player.sendOverlayMessage(Component.translatable("overlay.warlockery.resource.cooldown_short",
            player.getItemBySlot(EquipmentSlot.FEET).getHoverName(), (remaining + 999L) / 1000L));
        return true;
    }

    private static boolean pay(final ServerPlayer player, final MagicPath path, final int amount) {
        if (player.hasInfiniteMaterials() || MagicPathState.spend(player, path, amount)) return true;
        player.sendOverlayMessage(Component.translatable("message.warlockery.magic.insufficient_reserve",
            path.id(), MagicPathState.reserve(player, path), amount));
        return false;
    }
}
