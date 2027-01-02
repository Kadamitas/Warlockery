package com.kadamitas.warlockery.entity.spirit;

import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.behavior.CreatureBehavior;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.registry.ModSounds;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Shared flight, sounds and spawn setup for the non-hostile flying spirits. */
public abstract class SpectralEntity extends PathfinderMob implements ArcaneCreature {
    static final TagKey<Block> SOUL_LIGHTS = WarlockeryTags.Blocks.SOUL_LIGHTS;
    static final double ROUTE_SPEED = 1.0D;
    static final double ESCAPE_SPEED = 1.2D;

    private final CreatureKind spectralKind;

    protected SpectralEntity(
        final EntityType<? extends PathfinderMob> type,
        final Level level,
        final CreatureKind kind
    ) {
        super(type, level);
        this.spectralKind = kind;
        this.moveControl = new FlyingMoveControl<>(this, 20, true);
        this.xpReward = 3;
        setNoGravity(true);
    }

    @Override
    public final CreatureKind creatureKind() {
        return spectralKind;
    }

    /** Each spirit runtime controls movement and targeting. */
    @Override
    protected void registerGoals() {
        ArcaneCreature.addLookGoals(this, goalSelector);
    }

    @Override
    protected PathNavigation createNavigation(final Level level) {
        return ArcaneCreature.flightNavigation(this, level);
    }

    @Override
    protected void checkFallDamage(
        final double ya,
        final boolean onGround,
        final BlockState onState,
        final BlockPos pos
    ) {
    }

    @Override
    protected void playStepSound(final BlockPos pos, final BlockState blockState) {
    }

    /** Only Spirit and Lost Soul may bind. Finish their current episode in the same interaction. */
    @Override
    protected InteractionResult mobInteract(final Player player, final InteractionHand hand) {
        if (spectralKind != CreatureKind.SPIRIT && spectralKind != CreatureKind.LOST_SOUL) {
            return super.mobInteract(player, hand);
        }
        final Optional<UUID> before = CreatureBehaviorState.owner(this);
        final InteractionResult result = CreatureBehavior.forKind(spectralKind).interact(this, player, hand);
        final Optional<UUID> after = CreatureBehaviorState.owner(this);
        if (before.isEmpty() && after.isPresent() && level() instanceof ServerLevel serverLevel) {
            onBindingCommitted(serverLevel, after.orElseThrow());
        }
        return result == InteractionResult.PASS ? super.mobInteract(player, hand) : result;
    }

    protected void onBindingCommitted(final ServerLevel level, final UUID owner) {
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ModSounds.voice(creatureKind()).ambient().get();
    }

    @Override
    protected SoundEvent getHurtSound(final DamageSource source) {
        return ModSounds.voice(creatureKind()).hurt().get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.voice(creatureKind()).death().get();
    }

    @Override
    protected void populateDefaultEquipmentSlots(
        final net.minecraft.util.RandomSource random,
        final DifficultyInstance difficulty
    ) {
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(
        final ServerLevelAccessor level,
        final DifficultyInstance difficulty,
        final EntitySpawnReason reason,
        final @Nullable SpawnGroupData groupData
    ) {
        final SpawnGroupData result = super.finalizeSpawn(level, difficulty, reason, groupData);
        normalizeEquipment();
        // The registry-owned Vex attribute baseline is exact; the generic Mob random
        // follow-range spawn bonus would make it nondeterministic.
        final AttributeInstance followRange = getAttribute(Attributes.FOLLOW_RANGE);
        if (followRange != null) {
            followRange.removeModifier(RANDOM_SPAWN_BONUS_ID);
        }
        setDeltaMovement(Vec3.ZERO);
        return result;
    }

    protected final void normalizeEquipment() {
        ArcaneCreature.clearEquipment(this);
    }

    // ---------------------------------------------------------------- shared mechanics

    /**
     * The exact audited owner aura, preserved byte for byte from the generic writer that used to
     * own it: ambient, invisible Night Vision for 240 ticks. Nothing else is applied.
     */
    static void applyOwnerAura(final LivingEntity owner, final int durationTicks) {
        owner.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, durationTicks, 0, true, false));
    }

    static Optional<LivingEntity> resolveOwner(final Mob creature, final ServerLevel level) {
        return CreatureBehaviorState.owner(creature)
            .map(level::getEntity)
            .filter(LivingEntity.class::isInstance)
            .map(LivingEntity.class::cast)
            .filter(LivingEntity::isAlive);
    }

    static String dimensionOf(final ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    /**
     * Search at most 13 x 5 x 13 loaded blocks. Spirits consider the first 16 lights in scan
     * order. Lost souls consider the whole box. Equal distances use the signed packed position.
     */
    static Optional<BlockPos> nearestSoulLight(final ServerLevel level, final BlockPos origin, final int maxLights) {
        final int radius = 6, height = 2;
        if (!envelopeLoaded(level, origin, radius, height)) return Optional.empty();

        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int matches = 0;
        int bestDistance = Integer.MAX_VALUE;
        long best = 0L;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -height; dy <= height; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                    if (!level.getBlockState(cursor).is(SOUL_LIGHTS)) continue;
                    final int distance = dx * dx + dy * dy + dz * dz;
                    if (distance < bestDistance || (distance == bestDistance && cursor.asLong() < best)) {
                        bestDistance = distance;
                        best = cursor.asLong();
                    }
                    if (++matches == maxLights || distance == 0) return Optional.of(BlockPos.of(best));
                }
            }
        }
        return matches == 0 ? Optional.empty() : Optional.of(BlockPos.of(best));
    }

    /**
     * Bounded soul-light envelope check. The complete 2r+1 by 2v+1 by 2r+1 box must already be
     * loaded before any read happens, so a scan never forces a chunk and never crosses into an
     * unloaded neighbour.
     */
    static boolean envelopeLoaded(
        final ServerLevel level,
        final BlockPos center,
        final int horizontalRadius,
        final int verticalRadius
    ) {
        return verticalRadius >= 0 && level.hasChunksAt(
            center.getX() - horizontalRadius, center.getZ() - horizontalRadius,
            center.getX() + horizontalRadius, center.getZ() + horizontalRadius
        );
    }
}
