package com.kadamitas.warlockery.entity.spectral;

import com.kadamitas.warlockery.brew.BrewNightmare;
import com.kadamitas.warlockery.entity.ArcaneMob;
import com.kadamitas.warlockery.entity.EntityPresentationSync;
import com.kadamitas.warlockery.registry.ModSounds;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Ordinary steeds retain their mount behavior. A summoned Nightmare pursues its named victim. */
public class SpectralSteedEntity extends ArcaneMob {
    private static final String STATE_KEY = "WarlockerySpectralSteed";
    private static final int PRESENTATION_BALKING = 1;
    private static final int PRESENTATION_RESTING = 1 << 1;
    private static final int PRESENTATION_WARNING = 1 << 2;
    private static final EntityDataAccessor<Byte> DATA_PRESENTATION_GAIT =
        SynchedEntityData.defineId(SpectralSteedEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> DATA_PRESENTATION_BOND =
        SynchedEntityData.defineId(SpectralSteedEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_PRESENTATION_FATIGUE =
        SynchedEntityData.defineId(SpectralSteedEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> DATA_PRESENTATION_FLAGS =
        SynchedEntityData.defineId(SpectralSteedEntity.class, EntityDataSerializers.BYTE);

    private static final EntityDataAccessor<Boolean> HAUNTING =
        SynchedEntityData.defineId(SpectralSteedEntity.class, EntityDataSerializers.BOOLEAN);
    private @Nullable BrewNightmare apparition;

    private SpectralSteedState steedState = SpectralSteedState.empty();

    public SpectralSteedEntity(
        final EntityType<? extends Zombie> type,
        final Level level,
        final CreatureKind kind
    ) {
        super(type, level, kind);
        if (!SpectralSteedRules.isSteed(kind)) {
            throw new IllegalArgumentException("SpectralSteedEntity only bodies the steeds: " + kind);
        }
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PRESENTATION_GAIT,
            EntityPresentationSync.encode(SpectralSteedRules.Gait.HALT));
        builder.define(HAUNTING, false);
        builder.define(DATA_PRESENTATION_BOND, 0);
        builder.define(DATA_PRESENTATION_FATIGUE, 0);
        builder.define(DATA_PRESENTATION_FLAGS, (byte) 0);
    }

    public void beginHaunting(BrewNightmare nightmare) {
        apparition = nightmare;
        entityData.set(HAUNTING, true);
        targetSelector.removeAllGoals(goal -> true);
        goalSelector.removeAllGoals(goal -> true);
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.0, true));
        setCanBreakDoors(true);
        xpReward = 25;
    }

    @Override
    protected ModSounds.Voice voice() {
        return isHaunting() ? ModSounds.voice(CreatureKind.NIGHTMARE) : super.voice();
    }

    public boolean isHaunting() {
        return entityData.get(HAUNTING);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (HAUNTING.equals(key)) refreshDimensions();
    }

    @Override
    public EntityDimensions getDefaultDimensions(Pose pose) {
        return isHaunting() ? EntityDimensions.scalable(0.6F, 1.8F) : super.getDefaultDimensions(pose);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return (apparition == null || apparition.victim().equals(target.getUUID())) && super.canAttack(target);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        return isHaunting() ? InteractionResult.PASS : super.mobInteract(player, hand);
    }

    @Override
    public boolean fireImmune() {
        return isHaunting() || super.fireImmune();
    }

