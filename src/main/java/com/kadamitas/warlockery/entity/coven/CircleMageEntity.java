package com.kadamitas.warlockery.entity.coven;

import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.ArcaneMonster;
import com.kadamitas.warlockery.entity.behavior.CreatureBehavior;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.coven.CircleMageRules.Mode;
import com.kadamitas.warlockery.item.CovenRosterData;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.minecraft.util.ProblemReporter;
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
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** Circle Mages earn their place in a coven through a task, then study and defend their owner. */
public final class CircleMageEntity extends ArcaneMonster {
    /** The exact registry-owned baseline. Declared here only so normalization can restore it. */
    public static final double BASE_MAX_HEALTH = 20.0D;
    public static final double BASE_ATTACK_DAMAGE = 3.0D;
    public static final double BASE_ARMOR = 2.0D;
    public static final double BASE_FOLLOW_RANGE = 35.0D;
    public static final double BASE_MOVEMENT_SPEED = 0.23D;

    static final String STATE_KEY = "WarlockeryCircleMageState";

    private static final EntityDataAccessor<Byte> DATA_ACTIVITY =
        SynchedEntityData.defineId(CircleMageEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> DATA_FOCUS_PREPARED =
        SynchedEntityData.defineId(CircleMageEntity.class, EntityDataSerializers.BOOLEAN);

    private final CreatureBehavior covenBehavior = CreatureBehavior.forKind(CreatureKind.CIRCLE_MAGE);
    private final CircleMageRuntime.TransientState mageTransient = new CircleMageRuntime.TransientState();
    private final CircleMageRecruitment recruitment = new CircleMageRecruitment();
    private CircleMageState mageState = CircleMageState.empty();
    private final CircleMagePotions potions = new CircleMagePotions();
    private int visitTicks = -1;

    public CircleMageEntity(final EntityType<? extends Monster> type, final Level level) {
        super(type, level, CreatureKind.CIRCLE_MAGE);
        this.xpReward = 5;
        normalizeLifecycle();
    }

    public CircleMageState mageState() {
        return mageState;
    }

    public void setMageState(final CircleMageState state) {
        mageState = state == null ? CircleMageState.empty() : state;
    }

    public CircleMageRuntime.TransientState mageTransient() {
        return mageTransient;
    }

    public Optional<UUID> warlockeryOwner() {
        return CreatureBehaviorState.owner(this);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        ArcaneCreature.addLookGoals(this, goalSelector);
    }

    @Override
    protected void customServerAiStep(final ServerLevel level) {
        super.customServerAiStep(level);
        CircleMageRuntime.tick(this, level);
        potions.tick(this);
    }

    CircleMagePotions potions() {
        return potions;
    }

    /** Capture the single recallable body before removing it from the world. */
    public boolean returnToCoven(final ServerLevel level) {
        if (!remember(level)) return false;
        level.sendParticles(ParticleTypes.PORTAL, getX(), getY(0.5), getZ(), 24, 0.4, 0.8, 0.4, 0.2);
        discard();
        return true;
    }

    private boolean remember(final ServerLevel level) {
        final UUID owner = warlockeryOwner().orElse(null);
        if (owner == null || !isAlive() || isPassenger() || isVehicle() || isLeashed()) return false;
        final TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registryAccess());
        saveWithoutId(output);
        return CovenRosterData.get(level).remember(owner, this, output.buildResult());
    }

    /** Older saves only list UUIDs. Adopt a real body once it loads, never invent a replacement. */
    void beginVisit(final ServerLevel level) {
        if (remember(level)) visitTicks = 1200;
    }

    @Override
    public void tick() {
        super.tick();
        if (visitTicks < 0 || !(level() instanceof ServerLevel level) || !isAlive()) return;
        if (visitTicks > 0) visitTicks--;
        if (visitTicks == 0 && (getTarget() == null || !getTarget().isAlive())) {
            returnToCoven(level);
        }
    }

    // A summoned visit lives in the coven save. Never write a second body into an unloaded
    // chunk. Keep the normal shouldBeSaved contract so the chunk manager still unloads it.
    @Override
    public boolean saveAsPassenger(final ValueOutput output) {
        if (visitTicks < 0) return super.saveAsPassenger(output);
        // A visit can end at chunk save before the timeout. Keep wounds, effects and names.
        if (!isRemoved() && level() instanceof ServerLevel server && server.getServer().isSameThread()) {
            remember(server);
        }
        return false;
    }

