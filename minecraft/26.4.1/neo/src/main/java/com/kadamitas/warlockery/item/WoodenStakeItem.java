package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.entity.CreatureCombat;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class WoodenStakeItem extends Item {
    public WoodenStakeItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult interactLivingEntity(final ItemStack stack, final Player player,
                                                   final LivingEntity target, final InteractionHand hand) {
        if (target == player || !target.isAlive() || !com.kadamitas.warlockery.block.CoffinRest.isResting(target) || !CreatureCombat.isVampireTarget(target)
            || player.isSpectator() || target instanceof Player victim && !player.canHarmPlayer(victim)) {
            return InteractionResult.PASS;
        }
        if (target.level() instanceof ServerLevel level) {
            // Route through normal combat so invulnerability and server PvP protections still apply.
            if (!target.hurtServer(level, player.damageSources().playerAttack(player), target.getMaxHealth() * 100.0F)) {
                return InteractionResult.FAIL;
            }
            if (!player.hasInfiniteMaterials()) stack.shrink(1);
        }
        return InteractionResult.SUCCESS;
    }
}
