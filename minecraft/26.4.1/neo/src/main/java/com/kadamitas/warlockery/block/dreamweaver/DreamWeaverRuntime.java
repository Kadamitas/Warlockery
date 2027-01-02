package com.kadamitas.warlockery.block.dreamweaver;

import com.kadamitas.warlockery.block.WarlockCompatibilityTags;
import com.kadamitas.warlockery.transformation.SupernaturalForm;
import com.kadamitas.warlockery.transformation.SupernaturalState;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;

public final class DreamWeaverRuntime {
    private static final int REQUIRED_SLEEP_TICKS = 100;

    private DreamWeaverRuntime() {
    }

    public static void handleWake(final PlayerWakeUpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
            || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        if (player.getSleepTimer() >= REQUIRED_SLEEP_TICKS && !event.wakeImmediately()) {
            player.getSleepingPos()
                .filter(bed -> !(level.getBlockState(bed).getBlock() instanceof com.kadamitas.warlockery.block.CoffinBlock))
                .ifPresent(bed -> wake(level, player, bed));
        }
    }

    // A completed sleep is one world transition, even if several players wake in the same tick.
    private static final Map<ServerLevel, Long> LAST_WAKE = new WeakHashMap<>();

    public static void wake(final ServerLevel level, final ServerPlayer sleeper, final BlockPos bed) {
        final long tick = level.getGameTime();
        final Long last = LAST_WAKE.put(level, tick);
        if (last != null && last == tick) return;
        final long time = Math.floorMod(level.getOverworldClockTime(), 24_000L);
        final boolean night = time >= 13_000L && time <= 23_000L;
        for (final ServerPlayer player : level.players()) {
            if (player.isSpectator() || !player.isAlive()
                || (SupernaturalState.getForm(player) == SupernaturalForm.VAMPIRE) != night) continue;
            final BlockPos center = player == sleeper ? bed : player.getSleepingPos().orElse(player.blockPosition());
            reward(level, player, center);
        }
    }

    public static void reward(final ServerLevel level, final ServerPlayer player, final BlockPos center) {
        final var active = new ArrayList<Weave>();
        for (final BlockPos pos : BlockPos.betweenClosed(center.offset(-8, -8, -8), center.offset(8, 8, 8))) {
            if (!level.isLoaded(pos)) continue;
            final var state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof DreamWeaverBlock)) continue;
            final DreamWeaverMode mode = state.getValue(DreamWeaverBlock.MODE);
            if (mode == DreamWeaverMode.RESTORATION ? pos.distSqr(center) <= 64 : nearby(center, pos)) {
                active.add(new Weave(pos.immutable(), mode));
            }
        }
        if (active.isEmpty()) return;
        final boolean protectedDream = hasProtectivePlant(level, center);
        final var announced = EnumSet.noneOf(DreamWeaverMode.class);
        int meal = 0;
        for (final Weave weave : active) {
            boolean nightmare = false;
            boolean intense = false;
            // Each weave sees the neighbors of its own block, even beyond the sleeper's reach.
            final BlockPos origin = weave.pos();
            for (final BlockPos pos : BlockPos.betweenClosed(origin.offset(-5, -5, -5), origin.offset(5, 5, 5))) {
                if (origin.equals(pos) || !level.isLoaded(pos)) continue;
                final var state = level.getBlockState(pos);
                if (!(state.getBlock() instanceof DreamWeaverBlock)) continue;
                final DreamWeaverMode neighbor = state.getValue(DreamWeaverBlock.MODE);
                nightmare |= neighbor == DreamWeaverMode.NIGHTMARES;
                intense |= neighbor == DreamWeaverMode.INTENSITY;
                if (nightmare && intense) break;
            }
            final boolean corrupted = nightmare && !protectedDream;
            apply(player, weave.mode(), corrupted, intense, protectedDream);
            if (weave.mode() == DreamWeaverMode.FASTING && !corrupted) {
                meal = Math.max(meal, intense ? 12 : 8);
            }
            if (announced.add(weave.mode())) {
                player.sendSystemMessage(Component.translatable(
                    protectedDream && weave.mode() == DreamWeaverMode.NIGHTMARES
                        ? "message.warlockery.dream_weaver.protected"
                        : "message.warlockery.dream_weaver.wake",
                    Component.translatable("dream_weaver_mode.warlockery." + weave.mode().getSerializedName())
                ));
            }
        }
        // Grant one meal from the strongest uncorrupted weave, independent of scan order.
        if (meal > 0) player.getFoodData().eat(meal, meal == 12 ? 1.5F : 1.0F);
    }

    private static boolean nearby(final BlockPos a, final BlockPos b) {
        return Math.abs(a.getX() - b.getX()) <= 5 && Math.abs(a.getY() - b.getY()) <= 5
            && Math.abs(a.getZ() - b.getZ()) <= 5;
    }

    private record Weave(BlockPos pos, DreamWeaverMode mode) {}

    private static void apply(final ServerPlayer player, final DreamWeaverMode mode, final boolean corrupted,
                              final boolean intense, final boolean protectedDream) {
        final int strength = intense ? 1 : 0;
        switch (mode) {
            case RESTORATION -> player.addEffect(new MobEffectInstance(
                corrupted ? MobEffects.POISON : MobEffects.REGENERATION, 600, corrupted ? 0 : 1));
            case INTENSITY -> {
                player.addEffect(new MobEffectInstance(
                    corrupted ? MobEffects.BLINDNESS : MobEffects.NIGHT_VISION, 300, strength));
                if (corrupted) player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 300));
            }
            case NIGHTMARES -> {
                if (protectedDream) {
                    player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 2_400, 1));
                } else {
                    player.addEffect(new MobEffectInstance(
                        corrupted ? MobEffects.BLINDNESS : MobEffects.WEAKNESS, 1_200, strength));
                }
            }
            case FASTING -> {
                if (corrupted) {
                    player.addEffect(new MobEffectInstance(MobEffects.HUNGER, 4_800, strength));
                } else {
                    player.addEffect(new MobEffectInstance(MobEffects.SATURATION, intense ? 7_200 : 4_800));
                }
            }
            case FLEET_FOOT, IRON_ARM -> {
                final boolean fleet = mode == DreamWeaverMode.FLEET_FOOT;
                final var effect = corrupted ? (fleet ? MobEffects.SLOWNESS : MobEffects.MINING_FATIGUE)
                    : (fleet ? MobEffects.SPEED : MobEffects.HASTE);
                player.addEffect(new MobEffectInstance(effect, !corrupted && intense ? 4_800 : 7_200, strength));
            }
        }
        if (corrupted && (mode == DreamWeaverMode.FASTING || mode == DreamWeaverMode.FLEET_FOOT
            || mode == DreamWeaverMode.IRON_ARM)) {
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 2_400, 1));
        }
    }

    private static boolean hasProtectivePlant(final ServerLevel level, final BlockPos bed) {
        return BlockPos.betweenClosedStream(bed.offset(-4, -2, -4), bed.offset(4, 2, 4))
            .filter(level::isLoaded)
            .anyMatch(pos -> level.getBlockState(pos).is(WarlockCompatibilityTags.DREAM_PROTECTIVE_PLANTS)
                || level.getFluidState(pos).is(WarlockCompatibilityTags.DREAM_PROTECTIVE_FLUIDS));
    }
}
