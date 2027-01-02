package com.kadamitas.warlockery.brew;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;

final class BrewInheritance {
    private static final String SELECTED_SLOT = "selected_slot";
    private static final String CAPTURED = "drops_captured";

    private BrewInheritance() {
    }

    static void snapshot(final LivingEntity target) {
        if (!(target instanceof Player player) || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        if (BrewMarkerState.isActive(player, BrewMarkerKind.KEEP_EFFECTS)) {
            final int strength = BrewMarkerState.strength(player, BrewMarkerKind.KEEP_EFFECTS);
            BrewMarkerState.storeEffects(player, player.getActiveEffects().stream()
                .filter(effect -> !BrewDispelRuntime.harmful(effect) && effect.getAmplifier() <= strength)
                .toList());
        }
        if (BrewMarkerState.isActive(player, BrewMarkerKind.KEEP_INVENTORY)
            && !level.getGameRules().get(GameRules.KEEP_INVENTORY)) {
            final var inventory = player.getInventory();
            final var marker = BrewMarkerState.data(player, BrewMarkerKind.KEEP_INVENTORY).orElseThrow();
            marker.putInt(SELECTED_SLOT, inventory.getSelectedSlot());
            marker.remove(CAPTURED);
            BrewMarkerState.storeItems(player, IntStream.range(0, inventory.getContainerSize())
                .mapToObj(slot -> inventory.getItem(slot).copy()).toList());
        }
    }

    static void capture(final LivingEntity target, final Collection<ItemEntity> drops) {
        if (!(target instanceof Player player) || !(player.level() instanceof ServerLevel level)
            || !BrewMarkerState.isActive(player, BrewMarkerKind.KEEP_INVENTORY)
            || level.getGameRules().get(GameRules.KEEP_INVENTORY) || drops.isEmpty()) {
            return;
        }
        // Keep slot positions without recreating items removed by another death handler.
        final List<ItemStack> snapshot = new ArrayList<>(BrewMarkerState.savedItems(player));
        for (int slot = 0; slot < snapshot.size(); slot++) {
            final ItemStack original = snapshot.get(slot);
            if (original.isEmpty()) {
                continue;
            }
            final var match = drops.stream().filter(drop -> ItemStack.matches(drop.getItem(), original)).findFirst();
            if (match.isPresent()) {
                drops.remove(match.orElseThrow());
            } else {
                snapshot.set(slot, ItemStack.EMPTY);
            }
        }
        BrewMarkerState.storeItems(player, snapshot);
        BrewMarkerState.data(player, BrewMarkerKind.KEEP_INVENTORY).orElseThrow().putBoolean(CAPTURED, true);
    }

    static void restore(final Player original, final Player player) {
        BrewMarkerState.copyAfterDeath(original, player);
        BrewMarkerState.savedEffects(original).stream().map(MobEffectInstance::new).forEach(player::addEffect);
        final var marker = BrewMarkerState.data(original, BrewMarkerKind.KEEP_INVENTORY).orElse(null);
        if (marker == null || !marker.getBooleanOr(CAPTURED, false) || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        final var inventory = player.getInventory();
        final List<ItemStack> saved = BrewMarkerState.savedItems(original);
        for (int slot = 0; slot < saved.size(); slot++) {
            final ItemStack stack = saved.get(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (slot < inventory.getContainerSize() && inventory.getItem(slot).isEmpty()) {
                inventory.setItem(slot, stack);
            } else {
                inventory.add(stack);
                if (!stack.isEmpty()) {
                    player.spawnAtLocation(level, stack, 0.25F);
                }
            }
        }
        inventory.setSelectedSlot(marker.getIntOr(SELECTED_SLOT, inventory.getSelectedSlot()));
        inventory.setChanged();
        marker.remove(CAPTURED);
    }
}
