package com.kadamitas.warlockery.crafting;

import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SpellParticleOption;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.AABB;

public final class BrazierEffectRuntime {
    private static final int BUFF_RADIUS = 4;
    private static final int VEIL_RADIUS = 6;
    private static final int DRAIN_RADIUS = 3;
    private static final int BUFF_INTERVAL = 60;
    private static final int SUMMON_PARTICLE_INTERVAL = 100;
    private static final int DRAIN_INTERVAL = 5;
    private static final int SUSTAINED_DURATION = 120;
    private static final int MAX_SUMMON_ATTEMPTS = 8;
    private static final SpellParticleOption INSTANT_SPELL = SpellParticleOption.create(
        ParticleTypes.INSTANT_EFFECT,
        0xFFFFFF,
        1.0F
    );

    private BrazierEffectRuntime() {
    }

    public static boolean canIgnite(
        final boolean hasIngredient,
        final boolean outputAcceptsAsh,
        final boolean alreadyIgnited
    ) {
        return hasIngredient && outputAcceptsAsh && !alreadyIgnited;
    }

    public static boolean isRisingEdge(final boolean previouslyPowered, final boolean currentlyPowered) {
        return !previouslyPowered && currentlyPowered;
    }

    public static boolean restoreIgnitionAfterMigration(
        final boolean savedIgnited,
        final boolean migratedFromVersionZero
    ) {
        return savedIgnited && !migratedFromVersionZero;
    }

    public static boolean canContinueBurn(final boolean ignited, final boolean hasAsh) {
        return ignited && hasAsh;
    }

    public static int applyDuringBurn(
        final ServerLevel level,
        final BlockPos center,
        final Identifier recipeId,
        final int previousProgress,
        final int currentProgress
    ) {
        if (currentProgress <= previousProgress) {
            return 0;
        }
        final long loadedTick = level.getGameTime();
        final Effect effect = Effect.BY_PATH.get(recipeId.getPath());
        switch (effect) {
            case SUMMON_SPECTRE, SUMMON_BANSHEE, SUMMON_POLTERGEIST -> {
                if (loadedTick % SUMMON_PARTICLE_INTERVAL == 0) {
                    instantSpellParticles(level, center);
                }
            }
            case GRAVEYARD_MIST -> graveyardMist(level, center);
            case ANGUISH_OF_THE_DEAD, FORTIFICATION_OF_THE_CORPSE, DEATHLY_VEIL -> {
                if (loadedTick % BUFF_INTERVAL == 0) {
                    if (effect == Effect.DEATHLY_VEIL) {
                        applyEffect(level, center, VEIL_RADIUS, MobEffects.INVISIBILITY);
                    } else {
                        applyEffect(level, center, BUFF_RADIUS, effect == Effect.ANGUISH_OF_THE_DEAD
                            ? MobEffects.STRENGTH : MobEffects.RESISTANCE);
                    }
                }
            }
            case DRAIN_GROWTH -> {
                if (loadedTick % DRAIN_INTERVAL == 0) {
                    return drainGrowth(level, center, loadedTick);
                }
            }
            case null -> {}
        }
        return 0;
    }

    public static void apply(final ServerLevel level, final BlockPos center, final Identifier recipeId) {
        switch (Effect.BY_PATH.get(recipeId.getPath())) {
            case SUMMON_SPECTRE -> summon(level, center, "spectre");
            case SUMMON_BANSHEE -> summon(level, center, "banshee");
            case SUMMON_POLTERGEIST -> summon(level, center, "poltergeist");
            case null, default -> {}
        }
    }

    private static void summon(final ServerLevel level, final BlockPos center, final String entityId) {
        if (spawn(level, center, entityId, 1, 2, true) && level.getRandom().nextInt(20) == 0) {
            spawn(level, center, "poltergeist", 6, 10, false);
        }
    }

