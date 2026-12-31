package com.kadamitas.warlockery.block;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.OCCUPIED;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN;

import com.kadamitas.warlockery.block.dreamweaver.DreamWeaverRuntime;
import com.kadamitas.warlockery.brew.BrewMarkerKind;
import com.kadamitas.warlockery.brew.BrewMarkerState;
import com.kadamitas.warlockery.transformation.SupernaturalForm;
import com.kadamitas.warlockery.transformation.SupernaturalProgression;
import com.kadamitas.warlockery.transformation.WerewolfShape;
import com.kadamitas.warlockery.transformation.SupernaturalState;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;

/** Keeps old single-block saves and paired coffins on the same rest path. */
public final class CoffinRest {
    private static final int REST_TICKS = 100;
    private static final Map<ServerLevel, Map<BlockPos, Rest>> ACTIVE = new WeakHashMap<>();

    private record Rest(UUID player, boolean vampire, long finish) {}

    private CoffinRest() {}

    public static boolean isResting(final LivingEntity entity) {
        return entity.isSleeping() || entity instanceof ServerPlayer player && restPosition(player) != null;
    }

    private static @org.jspecify.annotations.Nullable BlockPos restPosition(final ServerPlayer player) {
        final var rests = ACTIVE.get(player.level());
        if (rests != null) {
            for (final var entry : rests.entrySet()) {
                if (entry.getValue().player().equals(player.getUUID()) && inReach(entry.getKey(), player)) {
                    return entry.getKey();
                }
            }
        }
        return null;
    }

    public static boolean interrupt(final LivingEntity entity) {
        if (!(entity instanceof ServerPlayer player)) return false;
        final BlockPos head = restPosition(player);
        if (head == null) return false;
        final var level = player.level();
        final var state = level.getBlockState(head);
        if (state.getBlock() instanceof CoffinBlock) clear(level, head, state);
        else forget(level, head);
        return true;
    }

    static void use(final ServerLevel level, final BlockPos head, final ServerPlayer player) {
        final BlockState state = level.getBlockState(head);
        if (!(state.getBlock() instanceof CoffinBlock)) return;
        final Map<BlockPos, Rest> rests = ACTIVE.computeIfAbsent(level, ignored -> new HashMap<>());
        if (rests.containsKey(head)) {
            player.sendOverlayMessage(Component.translatable("block.minecraft.bed.occupied"));
            return;
        }
        if (player.isShiftKeyDown()) {
            final BlockPos foot = foot(state, head);
            if (blocked(level, head) || blocked(level, foot)) {
                player.sendOverlayMessage(Component.translatable("block.minecraft.bed.obstructed"));
                return;
            }
            final boolean open = !state.getValue(OPEN);
            update(level, head, state.setValue(OPEN, open).setValue(OCCUPIED, false));
            level.playSound(null, head, open ? SoundEvents.CHEST_OPEN : SoundEvents.CHEST_CLOSE,
                SoundSource.BLOCKS, 0.5F, 1.0F);
            player.sendOverlayMessage(Component.translatable(open ? "message.warlockery.coffin.open"
                : "message.warlockery.coffin.closed"));
            return;
        }
        if (!state.getValue(OPEN)) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.coffin.closed"));
            return;
        }
        final var rule = level.environmentAttributes().getValue(EnvironmentAttributes.BED_RULE, player.position());
        if (level.dimensionType().defaultClock().isEmpty()
            || rule.destroyOnUse() || rule.destroyOnLeave() || !rule.canSetSpawn(level)
            || SupernaturalProgression.werewolfShape(player) != WerewolfShape.HUMAN
            || BrewMarkerState.isActive(player, BrewMarkerKind.RESIZING)) {
            player.sendOverlayMessage(rule.errorMessage().orElse(Component.translatable("block.minecraft.bed.no_sleep")));
            return;
        }
        final boolean vampire = SupernaturalState.getForm(player) == SupernaturalForm.VAMPIRE;
        if (vampire != daytime(level)) {
            player.sendOverlayMessage(Component.translatable(vampire ? "message.warlockery.coffin.already_night"
                : "block.minecraft.bed.no_sleep"));
            return;
        }
        if (!inReach(head, player)) {
            player.sendOverlayMessage(Component.translatable("block.minecraft.bed.too_far_away"));
            return;
        }
        if (unsafe(level, head, player)) {
            player.sendOverlayMessage(Component.translatable("block.minecraft.bed.not_safe"));
            return;
        }
        if (player.isSleeping() || player.isSpectator() || !player.isAlive()
            || rests.values().stream().anyMatch(rest -> rest.player().equals(player.getUUID()))) return;

