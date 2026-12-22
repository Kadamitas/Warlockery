package com.kadamitas.warlockery.entity.coven;

import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.ArcaneMonster;
import com.kadamitas.warlockery.entity.boss.BossAction;
import com.kadamitas.warlockery.entity.boss.BossFighter;
import com.kadamitas.warlockery.entity.coven.HedgeCroneRules.Mode;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * Dedicated F13 Hedge Crone: an independent boundary-anchored encounter built on a ground
 * {@code Monster} shell rather than the vanilla Zombie lifecycle. It installs only a float goal,
 * bounded LOOK-only goals, and one attack-only close-defense goal; every target, destination, and
 * navigation call belongs to {@link HedgeCroneRuntime}. The registered ID, display name,
 * dimensions, category, attributes, XP, loot and texture are untouched.
 *
 * <p>Deliberately not a Circle Mage, a shared practitioner, or a social variant of one: the Crone
 * has no owner, no roster, no aura, no peer report, and no conclave.</p>
 */
public final class HedgeCroneEntity extends ArcaneMonster implements BossFighter {
    /** The exact registry-owned baseline. Declared here only so normalization can restore it. */
    public static final double BASE_MAX_HEALTH = 60.0D;
    public static final double BASE_ATTACK_DAMAGE = 9.0D;
    public static final double BASE_ARMOR = 6.0D;
    public static final double BASE_FOLLOW_RANGE = 35.0D;
    public static final double BASE_MOVEMENT_SPEED = 0.23D;

    private static final EntityDataAccessor<Long> DATA_MOVE =
        SynchedEntityData.defineId(HedgeCroneEntity.class, EntityDataSerializers.LONG);
    private final BossAction action = new BossAction(this, DATA_MOVE);

    @Override
    public BossAction bossAction() {
        return action;
    }

    static final String STATE_KEY = "WarlockeryHedgeCroneState";

    private static final EntityDataAccessor<Byte> DATA_ACTIVITY =
        SynchedEntityData.defineId(HedgeCroneEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> DATA_WARD_PREPARED =
        SynchedEntityData.defineId(HedgeCroneEntity.class, EntityDataSerializers.BOOLEAN);

    private final HedgeCroneRuntime.TransientState croneTransient = new HedgeCroneRuntime.TransientState();
    private HedgeCroneState croneState = HedgeCroneState.empty();

    public HedgeCroneEntity(final EntityType<? extends Monster> type, final Level level) {
        super(type, level, CreatureKind.HEDGE_CRONE);
        this.xpReward = 10;
        normalizeLifecycle();
    }

    public HedgeCroneState croneState() {
        return croneState;
    }

    public void setCroneState(final HedgeCroneState state) {
        croneState = state == null ? HedgeCroneState.empty() : state;
    }

    public HedgeCroneRuntime.TransientState croneTransient() {
        return croneTransient;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new CovenDefenseGoal(this));
        ArcaneCreature.addLookGoals(this, goalSelector);
    }

    @Override
    protected void customServerAiStep(final ServerLevel level) {
        super.customServerAiStep(level);
        HedgeCroneRuntime.tick(this, level);
    }

    @Override
    public boolean canAttack(final LivingEntity target) {
        return super.canAttack(target) && HedgeCroneRuntime.legalTarget(this, target);
    }

    /**
     * The spell retains its target separately. Keep the close-defense goal idle through the
     * full cast and recovery even when a new attacker enters melee range.
     */
    @Override
    public void setTarget(final @Nullable LivingEntity target) {
        if (target != null && action.active()) return;
        if (target != null && !HedgeCroneRules.mayRetarget(
            croneState.action().action(),
            croneState.action().targetId().orElse(null),
            target.getUUID()
        )) {
            return;
        }
        super.setTarget(target);
    }

    @Override
    protected InteractionResult mobInteract(final Player player, final InteractionHand hand) {
        // The Hedge Crone has no recruitment, binding, offering, or trade surface at all.
        return super.mobInteract(player, hand);
    }

    @Override
    public boolean hurtServer(final ServerLevel level, final DamageSource source, final float amount) {
        final float before = getHealth() + getAbsorptionAmount();
        final boolean hurt = super.hurtServer(level, source, amount);
        final float accepted = before - (getHealth() + getAbsorptionAmount());
        if (hurt && accepted > 0.0F) {
            HedgeCroneRuntime.onAcceptedDamage(this, level, source, accepted);
        }
        return hurt;
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_MOVE, 0L);
        builder.define(DATA_ACTIVITY, (byte) Mode.IDLE.ordinal());
        builder.define(DATA_WARD_PREPARED, false);
    }

    public Mode presentationActivity() {
        final int stored = entityData.get(DATA_ACTIVITY);
        final Mode[] modes = Mode.values();
        return stored >= 0 && stored < modes.length ? modes[stored] : Mode.IDLE;
    }

    public boolean presentationWardPrepared() {
        return entityData.get(DATA_WARD_PREPARED);
    }

    /** Server-derived presentation only. No client fact is ever accepted. */
    public void syncPresentation(final Mode mode, final boolean wardPrepared) {
        final byte encoded = (byte) mode.ordinal();
        if (entityData.get(DATA_ACTIVITY) != encoded) {
            entityData.set(DATA_ACTIVITY, encoded);
        }
        if (entityData.get(DATA_WARD_PREPARED) != wardPrepared) {
            entityData.set(DATA_WARD_PREPARED, wardPrepared);
        }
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
     * Removes the legacy Zombie lifecycle: empties every equipment slot without a replacement
     * drop, strips the baby and random/leader/reinforcement spawn modifiers including the generic
     * {@code Mob} follow-range bonus so exact attribute assertions stay deterministic, restores the
     * declared registry bases, and clamps health to the normalized maximum.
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
        setHealth(Math.min(getHealth(), getMaxHealth()));
    }

    @Override
    protected void addAdditionalSaveData(final ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.store(STATE_KEY, CompoundTag.CODEC, croneState.write());
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput input) {
        super.readAdditionalSaveData(input);
        action.cancel();
        final String dimension = level().dimension().identifier().toString();
        croneState = input.read(STATE_KEY, CompoundTag.CODEC)
            .map(tag -> HedgeCroneState.read(tag, dimension))
            .orElse(HedgeCroneState.empty());
        croneTransient.resetForLoad();
        normalizeLifecycle();
        setTarget(null);
        getNavigation().stop();
        syncPresentation(croneState.mode(), croneState.work().wardPrepared());
    }
}
