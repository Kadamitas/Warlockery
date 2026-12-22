package com.kadamitas.warlockery.entity.spirit;

import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.ArcaneMonster;
import com.kadamitas.warlockery.entity.EntityPresentationSync;
import com.kadamitas.warlockery.entity.spirit.SpectreRules.Phase;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import com.kadamitas.warlockery.block.WitchcraftCompatibilityTags;
import com.kadamitas.warlockery.entity.EntityPresence;
import com.kadamitas.warlockery.item.HandOfDeathItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The veil-drawn apparition, summoned at night by the preserved {@code summon_spectre} rite and by
 * the brazier. It keeps its registry id, displayed name, hostile monster category, 0.65 x 1.8
 * dimensions, Vex attribute baseline, three XP, Vex-family sounds, spectral dust drop, spectral and
 * reagent tags, Sentinel and Ghost Walking fetish bindings, its role in {@code bind_death} and its
 * spawn egg exactly, and adds one species motive owned by {@link SpectreRuntime}: a finite
 * telegraphed haunting that delivers Darkness and Weakness once to one appointed witness.
 *
 * <p>An unbound spectre never strikes, never deals damage, never samples or answers a player's motion, never walks,
 * never binds to an owner and never refreshes or spreads a dread. That is what keeps it a different
 * being from the Echo Shade that shares its plan.</p>
 *
 * <p>Deliberately not a Vex, {@link SpiritMob}, {@link SpectralEntity}, {@link ArcaneMob},
 * {@link WingedArcaneMob}, familiar or caster. It stays a {@link Monster} so the shipped hostile
 * identity, peaceful-difficulty despawn and player-rest prevention are unchanged.</p>
 */
public final class SpectreEntity extends ArcaneMonster {
    static final String STATE_KEY = "WarlockerySpectre";
    private static final EntityDataAccessor<Byte> DATA_PRESENTATION_PHASE =
        SynchedEntityData.defineId(SpectreEntity.class, EntityDataSerializers.BYTE);

    private final SpectreRuntime.TransientState scratch = new SpectreRuntime.TransientState();
    private SpectreState state = SpectreState.empty();
    private long defendUntil;
    private java.util.UUID prey;
    private String preyType = "";
    private int nextStrike;

    public boolean isDefender() {
        return defendUntil > 0;
    }

    public void defendAgainst(final LivingEntity target, final long until) {
        defendUntil = until;
        prey = target.getUUID();
        preyType = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString();
        setTarget(target);
        entityTags().add(com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState.NO_DROPS);
        xpReward = 0;
        setPersistenceRequired();
    }

    @Override
    public void tick() {
        if (!level().isClientSide() && isDefender() && level().getGameTime() >= defendUntil) {
            discard();
            return;
        }
        super.tick();
    }

    private boolean eligiblePrey(final LivingEntity other) {
        return other != this && other.isAlive() && !other.isSpectator()
            && !other.typeHolder().is(WitchcraftCompatibilityTags.FETISH_IMMUNE)
            && !(other instanceof net.minecraft.world.entity.player.Player player && player.getAbilities().invulnerable)
            && !(other instanceof net.minecraft.world.entity.Mob mob && EntityPresence.isBoundFamiliar(mob))
            && super.canAttack(other);
    }

