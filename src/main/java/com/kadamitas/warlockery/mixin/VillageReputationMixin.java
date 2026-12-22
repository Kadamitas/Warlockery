package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.entity.guard.VillageGuardEntity;
import com.kadamitas.warlockery.entity.guard.VillageReputation;
import com.kadamitas.warlockery.entity.lycan.WerewolfHunterEntity;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.trading.MerchantOffer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Villager.class)
abstract class VillageReputationMixin {
    @Unique private @Nullable UUID warlockery$lastTrader;
    @Unique private int warlockery$tradeDelay;

    @Inject(method = "setLastHurtByMob", at = @At("HEAD"))
    private void warlockery$rememberAggressor(@Nullable LivingEntity attacker, CallbackInfo callback) {
        Villager villager = (Villager) (Object) this;
        if (attacker != null && !(attacker instanceof VillageGuardEntity || attacker instanceof WerewolfHunterEntity)
            && villager.level() instanceof ServerLevel level) {
            VillageReputation.villagerHurt(level, villager, attacker);
        }
    }

    @Inject(method = "die", at = @At("HEAD"))
    private void warlockery$rememberKiller(DamageSource source, CallbackInfo callback) {
        Villager villager = (Villager) (Object) this;
        if (source.getEntity() instanceof Player player && villager.level() instanceof ServerLevel level) {
            VillageReputation.villagerKilled(level, villager, player);
        }
    }

    @Inject(method = "rewardTradeXp", at = @At("HEAD"))
    private void warlockery$startTrade(MerchantOffer offer, CallbackInfo callback) {
        Villager villager = (Villager) (Object) this;
        Player customer = villager.getTradingPlayer();
        if (customer == null || !(villager.level() instanceof ServerLevel level)) return;
        VillageReputation.beginTrade(level, villager, customer);
        if (villager.getOffers().isEmpty()) return;
        // Legacy trades compared item identities, ignoring prices and stack sizes.
        MerchantOffer last = villager.getOffers().getLast();
        if (offer.getBaseCostA().getItem() == last.getBaseCostA().getItem()
            && offer.getCostB().getItem() == last.getCostB().getItem()
            && offer.getResult().getItem() == last.getResult().getItem()) {
            warlockery$lastTrader = customer.getUUID();
            warlockery$tradeDelay = 40;
        }
    }

    @Inject(method = "customServerAiStep", at = @At("HEAD"))
    private void warlockery$finishTrade(ServerLevel level, CallbackInfo callback) {
        if (warlockery$lastTrader == null) return;
        Villager villager = (Villager) (Object) this;
        if (!villager.isTrading() && --warlockery$tradeDelay == 0) {
            VillageReputation.finishTrade(level, villager, warlockery$lastTrader);
            warlockery$lastTrader = null;
        }
    }
}
