package com.kadamitas.warlockery.entity.infernal;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.ArcaneMob;
import com.kadamitas.warlockery.entity.EntityPresentationSync;
import com.kadamitas.warlockery.entity.boss.BossAction;
import com.kadamitas.warlockery.entity.boss.BossFighter;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyRules.Intent;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyRules.PhaseState;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyRules.Rank;
import com.kadamitas.warlockery.item.divination.BeastSpeechCharmItem;
import com.kadamitas.warlockery.magic.BranchAbyss;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

public final class InfernalHierarchyEntity extends ArcaneMob implements BossFighter {
    private static final EntityDataAccessor<Long> DATA_MOVE =
        SynchedEntityData.defineId(InfernalHierarchyEntity.class, EntityDataSerializers.LONG);
    private final BossAction bossAction = new BossAction(this, DATA_MOVE);

    public static final String STATE_KEY = "WarlockeryInfernalHierarchy";
    public static final String LEGACY_PHASE_KEY = "WarlockeryAbyssalTormentPhase";
    private static final EntityDataAccessor<Byte> DATA_PRESENTATION_INTENT =
        SynchedEntityData.defineId(InfernalHierarchyEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_PRESENTATION_PHASE =
        SynchedEntityData.defineId(InfernalHierarchyEntity.class, EntityDataSerializers.BYTE);

    private final Set<UUID> regentAttackers = new HashSet<>();
    private final Rank rank;
    private int archfiendRiseTicks;
    private final InfernalHierarchyRuntime.TransientState hierarchyTransient = new InfernalHierarchyRuntime.TransientState();
    private InfernalHierarchyState hierarchyState;

    public InfernalHierarchyEntity(final EntityType<? extends Zombie> type, final Level level, final CreatureKind kind) {
        super(type, level, kind);
        rank = InfernalHierarchyRules.rankOf(kind).orElseThrow(() ->
            new IllegalArgumentException("Not an infernal hierarchy kind: " + kind));
        hierarchyState = InfernalHierarchyState.empty(rank, getUUID(), level.getGameTime());
        goalSelector.removeAllGoals(goal -> true);
        targetSelector.removeAllGoals(goal -> true);
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new CourtMeleeGoal());
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        normalizeHierarchyIdentity();
    }

    private final class CourtMeleeGoal extends MeleeAttackGoal {
        CourtMeleeGoal() {
            super(InfernalHierarchyEntity.this, 1.0D, false);
        }

        @Override
        public boolean canUse() {
            return !specialLocked() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return !specialLocked() && super.canContinueToUse();
        }
    }

    private boolean specialLocked() {
        return archfiendRiseTicks > 0 || bossAction.active() || TideCourtCombat.inTormentPhase(hierarchyState);
    }

    public Rank hierarchyRank() {
        return rank;
    }

    public InfernalHierarchyState hierarchyState() {
        return hierarchyState;
    }

    public void setHierarchyState(final InfernalHierarchyState state) {
        hierarchyState = state == null
            ? InfernalHierarchyState.empty(rank, getUUID(), level().getGameTime())
            : state;
        syncPresentationFromRuntime();
    }