    private static boolean spawn(
        final ServerLevel level,
        final BlockPos center,
        final String entityId,
        final int minimumRange,
        final int maximumRange,
        final boolean primary
    ) {
        final var registration = ModEntities.ALL.get(entityId);
        if (registration == null || !registration.isPresent()) {
            return false;
        }
        final var created = registration.get().create(level, EntitySpawnReason.EVENT);
        if (!(created instanceof Mob summoned)) {
            return false;
        }
        for (int attempt = 0; attempt < MAX_SUMMON_ATTEMPTS; attempt++) {
            final Optional<BlockPos> candidate = safeSummonCandidate(level, center, minimumRange, maximumRange);
            if (candidate.isEmpty()) {
                continue;
            }
            final BlockPos position = candidate.orElseThrow();
            summoned.snapTo(position.getX() + 0.5, position.getY() + 0.05, position.getZ() + 0.5);
            if (!level.noCollision(summoned)) {
                continue;
            }
            summoned.finalizeSpawn(
                level,
                level.getCurrentDifficultyAt(position),
                EntitySpawnReason.EVENT,
                null
            );
            summoned.setPersistenceRequired();
            if (!level.addFreshEntity(summoned)) {
                return false;
            }
            summonFeedback(level, summoned, primary);
            return true;
        }
        return false;
    }

    private static int summonAxisOffset(final int roll, final int minimumRange, final int maximumRange) {
        final int shiftedRoll = roll > maximumRange - minimumRange ? roll + minimumRange * 2 : roll;
        return -maximumRange + shiftedRoll;
    }

    private static Optional<BlockPos> safeSummonCandidate(
        final ServerLevel level,
        final BlockPos center,
        final int minimumRange,
        final int maximumRange
    ) {
        final int activeRadius = maximumRange - minimumRange;
        final int rollBound = activeRadius * 2 + 1;
        final int x = center.getX() + summonAxisOffset(
            level.getRandom().nextInt(rollBound),
            minimumRange,
            maximumRange
        );
        final int z = center.getZ() + summonAxisOffset(
            level.getRandom().nextInt(rollBound),
            minimumRange,
            maximumRange
        );
        final BlockPos column = new BlockPos(x, center.getY(), z);
        if (!level.hasChunkAt(column) || !level.getWorldBorder().isWithinBounds(column)) {
            return Optional.empty();
        }

        int y = center.getY();
        final int searchTop = Math.min(level.getMaxY() - 2, center.getY() + 8);
        while (y < searchTop && !level.getBlockState(new BlockPos(x, y, z)).isAir()) {
            y++;
        }
        while (y > level.getMinY() && level.getBlockState(new BlockPos(x, y, z)).isAir()) {
            y--;
        }
        final BlockPos ground = new BlockPos(x, y, z);
        final BlockPos feet = ground.above();
        if (!level.getBlockState(ground).isFaceSturdy(level, ground, Direction.UP)
            || !level.getBlockState(feet).isAir()
            || !level.getBlockState(feet.above()).isAir()) {
            return Optional.empty();
        }
        return Optional.of(feet);
    }

    private static void summonFeedback(final ServerLevel level, final Mob summoned, final boolean primary) {
        level.sendParticles(
            primary ? INSTANT_SPELL : ParticleTypes.WITCH,
            summoned.getX(),
            summoned.getY(),
            summoned.getZ(),
            16,
            1.0,
            summoned.getBbHeight(),
            1.0,
            0.0
        );
        if (primary) {
            summoned.playAmbientSound();
        }
    }

    private static void instantSpellParticles(final ServerLevel level, final BlockPos center) {
        level.sendParticles(
            INSTANT_SPELL,
            center.getX() + 0.5,
            center.getY() + 1.0,
            center.getZ() + 0.5,
            16,
            0.5,
            1.0,
            0.5,
            0.0
        );
    }

    private static void graveyardMist(final ServerLevel level, final BlockPos center) {
        level.sendParticles(
            ParticleTypes.EXPLOSION,
            center.getX() + 0.5,
            center.getY(),
            center.getZ() + 0.5,
            64,
            16.0,
            4.0,
            16.0,
            0.0
        );
    }

