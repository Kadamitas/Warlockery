package com.kadamitas.warlockery.entity.guardian;

import com.kadamitas.warlockery.entity.ArcaneMonster;
import com.kadamitas.warlockery.entity.EntityPresentationSync;
import com.kadamitas.warlockery.entity.behavior.Ticks;
import com.kadamitas.warlockery.entity.boss.BossAction;
import com.kadamitas.warlockery.entity.boss.BossFighter;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

public final class ThornedPursuerEntity extends ArcaneMonster implements BossFighter {
    public static final double BASE_MAX_HEALTH = 100.0D;
    public static final double BASE_ATTACK_DAMAGE = 11.0D;
    public static final double BASE_ARMOR = 8.0D;
    public static final double BASE_FOLLOW_RANGE = 35.0D;
    public static final double BASE_MOVEMENT_SPEED = 0.23D;
    public static final double BASE_REINFORCEMENT_CHANCE = 0.0D;
    public static final int BASE_XP = 5;
    private static final String STATE_KEY = "WarlockeryThornedPursuerState";
    private static final EntityDataAccessor<Byte> DATA_PRESENTATION_PHASE =
        SynchedEntityData.defineId(ThornedPursuerEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> DATA_NET_READY =
        SynchedEntityData.defineId(ThornedPursuerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final Set<String> LIFECYCLE_MODIFIERS = Set.of(
        "minecraft:baby", "minecraft:random_spawn_bonus", "minecraft:zombie_random_spawn_bonus",
        "minecraft:leader_zombie_bonus", "minecraft:reinforcement_caller_charge",
        "minecraft:reinforcement_callee_charge", "warlockery:thorned_pursuer_course");

    private static final EntityDataAccessor<Long> DATA_MOVE =
        SynchedEntityData.defineId(ThornedPursuerEntity.class, EntityDataSerializers.LONG);
    private final BossAction action = new BossAction(this, DATA_MOVE);
    private final ServerBossEvent huntBar = new ServerBossEvent(getUUID(), getDisplayName(),
        BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.PROGRESS);
    int snareCooldown, escortCooldown, episodeCooldown;
    private final ThornedPursuerRuntime.Transient runtime = new ThornedPursuerRuntime.Transient();

    public ThornedPursuerEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level, CreatureKind.THORNED_PURSUER);
        xpReward = BASE_XP;
        huntBar.setVisible(false);
        normalizeLifecycle();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PRESENTATION_PHASE,
            EntityPresentationSync.encode(ThornedPursuerRules.Phase.ANCHORED));
        builder.define(DATA_NET_READY, true);
        builder.define(DATA_MOVE, 0L);
    }

    @Override public BossAction bossAction() { return action; }

    @Override public boolean fireImmune() { return true; }

    @Override public void startSeenByPlayer(final ServerPlayer player) {
        super.startSeenByPlayer(player);
        huntBar.addPlayer(player);
    }

    @Override public void stopSeenByPlayer(final ServerPlayer player) {
        super.stopSeenByPlayer(player);
        huntBar.removePlayer(player);
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 12.0F));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));
    }

    public ThornedPursuerRuntime.Transient pursuerRuntime() { return runtime; }

    public ThornedPursuerRules.Phase presentationPhase() {
        return EntityPresentationSync.decode(entityData.get(DATA_PRESENTATION_PHASE),
            ThornedPursuerRules.Phase.ANCHORED);
    }

    public boolean presentationNetReady() {
        return entityData.get(DATA_NET_READY);
    }

    void syncPresentationFromRuntime() {
        byte phase = EntityPresentationSync.encode(runtime.phase());
        if (entityData.get(DATA_PRESENTATION_PHASE) != phase) {
            entityData.set(DATA_PRESENTATION_PHASE, phase);
        }
        entityData.set(DATA_NET_READY, snareCooldown == 0);
    }

    private static final int ENTRANCE_TICKS = 150;
    private int entranceTicks;
    private boolean explosiveEntrance;

    public void beginHornEntrance() {
        beginEntrance(true);
    }

    public void beginWickerEntrance() {
        beginEntrance(false);
    }

    private void beginEntrance(boolean explosive) {
        explosiveEntrance = explosive;
        entranceTicks = ENTRANCE_TICKS;
        setHealth(getMaxHealth() / 4.0F);
    }

    @Override protected void customServerAiStep(ServerLevel level) {
        if (entranceTicks > 0) {
            if (entranceTicks % 10 == 0) heal(20.0F);
            if (--entranceTicks == 0) {
                if (explosiveEntrance) {
                    level.explode(this, getX(), getEyeY(), getZ(), 6.0F, Level.ExplosionInteraction.MOB);
                }
                level.levelEvent(LevelEvent.SOUND_WITHER_BOSS_SPAWN, blockPosition(), 0);
            }
            return;
        }
        super.customServerAiStep(level);
        snareCooldown = Ticks.decrementLoaded(snareCooldown);
        escortCooldown = Ticks.decrementLoaded(escortCooldown);
        episodeCooldown = Ticks.decrementLoaded(episodeCooldown);
        ThornedPursuerRuntime.tick(this, level);
        huntBar.setVisible(isAlive() && runtime.dueling());
        if (runtime.dueling()) {
            huntBar.setProgress(Math.clamp(getHealth() / getMaxHealth(), 0F, 1F));
            huntBar.setColor(getHealth() <= getMaxHealth() * 0.5F
                ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.GREEN);
        }
        syncPresentationFromRuntime();
    }

    @Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (entranceTicks > 0 && explosiveEntrance) return false;
        float beforeHealth = getHealth();
        float beforeAbsorption = getAbsorptionAmount();
        boolean accepted = super.hurtServer(level, source, entranceTicks > 0 ? Math.min(15.0F, amount) : amount);
        float acceptedLoss = ThornedPursuerRules.acceptedEffectiveLoss(beforeHealth, beforeAbsorption,
            getHealth(), getAbsorptionAmount());
        if (!isAlive()) {
            action.cancel();
            huntBar.setVisible(false);
        } else if (entranceTicks == 0 && accepted && acceptedLoss > 0.0F && source.getEntity() instanceof LivingEntity attacker) {
            ThornedPursuerRuntime.afterAcceptedDamage(this, level, attacker);
        }
        return accepted;
    }

    @Override public boolean isPreventingPlayerRest(ServerLevel level, Player player) {
        return runtime.phase().ordinal() >= ThornedPursuerRules.Phase.BAY.ordinal()
            && runtime.phase().ordinal() <= ThornedPursuerRules.Phase.BREAK.ordinal();
    }

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        var tag = new CompoundTag();
        tag.putInt("SchemaVersion", 1);
        if (entranceTicks > 0) tag.putInt(explosiveEntrance ? "HornEntrance" : "WickerEntrance", entranceTicks);
        tag.putInt("SnareCooldownRemaining", snareCooldown);
        tag.putInt("EscortCooldownRemaining", escortCooldown);
        tag.putInt("EpisodeCooldownRemaining", episodeCooldown);
        output.store(STATE_KEY, CompoundTag.CODEC, tag);
    }

    private static int readCooldown(CompoundTag tag, String key, int maximum) {
        int ticks = tag.getIntOr(key, 0);
        return ticks > 0 && ticks <= maximum ? ticks : 0;
    }

    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        var tag = input.read(STATE_KEY, CompoundTag.CODEC)
            .filter(saved -> saved.getIntOr("SchemaVersion", 0) == 1).orElseGet(CompoundTag::new);
        entranceTicks = readCooldown(tag, "HornEntrance", ENTRANCE_TICKS);
        explosiveEntrance = entranceTicks > 0;
        if (!explosiveEntrance) entranceTicks = readCooldown(tag, "WickerEntrance", ENTRANCE_TICKS);
        snareCooldown = readCooldown(tag, "SnareCooldownRemaining", ThornedPursuerRules.SNARE_COOLDOWN);
        escortCooldown = readCooldown(tag, "EscortCooldownRemaining", ThornedPursuerRules.ESCORT_COOLDOWN);
        episodeCooldown = readCooldown(tag, "EpisodeCooldownRemaining", ThornedPursuerRules.EPISODE_COOLDOWN);
        normalizeLifecycle();
        runtime.resetForLoad(this);
        syncPresentationFromRuntime();
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                                   EntitySpawnReason reason,
                                                   @Nullable SpawnGroupData groupData) {
        SpawnGroupData result = super.finalizeSpawn(level, difficulty, reason, groupData);
        normalizeLifecycle();
        return result;
    }

    public void normalizeLifecycle() {
        setCanPickUpLoot(false);
        for (EquipmentSlot slot : EquipmentSlot.values()) setItemSlot(slot, ItemStack.EMPTY);
        setAttributeBase(Attributes.MAX_HEALTH, BASE_MAX_HEALTH);
        setAttributeBase(Attributes.ATTACK_DAMAGE, BASE_ATTACK_DAMAGE);
        setAttributeBase(Attributes.ARMOR, BASE_ARMOR);
        setAttributeBase(Attributes.FOLLOW_RANGE, BASE_FOLLOW_RANGE);
        setAttributeBase(Attributes.MOVEMENT_SPEED, BASE_MOVEMENT_SPEED);
        setAttributeBase(Attributes.SPAWN_REINFORCEMENTS_CHANCE, BASE_REINFORCEMENT_CHANCE);
        setHealth(Math.min(getHealth(), getMaxHealth()));
    }

    @Override public void remove(RemovalReason reason) {
        huntBar.removeAllPlayers();
        if (level() instanceof ServerLevel serverLevel) ThornedPursuerRuntime.onRemoved(this, serverLevel);
        else runtime.reset(this);
        super.remove(reason);
    }

    @Override public Entity teleport(TeleportTransition transition) {
        if (level() instanceof ServerLevel serverLevel) ThornedPursuerRuntime.onRemoved(this, serverLevel);
        else runtime.resetForLoad(this);
        Entity arrived = super.teleport(transition);
        if (arrived instanceof ThornedPursuerEntity pursuer) pursuer.pursuerRuntime().resetForLoad(pursuer);
        return arrived;
    }

    private void setAttributeBase(net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                                  double value) {
        var instance = getAttribute(attribute);
        if (instance != null) {
            for (String id : LIFECYCLE_MODIFIERS) instance.removeModifier(net.minecraft.resources.Identifier.parse(id));
            instance.setBaseValue(value);
        }
    }
}
