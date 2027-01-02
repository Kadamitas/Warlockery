package com.kadamitas.warlockery.brew;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

public final class BrewFortune {
    private static final ThreadLocal<Boolean> REROLLING = ThreadLocal.withInitial(() -> false);

    private BrewFortune() {
    }

    // Reroll with an enchanted copy of the harvesting tool. Never modify the player's inventory.
    public static @Nullable List<ItemStack> reroll(final ServerLevel level, final BlockPos pos, final BlockState state,
                                                   final @Nullable Entity breaker, final @Nullable ItemInstance tool) {
        if (!(breaker instanceof Player player) || !(tool instanceof ItemStack stack)
            || state.hasBlockEntity() || REROLLING.get() || !BrewMarkerState.isActive(player, BrewMarkerKind.FORTUNE)) {
            return null;
        }
        final var enchantments = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        if (EnchantmentHelper.getItemEnchantmentLevel(enchantments.getOrThrow(Enchantments.SILK_TOUCH), stack) > 0) {
            return null;
        }
        final var fortune = enchantments.getOrThrow(Enchantments.FORTUNE);
        final int bonus = BrewMarkerState.strength(player, BrewMarkerKind.FORTUNE) > 2 ? 2 : 1;
        final ItemStack enchanted = stack.isEmpty() ? new ItemStack(Items.STICK) : stack.copy();
        enchanted.enchant(fortune, Math.min(255, EnchantmentHelper.getItemEnchantmentLevel(fortune, stack) + bonus));
        REROLLING.set(true);
        try {
            return Block.getDrops(state, level, pos, null, player, enchanted);
        } finally {
            REROLLING.remove();
        }
    }
}
