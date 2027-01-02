package com.kadamitas.warlockery.entity.spirit;

import com.kadamitas.warlockery.entity.EntityPresentationSync;
import com.kadamitas.warlockery.entity.behavior.CreatureBehavior;
import com.kadamitas.warlockery.entity.spirit.BansheeRules.Mode;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** The Banshee accepts dust offerings and reacts to damage through its own runtime. */
public final class BansheeEntity extends SpectralEntity {
    static final String STATE_KEY = "WarlockeryBanshee";
    private static final EntityDataAccessor<Byte> DATA_ACTIVITY =
        SynchedEntityData.defineId(BansheeEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> DATA_PULSE_SEQUENCE =
        SynchedEntityData.defineId(BansheeEntity.class, EntityDataSerializers.INT);

    private final CreatureBehavior dustBehavior = CreatureBehavior.forKind(CreatureKind.BANSHEE);
    private final BansheeRuntime.TransientState bansheeTransient = new BansheeRuntime.TransientState();
    private BansheeState bansheeState = BansheeState.empty();

    public BansheeEntity(final EntityType<? extends PathfinderMob> type, final Level level) {
        super(type, level, CreatureKind.BANSHEE);
    }

    public BansheeState bansheeState() {
        return bansheeState;
    }

    public void setBansheeState(final BansheeState state) {
        bansheeState = state == null ? BansheeState.empty() : state;
    }

    public BansheeRuntime.TransientState bansheeTransient() {
        return bansheeTransient;
    }

    @Override
    public boolean canAttack(final LivingEntity target) {
        return false;
    }

    @Override
    protected void customServerAiStep(final ServerLevel level) {
        super.customServerAiStep(level);
        BansheeRuntime.tick(this, level);
    }

    @Override
    protected InteractionResult mobInteract(final Player player, final InteractionHand hand) {
        final InteractionResult result = dustBehavior.interact(this, player, hand);
        return result == InteractionResult.PASS ? super.mobInteract(player, hand) : result;
    }

    @Override
    public boolean hurtServer(final ServerLevel level, final DamageSource source, final float amount) {
        final boolean hurt = super.hurtServer(level, source, amount);
        if (hurt && amount > 0.0F) {
            BansheeRuntime.onAcceptedDamage(this, level, source);
        }
        return hurt;
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(DATA_ACTIVITY, EntityPresentationSync.encode(Mode.VIGIL));
        entityData.define(DATA_PULSE_SEQUENCE, 0);
    }

    public Mode presentationActivity() {
        return EntityPresentationSync.decode(entityData.get(DATA_ACTIVITY), Mode.VIGIL);
    }

    public int presentationPulseSequence() {
        return entityData.get(DATA_PULSE_SEQUENCE);
    }

    public void syncPresentation(final Mode mode) {
        EntityPresentationSync.setPhase(entityData, DATA_ACTIVITY, mode);
    }

    public void syncPulse() {
        entityData.set(DATA_PULSE_SEQUENCE, entityData.get(DATA_PULSE_SEQUENCE) + 1);
    }

    @Override
    protected void addAdditionalSaveData(final ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.store(STATE_KEY, CompoundTag.CODEC, bansheeState.write());
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput input) {
        super.readAdditionalSaveData(input);
        final String dimension = level().dimension().identifier().toString();
        bansheeState = input.read(STATE_KEY, CompoundTag.CODEC)
            .map(tag -> BansheeState.read(tag, dimension))
            .orElse(BansheeState.empty());
        bansheeTransient.resetForLoad();
        normalizeEquipment();
        setNoGravity(true);
    }
}
