package com.kadamitas.warlockery.entity.guardian;

import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.ArcaneMonster;
import com.kadamitas.warlockery.entity.EntityPresentationSync;
import com.kadamitas.warlockery.entity.boss.BossAction;
import com.kadamitas.warlockery.entity.boss.BossFighter;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.guardian.IronboundSentinelRules.Phase;
import com.kadamitas.warlockery.entity.guardian.IronboundSentinelRules.SocketAct;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * Dedicated F36 Ironbound Sentinel: a charge-bound ward keeper on a plain ground {@code Monster}
 * shell with no {@code Zombie} lifecycle at all.
 *
 * <p>It records the station it was made on, seats a durable four-state charge, keeps a small ward
 * around that station by inspecting one persisted quadrant bearing at a time, bars and repels only
 * what it can actually see inside that ward, never pursues past its tether, accumulates strain while
 * its charge cannot be discharged, and stands itself down at the cap. One deliberate open-handed
 * socket act seats or draws the charge. A ritual guard reserves that control for its caster.</p>
 *
 * <p>Everything the species does is owned by {@link IronboundSentinelRuntime}, which is the sole
 * navigation writer. The goal selector holds only {@code JUMP} and {@code LOOK} work and the target
 * selector is empty, so no vanilla goal can take navigation or pick a target behind the runtime's
 * back. Deliberately absent: the Drowned conversion and its underwater timer, reinforcement
 * summoning, baby and jockey variants, door breaking, turtle-egg destruction, village travel, random
 * strolling, {@code HurtByTargetGoal}, loot pickup and sunlight combustion.</p>
 */
public final class IronboundSentinelEntity extends ArcaneMonster implements BossFighter {
    private static final EntityDataAccessor<Long> DATA_MOVE =
        SynchedEntityData.defineId(IronboundSentinelEntity.class, EntityDataSerializers.LONG);
    private final BossAction action = new BossAction(this, DATA_MOVE);

    @Override
    public BossAction bossAction() {
        return action;
    }

    /**
     * The exact values in effect today. The kind matches no rule in {@code ATTRIBUTE_FACTORY_RULES}
     * and no arm of {@code groundAttributes}, so the registry supplies the bare
     * {@code Zombie.createAttributes()} result: follow range 35.0, movement speed 0.23, attack
     * damage 3.0, armor 2.0 and the {@code MAX_HEALTH} attribute default of 20.0 inherited through
     * {@code Monster.createMonsterAttributes()}. F36 declares no new number; it restores the one
     * already in effect so a route-dependent finalization cannot change it.
     */
    public static final double BASE_MAX_HEALTH = 20.0D;
    public static final double BASE_ATTACK_DAMAGE = 3.0D;
    public static final double BASE_ARMOR = 2.0D;
    public static final double BASE_FOLLOW_RANGE = 35.0D;
    public static final double BASE_MOVEMENT_SPEED = 0.23D;
    /** The inherited experience reward, {@code Monster}'s own value, restated so it cannot drift. */
    public static final int XP_REWARD = 5;

    static final String STATE_KEY = "WarlockerySentinelState";
    private static final String RITUAL_GUARD_KEY = "WarlockeryRitualGuard";
    private static final EntityDataAccessor<Boolean> DATA_PRESENTATION_CHARGED =
        SynchedEntityData.defineId(IronboundSentinelEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> DATA_PRESENTATION_PHASE =
        SynchedEntityData.defineId(IronboundSentinelEntity.class, EntityDataSerializers.BYTE);

    private final IronboundSentinelRuntime.TransientState sentinelTransient =
        new IronboundSentinelRuntime.TransientState();
    private IronboundSentinelState sentinelState = IronboundSentinelState.empty();
    private boolean ritualGuard;
    private long fetishUntil;

    public IronboundSentinelEntity(final EntityType<? extends Monster> type, final Level level) {
        super(type, level, CreatureKind.IRONBOUND_SENTINEL);
        this.xpReward = XP_REWARD;
        normalizeLifecycle();
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_MOVE, 0L);
        builder.define(DATA_PRESENTATION_CHARGED, true);
        builder.define(DATA_PRESENTATION_PHASE, EntityPresentationSync.encode(Phase.STILLED));
    }

    public IronboundSentinelState sentinelState() {
        return sentinelState;
    }

    public void setSentinelState(final IronboundSentinelState state) {
        sentinelState = state == null ? IronboundSentinelState.empty() : state;
        syncPresentationFromRuntime();
    }

