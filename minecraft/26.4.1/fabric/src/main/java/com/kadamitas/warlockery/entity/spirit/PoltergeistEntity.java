package com.kadamitas.warlockery.entity.spirit;

import com.kadamitas.warlockery.entity.EntityPresentationSync;
import com.kadamitas.warlockery.entity.spirit.PoltergeistRules.Phase;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** A summoned household spirit whose thrown props can deal damage. */
public final class PoltergeistEntity extends SpectralEntity {
    static final String STATE_KEY = "WarlockeryPoltergeist";
    private static final EntityDataAccessor<Byte> DATA_PRESENTATION_PHASE =
        SynchedEntityData.defineId(PoltergeistEntity.class, EntityDataSerializers.BYTE);

    private static final EntityDataAccessor<Byte> DATA_PROP =
        SynchedEntityData.defineId(PoltergeistEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> DATA_PROP_HIDDEN =
        SynchedEntityData.defineId(PoltergeistEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Long> DATA_LIFT_END =
        SynchedEntityData.defineId(PoltergeistEntity.class, EntityDataSerializers.LONG);

    private final PoltergeistRuntime.TransientState scratch = new PoltergeistRuntime.TransientState();
    private PoltergeistState state = PoltergeistState.empty();

    public PoltergeistEntity(final EntityType<? extends PathfinderMob> type, final Level level) {
        super(type, level, CreatureKind.POLTERGEIST);
    }

    public PoltergeistState poltergeistState() {
        return state;
    }

    public void setPoltergeistState(final PoltergeistState updated) {
        final Phase previous = state.phase();
        state = updated == null ? PoltergeistState.empty() : updated;
        if (previous != state.phase()) {
            if (state.phase() == Phase.LIFT) {
                // This timestamp only drives rendering. The attack still counts loaded ticks.
                entityData.set(DATA_LIFT_END, level().getGameTime() + state.episode().phaseRemainingTicks());
            } else if (state.phase() == Phase.LURK) {
                clearProp();
            }
        }
        EntityPresentationSync.setPhase(entityData, DATA_PRESENTATION_PHASE, state.phase());
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(DATA_PRESENTATION_PHASE, EntityPresentationSync.encode(Phase.LURK));
        entityData.define(DATA_PROP, (byte) -1);
        entityData.define(DATA_PROP_HIDDEN, false);
        entityData.define(DATA_LIFT_END, 0L);
    }

    /** The selected orbit slot, or -1 when idle or throwing a real item. */
    public int propIndex() {
        return entityData.get(DATA_PROP);
    }

    public boolean propHidden() {
        return entityData.get(DATA_PROP_HIDDEN);
    }

    public float throwProgress(final float partialTick) {
        if (propIndex() < 0 || propHidden()) {
            return 0.0F;
        }
        return switch (presentationPhase()) {
            case LIFT -> {
                final float left = entityData.get(DATA_LIFT_END) - level().getGameTime() - partialTick;
                yield Math.clamp(1.0F - left / PoltergeistRules.LIFT_TICKS, 0.0F, 1.0F);
            }
            case THROW -> entityData.get(DATA_LIFT_END) > 0L ? 1.0F : 0.0F;
            default -> 0.0F;
        };
    }

    void selectOrbitProp() {
        if (propIndex() < 0) {
            entityData.set(DATA_PROP, (byte) scratch.nextProp);
            scratch.propId = null;
        }
    }

    void setPropHidden(final boolean hidden) {
        if (hidden) {
            entityData.set(DATA_LIFT_END, 0L);
        }
        entityData.set(DATA_PROP_HIDDEN, hidden);
    }

    void clearProp() {
        entityData.set(DATA_PROP, (byte) -1);
        setPropHidden(false);
        entityData.set(DATA_LIFT_END, 0L);
    }

    public Phase presentationPhase() {
        return EntityPresentationSync.decode(entityData.get(DATA_PRESENTATION_PHASE), Phase.LURK);
    }

    public PoltergeistRuntime.TransientState poltergeistTransient() {
        return scratch;
    }

    @Override
    public boolean canAttack(final LivingEntity target) {
        return PoltergeistRules.canAttack();
    }

    @Override
    protected void customServerAiStep(final ServerLevel level) {
        super.customServerAiStep(level);
        PoltergeistRuntime.tick(this, level);
    }

    @Override
    public boolean hurtServer(final ServerLevel level, final DamageSource source, final float amount) {
        final boolean hurt = super.hurtServer(level, source, amount);
        if (hurt && amount > 0.0F) {
            PoltergeistRuntime.onAcceptedDamage(this, level, source, amount);
        }
        return hurt;
    }

    @Override
    protected void addAdditionalSaveData(final ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.store(STATE_KEY, CompoundTag.CODEC, state.write());
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput input) {
        super.readAdditionalSaveData(input);
        state = input.read(STATE_KEY, CompoundTag.CODEC)
            .map(PoltergeistState::read)
            .orElse(PoltergeistState.empty());
        EntityPresentationSync.setPhase(entityData, DATA_PRESENTATION_PHASE, state.phase());
        scratch.resetForLoad();
        clearProp();
        normalizeEquipment();
        setNoGravity(true);
    }
}
