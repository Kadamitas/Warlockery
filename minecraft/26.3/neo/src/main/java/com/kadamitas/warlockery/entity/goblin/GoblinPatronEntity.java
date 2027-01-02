package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.entity.EntityPresentationSync;
import com.kadamitas.warlockery.entity.PrimaryAttackModifier;
import com.kadamitas.warlockery.entity.behavior.CreatureBehavior;
import com.kadamitas.warlockery.entity.boss.BossAction;
import com.kadamitas.warlockery.entity.boss.BossFighter;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.ModSounds;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Both registered patrons share the merchant lifecycle and keep their own combat and trade profiles. */
public final class GoblinPatronEntity extends AbstractGoblinMerchantEntity implements BossFighter {
    public static final String STATE_KEY = "WarlockeryGoblinPatron";
    private static final String LEGACY_EMPOWERMENT_KEY = "WarlockeryEmpowerment";
    private static final EntityDataAccessor<Byte> DATA_PRESENTATION_ACTION =
        SynchedEntityData.defineId(GoblinPatronEntity.class, EntityDataSerializers.BYTE);

    private static final EntityDataAccessor<Boolean> STATUE_SUMMON =
        SynchedEntityData.defineId(GoblinPatronEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Long> DATA_MOVE =
        SynchedEntityData.defineId(GoblinPatronEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Boolean> DATA_ARCHERY_ACTIVE =
        SynchedEntityData.defineId(GoblinPatronEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_ARROW_SEQUENCE =
        SynchedEntityData.defineId(GoblinPatronEntity.class, EntityDataSerializers.INT);
    private final BossAction action = new BossAction(this, DATA_MOVE);
    private final PatronSpecial special = new PatronSpecial();
    private final StatuePatronCombat challenge = new StatuePatronCombat();
    private final CreatureKind kind;
    private final CreatureBehavior contractBehavior;
    private final ServerBossEvent bossEvent;
    private final GoblinPatronRuntime.TransientState scratch = new GoblinPatronRuntime.TransientState();
    private GoblinPatronState state;
    private boolean suppressContractPersistenceLatch;

    public static GoblinPatronEntity stonebroker(final EntityType<GoblinPatronEntity> type, final Level level) {
        return new GoblinPatronEntity(type, level, CreatureKind.STONEBROKER);
    }

    public static GoblinPatronEntity forgewarden(final EntityType<GoblinPatronEntity> type, final Level level) {
        return new GoblinPatronEntity(type, level, CreatureKind.FORGEWARDEN);
    }

    private GoblinPatronEntity(final EntityType<GoblinPatronEntity> type, final Level level, final CreatureKind kind) {
        super(type, level);
        this.kind = kind;
        this.xpReward = 30;
        contractBehavior = CreatureBehavior.forKind(kind);
        state = GoblinPatronState.empty(kind);
        final boolean forgewarden = kind == CreatureKind.FORGEWARDEN;
        bossEvent = new ServerBossEvent(
            getUUID(),
            Component.translatable("entity.warlockery." + speciesTranslationKey()),
            forgewarden ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.GREEN,
            forgewarden ? BossEvent.BossBarOverlay.NOTCHED_6 : BossEvent.BossBarOverlay.PROGRESS
        );
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATUE_SUMMON, false);
        builder.define(DATA_MOVE, 0L);
        builder.define(DATA_ARCHERY_ACTIVE, false);
        builder.define(DATA_ARROW_SEQUENCE, 0);
        builder.define(DATA_PRESENTATION_ACTION,
            EntityPresentationSync.encode(GoblinPatronRules.Action.IDLE));
    }

    @Override
    public BossAction bossAction() {
        return action;
    }

    public boolean isArcheryActive() {
        return kind == CreatureKind.STONEBROKER && (isStatueSummon() || entityData.get(DATA_ARCHERY_ACTIVE));
    }

    /** Only actual releases increment the sequence. No animation event survives a reload. */
    public int arrowSequence() {
        return entityData.get(DATA_ARROW_SEQUENCE);
    }

    void holdCombatPosition() {
        getNavigation().stop();
        // Navigation issued this tick's step before customServerAiStep. Clear that step too,
        // or MoveControl turns the patron back down the old path just as the weapon rises.
        if (getMoveControl().hasWanted()) {
            getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0);
        }
    }

    void aimBow(final LivingEntity target) {
        aimWeapon(target.getEyePosition().subtract(getEyePosition()));
    }

    void aimWeapon(final Vec3 direction) {
        holdCombatPosition();
        if (direction.horizontalDistanceSqr() > 1.0E-4D) {
            final float yaw = (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
            setYRot(Mth.approachDegrees(getYRot(), yaw, 35.0F));
            setYBodyRot(getYRot());
        }
        getLookControl().setLookAt(getX() + direction.x, getEyeY() + direction.y, getZ() + direction.z, 35, 30);
    }

    void recordArrowShot() {
        entityData.set(DATA_ARROW_SEQUENCE, arrowSequence() + 1);
    }

    PatronSpecial special() {
        return special;
    }

    @Override
    protected boolean meleeEnabled() {
        // Only the merchant Forgewarden uses the inherited attack goal.
        return kind == CreatureKind.FORGEWARDEN && !isStatueSummon() && !action.active();
    }

    public boolean isStatueSummon() {
        return entityData != null && entityData.get(STATUE_SUMMON);
    }

    public void beginStatueChallenge() {
        entityData.set(STATUE_SUMMON, true);
        setPersistenceRequired();
        xpReward = 35;
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.35);
        getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(50);
        getAttribute(Attributes.ARMOR).setBaseValue(kind == CreatureKind.FORGEWARDEN ? 8 : 5);
        if (kind == CreatureKind.FORGEWARDEN) {
            getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        } else {
            setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            setDropChance(EquipmentSlot.MAINHAND, 0);
        }
    }

    @Override
    public EntityDimensions getDefaultDimensions(final Pose pose) {
        return isStatueSummon() ? EntityDimensions.scalable(0.8F, 1.8F).withEyeHeight(1.53F)
            : super.getDefaultDimensions(pose);
    }

    @Override
    public void onSyncedDataUpdated(final EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STATUE_SUMMON.equals(key)) refreshDimensions();
    }