    @Override
    public BossAction bossAction() {
        return bossAction;
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_MOVE, 0L);
        builder.define(DATA_PRESENTATION_INTENT, EntityPresentationSync.encode(Intent.IDLE));
        builder.define(DATA_PRESENTATION_PHASE, EntityPresentationSync.encode(PhaseState.NONE));
    }

    public Intent presentationIntent() {
        return EntityPresentationSync.decode(entityData.get(DATA_PRESENTATION_INTENT), Intent.IDLE);
    }

    public PhaseState presentationPhaseState() {
        return EntityPresentationSync.decode(entityData.get(DATA_PRESENTATION_PHASE), PhaseState.NONE);
    }

    private void syncPresentationFromRuntime() {
        final byte intent = EntityPresentationSync.encode(hierarchyState.intent());
        final byte phase = EntityPresentationSync.encode(hierarchyState.phaseState());
        if (entityData.get(DATA_PRESENTATION_INTENT) != intent) {
            entityData.set(DATA_PRESENTATION_INTENT, intent);
        }
        if (entityData.get(DATA_PRESENTATION_PHASE) != phase) {
            entityData.set(DATA_PRESENTATION_PHASE, phase);
        }
    }

    InfernalHierarchyRuntime.TransientState hierarchyTransient() {
        return hierarchyTransient;
    }

    public int operationalTargetGoalCount() {
        return targetSelector.getAvailableGoals().size();
    }

    public java.util.List<String> operationalGoalNames() {
        return goalSelector.getAvailableGoals().stream()
            .map(goal -> goal.getGoal().getClass().getSimpleName())
            .toList();
    }

    public void beginCauldronSummon() {
        if (rank != Rank.EMBERHORN_ARCHFIEND) return;
        setPersistenceRequired();
        archfiendRiseTicks = 150;
        setHealth(getMaxHealth() * 0.25F);
    }

    @Override
    protected void customServerAiStep(final ServerLevel level) {
        if (archfiendRiseTicks > 0) {
            if (--archfiendRiseTicks % 10 == 0) heal(getMaxHealth() * 0.05F);
            if (archfiendRiseTicks == 0) {
                level.globalLevelEvent(1023, blockPosition(), 0);
            }
            return;
        }
        super.customServerAiStep(level);
    }

    @Override
    protected void tickSpecializedActivity(final ServerLevel level) {
        InfernalHierarchyRuntime.tick(this, level);
        TideCourtCombat.tick(this, level);
        syncPresentationFromRuntime();
    }

    @Override
    public boolean canAttack(final LivingEntity target) {
        return archfiendRiseTicks == 0 && !(rank == Rank.DEMON && BeastSpeechCharmItem.holdsSilverTongue(target))
            && super.canAttack(target) && InfernalHierarchyRuntime.eligibleTarget(this, target);
    }

    @Override
    public boolean hurtServer(final ServerLevel level, final DamageSource source, final float amount) {
        // A demon withstands even Death Knell. Higher ranks have their own defenses.
        final float incoming = rank == Rank.DEMON && !source.is(
            net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY
        ) ? Math.min(amount, 15.0F) : amount;
        final boolean hurt = super.hurtServer(level, source, incoming);
        if (hurt) {
            InfernalHierarchyRuntime.recordDirectAttack(this, level, source, incoming);
            if (rank == Rank.ABYSSAL_REGENT) {
                if (source.getEntity() instanceof Player player) regentAttackers.add(player.getUUID());
                if (getHealth() <= getMaxHealth() * 0.5F) BranchAbyss.challenge(level, this, regentAttackers);
            }
        }
        return hurt;
    }

    @Override
    protected InteractionResult mobInteract(final Player player, final InteractionHand hand) {
        if (rank == Rank.DEMON && hand == InteractionHand.MAIN_HAND && player.getItemInHand(hand).isEmpty()
            && !player.isSecondaryUseActive() && !BeastSpeechCharmItem.holdsSilverTongue(player)) {
            return BeastSpeechCharmItem.demonShop(player, this, hand);
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public boolean doHurtTarget(final ServerLevel level, final net.minecraft.world.entity.Entity target) {
        if (specialLocked() || rank == Rank.DEMON && target instanceof LivingEntity living
            && BeastSpeechCharmItem.holdsSilverTongue(living)) return false;
        final boolean hurt = super.doHurtTarget(level, target);
        if (hurt) {
            InfernalHierarchyRuntime.recordSuccessfulMelee(this, level);
            hierarchyTransient.nextSpecialAt = Math.max(hierarchyTransient.nextSpecialAt, level.getGameTime() + 12L);
        }
        return hurt;
    }

    @Override
    protected void dropCustomDeathLoot(final ServerLevel level, final DamageSource source, final boolean killedByPlayer) {
        super.dropCustomDeathLoot(level, source, killedByPlayer);
        if (rank != Rank.EMBERHORN_ARCHFIEND) return;
        // The Archfiend's book carries one enchantment, starting two levels above its minimum where possible.
        level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getRandom(getRandom()).ifPresent(enchantment -> {
            final int max = enchantment.value().getMaxLevel();
            final int min = Math.min(max, enchantment.value().getMinLevel() + 2);
            final var book = new ItemStack(Items.ENCHANTED_BOOK);
            book.enchant(enchantment, getRandom().nextIntBetweenInclusive(min, max));
            spawnAtLocation(level, book);
        });
    }

    @Override
    public void die(final DamageSource source) {
        final boolean announce = !isRemoved() && level() instanceof ServerLevel;
        super.die(source);
        if (announce && level() instanceof ServerLevel level) {
            InfernalHierarchyRuntime.recordAllyLoss(this, level);
            InfernalHierarchyRuntime.dissolveCommandOnLeaderDeath(this, level);
        }
    }

    @Override
    protected boolean convertsInWater() {
        return false;
    }

    @Override
    public boolean isUnderWaterConverting() {
        return false;
    }

    @Override
    public boolean convertVillagerToZombieVillager(final ServerLevel level, final Villager villager) {
        return false;
    }

    @Override
    protected void populateDefaultEquipmentSlots(final RandomSource random, final DifficultyInstance difficulty) {
    }

    @Override
    protected void randomizeReinforcementsChance() {
        final var reinforcements = getAttribute(
            net.minecraft.world.entity.ai.attributes.Attributes.SPAWN_REINFORCEMENTS_CHANCE
        );
        if (reinforcements != null) {
            reinforcements.setBaseValue(0.0D);
        }
    }

    @Override
    protected void handleAttributes(final float difficultyModifier, final EntitySpawnReason spawnReason) {
        randomizeReinforcementsChance();
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(
        final ServerLevelAccessor level,
        final DifficultyInstance difficulty,
        final EntitySpawnReason reason,
        final @Nullable SpawnGroupData groupData
    ) {
        final LivingEntity authoredTarget = getTargetUnchecked();
        final boolean authoredPersistence = isPersistenceRequired();
        final SpawnGroupData sanitized = groupData != null
            ? groupData
            : new Zombie.ZombieGroupData(false, false);
        final SpawnGroupData result = super.finalizeSpawn(level, difficulty, reason, sanitized);
        normalizeHierarchyIdentity();
        if (authoredTarget != null) setTarget(authoredTarget);
        if (authoredPersistence) {
            setPersistenceRequired();
        }
        return result;
    }

    @Override
    protected @Nullable LivingEntity asValidTarget(final @Nullable LivingEntity target) {
        return target instanceof Player player && (player.isCreative() || player.isSpectator())
            ? null
            : target;
    }

    @Override
    public @Nullable LivingEntity getTarget() {
        final LivingEntity target = getTargetUnchecked();
        return target != null && canAttack(target) ? target : null;
    }

    private void normalizeHierarchyIdentity() {
        setBaby(false);
        setCanBreakDoors(false);
        setCanPickUpLoot(false);
        randomizeReinforcementsChance();
        for (final EquipmentSlot slot : EquipmentSlot.values()) {
            if (!getItemBySlot(slot).isEmpty()) {
                setItemSlot(slot, ItemStack.EMPTY);
            }
        }
        if (isPassenger()) {
            stopRiding();
        }
        setInWaterTime(-1);
        setConversionTime(-1);
    }

    @Override
    protected void addAdditionalSaveData(final ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (archfiendRiseTicks > 0) output.putInt("ArchfiendRiseTicks", archfiendRiseTicks);
        if (!regentAttackers.isEmpty()) {
            output.store("RegentAttackers", UUIDUtil.CODEC.listOf(), List.copyOf(regentAttackers));
        }
        output.store(STATE_KEY, CompoundTag.CODEC, hierarchyState.write());
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput input) {
        super.readAdditionalSaveData(input);
        bossAction.cancel();
        archfiendRiseTicks = rank == Rank.EMBERHORN_ARCHFIEND
            ? Math.clamp(input.getIntOr("ArchfiendRiseTicks", 0), 0, 150) : 0;
        regentAttackers.clear();
        input.read("RegentAttackers", UUIDUtil.CODEC.listOf()).ifPresent(regentAttackers::addAll);
        input.read("ForgeData", CompoundTag.CODEC)
            .ifPresent(forgeData -> WarlockeryEntityData.get(this).merge(forgeData.copy()));
        final boolean legacyPhaseTriggered = WarlockeryEntityData.get(this)
            .getBooleanOr(LEGACY_PHASE_KEY, false);
        hierarchyState = input.read(STATE_KEY, CompoundTag.CODEC)
            .map(tag -> InfernalHierarchyState.read(tag, rank, getUUID(), level().getGameTime(), legacyPhaseTriggered))
            .orElseGet(() -> InfernalHierarchyState.empty(rank, getUUID(), level().getGameTime())
                .withPhase(
                    legacyPhaseTriggered
                        ? InfernalHierarchyRules.PhaseState.DONE
                        : InfernalHierarchyRules.PhaseState.NONE,
                    legacyPhaseTriggered,
                    0L
                ));
        if (hierarchyState.phaseCompleted()) {
            WarlockeryEntityData.get(this).putBoolean(LEGACY_PHASE_KEY, true);
        }
        normalizeHierarchyIdentity();
        syncPresentationFromRuntime();
    }
}
