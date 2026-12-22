package com.kadamitas.warlockery.block.dreamweaver;

import com.kadamitas.warlockery.block.WitchcraftCompatibilityTags;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;

public final class DreamWeaverRuntime {
    private static final int SEARCH_RADIUS = 8;
    private static final int REQUIRED_SLEEP_TICKS = 100;

    private DreamWeaverRuntime() {
    }

    public static void handleWake(final PlayerWakeUpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
            || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        if (player.getSleepTimer() >= REQUIRED_SLEEP_TICKS && !event.wakeImmediately()) {
            player.getSleepingPos().ifPresent(bed -> reward(level, player, bed));
        }
    }

    private static void reward(final ServerLevel level, final ServerPlayer player, final BlockPos bed) {
        DreamWeaverMode nearest = null;
        double nearestDistance = Double.POSITIVE_INFINITY;
        int nightmares = 0;
        boolean intensity = false;
        for (BlockPos pos : BlockPos.betweenClosed(
            bed.offset(-SEARCH_RADIUS, -SEARCH_RADIUS, -SEARCH_RADIUS),
            bed.offset(SEARCH_RADIUS, SEARCH_RADIUS, SEARCH_RADIUS)
        )) {
            final double distance = pos.distSqr(bed);
            if (distance > SEARCH_RADIUS * SEARCH_RADIUS || !level.isLoaded(pos)) {
                continue;
            }
            final var state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof DreamWeaverBlock)) {
                continue;
            }
            final DreamWeaverMode mode = state.getValue(DreamWeaverBlock.MODE);
            if (distance < nearestDistance) {
                nearest = mode;
                nearestDistance = distance;
            }
            if (mode == DreamWeaverMode.NIGHTMARES) {
                nightmares++;
            } else if (mode == DreamWeaverMode.INTENSITY) {
                intensity = true;
            }
        }
        if (nearest == null) {
            return;
        }

        final boolean protectedDream = nightmares > 0 && hasProtectivePlant(level, bed);
        final boolean corrupted = nightmares > 0 && !protectedDream;
        switch (nearest) {
            case RESTORATION -> player.addEffect(new MobEffectInstance(
                corrupted ? MobEffects.POISON : MobEffects.REGENERATION, 600, corrupted ? 0 : 1
            ));
            case INTENSITY -> player.addEffect(new MobEffectInstance(
                corrupted ? MobEffects.DARKNESS : MobEffects.NIGHT_VISION, 300, 0
            ));
            case NIGHTMARES -> {
                if (protectedDream) {
                    player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 2_400, 1));
                } else {
                    if (nightmares >= 2) {
                        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 600, 0));
                    }
                    player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 2_400, 1));
                }
            }
            case FASTING, FLEET_FOOT, IRON_ARM -> {
                if (corrupted) {
                    final var effect = switch (nearest) {
                        case FASTING -> MobEffects.HUNGER;
                        case FLEET_FOOT -> MobEffects.SLOWNESS;
                        default -> MobEffects.MINING_FATIGUE;
                    };
                    player.addEffect(new MobEffectInstance(effect, 2_400, 1));
                    player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 2_400, 1));
                } else if (nearest == DreamWeaverMode.FASTING) {
                    player.getFoodData().eat(intensity ? 12 : 8, intensity ? 1.5F : 1.0F);
                    player.addEffect(new MobEffectInstance(MobEffects.SATURATION, 1, intensity ? 2 : 1));
                } else {
                    final var effect = nearest == DreamWeaverMode.FLEET_FOOT ? MobEffects.SPEED : MobEffects.HASTE;
                    player.addEffect(new MobEffectInstance(effect, intensity ? 1_800 : 2_400, intensity ? 2 : 1));
                }
            }
        }
        player.sendSystemMessage(Component.translatable(
            protectedDream && nearest == DreamWeaverMode.NIGHTMARES
                ? "message.warlockery.dream_weaver.protected"
                : "message.warlockery.dream_weaver.wake",
            Component.translatable("dream_weaver_mode.warlockery." + nearest.getSerializedName())
        ));
    }

    private static boolean hasProtectivePlant(final ServerLevel level, final BlockPos bed) {
        return BlockPos.betweenClosedStream(bed.offset(-4, -2, -4), bed.offset(4, 2, 4))
            .filter(level::isLoaded)
            .anyMatch(pos -> level.getBlockState(pos).is(WitchcraftCompatibilityTags.DREAM_PROTECTIVE_PLANTS)
                || level.getFluidState(pos).is(WitchcraftCompatibilityTags.DREAM_PROTECTIVE_FLUIDS));
    }
}