    private void defend(final ServerLevel level) {
        final LivingEntity target;
        if (prey != null && level.getEntity(prey) instanceof LivingEntity current && eligiblePrey(current)) {
            target = current;
            if (preyType.isEmpty()) preyType = BuiltInRegistries.ENTITY_TYPE.getKey(current.getType()).toString();
        } else {
            setTarget(null);
            getNavigation().stop();
            if (preyType.isEmpty() || tickCount % 10 != 0) return;
            target = level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(16.0),
                other -> preyType.equals(BuiltInRegistries.ENTITY_TYPE.getKey(other.getType()).toString())
                    && eligiblePrey(other) && hasLineOfSight(other))
                .stream().min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            if (target == null) return;
            prey = target.getUUID();
        }
        if (getTarget() != target) setTarget(target);
        getLookControl().setLookAt(target);
        if (distanceToSqr(target) > 2.25 || !hasLineOfSight(target)) {
            if (tickCount % 5 == 0 || getNavigation().isDone()) getNavigation().moveTo(target, 1.0);
            return;
        }
        getNavigation().stop();
        if (tickCount < nextStrike) return;
        nextStrike = tickCount + 20;
        swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
        HandOfDeathItem.spectreStrike(level, this, target);
    }

    public SpectreEntity(final EntityType<? extends Monster> type, final Level level) {
        super(type, level, CreatureKind.SPECTRE);
        this.moveControl = new FlyingMoveControl<>(this, 20, true);
        this.xpReward = 3;
        setNoGravity(true);
    }

    public SpectreState spectreState() {
        return state;
    }

    public void setSpectreState(final SpectreState updated) {
        state = updated == null ? SpectreState.empty() : updated;
        EntityPresentationSync.setPhase(entityData, DATA_PRESENTATION_PHASE, state.phase());
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(DATA_PRESENTATION_PHASE, EntityPresentationSync.encode(Phase.DRIFT));
    }

    public Phase presentationPhase() {
        return EntityPresentationSync.decode(entityData.get(DATA_PRESENTATION_PHASE), Phase.DRIFT);
    }

    public SpectreRuntime.TransientState spectreTransient() {
        return scratch;
    }

    /**
     * LOOK only. Movement authority belongs exclusively to {@link SpectreRuntime}, and no target
     * goal is ever registered, so no goal can appoint a witness or start an attack.
     */
    @Override
    protected void registerGoals() {
        ArcaneCreature.addLookGoals(this, goalSelector);
    }

    @Override
    protected PathNavigation createNavigation(final Level level) {
        return ArcaneCreature.flightNavigation(this, level);
    }

    @Override
    protected void customServerAiStep(final ServerLevel level) {
        super.customServerAiStep(level);
        if (isDefender()) defend(level);
        else SpectreRuntime.tick(this, level);
    }

    /** Only the short-lived guards raised by a fetish may attack their assigned intruder. */
    @Override
    public boolean canAttack(final LivingEntity target) {
        return isDefender() && target.getUUID().equals(prey) && super.canAttack(target);
    }

    // ---------------------------------------------------------------- preserved identity

    @Override
    protected void checkFallDamage(
        final double ya,
        final boolean onGround,
        final BlockState onState,
        final BlockPos pos
    ) {
    }

    @Override
    protected void playStepSound(final BlockPos pos, final BlockState blockState) {
    }

    @Override
    protected void populateDefaultEquipmentSlots(
        final net.minecraft.util.RandomSource random,
        final DifficultyInstance difficulty
    ) {
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(
        final ServerLevelAccessor level,
        final DifficultyInstance difficulty,
        final EntitySpawnReason reason,
        final @Nullable SpawnGroupData groupData
    ) {
        final SpawnGroupData result = super.finalizeSpawn(level, difficulty, reason, groupData);
        normalizeEquipment();
        // The registry-owned Vex attribute baseline is exact; the generic Mob random follow-range
        // spawn bonus would make it nondeterministic.
        final AttributeInstance followRange = getAttribute(Attributes.FOLLOW_RANGE);
        if (followRange != null) {
            followRange.removeModifier(RANDOM_SPAWN_BONUS_ID);
        }
        setDeltaMovement(Vec3.ZERO);
        return result;
    }

    void normalizeEquipment() {
        ArcaneCreature.clearEquipment(this);
    }

    // ---------------------------------------------------------------- persistence

    @Override
    protected void addAdditionalSaveData(final ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.store(STATE_KEY, CompoundTag.CODEC, state.write());
        if (isDefender() && prey != null) {
            output.putLong("FetishUntil", defendUntil);
            output.putString("FetishPreyType", preyType);
            output.store("FetishPrey", net.minecraft.core.UUIDUtil.CODEC, prey);
        }
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput input) {
        super.readAdditionalSaveData(input);
        final String dimension = level().dimension().identifier().toString();
        state = input.read(STATE_KEY, CompoundTag.CODEC)
            .map(tag -> SpectreState.read(tag, dimension))
            .orElse(SpectreState.empty());
        EntityPresentationSync.setPhase(entityData, DATA_PRESENTATION_PHASE, state.phase());
        scratch.resetForLoad();
        preyType = input.getStringOr("FetishPreyType", "");
        defendUntil = input.getLongOr("FetishUntil", 0L);
        prey = input.read("FetishPrey", net.minecraft.core.UUIDUtil.CODEC).orElse(null);
        if (isDefender()) xpReward = 0;
        normalizeEquipment();
        setNoGravity(true);
    }
}
