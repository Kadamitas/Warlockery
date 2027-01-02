package com.kadamitas.warlockery.entity.behavior;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.familiar.FamiliarBondRules;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.lang.ref.WeakReference;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

public final class AmbientActivityRuntime {
    private static final int TEMPORARY_HEARTH_TICKS = 1_200;
    private static final String HEARTH_POSITION = "WarlockeryAmbientHearthPosition";
    private static final String HEARTH_EXPIRES = "WarlockeryAmbientHearthExpires";
    private static final BlockPos[] SEARCH_OFFSETS = offsets(12, 4);
    private static final BlockPos[] HEARTH_OFFSETS = offsets(6, 2);
    private static final Map<Mob, WeakReference<net.minecraft.world.level.block.entity.BlockEntity>> ACTIVE_HEARTHS =
        new WeakHashMap<>();

    private AmbientActivityRuntime() {
    }

    public static void tick(final Mob creature, final ServerLevel level, final CreatureKind kind) {
        clearExpiredHearth(creature, level);
        final AmbientActivity activity = AmbientActivity.forKind(kind);
        final long gameTime = level.getGameTime();
        if (activity == null || !activity.due(creature.tickCount, creature.getId(), gameTime)
            || !creature.isAlive() || creature.isNoAi() || creature.isPassenger()
            || gameTime < WarlockeryEntityData.get(creature).getLongOr(activity.cooldownKey, 0L)
            || (creature.getTarget() != null && creature.getTarget().isAlive())
            || TacticalCombatRuntime.hasRecentDirectedThreat(creature, gameTime)) {
            return;
        }
        if (!FamiliarBondRules.isClassicFamiliar(kind)
            && HazardEscapeRuntime.currentHazard(creature, level)
                .filter(found -> found.affects(kind)).isPresent()) {
            return;
        }
        if (perform(creature, level, activity)) {
            WarlockeryEntityData.get(creature).putLong(activity.cooldownKey, gameTime + activity.cooldown);
        }
    }

    private static boolean perform(final Mob creature, final ServerLevel level, final AmbientActivity activity) {
        return switch (activity) {
            case WINTER_HEARTH -> makeWinterHearth(creature, level);
            case HAUNTED_BELL -> hauntBell(creature, level);
            case MOON_GAZE -> gazeAtMoon(creature, level);
            case SHINY_CURIOSITY -> seekAndSignal(creature, level,
                state -> state.is(WarlockeryTags.Blocks.SHINY_STORAGE_BLOCKS), ParticleTypes.ENCHANT, true);
            case NIGHT_PERCH -> Ticks.isNight(level.getDefaultClockTime())
                && seekAndSignal(creature, level, state -> state.is(BlockTags.LOGS)
                    || state.is(WarlockeryTags.Blocks.BOOKSHELVES), ParticleTypes.ENCHANT, false);
            case POND_REST -> seekAndSignal(creature, level,
                state -> state.is(WarlockeryTags.Blocks.POND_REST_BLOCKS), ParticleTypes.HAPPY_VILLAGER, false);
            case STORM_ROD -> level.isRaining() && seekAndSignal(creature, level,
                state -> state.is(WarlockeryTags.Blocks.LIGHTNING_RODS), ParticleTypes.ENCHANTED_HIT, true);
            case HAY_REST -> restAtHay(creature, level);
            case VILLAGE_WATCH -> level.isVillage(creature.blockPosition()) && seekAndSignal(creature, level,
                state -> state.getBlock() instanceof BellBlock, ParticleTypes.HAPPY_VILLAGER, false);
            case FAMILIAR_HOME -> seekAndSignal(creature, level, state -> state.is(BlockTags.BEDS)
                || state.is(WarlockeryTags.Blocks.HOME_STORAGE), ParticleTypes.HEART, false);
            case THORN_GARDEN -> seekAndSignal(creature, level,
                state -> state.is(WarlockeryTags.Blocks.THORNY_PLANTS), ParticleTypes.HAPPY_VILLAGER, false);
            case MIRROR_GAZE -> seekAndSignal(creature, level,
                state -> state.is(WarlockeryTags.Blocks.GLASS_BLOCKS), ParticleTypes.WITCH, false);
        };
    }

