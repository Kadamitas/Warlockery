package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.util.DataParsing;
import com.kadamitas.warlockery.world.VillageAssaultData.AssaultState;
import com.kadamitas.warlockery.world.VillageAssaultRules.DefenseReward;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

final class VillageAssaultDefense {
    private VillageAssaultDefense() {
    }

    static void recordContribution(final ServerPlayer player, final LivingEntity target) {
        if (!VillageAssaultRuntime.isAssaultRaider(target)) {
            return;
        }
        final ServerLevel level = player.level();
        final long center = WarlockeryEntityData.get(target).getLongOr(
            VillageAssaultRuntime.ASSAULT_CENTER,
            Long.MIN_VALUE
        );
        final VillageAssaultData data = VillageAssaultData.get(level);
        data.active()
            .filter(state -> state.center().asLong() == center)
            .map(state -> state.addParticipants(Set.of(player.getStringUUID())))
            .filter(updated -> data.active().orElseThrow() != updated)
            .ifPresent(data::update);
    }

    static void rewardDefenders(final ServerLevel level, final AssaultState state) {
        final DefenseReward reward = VillageAssaultRules.reward(state.kind(), state.settlement(), state.wave());
        if (!reward.complete() || state.raidersRetreating()) {
            return;
        }
        state.participants().stream()
            .map(DataParsing::uuid)
            .flatMap(Optional::stream)
            .map(level.getServer().getPlayerList()::getPlayer)
            .filter(Objects::nonNull)
            .forEach(player -> applyReward(player, level, reward));
        level.getEntitiesOfClass(
            LivingEntity.class,
            new AABB(state.center()).inflate(72.0, 24.0, 72.0),
            VillageAssaultRuntime::isSilverGuard
        ).forEach(guard -> guard.heal(guard.getMaxHealth()));
    }

    private static void applyReward(
        final ServerPlayer player,
        final ServerLevel level,
        final DefenseReward reward
    ) {
        player.addEffect(new MobEffectInstance(MobEffects.HERO_OF_THE_VILLAGE, reward.villageFavorTicks(), 0));
        player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, reward.absorptionTicks(), 1));
        player.addEffect(new MobEffectInstance(
            switch (reward.theme()) {
                case INDUSTRY -> MobEffects.HASTE;
                case DAWNWARD -> MobEffects.REGENERATION;
                case MOONWARD -> MobEffects.SPEED;
            },
            reward.signatureBoonTicks(),
            reward.signatureAmplifier()
        ));
        WarlockeryEntityData.get(player).putLong("WarlockerySettlementFavorUntil",
            level.getGameTime() + reward.villageFavorTicks());
        WarlockeryEntityData.get(player).putString("WarlockerySettlementFavor",
            reward.settlement().serializedName());
        player.sendSystemMessage(Component.translatable("message.warlockery.village.assault_defended")
            .withStyle(ChatFormatting.GOLD));
    }
}
