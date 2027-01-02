package com.kadamitas.warlockery.block;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.OCCUPIED;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN;

import com.kadamitas.warlockery.block.dreamweaver.DreamWeaverRuntime;
import com.kadamitas.warlockery.brew.BrewMarkerKind;
import com.kadamitas.warlockery.brew.BrewMarkerState;
import com.kadamitas.warlockery.mixin.CoffinSleepTimer;
import com.kadamitas.warlockery.transformation.SupernaturalForm;
import com.kadamitas.warlockery.transformation.SupernaturalProgression;
import com.kadamitas.warlockery.transformation.SupernaturalState;
import com.kadamitas.warlockery.transformation.WerewolfShape;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.attribute.BedRule;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.Result;
import net.minecraftforge.event.entity.player.SleepingTimeCheckEvent;

/** The player sleeps in a real sleeping pose. The level's normal vote decides when to wake everyone. */
public final class CoffinRest {
    // Keep no player or world references in the values. A vote never survives leaving the server.
    private static final Map<ServerLevel, Map<BlockPos, Rest>> ACTIVE = new WeakHashMap<>();
    private record Rest(UUID player, boolean vampire) {}

    private CoffinRest() {}

    public static boolean isResting(final LivingEntity entity) {
        return entity.isSleeping();
    }

    public static boolean interrupt(final LivingEntity entity) {
        if (!(entity instanceof ServerPlayer player)) return false;
        final var pos = player.getSleepingPos().orElse(null);
        if (pos == null || !(player.level().getBlockState(pos).getBlock() instanceof CoffinBlock)) return false;
        player.stopSleepInBed(true, true);
        return true;
    }

    static void use(final ServerLevel level, final BlockPos head, final ServerPlayer player) {
        final BlockState state = level.getBlockState(head);
        if (!(state.getBlock() instanceof CoffinBlock) || !completePair(level, head, state)
            || !player.isAlive() || player.isSpectator() || player.isSleeping()) return;
        final var occupant = level.players().stream().filter(p -> p.isAlive() && !p.isSpectator()
            && p.getSleepingPos().filter(head::equals).isPresent()).findFirst();
        if (occupant.isPresent()) {
            player.sendOverlayMessage(Component.translatable("block.minecraft.bed.occupied"));
            return;
        }
        // Older chunks can have the occupied bit set without a live occupant.
        release(level, head);
        if (player.isShiftKeyDown()) {
            if (blocked(level, head) || blocked(level, foot(state, head))) {
                player.sendOverlayMessage(Component.translatable("block.minecraft.bed.obstructed"));
                return;
            }
            final boolean open = !state.getValue(OPEN);
            update(level, head, state.setValue(OPEN, open).setValue(OCCUPIED, false));
            player.sendOverlayMessage(Component.translatable(open ? "message.warlockery.coffin.open"
                : "message.warlockery.coffin.closed"));
            return;
        }
        if (!state.getValue(OPEN)) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.coffin.closed"));
            return;
        }
        final BedRule rule = level.environmentAttributes().getValue(EnvironmentAttributes.BED_RULE, head);
        if (rule.destroyOnUse()) {
            // Mirror the dimension's bed rule. Removing the head also removes its matching foot without loot.
            level.removeBlock(head, false);
            final Vec3 center = Vec3.atCenterOf(head);
            level.explode(null, level.damageSources().badRespawnPointExplosion(center), null,
                center, 5.0F, true, Level.ExplosionInteraction.BLOCK);
            return;
        }
        if (!permitsSpawn(level, rule)) {
            player.sendOverlayMessage(rule.errorMessage().orElse(Component.translatable("block.minecraft.bed.no_sleep")));
            return;
        }
        if (restricted(player)) {
            player.sendOverlayMessage(Component.translatable(
                SupernaturalProgression.werewolfShape(player) != WerewolfShape.HUMAN
                    ? "message.warlockery.coffin.human_form" : "message.warlockery.coffin.resized"));
            return;
        }
        final boolean vampire = vampire(player);
        if (vampire ? !level.isBrightOutside() : !rule.canSleep(level)) {
            player.sendOverlayMessage(Component.translatable(vampire ? "message.warlockery.coffin.already_night"
                : "block.minecraft.bed.no_sleep"));
            return;
        }
        if (!inReach(head, player)) {
            player.sendOverlayMessage(Component.translatable("block.minecraft.bed.too_far_away"));
            return;
        }
        if (blocked(level, head) || blocked(level, foot(state, head))) {
            player.sendOverlayMessage(Component.translatable("block.minecraft.bed.obstructed"));
            return;
        }
        if (unsafe(level, head, player)) {
            player.sendOverlayMessage(Component.translatable("block.minecraft.bed.not_safe"));
            return;
        }