    // ---------------------------------------------------------------- identity

    @Override
    public CreatureKind creatureKind() {
        return kind;
    }

    @Override
    protected String speciesTranslationKey() {
        return kind == CreatureKind.FORGEWARDEN ? "forgewarden" : "stonebroker";
    }

    @Override
    public boolean fireImmune() {
        return isStatueSummon() || kind == CreatureKind.FORGEWARDEN || super.fireImmune();
    }

    ServerBossEvent bossEvent() {
        return bossEvent;
    }

    void setContractLatchSuppressed(final boolean suppressed) {
        suppressContractPersistenceLatch = suppressed;
    }

    @Override
    protected ModSounds.CreatureSoundSet soundSet() {
        return kind == CreatureKind.STONEBROKER ? ModSounds.GOBLIN : ModSounds.HOBGOBLIN;
    }

    @Override
    protected void refreshDisplayName() {
        // Patrons keep their registered names or a custom name supplied by the player.
    }

    public GoblinPatronState goblinPatronState() {
        return state;
    }

    void updateState(final GoblinPatronState updated) {
        if (updated != null) {
            state = updated;
        }
    }

    public void setGoblinPatronState(final GoblinPatronState updated) {
        updateState(updated);
        syncPresentationFromRuntime();
    }

    public GoblinPatronRules.Action presentationAction() {
        return EntityPresentationSync.decode(entityData.get(DATA_PRESENTATION_ACTION),
            GoblinPatronRules.Action.IDLE);
    }

    private void syncPresentationFromRuntime() {
        final var presented = isStatueSummon() ? challenge.presentation() : state.combat().action();
        entityData.set(DATA_PRESENTATION_ACTION, EntityPresentationSync.encode(presented));
        if (kind == CreatureKind.STONEBROKER && !isStatueSummon()) {
            entityData.set(DATA_ARCHERY_ACTIVE, !isTrading() && !state.engagement().open()
                && (action.active() || presented == GoblinPatronRules.Action.LEDGER_VOLLEY || getTarget() != null));
        }
    }