    @Override
    public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
        return !isHaunting() && super.causeFallDamage(distance, multiplier, source);
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        return apparition == null ? super.doHurtTarget(level, target) : apparition.strike(level, this, target);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (apparition == null) return super.hurtServer(level, source, amount);
        return !apparition.shielded(level, this, source) && super.hurtServer(level, source, Math.min(15, amount));
    }

    @Override
    protected void dropFromLootTable(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        if (apparition == null && (creatureKind() != CreatureKind.NIGHTMARE
                || !com.kadamitas.warlockery.dream.SpiritWorldRuntime.isSpiritWorld(level))) {
            super.dropFromLootTable(level, source, killedByPlayer);
        }
        else BrewNightmare.drop(level, this, source);
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        if (apparition == null) super.dropCustomDeathLoot(level, source, killedByPlayer);
    }

    @Override
    protected void tickProfiledBehavior(ServerLevel level) {
        if (apparition == null) super.tickProfiledBehavior(level);
    }

    public SpectralSteedState steedState() {
        return steedState;
    }

    public void setSteedState(final SpectralSteedState state) {
        steedState = state == null ? SpectralSteedState.empty() : state;
        syncPresentationFromRuntime();
    }

    public SpectralSteedRules.Gait presentationGait() {
        return EntityPresentationSync.decode(entityData.get(DATA_PRESENTATION_GAIT),
            SpectralSteedRules.Gait.HALT);
    }

    public int presentationBond() {
        return entityData.get(DATA_PRESENTATION_BOND);
    }

    public int presentationFatigue() {
        return entityData.get(DATA_PRESENTATION_FATIGUE);
    }

    public boolean presentationBalking() {
        return EntityPresentationSync.flag(entityData.get(DATA_PRESENTATION_FLAGS),
            PRESENTATION_BALKING);
    }

    public boolean presentationResting() {
        return EntityPresentationSync.flag(entityData.get(DATA_PRESENTATION_FLAGS),
            PRESENTATION_RESTING);
    }

    public boolean presentationWarning() {
        return EntityPresentationSync.flag(entityData.get(DATA_PRESENTATION_FLAGS),
            PRESENTATION_WARNING);
    }

    private void syncPresentationFromRuntime() {
        final byte gait = EntityPresentationSync.encode(steedState.gait());
        int flags = 0;
        if (steedState.balking()) flags |= PRESENTATION_BALKING;
        if (steedState.resting()) flags |= PRESENTATION_RESTING;
        if (steedState.warningTelegraphs() > 0L) flags |= PRESENTATION_WARNING;
        final byte presentationFlags = (byte) flags;
        if (entityData.get(DATA_PRESENTATION_GAIT) != gait) entityData.set(DATA_PRESENTATION_GAIT, gait);
        if (entityData.get(DATA_PRESENTATION_BOND) != steedState.bond()) {
            entityData.set(DATA_PRESENTATION_BOND, steedState.bond());
        }
        if (entityData.get(DATA_PRESENTATION_FATIGUE) != steedState.fatigue()) {
            entityData.set(DATA_PRESENTATION_FATIGUE, steedState.fatigue());
        }
        if (entityData.get(DATA_PRESENTATION_FLAGS) != presentationFlags) {
            entityData.set(DATA_PRESENTATION_FLAGS, presentationFlags);
        }
    }

    /**
     * The generic tactical and ambient layers stand aside while the owner is steering, because both
     * of them issue navigation and would fight the rider for it. Unridden, both still run, so hay
     * rest and the shared pack doctrine keep working exactly as before.
     */
    @Override
    protected void tickSpecializedActivity(final ServerLevel level) {
        if (apparition != null) {
            apparition.tick(level, this);
            return;
        }
        if (!SpectralSteedRuntime.carryingOwner(this)) {
            super.tickSpecializedActivity(level);
        }
        SpectralSteedRuntime.tick(this, level);
        syncPresentationFromRuntime();
    }

    /** The shared mount speed, scaled by the band this steed has actually reached. */
    @Override
    protected float getRiddenSpeed(final Player controller) {
        return super.getRiddenSpeed(controller)
            * SpectralSteedRules.gaitSpeedFactor(steedState.gait());
    }

    /** A balking steed accepts no steering, and the rider stays on it throughout. */
    @Override
    protected Vec3 getRiddenInput(final Player controller, final Vec3 selfInput) {
        return super.getRiddenInput(controller, selfInput)
            .scale(SpectralSteedRules.riddenInputScale(steedState.balking()));
    }

    /** Mounting starts a ride episode: transient bands and per-ride accumulators reset. */
    @Override
    protected void addPassenger(final Entity passenger) {
        super.addPassenger(passenger);
        setSteedState(steedState.episodeStart());
    }

    /** Dismounting ends it, leaving every durable fact in place. */
    @Override
    protected void removePassenger(final Entity passenger) {
        super.removePassenger(passenger);
        setSteedState(steedState.episodeEnd());
    }

    @Override
    public Vec3 getDismountLocationForPassenger(final LivingEntity passenger) {
        return level() instanceof ServerLevel level
            ? SpectralSteedRuntime.dismountLocation(this, level)
            : super.getDismountLocationForPassenger(passenger);
    }

    @Override
    protected void addAdditionalSaveData(final ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (apparition != null) output.store("HauntingVictim", UUIDUtil.CODEC, apparition.victim());
        output.store(STATE_KEY, CompoundTag.CODEC, steedState.write(creatureKind()));
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput input) {
        super.readAdditionalSaveData(input);
        input.read("HauntingVictim", UUIDUtil.CODEC).ifPresent(id -> beginHaunting(new BrewNightmare(id)));
        setSteedState(input.read(STATE_KEY, CompoundTag.CODEC)
            .map(tag -> SpectralSteedState.read(tag, creatureKind()))
            .orElseGet(SpectralSteedState::empty));
        syncPresentationFromRuntime();
    }
}