    public boolean presentationCharged() {
        return entityData.get(DATA_PRESENTATION_CHARGED);
    }

    public Phase presentationPhase() {
        return EntityPresentationSync.decode(entityData.get(DATA_PRESENTATION_PHASE), Phase.STILLED);
    }

    private void syncPresentationFromRuntime() {
        final boolean charged = sentinelState.charge().mayAct();
        final byte phase = EntityPresentationSync.encode(sentinelTransient.phase());
        if (entityData.get(DATA_PRESENTATION_CHARGED) != charged) {
            entityData.set(DATA_PRESENTATION_CHARGED, charged);
        }
        if (entityData.get(DATA_PRESENTATION_PHASE) != phase) {
            entityData.set(DATA_PRESENTATION_PHASE, phase);
        }
    }

    public IronboundSentinelRuntime.TransientState sentinelTransient() {
        return sentinelTransient;
    }

    /** Called on the newly created guardian before it is added to the world. */
    public void bindGuard(final UUID casterId, final BlockPos station) {
        if (ritualGuard || !CreatureBehaviorState.bind(this, casterId)) {
            throw new IllegalStateException("The Sentinel is already bound");
        }
        ritualGuard = true;
        setSentinelState(IronboundSentinelState.empty().stationedAt(station));
        setPersistenceRequired();
    }

    /** A fetish calls a temporary keeper. Its post and its lifetime survive unloading. */
    public void guardFetish(final BlockPos post, final long until) {
        ritualGuard = true;
        fetishUntil = until;
        setSentinelState(IronboundSentinelState.empty().stationedAt(post));
        setPersistenceRequired();
        entityTags().add(CreatureBehaviorState.NO_DROPS);
        xpReward = 0;
    }

    public boolean isFetishGuard() {
        return fetishUntil > 0;
    }

    @Override
    public void tick() {
        if (!level().isClientSide() && isFetishGuard() && level().getGameTime() >= fetishUntil) {
            discard();
            return;
        }
        super.tick();
    }

    public boolean isRitualGuard() {
        return ritualGuard;
    }

    @Override
    public void checkDespawn() {
        // Mob checks the type's Peaceful exclusion before the usual persistence flag.
        if (!ritualGuard || level().getDifficulty() != Difficulty.PEACEFUL) {
            super.checkDespawn();
        }
    }

    @Override
    protected boolean considersEntityAsAlly(final Entity other) {
        if (ritualGuard && (other instanceof Player || other instanceof AbstractVillager
            || other instanceof IronGolem || other instanceof IronboundSentinelEntity)) {
            return true;
        }
        return super.considersEntityAsAlly(other);
    }

    public Optional<UUID> warlockeryOwner() {
        return CreatureBehaviorState.owner(this);
    }