    private static boolean makeWinterHearth(final Mob creature, final ServerLevel level) {
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING)
            || activeHearth(creature, level).isPresent()
            || !isColdAround(creature, level)
            || nearestBlock(creature, level, state -> state.is(Blocks.CAMPFIRE)
                || state.is(Blocks.SOUL_CAMPFIRE)).isPresent()) {
            return false;
        }
        return hearthPosition(creature, level).map(position -> {
            if (!level.setBlockAndUpdate(position, Blocks.CAMPFIRE.defaultBlockState())) {
                return false;
            }
            final var hearth = level.getBlockEntity(position);
            if (hearth == null) {
                level.removeBlock(position, false);
                return false;
            }
            AmbientActivityHearthData.get(level).claim(position, creature.getUUID(), level.getBlockState(position));
            ACTIVE_HEARTHS.put(creature, new WeakReference<>(hearth));
            WarlockeryEntityData.get(creature).putLong(HEARTH_POSITION, position.asLong());
            WarlockeryEntityData.get(creature).putLong(
                HEARTH_EXPIRES,
                level.getGameTime() + TEMPORARY_HEARTH_TICKS
            );
            level.sendParticles(
                ParticleTypes.FLAME,
                position.getX() + 0.5,
                position.getY() + 0.55,
                position.getZ() + 0.5,
                8,
                0.25,
                0.15,
                0.25,
                0.01
            );
            return true;
        }).orElse(false);
    }

    private static boolean hauntBell(final Mob creature, final ServerLevel level) {
        final Optional<BlockPos> bell = nearestBlock(creature, level, state -> state.getBlock() instanceof BellBlock);
        if (bell.isEmpty()) {
            return false;
        }
        final BlockPos position = bell.orElseThrow();
        moveTo(creature, position, 1.0);
        if (creature.distanceToSqr(Vec3.atCenterOf(position)) <= 16.0) {
            ((BellBlock) level.getBlockState(position).getBlock())
                .attemptToRing(creature, level, position, Direction.UP);
            level.sendParticles(
                ParticleTypes.SOUL,
                position.getX() + 0.5,
                position.getY() + 1.0,
                position.getZ() + 0.5,
                5,
                0.35,
                0.35,
                0.35,
                0.01
            );
        }
        return true;
    }

    private static boolean restAtHay(final Mob creature, final ServerLevel level) {
        return nearestBlock(creature, level, state -> state.is(WarlockeryTags.Blocks.HAY_BLOCKS)).map(position -> {
            signal(creature, level, position, ParticleTypes.HAPPY_VILLAGER, false);
            if (creature.distanceToSqr(Vec3.atCenterOf(position)) <= 9.0) {
                creature.heal(1.0F);
            }
            return true;
        }).orElse(false);
    }

    private static boolean gazeAtMoon(final Mob creature, final ServerLevel level) {
        if (!Ticks.isNight(level.getDefaultClockTime())
            || !level.canSeeSky(creature.blockPosition())) {
            return false;
        }
        creature.getLookControl().setLookAt(
            creature.getX(),
            creature.getY() + 12.0,
            creature.getZ() - 12.0
        );
        level.sendParticles(
            ParticleTypes.ENCHANT,
            creature.getX(),
            creature.getY() + creature.getBbHeight(),
            creature.getZ(),
            5,
            0.3,
            0.3,
            0.3,
            0.01
        );
        return true;
    }

    private static Optional<BlockPos> activeHearth(final Mob creature, final ServerLevel level) {
        final long encoded = WarlockeryEntityData.get(creature).getLongOr(HEARTH_POSITION, Long.MIN_VALUE);
        if (encoded == Long.MIN_VALUE) {
            return Optional.empty();
        }
        final BlockPos position = BlockPos.of(encoded);
        final var hearth = level.getBlockEntity(position);
        final WeakReference<net.minecraft.world.level.block.entity.BlockEntity> expected = ACTIVE_HEARTHS.get(creature);
        return hearth != null
            && level.getBlockState(position).is(Blocks.CAMPFIRE)
            && AmbientActivityHearthData.get(level).owns(position, creature.getUUID(), level.getBlockState(position))
            && (expected == null || expected.get() == hearth)
                ? Optional.of(position)
                : Optional.empty();
    }

    public static void clearExpiredHearth(final Mob creature, final ServerLevel level) {
        final var data = WarlockeryEntityData.getIfPresent(creature);
        if (data != null && level.getGameTime() >= data.getLongOr(HEARTH_EXPIRES, Long.MAX_VALUE)) {
            releaseExactOwnedLegacyHearth(creature, level);
        }
    }

    public static void releaseExactOwnedLegacyHearth(final Mob creature, final ServerLevel level) {
        final long encoded = WarlockeryEntityData.get(creature).getLongOr(HEARTH_POSITION, Long.MIN_VALUE);
        if (encoded != Long.MIN_VALUE) {
            final BlockPos position = BlockPos.of(encoded);
            activeHearth(creature, level).ifPresent(owned -> level.removeBlock(owned, false));
            AmbientActivityHearthData.get(level).release(position, creature.getUUID());
        }
        ACTIVE_HEARTHS.remove(creature);
        WarlockeryEntityData.get(creature).remove(HEARTH_POSITION);
        WarlockeryEntityData.get(creature).remove(HEARTH_EXPIRES);
    }

    private static Optional<BlockPos> hearthPosition(final Mob creature, final ServerLevel level) {
        final BlockPos origin = creature.blockPosition();
        final BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();
        for (final BlockPos offset : HEARTH_OFFSETS) {
            if (offset.distSqr(BlockPos.ZERO) < 4.0) {
                continue;
            }
            position.setWithOffset(origin, offset);
            if (!level.getBlockState(position).isAir()) {
                continue;
            }
            final BlockPos below = position.below();
            if (level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)
                && Blocks.CAMPFIRE.defaultBlockState().canSurvive(level, position)
                && clearOfTrees(level, position)) {
                return Optional.of(position.immutable());
            }
        }
        return Optional.empty();
    }

    private static boolean clearOfTrees(final ServerLevel level, final BlockPos position) {
        for (final BlockPos candidate : BlockPos.betweenClosed(position.offset(-2, -1, -2), position.offset(2, 2, 2))) {
            final BlockState state = level.getBlockState(candidate);
            if (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isColdAround(final Mob creature, final ServerLevel level) {
        if (level.getBlockState(creature.blockPosition().below()).is(Blocks.SNOW_BLOCK)
            || level.getBlockState(creature.blockPosition()).is(Blocks.SNOW)) {
            return true;
        }
        final String biome = level.registryAccess().lookupOrThrow(Registries.BIOME)
            .getKey(level.getBiome(creature.blockPosition()).value()).toString();
        return biome.contains("snow") || biome.contains("frozen") || biome.contains("ice_spikes")
            || biome.contains("grove") || biome.contains("jagged_peaks");
    }

    private static boolean seekAndSignal(
        final Mob creature, final ServerLevel level,
        final Predicate<BlockState> predicate,
        final SimpleParticleType particle,
        final boolean chime
    ) {
        return nearestBlock(creature, level, predicate).map(position -> {
            signal(creature, level, position, particle, chime);
            return true;
        }).orElse(false);
    }

    private static void signal(
        final Mob creature, final ServerLevel level, final BlockPos position,
        final SimpleParticleType particle, final boolean chime
    ) {
        moveTo(creature, position, 1.0);
        if (creature.distanceToSqr(Vec3.atCenterOf(position)) <= 16.0) {
            level.sendParticles(
                particle,
                position.getX() + 0.5,
                position.getY() + 0.8,
                position.getZ() + 0.5,
                5,
                0.25,
                0.25,
                0.25,
                0.01
            );
            if (chime) {
                level.playSound(
                    null,
                    position,
                    SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.NEUTRAL,
                    0.4F,
                    1.25F
                );
            }
        }
    }

    // Stable sorting preserves the box traversal order for equidistant blocks.
    private static BlockPos[] offsets(final int radius, final int height) {
        return BlockPos.betweenClosedStream(-radius, -height, -radius, radius, height, radius)
            .map(BlockPos::immutable)
            .sorted(Comparator.comparingDouble(BlockPos.ZERO::distSqr))
            .toArray(BlockPos[]::new);
    }

    private static Optional<BlockPos> nearestBlock(
        final Mob creature, final ServerLevel level, final Predicate<BlockState> predicate
    ) {
        final BlockPos origin = creature.blockPosition();
        final BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();
        for (final BlockPos offset : SEARCH_OFFSETS) {
            position.setWithOffset(origin, offset);
            if (predicate.test(level.getBlockState(position))) {
                return Optional.of(position.immutable());
            }
        }
        return Optional.empty();
    }

    private static void moveTo(final Mob creature, final BlockPos position, final double speed) {
        creature.getNavigation().moveTo(
            position.getX() + 0.5,
            position.getY() + 0.5,
            position.getZ() + 0.5,
            speed
        );
    }
}
