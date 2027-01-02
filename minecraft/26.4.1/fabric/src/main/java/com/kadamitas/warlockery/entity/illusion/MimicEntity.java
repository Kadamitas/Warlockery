package com.kadamitas.warlockery.entity.illusion;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.block.MirrorDisguise;
import com.kadamitas.warlockery.block.MirrorWorld;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.entity.ArcaneMonster;
import com.kadamitas.warlockery.entity.EntityPresentationSync;
import com.kadamitas.warlockery.entity.illusion.MimicryRules.Species;
import com.kadamitas.warlockery.ritual.hex.HexEntityMarkers;
import com.kadamitas.warlockery.util.DataParsing;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Registered separately for each illusion. The species controls its AI, sound and initial phase. */
public final class MimicEntity extends ArcaneMonster implements RangedAttackMob {
    private @Nullable MirrorCombat mirrorCombat;
    private static final String REFLECTED_TARGET_KEY = "WarlockeryReflectedTarget";

    /** Every mimic stores its two bounded counters beneath this one key. */
    public static final String STATE_KEY = "WarlockeryMimicry";
    private static final EntityDataAccessor<Byte> DATA_PRESENTATION_PHASE =
        SynchedEntityData.defineId(MimicEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> DATA_PRESENTATION_ACCEPTED_HITS =
        SynchedEntityData.defineId(MimicEntity.class, EntityDataSerializers.INT);

    private static final ResolvableProfile NO_PROFILE = ResolvableProfile.createUnresolved(Util.NIL_UUID);
    private static final EntityDataAccessor<ResolvableProfile> DATA_REFLECTED_PROFILE =
        SynchedEntityData.defineId(MimicEntity.class, EntityDataSerializers.RESOLVABLE_PROFILE);
    private static final EntityDataAccessor<Boolean> DATA_REFLECTED_WOLFMAN =
        SynchedEntityData.defineId(MimicEntity.class, EntityDataSerializers.BOOLEAN);
    private boolean reflectedVampire;

    private final MimicryRuntime.Core core;

    public MimicEntity(final EntityType<? extends Monster> type, final Level level, final Species species) {
        super(type, level, species.kind());
        this.core = new MimicryRuntime.Core(species);
        entityData.set(DATA_PRESENTATION_PHASE, EntityPresentationSync.encode(species.routine()));
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        // Entity constructs the data table before the species is available.
        builder.define(DATA_PRESENTATION_PHASE, (byte) 0);
        builder.define(DATA_PRESENTATION_ACCEPTED_HITS, 0);
        builder.define(DATA_REFLECTED_PROFILE, NO_PROFILE);
        builder.define(DATA_REFLECTED_WOLFMAN, false);
    }

    Species mimicSpecies() {
        return core.species;
    }

    MimicryRuntime.Core mimicCore() {
        return core;
    }

    public final MimicryRules.Phase presentationPhase() {
        return EntityPresentationSync.decode(entityData.get(DATA_PRESENTATION_PHASE),
            mimicSpecies().routine());
    }

    public final int presentationAcceptedHits() {
        return entityData.get(DATA_PRESENTATION_ACCEPTED_HITS);
    }

    private void syncPresentationFromRuntime() {
        final byte phase = EntityPresentationSync.encode(core.phase());
        final int acceptedHits = core.acceptedHits();
        if (entityData.get(DATA_PRESENTATION_PHASE) != phase) {
            entityData.set(DATA_PRESENTATION_PHASE, phase);
        }
        if (entityData.get(DATA_PRESENTATION_ACCEPTED_HITS) != acceptedHits) {
            entityData.set(DATA_PRESENTATION_ACCEPTED_HITS, acceptedHits);
        }
    }

    /** An illusion conjured by Insanity exists only for its victim. */
    @Override
    public boolean broadcastToPlayer(final ServerPlayer player) {
        return super.broadcastToPlayer(player) && HexEntityMarkers.threat(this)
            .map(marker -> marker.targetId().equals(player.getUUID())).orElse(true);
    }

    /** Send the same visible profile to players arriving before the first combat tick. */
    @Override
    public void startSeenByPlayer(final ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (mimicSpecies() == Species.PRESENTED_LIKENESS && reflectedProfile() == null) {
            reflectedTargetIdentity().map(id -> player.level().getServer().getPlayerList().getPlayer(id))
                .ifPresent(owner -> entityData.set(DATA_REFLECTED_PROFILE, MirrorDisguise.appearance(owner)));
        }
    }

    public @Nullable ResolvableProfile reflectedProfile() {
        final ResolvableProfile profile = entityData.get(DATA_REFLECTED_PROFILE);
        return NO_PROFILE.equals(profile) ? null : profile;
    }

    public Optional<UUID> reflectedPlayer() {
        return Optional.ofNullable(reflectedProfile()).map(profile -> profile.partialProfile().id());
    }

    Optional<UUID> reflectedTargetIdentity() {
        return DataParsing.uuid(WarlockeryEntityData.get(this), REFLECTED_TARGET_KEY);
    }

    public boolean isMirrorGuardian() {
        return entityTags().contains("warlockery.mirror_guardian") && mimicSpecies() == Species.PRESENTED_LIKENESS;
    }

    public boolean reflectsWolfman() {
        return entityData.get(DATA_REFLECTED_WOLFMAN);
    }

    public boolean reflectsVampire() {
        return reflectedVampire;
    }

    void showReflection(final @Nullable ResolvableProfile skin, final boolean wolfman, final boolean vampire) {
        entityData.set(DATA_REFLECTED_PROFILE, skin == null ? NO_PROFILE : skin);
        entityData.set(DATA_REFLECTED_WOLFMAN, wolfman);
        reflectedVampire = vampire;
    }

    @Override
    public void performRangedAttack(final LivingEntity target, final float power) {
        if (isMirrorGuardian() && level() instanceof ServerLevel level) MirrorCombat.shoot(this, level, target, power);
    }

    @Override public boolean fireImmune() { return isMirrorGuardian() || super.fireImmune(); }

    @Override
    public void die(final DamageSource source) {
        super.die(source);
        if (isMirrorGuardian() && level() instanceof ServerLevel) MirrorWorld.defeated(this);
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        if (isMirrorGuardian()) {
            spawnAtLocation(level, ModBlocks.ALL.get("demonheart").get());
        } else {
            super.dropCustomDeathLoot(level, source, killedByPlayer);
        }
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        ArcaneCreature.addLookGoals(this, goalSelector);
    }

    @Override
    protected void customServerAiStep(final ServerLevel level) {
        super.customServerAiStep(level);
        if (HexEntityMarkers.threat(this).isPresent()) return;
        if (isMirrorGuardian()) {
            if (mirrorCombat == null) {
                xpReward = 50;
                mirrorCombat = new MirrorCombat(this, goalSelector, targetSelector);
            }
            mirrorCombat.tick(level);
            return;
        }
        MimicryRuntime.tick(this, level);
        syncPresentationFromRuntime();
    }

    @Override
    public void remove(final RemovalReason reason) {
        if (!isRemoved()) {
            MimicryRuntime.cancel(this);
        }
        super.remove(reason);
    }

    /**
     * Only an effective positive loss mints an attribution. A truthy call that removed no health
     * and no absorption is not an accepted-damage event, and only a causing {@link LivingEntity}
     * may be attributed at all.
     */
    @Override
    public boolean hurtServer(final ServerLevel level, final DamageSource source, final float amount) {
        if (HexEntityMarkers.threat(this).isPresent()) return false;
        if (isMirrorGuardian()) return super.hurtServer(level, source, Math.min(6.0F, amount));
        final float before = getHealth() + getAbsorptionAmount();
        final boolean hurt = super.hurtServer(level, source, amount);
        if (hurt && getHealth() + getAbsorptionAmount() < before
            && source.getEntity() instanceof LivingEntity attacker) {
            MimicryRuntime.onAcceptedDamage(this, attacker);
        }
        return hurt;
    }

    /** A quiet mimic in its routine or spent phase does not block the night. */
    @Override
    public boolean isPreventingPlayerRest(final ServerLevel level, final Player player) {
        final Species species = mimicSpecies();
        final MimicryRules.Phase phase = core.phase();
        return phase != species.routine() && phase != species.spent()
            && super.isPreventingPlayerRest(level, player);
    }

    /**
     * Daylight neutrality is structural rather than an override: a mimic is a {@link Monster} and
     * not a {@code Zombie}, so no sunlight combustion path exists to suppress. The previous bodies
     * needed {@code ArcaneMob.isSunSensitive()} returning false only because they inherited one.
     */

    // ---------------------------------------------------------------- preserved identity

    private boolean hasReflectionVoice() {
        return mimicSpecies() == Species.PRESENTED_LIKENESS && HexEntityMarkers.threat(this).isEmpty();
    }

    @Override
    protected SoundEvent getAmbientSound() {
        if (hasReflectionVoice()) return super.getAmbientSound();
        return switch (mimicSpecies()) {
            case HOLLOW_FUSE -> SoundEvents.CREEPER_HURT;
            case THRESHOLD_WEAVER -> SoundEvents.SPIDER_AMBIENT;
            case HOLLOW_DECOY, PRESENTED_LIKENESS -> SoundEvents.ZOMBIE_AMBIENT;
        };
    }

    @Override
    protected final SoundEvent getHurtSound(final DamageSource source) {
        return hasReflectionVoice() ? super.getHurtSound(source) : SoundEvents.ZOMBIE_HURT;
    }

    @Override
    protected final SoundEvent getDeathSound() {
        return hasReflectionVoice() ? super.getDeathSound() : SoundEvents.ZOMBIE_DEATH;
    }

    @Override
    protected void playStepSound(final BlockPos pos, final BlockState blockState) {
        if (isMirrorGuardian()) {
            final var step = blockState.getSounds(level());
            step.stepSound().ifPresent(sound -> playSound(sound.value(), step.volume() * 0.15F, step.pitch()));
        } else {
            playSound(SoundEvents.ZOMBIE_STEP, 0.15F, 1.0F);
        }
    }

    @Override
    protected void populateDefaultEquipmentSlots(
        final RandomSource random,
        final DifficultyInstance difficulty
    ) {
    }

    @Override
    public final @Nullable SpawnGroupData finalizeSpawn(
        final ServerLevelAccessor level,
        final DifficultyInstance difficulty,
        final EntitySpawnReason reason,
        final @Nullable SpawnGroupData groupData
    ) {
        final SpawnGroupData result = super.finalizeSpawn(level, difficulty, reason, groupData);
        normalizeLifecycle();
        // The registry-owned attribute baseline is exact. The generic Mob random follow-range spawn
        // bonus would make every exact-attribute assertion nondeterministic.
        final AttributeInstance followRange = getAttribute(Attributes.FOLLOW_RANGE);
        if (followRange != null) {
            followRange.removeModifier(RANDOM_SPAWN_BONUS_ID);
        }
        setDeltaMovement(Vec3.ZERO);
        return result;
    }

    /**
     * The adult empty lifecycle. Every equipment slot is cleared without spawning a replacement
     * drop, so legacy copied player gear on an existing saved mimic disappears with no loot change
     * and no item entity created. Every drop chance on those slots was already zero.
     */
    public void normalizeLifecycle() {
        setCanPickUpLoot(false);
        ArcaneCreature.clearEquipment(this);
        setTarget(null);
    }

    // ---------------------------------------------------------------- persistence

    @Override
    protected void addAdditionalSaveData(final ValueOutput output) {
        super.addAdditionalSaveData(output);
        MimicryRuntime.writeSaveData(this, output, STATE_KEY);
        if (isMirrorGuardian()) {
            final ResolvableProfile face = reflectedProfile();
            if (face != null) output.store("ReflectedProfile", ResolvableProfile.CODEC, face);
            output.putBoolean("ReflectedWolfman", reflectsWolfman());
            output.putBoolean("ReflectedVampire", reflectsVampire());
        }
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput input) {
        super.readAdditionalSaveData(input);
        MimicryRuntime.readSaveData(this, input, STATE_KEY);
        if (isMirrorGuardian()) {
            final var face = input.read("ReflectedProfile", ResolvableProfile.CODEC)
                .or(() -> input.read("ReflectedSkin", UUIDUtil.CODEC).map(ResolvableProfile::createUnresolved));
            showReflection(face.orElse(null),
                input.getBooleanOr("ReflectedWolfman", false), input.getBooleanOr("ReflectedVampire", false));
        }
        normalizeLifecycle();
        syncPresentationFromRuntime();
    }
}
