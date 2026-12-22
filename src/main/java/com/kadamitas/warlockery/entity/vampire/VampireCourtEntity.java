package com.kadamitas.warlockery.entity.vampire;

import com.kadamitas.warlockery.entity.ArcaneMob;
import com.kadamitas.warlockery.entity.EntityPresentationSync;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

public final class VampireCourtEntity extends ArcaneMob {
    private static final String STATE_KEY = "WarlockeryVampireCourt";
    private static final EntityDataAccessor<Byte> DATA_PRESENTATION_INTENT =
        SynchedEntityData.defineId(VampireCourtEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_PRESENTATION_ROLE =
        SynchedEntityData.defineId(VampireCourtEntity.class, EntityDataSerializers.BYTE);
    private static final Identifier ZOMBIE_RANDOM_SPAWN_BONUS =
        Identifier.withDefaultNamespace("zombie_random_spawn_bonus");
    private static final Identifier LEADER_ZOMBIE_BONUS =
        Identifier.withDefaultNamespace("leader_zombie_bonus");

    private VampireCourtState courtState;

    public VampireCourtEntity(
        final EntityType<? extends Zombie> type,
        final Level level,
        final CreatureKind kind
    ) {
        super(type, level, requireCourtKind(kind));
        courtState = VampireCourtState.empty(kind, level.getGameTime());
        normalizeLifecycle();
    }

    private static CreatureKind requireCourtKind(final CreatureKind kind) {
        if (kind != CreatureKind.VAMPIRE && kind != CreatureKind.BLOOD_THRALL) {
            throw new IllegalArgumentException("VampireCourtEntity requires a court kind");
        }
        return kind;
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(DATA_PRESENTATION_INTENT, (byte) VampireCourtRules.Intent.UNBOUND.ordinal());
        entityData.define(DATA_PRESENTATION_ROLE, (byte) VampireCourtRules.AssaultRole.UNBOUND.ordinal());
    }

    @Override
    protected void registerGoals() {
        registerMeleeGoals(this, VampireCourtRuntime::meleeExecutorMayRun);
    }

    /** Court AI handles both combat and daylight shelter on its own schedule. */
    @Override
    protected void tickSpecializedActivity(final ServerLevel level) {
        VampireCourtRuntime.tick(this, level);
    }

    public VampireCourtState courtState() {
        return courtState;
    }

    public void setCourtState(final VampireCourtState state) {
        courtState = state == null || state.kind() != creatureKind()
            ? VampireCourtState.empty(creatureKind(), level().getGameTime()) : state;
        EntityPresentationSync.setPhase(entityData, DATA_PRESENTATION_INTENT, courtState.intent());
        EntityPresentationSync.setPhase(entityData, DATA_PRESENTATION_ROLE, courtState.assaultRole());
    }

    public VampireCourtRules.Intent presentationIntent() {
        return EntityPresentationSync.decode(entityData.get(DATA_PRESENTATION_INTENT), VampireCourtRules.Intent.UNBOUND);
    }

    public VampireCourtRules.AssaultRole presentationAssaultRole() {
        return EntityPresentationSync.decode(entityData.get(DATA_PRESENTATION_ROLE), VampireCourtRules.AssaultRole.UNBOUND);
    }

    @Override
    public boolean canAttack(final LivingEntity target) {
        return VampireCourtRuntime.eligibleTarget(this, target);
    }

    boolean courtBaseMayAttack(final LivingEntity target) {
        return super.canAttack(target);
    }

    @Override
    public boolean doHurtTarget(final ServerLevel level, final Entity target) {
        final boolean hurt = super.doHurtTarget(level, target);
        if (hurt) VampireCourtRuntime.afterSuccessfulAttack(this, target, level.getGameTime());
        return hurt;
    }

    @Override
    public boolean hurtServer(final ServerLevel level, final DamageSource source, final float amount) {
        final boolean hurt = super.hurtServer(level, source, amount);
        if (hurt) VampireCourtRuntime.rememberAttacker(this, source.getEntity(), level.getGameTime());
        return hurt;
    }

    @Override
    public boolean convertsInWater() {
        return false;
    }

    @Override
    public boolean isUnderWaterConverting() {
        return false;
    }

    @Override
    public boolean killedEntity(final ServerLevel level, final LivingEntity entity, final DamageSource source) {
        return entity instanceof Villager || super.killedEntity(level, entity, source);
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(
        final ServerLevelAccessor level,
        final DifficultyInstance difficulty,
        final EntitySpawnReason reason,
        final @Nullable SpawnGroupData groupData
    ) {
        final SpawnGroupData result = super.finalizeSpawn(
            level, difficulty, reason, new Zombie.ZombieGroupData(false, false)
        );
        normalizeLifecycle();
        return result;
    }

    private void normalizeLifecycle() {
        setBaby(false);
        setCanBreakDoors(false);
        setCanPickUpLoot(false);
        for (final EquipmentSlot slot : EquipmentSlot.values()) setItemSlot(slot, ItemStack.EMPTY);
        removeModifier(Attributes.FOLLOW_RANGE, RANDOM_SPAWN_BONUS_ID);
        removeModifier(Attributes.FOLLOW_RANGE, ZOMBIE_RANDOM_SPAWN_BONUS);
        removeModifier(Attributes.KNOCKBACK_RESISTANCE, RANDOM_SPAWN_BONUS_ID);
        removeModifier(Attributes.MAX_HEALTH, LEADER_ZOMBIE_BONUS);
        removeModifier(Attributes.SPAWN_REINFORCEMENTS_CHANCE, LEADER_ZOMBIE_BONUS);
        final AttributeInstance reinforcement = getAttribute(Attributes.SPAWN_REINFORCEMENTS_CHANCE);
        if (reinforcement != null) {
            reinforcement.removeModifiers();
            reinforcement.setBaseValue(0.0D);
        }
        setHealth(Math.min(getHealth(), getMaxHealth()));
    }

    private void removeModifier(final Holder<Attribute> attribute, final Identifier identifier) {
        final AttributeInstance instance = getAttribute(attribute);
        if (instance != null) instance.removeModifier(identifier);
    }

    @Override
    protected void addAdditionalSaveData(final ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.store(STATE_KEY, CompoundTag.CODEC, courtState.write());
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput input) {
        super.readAdditionalSaveData(input);
        setCourtState(input.read(STATE_KEY, CompoundTag.CODEC)
            .map(tag -> VampireCourtState.read(tag, creatureKind(), level().getGameTime()))
            .orElse(VampireCourtState.empty(creatureKind(), level().getGameTime())));
        normalizeLifecycle();
    }
}
