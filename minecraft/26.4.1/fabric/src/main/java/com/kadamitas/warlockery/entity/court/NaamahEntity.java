package com.kadamitas.warlockery.entity.court;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.entity.ArcaneMob;
import com.kadamitas.warlockery.entity.EntityPresentationSync;
import com.kadamitas.warlockery.entity.boss.BossAction;
import com.kadamitas.warlockery.entity.boss.BossFighter;
import com.kadamitas.warlockery.transformation.SupernaturalForm;
import com.kadamitas.warlockery.transformation.SupernaturalProgression;
import com.kadamitas.warlockery.transformation.SupernaturalProgressionRuntime;
import com.kadamitas.warlockery.transformation.SupernaturalState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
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

public final class NaamahEntity extends ArcaneMob implements BossFighter {
    private static final EntityDataAccessor<Long> DATA_MOVE =
        SynchedEntityData.defineId(NaamahEntity.class, EntityDataSerializers.LONG);
    private final BossAction bossAction = new BossAction(this, DATA_MOVE);

    private static final Identifier ZOMBIE_RANDOM_SPAWN_BONUS = Identifier.withDefaultNamespace("zombie_random_spawn_bonus");
    private static final Identifier LEADER_ZOMBIE_BONUS = Identifier.withDefaultNamespace("leader_zombie_bonus");
    private static final EntityDataAccessor<Byte> DATA_PRESENTATION_ACTION =
        SynchedEntityData.defineId(NaamahEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_PRESENTATION_PHASE =
        SynchedEntityData.defineId(NaamahEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> DATA_PRESENTATION_GAZE_MENDING =
        SynchedEntityData.defineId(NaamahEntity.class, EntityDataSerializers.BOOLEAN);
    private final ServerBossEvent courtBossEvent;
    private NaamahCourtState courtState = NaamahCourtState.empty();
    private long regenerationSuppressedUntil;
    private long nextRegenerationAt;

    public NaamahEntity(final EntityType<? extends Zombie> type, final Level level) {
        super(type, level, CreatureKind.NAAMAH);
        setCustomName(Component.translatable("entity.warlockery.naamah"));
        setCustomNameVisible(true);
        courtBossEvent = new ServerBossEvent(
            getUUID(), Component.translatable("entity.warlockery.naamah"),
            BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS
        );
        normalizeLifecycle();
    }

    @Override
    public BossAction bossAction() {
        return bossAction;
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_MOVE, 0L);
        builder.define(DATA_PRESENTATION_ACTION,
            EntityPresentationSync.encode(NaamahCourtRules.Action.NONE));
        builder.define(DATA_PRESENTATION_PHASE,
            EntityPresentationSync.encode(NaamahCourtRules.Phase.ENTHRONED));
        builder.define(DATA_PRESENTATION_GAZE_MENDING, false);
    }

    @Override
    protected void registerGoals() {
        registerMeleeGoals(this, NaamahCourtRuntime::meleeExecutorMayRun);
    }

    @Override
    protected void tickSpecializedActivity(final ServerLevel level) {
        NaamahCourtRuntime.tick(this, level);
        syncPresentationFromRuntime();
    }

    public NaamahCourtState courtState() {
        return courtState;
    }

    public void setCourtState(final NaamahCourtState state) {
        courtState = state == null ? NaamahCourtState.empty() : state;
        syncPresentationFromRuntime();
    }

    public NaamahCourtRules.Action presentationAction() {
        return EntityPresentationSync.decode(entityData.get(DATA_PRESENTATION_ACTION),
            NaamahCourtRules.Action.NONE);
    }

    public NaamahCourtRules.Phase presentationPhase() {
        return EntityPresentationSync.decode(entityData.get(DATA_PRESENTATION_PHASE),
            NaamahCourtRules.Phase.ENTHRONED);
    }

    public boolean presentationGazeMending() {
        return entityData.get(DATA_PRESENTATION_GAZE_MENDING);
    }

    private void syncPresentationFromRuntime() {
        final byte action = EntityPresentationSync.encode(courtState.action());
        final byte phase = EntityPresentationSync.encode(courtState.phase());
        final boolean gazeMending = !bossAction.recovering() && getTarget() != null
            && getHealth() < getMaxHealth()
            && level().getGameTime() >= regenerationSuppressedUntil;
        if (entityData.get(DATA_PRESENTATION_ACTION) != action) {
            entityData.set(DATA_PRESENTATION_ACTION, action);
        }
        if (entityData.get(DATA_PRESENTATION_PHASE) != phase) {
            entityData.set(DATA_PRESENTATION_PHASE, phase);
        }
        if (entityData.get(DATA_PRESENTATION_GAZE_MENDING) != gazeMending) {
            entityData.set(DATA_PRESENTATION_GAZE_MENDING, gazeMending);
        }
    }

    public long regenerationSuppressedUntil() {
        return regenerationSuppressedUntil;
    }

    public void suppressRegenerationUntil(final long tick) {
        regenerationSuppressedUntil = Math.max(regenerationSuppressedUntil, tick);
        syncPresentationFromRuntime();
    }

    public long nextRegenerationAt() {
        return nextRegenerationAt;
    }

    public void setNextRegenerationAt(final long tick) {
        nextRegenerationAt = tick;
    }

    void updateCourtBossBar() {
        courtBossEvent.setProgress(Math.clamp(getHealth() / Math.max(1.0F, getMaxHealth()), 0.0F, 1.0F));
        courtBossEvent.setVisible(isAlive() && !courtState.audienceConcluded());
    }

    @Override
    public void startSeenByPlayer(final ServerPlayer player) {
        super.startSeenByPlayer(player);
        courtBossEvent.addPlayer(player);
        updateCourtBossBar();
    }

    @Override
    public void stopSeenByPlayer(final ServerPlayer player) {
        super.stopSeenByPlayer(player);
        courtBossEvent.removePlayer(player);
    }

    @Override
    public boolean canAttack(final LivingEntity target) {
        return NaamahCourtRuntime.eligibleTarget(this, target) && super.canAttack(target);
    }

    @Override
    public boolean doHurtTarget(final ServerLevel level, final net.minecraft.world.entity.Entity target) {
        return !bossAction.active() && super.doHurtTarget(level, target);
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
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
        final EntitySpawnReason spawnReason,
        final @Nullable SpawnGroupData groupData
    ) {
        final SpawnGroupData finalized = super.finalizeSpawn(
            level, difficulty, spawnReason, new Zombie.ZombieGroupData(false, false)
        );
        normalizeLifecycle();
        return finalized;
    }

    private void normalizeLifecycle() {
        setBaby(false);
        setCanBreakDoors(false);
        setCanPickUpLoot(false);
        for (final EquipmentSlot slot : EquipmentSlot.values()) {
            setItemSlot(slot, ItemStack.EMPTY);
        }
        clearRandomZombieAttributes();
        setPersistenceRequired();
    }

    private void clearRandomZombieAttributes() {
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

    private void removeModifier(final net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                                final Identifier identifier) {
        final AttributeInstance instance = getAttribute(attribute);
        if (instance != null) instance.removeModifier(identifier);
    }

    @Override
    public boolean hurtServer(final ServerLevel level, final DamageSource source, final float amount) {
        if (amount >= getHealth()
            && source.getEntity() instanceof ServerPlayer player
            && player.getStringUUID().equals(WarlockeryEntityData.get(this).getStringOr(
                SupernaturalProgressionRuntime.NAAMAH_TRIAL_OWNER,
                ""
            ))
            && SupernaturalState.getForm(player) == SupernaturalForm.VAMPIRE
            && SupernaturalProgression.level(player, SupernaturalProgression.Path.VAMPIRE) == 6) {
            setHealth(1.0F);
            clearFire();
            setTarget(null);
            getNavigation().stop();
            bossAction.cancel();
            setCourtState(courtState.conclude(player.getUUID()));
            updateCourtBossBar();
            SupernaturalProgressionRuntime.recordNaamahDefeat(player);
            return true;
        }
        final boolean hurt = super.hurtServer(level, source, amount);
        if (hurt) {
            NaamahCourtRuntime.rememberAttacker(this, source.getEntity(), level.getGameTime());
            updateCourtBossBar();
        }
        return hurt;
    }

    @Override
    protected void addAdditionalSaveData(final ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.store("WarlockeryNaamahCourt", CompoundTag.CODEC, courtState.write());
        output.putLong("WarlockeryNaamahRegenSuppressedUntil", regenerationSuppressedUntil);
        output.putLong("WarlockeryNaamahNextRegenerationAt", nextRegenerationAt);
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput input) {
        super.readAdditionalSaveData(input);
        bossAction.cancel();
        courtState = input.read("WarlockeryNaamahCourt", CompoundTag.CODEC)
            .map(tag -> NaamahCourtState.read(tag, level().getGameTime(), getHealth(), getMaxHealth()))
            .orElse(NaamahCourtState.empty().latchPhase(getHealth(), getMaxHealth()));
        regenerationSuppressedUntil = input.getLongOr("WarlockeryNaamahRegenSuppressedUntil", 0L);
        nextRegenerationAt = input.getLongOr("WarlockeryNaamahNextRegenerationAt", 0L);
        normalizeLifecycle();
        syncPresentationFromRuntime();
    }
}