    /**
     * {@code JUMP} and {@code LOOK} only. Nothing here owns {@code MOVE} or {@code TARGET}: the
     * runtime is the sole navigation writer and the target selector stays permanently empty, so the
     * three-writer contention the audit records cannot recur.
     */
    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(9, ArcaneCreature.lookOnly(this));
    }

    @Override
    protected void customServerAiStep(final ServerLevel level) {
        super.customServerAiStep(level);
        IronboundSentinelRuntime.tick(this, level);
        syncPresentationFromRuntime();
    }

    /**
     * The ordered charge legality function is the final absolute gate on offence. The Sentinel can
     * only ever strike what its own runtime has already bound, which is what stops an external
     * {@code setTarget} from turning a ward keeper into a hunter.
     */
    @Override
    public boolean canAttack(final LivingEntity target) {
        return super.canAttack(target) && IronboundSentinelRuntime.legalSubject(this, target);
    }

    /**
     * The socket act. It is a pure predicate over the interaction, never a tick, and its default arm
     * is an ordinary {@link InteractionResult#PASS} so a failed act stays an ordinary click rather
     * than a swallowed one. Only the caster can switch a ritual guard on or off.
     */
    @Override
    protected InteractionResult mobInteract(final Player player, final InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !(level() instanceof ServerLevel server)) {
            return super.mobInteract(player, hand);
        }
        final SocketAct act = IronboundSentinelRuntime.socketDecision(this, player);
        return switch (act) {
            case SEAT, DRAW -> IronboundSentinelRuntime.applySocketAct(this, server, act);
            case PASS -> super.mobInteract(player, hand);
        };
    }

    @Override
    public boolean hurtServer(final ServerLevel level, final DamageSource source, final float amount) {
        // Vanilla golems can set a target on collision without checking team allegiance.
        if (ritualGuard && source.getEntity() instanceof IronGolem golem) {
            if (golem.getTarget() == this) golem.setTarget(null);
            return false;
        }
        final float before = getHealth() + getAbsorptionAmount();
        final boolean hurt = super.hurtServer(level, source, amount);
        if (hurt && before - (getHealth() + getAbsorptionAmount()) > 0.0F) {
            IronboundSentinelRuntime.onAcceptedDamage(this, level, source);
        }
        return hurt;
    }

    /**
     * A {@code MONSTER} standing in somebody's base must not block the night. The species has no
     * sleep relationship in any phase and in any charge state.
     */
    @Override
    public boolean isPreventingPlayerRest(final ServerLevel level, final Player player) {
        return false;
    }

    /** Removal for any reason drops every held scratch, so nothing outlives the entity. */
    @Override
    public void remove(final RemovalReason reason) {
        IronboundSentinelRuntime.onRemoved(this);
        super.remove(reason);
    }

    /** The phase currently in force, transient and always normalized from the durable charge. */
    public Phase phase() {
        return sentinelTransient.phase();
    }

    public Optional<BlockPos> station() {
        return sentinelState.station();
    }

    @Override
    protected void playStepSound(final BlockPos position, final BlockState state) {
        playSound(SoundEvents.ZOMBIE_STEP, 0.15F, 1.0F);
    }

    @Override
    protected void populateDefaultEquipmentSlots(
        final RandomSource random,
        final DifficultyInstance difficulty
    ) {
        normalizeLifecycle();
    }

    /**
     * The one place a route-dependent difference could still enter. {@code Mob.finalizeSpawn} adds a
     * random follow-range bonus modifier; normalizing after {@code super} strips it, so a spawn-egg
     * Sentinel, a command-summoned one and a datapack one carry byte-identical statistics.
     */
    @Override
    public @Nullable SpawnGroupData finalizeSpawn(
        final ServerLevelAccessor level,
        final DifficultyInstance difficulty,
        final EntitySpawnReason reason,
        final @Nullable SpawnGroupData groupData
    ) {
        final SpawnGroupData result = super.finalizeSpawn(level, difficulty, reason, groupData);
        normalizeLifecycle();
        return result;
    }

    /**
     * Removes the legacy Zombie lifecycle and restores the declared bases. The Sentinel carries no
     * equipment at any point and never picks any up, which is a deliberate, player-visible removal
     * of the one path by which the current mob can drop anything.
     */
    public void normalizeLifecycle() {
        setCanPickUpLoot(false);
        ArcaneCreature.clearEquipment(this);
        restoreLegacyBase(Attributes.MAX_HEALTH, BASE_MAX_HEALTH);
        restoreLegacyBase(Attributes.ATTACK_DAMAGE, BASE_ATTACK_DAMAGE);
        restoreLegacyBase(Attributes.ARMOR, BASE_ARMOR);
        restoreLegacyBase(Attributes.FOLLOW_RANGE, BASE_FOLLOW_RANGE);
        restoreLegacyBase(Attributes.MOVEMENT_SPEED, BASE_MOVEMENT_SPEED);
        restoreLegacyBase(Attributes.KNOCKBACK_RESISTANCE, null);
        // The attribute survives on the registry-owned supplier even though no Zombie code can read
        // it any more. Pinning the base at zero means an old save that was carrying a randomized
        // reinforcement chance cannot keep it.
        restoreLegacyBase(Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0.0D);
        setHealth(Math.min(getHealth(), getMaxHealth()));
    }

    @Override
    protected void addAdditionalSaveData(final ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.store(STATE_KEY, CompoundTag.CODEC, sentinelState.write());
        if (ritualGuard) output.putBoolean(RITUAL_GUARD_KEY, true);
        if (isFetishGuard()) output.putLong("FetishUntil", fetishUntil);
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput input) {
        super.readAdditionalSaveData(input);
        ritualGuard = input.getBooleanOr(RITUAL_GUARD_KEY, false);
        if (ritualGuard) setPersistenceRequired();
        fetishUntil = input.getLongOr("FetishUntil", 0L);
        if (isFetishGuard()) xpReward = 0;
        sentinelState = input.read(STATE_KEY, CompoundTag.CODEC)
            .map(IronboundSentinelState::read)
            .orElseGet(IronboundSentinelState::empty);
        action.cancel();
        sentinelTransient.resetForLoad();
        normalizeLifecycle();
        setTarget(null);
        getNavigation().stop();
        syncPresentationFromRuntime();
    }
}