    @Override
    public boolean canAttack(final LivingEntity target) {
        return super.canAttack(target)
            && covenBehavior.canAttack(this, target)
            && CircleMageRuntime.legalTarget(this, target);
    }

    /**
     * Enforces the immutable action target. During a bolt windup no closer candidate and no
     * external {@code setTarget} call may replace the frozen identity; an explicit clear is always
     * allowed because cancellation is the runtime's own decision.
     */
    @Override
    public void setTarget(final @Nullable LivingEntity target) {
        if (target != null && !CircleMageRules.mayRetarget(
            mageState.action().action(),
            mageState.action().targetId().orElse(null),
            target.getUUID()
        )) {
            return;
        }
        super.setTarget(target);
    }

    CircleMageRecruitment recruitment() {
        return recruitment;
    }

    @Override
    protected InteractionResult mobInteract(final Player player, final InteractionHand hand) {
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        return covenBehavior.interact(this, player, hand);
    }

    @Override
    protected float getDamageAfterMagicAbsorb(final DamageSource source, final float amount) {
        final float damage = super.getDamageAfterMagicAbsorb(source, amount);
        if (!source.is(DamageTypeTags.WITCH_RESISTANT_TO)) return damage;
        // NeoForge applies the container's final value after this hook, as it does for vanilla witches.
        damageContainers.peek().setReduction(DamageContainer.Reduction.INNATE_RESISTANCE, damage * 0.85F);
        return damage * 0.15F;
    }

    @Override
    public boolean hurtServer(final ServerLevel level, final DamageSource source, final float amount) {
        if (source.getEntity() == this) return false;
        final float before = getHealth() + getAbsorptionAmount();
        final boolean hurt = super.hurtServer(level, source, amount);
        if (hurt && before - (getHealth() + getAbsorptionAmount()) > 0.0F) {
            CircleMageRuntime.onAcceptedDamage(this, level, source);
        }
        return hurt;
    }

    /** Cancels bolt, study, conclave, report, and destination state after an explicit Seer call. */
    public void onSeerRecall(final ServerLevel level, final BlockPos circleCenter) {
        CircleMageRuntime.onSeerRecall(this, level, circleCenter);
        beginVisit(level);
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ACTIVITY, (byte) Mode.IDLE.ordinal());
        builder.define(DATA_FOCUS_PREPARED, false);
    }

    public Mode presentationActivity() {
        final int stored = entityData.get(DATA_ACTIVITY);
        final Mode[] modes = Mode.values();
        return stored >= 0 && stored < modes.length ? modes[stored] : Mode.IDLE;
    }

    public boolean presentationFocusPrepared() {
        return entityData.get(DATA_FOCUS_PREPARED);
    }

    public void syncPresentation(final Mode mode, final boolean focusPrepared) {
        final byte encoded = (byte) mode.ordinal();
        if (entityData.get(DATA_ACTIVITY) != encoded) {
            entityData.set(DATA_ACTIVITY, encoded);
        }
        if (entityData.get(DATA_FOCUS_PREPARED) != focusPrepared) {
            entityData.set(DATA_FOCUS_PREPARED, focusPrepared);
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
     * Removes the legacy Zombie lifecycle and the audited route-dependent finalization difference:
     * ritual creation, structure gathering, and spawn eggs now all produce the identical
     * empty-handed Mage with the declared registry bases and no arbitrary loot pickup.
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
        recruitment.save(output);
        output.store(STATE_KEY, CompoundTag.CODEC, mageState.write());
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput input) {
        super.readAdditionalSaveData(input);
        recruitment.load(input);
        final String dimension = level().dimension().identifier().toString();
        mageState = input.read(STATE_KEY, CompoundTag.CODEC)
            .map(tag -> CircleMageState.read(tag, dimension))
            .orElse(CircleMageState.empty());
        mageTransient.resetForLoad();
        normalizeLifecycle();
        setTarget(null);
        getNavigation().stop();
        syncPresentation(mageState.mode(), mageState.study().focusPrepared());
    }
}