    public GoblinPatronRuntime.TransientState patronTransient() {
        return scratch;
    }

    // ---------------------------------------------------------------- merchant hooks

    @Override
    public int merchantLevel() {
        return state.merchant().level();
    }

    @Override
    public int getVillagerXp() {
        return state.merchant().xp();
    }

    @Override
    protected void awardMerchantXp(final int xp) {
        GoblinPatronRuntime.awardMerchantXp(this, xp);
    }

    @Override
    protected boolean safeToTrade() {
        return GoblinPatronRuntime.safeToTrade(this);
    }

    @Override
    public boolean canRestock() {
        return true;
    }

    /**
     * The patron catalog, seeded from identity, exact kind, level, and restock epoch. The shared
     * base seeds from the Goblin kind, which would make both patrons roll identical specialties.
     */
    @Override
    protected void updateTrades(final ServerLevel level) {
        getOffers().addAll(GoblinPatronRuntime.createOffers(this));
    }

    // ---------------------------------------------------------------- executors and tick

    @Override
    protected void customServerAiStep(final ServerLevel level) {
        super.customServerAiStep(level);
        if (isStatueSummon()) {
            challenge.tick(this, level);
        } else {
            GoblinPatronRuntime.tick(this, level);
        }
        syncPresentationFromRuntime();
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(
        final ServerLevelAccessor level,
        final DifficultyInstance difficulty,
        final EntitySpawnReason spawnReason,
        final @Nullable SpawnGroupData groupData
    ) {
        final SpawnGroupData result = super.finalizeSpawn(level, difficulty, spawnReason, groupData);
        final AttributeInstance followRange = getAttribute(Attributes.FOLLOW_RANGE);
        if (followRange != null) {
            followRange.removeModifier(RANDOM_SPAWN_BONUS_ID);
        }
        return result;
    }

    // ---------------------------------------------------------------- interaction and combat

    @Override
    protected InteractionResult mobInteract(final Player player, final InteractionHand hand) {
        if (isStatueSummon()) return InteractionResult.PASS;
        final InteractionResult offering = GoblinPatronRuntime.interact(this, contractBehavior, player, hand);
        if (offering != InteractionResult.PASS) {
            return offering;
        }
        final InteractionResult result = super.mobInteract(player, hand);
        if (isTrading()) {
            GoblinPatronRuntime.onTradeOpened(this);
        }
        return result;
    }

    @Override
    public boolean canAttack(final LivingEntity target) {
        return GoblinPatronRuntime.canAttack(this, target)
            && contractBehavior.canAttack(this, target);
    }

    @Override
    public boolean doHurtTarget(final ServerLevel level, final Entity target) {
        if (kind != CreatureKind.FORGEWARDEN || action.active()) return false;
        if (isStatueSummon()) return challenge.strike(this, level, target);
        final boolean hurt = PrimaryAttackModifier.withDamageBonus(
            this,
            GoblinPatronRuntime.attackDamageBonus(this, level, target),
            () -> super.doHurtTarget(level, target)
        );
        if (hurt) {
            GoblinPatronRuntime.afterAttack(this, target);
        }
        return hurt;
    }

    /**
     * The accorded Forgewarden's visible ward stance is the only thing that reduces this patron's
     * accepted damage, and it is applied to the incoming amount before the hit resolves.
     */
    @Override
    public boolean hurtServer(final ServerLevel level, final DamageSource source, final float amount) {
        if (isStatueSummon()) {
            final float scaled = challenge.damage(this, level, amount);
            return scaled > 0 && super.hurtServer(level, source, scaled);
        }
        final float reduction = kind == CreatureKind.STONEBROKER
            ? GoblinPatronRuntime.wardReductionFor(this, level, source) : 0.0F;
        final boolean hurt = super.hurtServer(level, source, amount * (1.0F - reduction));
        if (hurt && amount > 0.0F) {
            GoblinPatronRuntime.onAcceptedDamage(this, level, source);
            contractBehavior.afterHurt(this, level, source, amount);
        }
        return hurt;
    }

    /** A patron owns no work, so it never ingests loose items into its merchant inventory. */
    @Override
    public boolean wantsToPickUp(final ServerLevel level, final ItemStack stack) {
        return false;
    }

    @Override
    public @Nullable AgeableMob getBreedOffspring(final ServerLevel level, final AgeableMob partner) {
        return null;
    }

    @Override
    protected void dropFromLootTable(final ServerLevel level, final DamageSource source, final boolean killedByPlayer) {
        if (!isStatueSummon()) {
            super.dropFromLootTable(level, source, killedByPlayer);
            return;
        }
        final var nugget = ModItems.ALL.get("ingredient_delvealloynugget").get();
        spawnAtLocation(level, new ItemStack(nugget, 1 + getRandom().nextInt(3)));
        final var piece = switch (getRandom().nextInt(4)) {
            case 0 -> Items.CHAINMAIL_BOOTS;
            case 1 -> Items.CHAINMAIL_LEGGINGS;
            case 2 -> Items.CHAINMAIL_CHESTPLATE;
            default -> Items.CHAINMAIL_HELMET;
        };
        final var enchantments = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        spawnAtLocation(level, EnchantmentHelper.enchantItem(level.getRandom(), new ItemStack(piece), 30,
            level.registryAccess(), enchantments.get(EnchantmentTags.IN_ENCHANTING_TABLE)));
        if (level.getRandom().nextInt(2) == 0) {
            final String reward = kind == CreatureKind.FORGEWARDEN ? "forgewardens_girdle" : "stonebrokers_quiver";
            spawnAtLocation(level, new ItemStack(ModItems.ALL.get(reward).get()));
        }
    }

    // ---------------------------------------------------------------- persistence and lifecycle

    /** A summoned patron is a persistent challenge entity and never distance-despawns. */
    @Override
    public boolean removeWhenFarAway(final double distanceSquared) {
        return false;
    }

    @Override
    public boolean isPersistenceRequired() {
        return super.isPersistenceRequired() || isAlive();
    }

    /**
     * Suppresses exactly one latch write: the one the shared contract path makes.
     *
     * <p>{@code CreatureBehaviorRuntime.bindCompanion} ends in the one-way
     * {@code setPersistenceRequired()}, which has no clearing setter, so honouring it would make
     * every mob that ever reached a binding path permanently persistent. The suppression flag is
     * set only around the single {@code contractBehavior.interact} call, so a name tag, a
     * dispenser, a command, a hopper, and the GameTest entity builder all still latch normally.</p>
     */
    @Override
    public void setPersistenceRequired() {
        if (suppressContractPersistenceLatch) {
            return;
        }
        super.setPersistenceRequired();
    }

    /** Exposed so the live fixture can prove both halves of the latch contract separately. */
    public boolean vanillaPersistenceLatched() {
        return super.isPersistenceRequired();
    }

    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    @Override
    public void startSeenByPlayer(final ServerPlayer player) {
        super.startSeenByPlayer(player);
        bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(final ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossEvent.removePlayer(player);
    }

    @Override
    public void remove(final RemovalReason reason) {
        if (!level().isClientSide()) action.cancel();
        GoblinPatronRuntime.onRemoved(this);
        super.remove(reason);
    }

    @Override
    protected void addAdditionalSaveData(final ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.store(STATE_KEY, CompoundTag.CODEC, state.write());
        if (isStatueSummon()) output.putBoolean("WarlockeryStatueSummon", true);
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput input) {
        super.readAdditionalSaveData(input);
        entityData.set(STATUE_SUMMON, input.getBooleanOr("WarlockeryStatueSummon", false));
        if (isStatueSummon()) xpReward = 35;
        state = input.read(STATE_KEY, CompoundTag.CODEC)
            .map(tag -> GoblinPatronState.read(tag, kind, level().dimension().identifier().toString()))
            .orElseGet(() -> GoblinPatronState.migrateLegacy(
                kind, input.getIntOr(LEGACY_EMPOWERMENT_KEY, 0), input.getIntOr("Xp", 0)
            ));
        action.cancel();
        scratch.resetForLoad();
        syncPresentationFromRuntime();
    }
}