        // Use ServerPlayer's normal sleep entry (dismount, sync, teleport and time-since-rest reset).
        if (!player.startSleeping(head)) return;
        ((CoffinSleepTimer) player).warlockery$setSleepCounter(0);
        player.setRespawnPosition(new ServerPlayer.RespawnConfig(
            LevelData.RespawnData.of(level.dimension(), head, player.getYRot(), player.getXRot()), false), true);
        player.awardStat(Stats.SLEEP_IN_BED);
        CriteriaTriggers.SLEPT_IN_BED.trigger(player);
        ACTIVE.computeIfAbsent(level, ignored -> new HashMap<>()).put(head.immutable(), new Rest(player.getUUID(), vampire));
        level.scheduleTick(head, state.getBlock(), 20);
        player.sendOverlayMessage(Component.translatable(level.canSleepThroughNights()
            ? "message.warlockery.coffin.resting" : "sleep.not_possible"));
        level.updateSleepingPlayerList();
    }

    public static void allowDaytimeRest(final SleepingTimeCheckEvent event) {
        if (event.getResult() == Result.DEFAULT && event.getEntity() instanceof ServerPlayer player
            && daySleeper(player) && player.level().isBrightOutside()) {
            event.setResult(Result.ALLOW);
        }
    }

    private static boolean restricted(final ServerPlayer player) {
        return SupernaturalProgression.werewolfShape(player) != WerewolfShape.HUMAN
            || BrewMarkerState.isActive(player, BrewMarkerKind.RESIZING);
    }

    private static boolean vampire(final ServerPlayer player) {
        return SupernaturalState.getForm(player) == SupernaturalForm.VAMPIRE;
    }

    private static boolean completePair(final Level level, final BlockPos head, final BlockState state) {
        if (state.getValue(CoffinBlock.PART) == CoffinBlock.Part.SINGLE) return true;
        final BlockPos other = foot(state, head);
        if (other.equals(head) || !level.isLoaded(other)) return false;
        final var end = level.getBlockState(other);
        return end.is(state.getBlock()) && end.getValue(CoffinBlock.PART) == CoffinBlock.Part.FOOT
            && end.getValue(HORIZONTAL_FACING) == state.getValue(HORIZONTAL_FACING);
    }

    public static boolean canLieDown(final BlockState state) {
        return state.getBlock() instanceof CoffinBlock && state.getValue(OPEN)
            && state.getValue(CoffinBlock.PART) != CoffinBlock.Part.FOOT;
    }

    public static double mattress(final BlockState state) {
        return state.getValue(CoffinBlock.PART) == CoffinBlock.Part.SINGLE ? 10.0 / 16.0 : CoffinBlock.MATTRESS_HEIGHT / 16.0;
    }

    public static void occupy(final ServerLevel level, final BlockPos head, final BlockState state) {
        update(level, head, state.setValue(OCCUPIED, true));
    }

    public static void release(final ServerLevel level, final BlockPos head) {
        final var rests = ACTIVE.get(level);
        if (rests != null) rests.remove(head);
        if (!level.isLoaded(head)) return;
        final var state = level.getBlockState(head);
        if (state.getBlock() instanceof CoffinBlock && state.getValue(OCCUPIED)) {
            update(level, head, state.setValue(OCCUPIED, false));
        }
    }

    static void removed(final ServerLevel level, final BlockPos head, final BlockState removed) {
        final var rests = ACTIVE.get(level);
        final var rest = rests == null ? null : rests.remove(head);
        if (rest == null) return;
        final var player = level.getServer().getPlayerList().getPlayer(rest.player());
        if (player != null && player.level() == level && player.getSleepingPos().filter(head::equals).isPresent()) {
            // A broken pair cannot be a respawn point, but its sleeper still needs a safe way out.
            // The vanilla fallback above the head can leave a standing player inside a low ceiling.
            final var facing = removed.getValue(HORIZONTAL_FACING);
            final var parts = removed.getValue(CoffinBlock.PART) == CoffinBlock.Part.SINGLE
                ? List.of(head) : List.of(head, head.relative(facing.getOpposite()));
            final var exit = findExit(level, parts, facing, player.getYRot());
            player.stopSleepInBed(true, true);
            exit.ifPresent(pos -> player.teleportTo(pos.x, pos.y, pos.z));
        }
    }

    // Scheduled ticks survive a save. Clear abandoned flags even if nobody clicks after the next load.
    static void tick(final ServerLevel level, final BlockPos head, final BlockState state) {
        if (!state.getValue(OCCUPIED) || state.getValue(CoffinBlock.PART) == CoffinBlock.Part.FOOT) return;
        if (ACTIVE.getOrDefault(level, Map.of()).containsKey(head)) level.scheduleTick(head, state.getBlock(), 20);
        else release(level, head);
    }

    /** Drop invalid votes before SleepStatus evaluates this tick, including the final sleep tick. */
    public static void beforeVote(final ServerLevel level) {
        final var rests = ACTIVE.get(level);
        if (rests == null || rests.isEmpty()) return;
        // stopSleepInBed and callbacks remove entries synchronously.
        for (final var entry : List.copyOf(rests.entrySet())) {
            final BlockPos head = entry.getKey();
            final Rest rest = entry.getValue();
            final ServerPlayer player = level.getServer().getPlayerList().getPlayer(rest.player());
            if (player == null || player.hasDisconnected() || player.level() != level || !player.getSleepingPos().filter(head::equals).isPresent()) {
                release(level, head);
                level.updateSleepingPlayerList();
                continue;
            }
            if (!level.isLoaded(head) || !player.isAlive() || player.isSpectator() || player.isShiftKeyDown()
                || !inReach(head, player) || vampire(player) != rest.vampire() || restricted(player)) {
                player.stopSleepInBed(true, true);
                continue;
            }
            final BlockState state = level.getBlockState(head);
            final BedRule rule = level.environmentAttributes().getValue(EnvironmentAttributes.BED_RULE, head);
            if (!canLieDown(state) || !state.getValue(OCCUPIED) || !completePair(level, head, state)
                || !permitsSpawn(level, rule) || (rest.vampire() ? !level.isBrightOutside() : !rule.canSleep(level))) {
                player.stopSleepInBed(true, true);
            } else if (player.isSleepingLongEnough() && unsafe(level, head, player)) {
                player.stopSleepInBed(true, true);
                player.sendOverlayMessage(Component.translatable("block.minecraft.bed.not_safe"));
            }
        }
    }

    public static boolean daySleeper(final ServerPlayer player) {
        final var rests = ACTIVE.get(player.level());
        if (rests == null || rests.isEmpty()) return false;
        final var head = player.getSleepingPos().orElse(null);
        final Rest rest = head == null ? null : rests.get(head);
        return rest != null && rest.vampire() && rest.player().equals(player.getUUID());
    }

    public static boolean skippingDay(final ServerLevel level, final boolean deep) {
        final var rests = ACTIVE.get(level);
        return rests != null && !rests.isEmpty() && level.players().stream()
            .anyMatch(p -> (!deep || p.isSleepingLongEnough()) && daySleeper(p));
    }

    /** Called once by vanilla after the clock adjustment, before any sleeping positions are cleared. */
    public static void completingVote(final ServerLevel level) {
        final var rests = ACTIVE.get(level);
        if (rests == null || rests.isEmpty()) return;
        final long time = Math.floorMod(level.getOverworldClockTime(), 24_000L);
        final boolean night = time >= 13_000L && time <= 23_000L;
        for (final var player : level.players()) {
            if (!player.isSleepingLongEnough()) continue;
            final var head = player.getSleepingPos().orElseThrow();
            final Rest rest = rests.get(head);
            if (rest == null || rest.vampire() != night || !rest.player().equals(player.getUUID())) continue;
            if (rest.vampire()) {
                player.heal(6.0F);
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 0));
                player.sendOverlayMessage(Component.translatable("message.warlockery.coffin.nightfall"));
            }
            DreamWeaverRuntime.wake(level, player, head);
        }
    }

    private static boolean permitsSpawn(final ServerLevel level, final BedRule rule) {
        return level.dimensionType().defaultClock().isPresent()
            && !rule.destroyOnUse() && !rule.destroyOnLeave() && rule.canSetSpawn(level);
    }

    /** Resolve only an existing spawn claim. Resting decides who may make one. */
    public static Optional<Vec3> findRespawnPosition(final ServerLevel level, final BlockPos saved, final float yaw) {
        final var state = level.getBlockState(saved);
        if (!(state.getBlock() instanceof CoffinBlock)) return Optional.empty();
        final BlockPos head = CoffinBlock.headPosition(state, saved);
        if (!permitsSpawn(level, level.environmentAttributes().getValue(EnvironmentAttributes.BED_RULE, head))) {
            return Optional.empty();
        }
        final var facing = state.getValue(HORIZONTAL_FACING);
        final List<BlockPos> parts;
        if (state.getValue(CoffinBlock.PART) == CoffinBlock.Part.SINGLE) {
            parts = List.of(head);
        } else {
            final BlockPos foot = head.relative(facing.getOpposite());
            if (level.getBlockState(head) != state.setValue(CoffinBlock.PART, CoffinBlock.Part.HEAD)
                || level.getBlockState(foot) != state.setValue(CoffinBlock.PART, CoffinBlock.Part.FOOT)) {
                return Optional.empty();
            }
            parts = List.of(head, foot);
        }
        for (final BlockPos part : parts) {
            if (!level.getWorldBorder().isWithinBounds(part) || !state.canSurvive(level, part)) return Optional.empty();
        }
        return findExit(level, parts, facing, yaw);
    }

    private static Optional<Vec3> findExit(final ServerLevel level, final List<BlockPos> parts,
                                            final Direction facing, final float yaw) {
        // Prefer the side a bed would use. Never fall back to a dangerous floor when every exit is blocked.
        final var offsets = DismountHelper.offsetsForDirection(
            facing.getClockWise().isFacingAngle(yaw) ? facing.getOpposite() : facing);
        for (final BlockPos part : parts) {
            for (final int[] offset : offsets) {
                final BlockPos beside = part.offset(offset[0], 0, offset[1]);
                if (parts.contains(beside)) continue;
                final var exit = safeExit(level, beside);
                if (exit.isPresent()) return exit;
            }
        }
        for (final BlockPos part : parts) {
            final var exit = safeExit(level, part);
            if (exit.isPresent()) return exit;
        }
        return Optional.empty();
    }

    private static Optional<Vec3> safeExit(final ServerLevel level, final BlockPos pos) {
        final var exit = DismountHelper.findSafeDismountLocation(EntityTypes.PLAYER, level, pos, true);
        if (exit == null || EntityTypes.PLAYER.isBlockDangerous(level.getBlockState(pos.above()))) return Optional.empty();
        final var bounds = EntityTypes.PLAYER.getDimensions().makeBoundingBox(exit);
        return !level.containsAnyLiquid(bounds) && level.noCollision(bounds) ? Optional.of(exit) : Optional.empty();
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