    private static void applyEffect(
        final ServerLevel level,
        final BlockPos center,
        final int radius,
        final net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect
    ) {
        final double centerX = center.getX() + 0.5;
        final double centerY = center.getY();
        final double centerZ = center.getZ() + 0.5;
        final double radiusSquared = (double) radius * radius;
        final var bounds = new AABB(
            centerX - radius,
            centerY - radius,
            centerZ - radius,
            centerX + radius,
            centerY + radius,
            centerZ + radius
        );
        final var targets = level.getEntitiesOfClass(LivingEntity.class, bounds, entity ->
            entity.distanceToSqr(centerX, centerY, centerZ) <= radiusSquared
        );
        targets.forEach(entity -> entity.addEffect(new MobEffectInstance(effect, SUSTAINED_DURATION, 0)));
    }

    private static int drainGrowth(final ServerLevel level, final BlockPos center, final long activationTick) {
        final BlockPos cropPos = center.offset(
            level.getRandom().nextInt(DRAIN_RADIUS * 2 + 1) - DRAIN_RADIUS,
            -2 + Math.floorMod(activationTick, 30) / 5,
            level.getRandom().nextInt(DRAIN_RADIUS * 2 + 1) - DRAIN_RADIUS
        );
        final var state = level.getBlockState(cropPos);
        if (!state.is(WarlockeryTags.Blocks.RITUAL_CROPS)
            || !(state.getBlock() instanceof CropBlock crop)
            || crop.getAge(state) <= 0) {
            return 0;
        }
        level.setBlockAndUpdate(cropPos, crop.getStateForAge(crop.getAge(state) - 1));

        level.sendParticles(
            ParticleTypes.WITCH,
            center.getX() + 0.5,
            center.getY() + 1.0,
            center.getZ() + 0.5,
            8,
            0.3,
            0.5,
            0.3,
            0.0
        );

        final var undead = level.getEntitiesOfClass(
            LivingEntity.class,
            new AABB(
                center.getX() - DRAIN_RADIUS,
                center.getY() - DRAIN_RADIUS,
                center.getZ() - DRAIN_RADIUS,
                center.getX() + DRAIN_RADIUS,
                center.getY() + DRAIN_RADIUS,
                center.getZ() + DRAIN_RADIUS
            ),
            entity -> entity.isAlive()
                && entity.typeHolder().is(EntityTypeTags.UNDEAD)
                && entity.getMaxHealth() > 0.0F
                && entity.getHealth() < entity.getMaxHealth()
        );
        undead.forEach(entity -> {
            entity.heal(entity.getMaxHealth() * 0.1F);
            level.sendParticles(
                ParticleTypes.HEART,
                entity.getX(),
                entity.getY() + entity.getBbHeight() * 0.6,
                entity.getZ(),
                4,
                0.3,
                0.3,
                0.3,
                0.0
            );
        });
        return 1;
    }

    public enum Effect {
        SUMMON_SPECTRE("brazier_summon_spectre"),
        SUMMON_BANSHEE("brazier_summon_banshee"),
        SUMMON_POLTERGEIST("brazier_summon_poltergeist"),
        GRAVEYARD_MIST("brazier_graveyard_mist"),
        ANGUISH_OF_THE_DEAD("brazier_anguish_of_the_dead"),
        FORTIFICATION_OF_THE_CORPSE("brazier_fortification_of_the_corpse"),
        DEATHLY_VEIL("brazier_deathly_veil"),
        DRAIN_GROWTH("brazier_drain_growth");

        private static final Map<String, Effect> BY_PATH = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(Effect::recipePath, effect -> effect));
        private final String recipePath;

        Effect(final String recipePath) {
            this.recipePath = recipePath;
        }

        public String recipePath() {
            return recipePath;
        }

        public static Optional<Effect> fromRecipe(final Identifier recipeId) {
            return Optional.ofNullable(BY_PATH.get(recipeId.getPath()));
        }
    }
}