        player.setRespawnPosition(new ServerPlayer.RespawnConfig(
            LevelData.RespawnData.of(level.dimension(), head, player.getYRot(), player.getXRot()), false), true);
        rests.put(head.immutable(), new Rest(player.getUUID(), vampire, level.getGameTime() + REST_TICKS));
        update(level, head, state.setValue(OCCUPIED, true));
        level.scheduleTick(head, state.getBlock(), 1);
        player.sendOverlayMessage(Component.translatable("message.warlockery.coffin.resting"));
    }

    static void tick(final ServerLevel level, final BlockPos head, final BlockState state) {
        if (!state.getValue(OCCUPIED) || state.getValue(CoffinBlock.PART) == CoffinBlock.Part.FOOT) return;
        final Rest rest = ACTIVE.getOrDefault(level, Map.of()).get(head);
        final ServerPlayer player = rest == null ? null : level.getServer().getPlayerList().getPlayer(rest.player());
        if (player == null || player.level() != level || !player.isAlive() || player.isSpectator()
            || player.isShiftKeyDown() || player.isSleeping() || !inReach(head, player)
            || rest.vampire() != (SupernaturalState.getForm(player) == SupernaturalForm.VAMPIRE)) {
            clear(level, head, state);
            return;
        }
        if (level.getGameTime() < rest.finish()) {
            level.scheduleTick(head, state.getBlock(), 1);
            return;
        }
        clear(level, head, state);
        if (unsafe(level, head, player)) {
            player.sendOverlayMessage(Component.translatable("block.minecraft.bed.not_safe"));
            return;
        }
        if (rest.vampire() == daytime(level)) {
            // Advance to the next boundary, keeping the world's accumulated days intact.
            final long target = rest.vampire() ? 13_000L : 1_000L;
            final long advance = Math.floorMod(target - level.getOverworldClockTime(), 24_000L);
            level.dimensionType().defaultClock().ifPresent(clock -> level.clockManager().setTotalTicks(
                clock, level.clockManager().getInstance(clock).totalTicks() + advance));
        }
        if (rest.vampire()) {
            player.heal(6.0F);
            player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 0));
            player.sendOverlayMessage(Component.translatable("message.warlockery.coffin.nightfall"));
        }
        DreamWeaverRuntime.wake(level, player, head);
    }

    static void forget(final ServerLevel level, final BlockPos head) {
        final var rests = ACTIVE.get(level);
        if (rests != null) rests.remove(head);
    }

    private static void clear(final ServerLevel level, final BlockPos head, final BlockState state) {
        forget(level, head);
        update(level, head, state.setValue(OCCUPIED, false));
    }

    private static boolean daytime(final Level level) {
        final long clock = Math.floorMod(level.getOverworldClockTime(), 24_000L);
        return clock < 13_000L || clock > 23_000L;
    }

    private static boolean inReach(final BlockPos head, final ServerPlayer player) {
        return Math.abs(player.getX() - head.getX() - 0.5) <= 3.0
            && Math.abs(player.getY() - head.getY()) <= 2.0
            && Math.abs(player.getZ() - head.getZ() - 0.5) <= 3.0;
    }

    private static boolean unsafe(final ServerLevel level, final BlockPos head, final ServerPlayer player) {
        return !level.getEntitiesOfClass(Monster.class, new AABB(head).inflate(8, 5, 8),
            mob -> mob.isAlive() && mob.isPreventingPlayerRest(level, player)).isEmpty();
    }

    private static boolean blocked(final Level level, final BlockPos pos) {
        return level.getBlockState(pos.above()).isFaceSturdy(level, pos.above(), Direction.DOWN);
    }

    private static BlockPos foot(final BlockState state, final BlockPos head) {
        return state.getValue(CoffinBlock.PART) == CoffinBlock.Part.HEAD
            ? head.relative(state.getValue(HORIZONTAL_FACING).getOpposite()) : head;
    }

    private static void update(final ServerLevel level, final BlockPos head, final BlockState state) {
        final BlockPos other = foot(state, head);
        final var old = level.getBlockState(other);
        level.setBlockAndUpdate(head, state);
        if (!other.equals(head) && old.is(state.getBlock()) && old.getValue(CoffinBlock.PART) == CoffinBlock.Part.FOOT
            && old.getValue(HORIZONTAL_FACING) == state.getValue(HORIZONTAL_FACING)) {
            level.setBlockAndUpdate(other, state.setValue(CoffinBlock.PART, CoffinBlock.Part.FOOT));
        }
    }
}
