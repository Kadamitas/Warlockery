package com.kadamitas.warlockery.entity.lycan;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.entity.WolfTrapBlockEntity;
import com.kadamitas.warlockery.entity.ArcaneMob;
import com.kadamitas.warlockery.entity.EntityPresentationSync;
import com.kadamitas.warlockery.entity.behavior.AmbientActivityRuntime;
import com.kadamitas.warlockery.entity.lycan.LycanPackRules.Variant;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.wolf.WolfVariant;
import net.minecraft.world.entity.animal.wolf.WolfVariants;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.variant.SpawnContext;
import net.minecraft.world.entity.variant.VariantUtils;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

public final class WerewolfEntity extends ArcaneMob {
    private static final String STATE_KEY = "WarlockeryLycanPack";
    private static final String TRANSFORMED_VILLAGER_DATA_KEY =
        "WarlockeryTransformedVillagerAppearance";
    private static final EntityDataAccessor<Boolean> DATA_TRANSFORMED_VILLAGER =
        SynchedEntityData.defineId(WerewolfEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<VillagerData> DATA_TRANSFORMED_VILLAGER_APPEARANCE =
        SynchedEntityData.defineId(WerewolfEntity.class, EntityDataSerializers.VILLAGER_DATA);
    private static final EntityDataAccessor<Integer> DATA_PRESENTATION_HUNGER =
        SynchedEntityData.defineId(WerewolfEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_PRESENTATION_FEAR =
        SynchedEntityData.defineId(WerewolfEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> DATA_PRESENTATION_ACTION =
        SynchedEntityData.defineId(WerewolfEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> DATA_PRESENTATION_FLEEING =
        SynchedEntityData.defineId(WerewolfEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Holder<WolfVariant>> DATA_WOLF_VARIANT =
        SynchedEntityData.defineId(WerewolfEntity.class, EntityDataSerializers.WOLF_VARIANT);
    private static final Identifier ZOMBIE_RANDOM_SPAWN_BONUS =
        Identifier.withDefaultNamespace("zombie_random_spawn_bonus");
    private static final Identifier LEADER_ZOMBIE_BONUS =
        Identifier.withDefaultNamespace("leader_zombie_bonus");

    private final LycanPackRuntime.Counters packCounters = new LycanPackRuntime.Counters();
    private final Variant variant;
    private LycanPackState packState;
    private @Nullable UUID transientAttackerId;
    private long transientAttackerUntil;
    private @Nullable UUID transientCarrionId;

    public WerewolfEntity(final EntityType<? extends Zombie> type, final Level level) {
        this(type, level, Variant.WEREWOLF);
    }

    public static WerewolfEntity feral(final EntityType<WerewolfEntity> type, final Level level) {
        return new WerewolfEntity(type, level, Variant.FERAL_LYCAN);
    }

    private WerewolfEntity(final EntityType<? extends Zombie> type, final Level level, final Variant variant) {
        super(type, level, CreatureKind.WEREWOLF);
        this.variant = variant;
        packState = LycanPackState.empty(variant, level.getGameTime());
        syncPresentationFromRuntime();
        normalizeLifecycle();
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(DATA_TRANSFORMED_VILLAGER, false);
        entityData.define(DATA_TRANSFORMED_VILLAGER_APPEARANCE, Villager.createDefaultVillagerData());
        entityData.define(DATA_PRESENTATION_HUNGER, LycanPackRules.defaultHunger(Variant.WEREWOLF));
        entityData.define(DATA_PRESENTATION_FEAR, LycanPackRules.DEFAULT_FEAR);
        entityData.define(DATA_PRESENTATION_ACTION,
            EntityPresentationSync.encode(LycanPackRules.ActionKind.NONE));
        entityData.define(DATA_PRESENTATION_FLEEING, false);
        entityData.define(DATA_WOLF_VARIANT, VariantUtils.getDefaultOrAny(registryAccess(), WolfVariants.DEFAULT));
    }

    public Holder<WolfVariant> wolfVariant() {
        return entityData.get(DATA_WOLF_VARIANT);
    }

    public void setWolfVariant(final Holder<WolfVariant> variant) {
        entityData.set(DATA_WOLF_VARIANT, variant);
    }

    public Variant variant() {
        return variant;
    }

    @Override
    protected void registerGoals() {
        registerMeleeGoals(this, LycanPackRuntime::meleeExecutorMayRun);
    }

    /**
     * The pack runtime replaces the generic tactical layer completely: it owns target arbitration,
     * the pounce and harry actions, the fear retreat and every navigation request, all under its own
     * cadence and route-failure accounting, so {@link TacticalCombatRuntime} stays out by
     * construction and the PACK doctrine row for this kind is retired rather than left unreachable.
     *
     * <p>It replaced nothing in the ambient layer. The moon is read only to size a hunt, and an idle
     * sated lycan has no night posture of its own, so the declared MOON_GAZE vigil is reached again
     * here. The ambient pass yields on its own whenever a target, a hazard or a passenger state is
     * live, which is exactly when the pack runtime is steering.</p>
     */
    @Override
    protected void tickSpecializedActivity(final ServerLevel level) {
        LycanPackRuntime.tick(this, level);
        syncPresentationFromRuntime();
        AmbientActivityRuntime.tick(this, level, CreatureKind.WEREWOLF);
    }

    public LycanPackState packState() {
        return packState;
    }

    public void setPackState(final LycanPackState state) {
        packState = state == null || state.variant() != variant()
            ? LycanPackState.empty(variant(), level().getGameTime()) : state;
        syncPresentationFromRuntime();
    }

    public int presentationHunger() {
        return entityData.get(DATA_PRESENTATION_HUNGER);
    }

    public int presentationFear() {
        return entityData.get(DATA_PRESENTATION_FEAR);
    }

    public boolean presentationFleeing() {
        return entityData.get(DATA_PRESENTATION_FLEEING);
    }

    // Navigation is transient. If a retreat ends under a ledge, stay low until the wolf can stand.
    void setPresentationFleeing(final boolean fleeing) {
        if (variant == Variant.FERAL_LYCAN && presentationFleeing() != fleeing && (fleeing || canStandUpright())) {
            entityData.set(DATA_PRESENTATION_FLEEING, fleeing);
        }
    }

    private boolean canStandUpright() {
        return level().noCollision(this, super.getDefaultDimensions(Pose.STANDING).scale(getScale())
            .makeBoundingBox(position()).deflate(1.0E-7D));
    }

    @Override
    public void tick() {
        // A saved wolf may reload in a space that only accommodated its running stance.
        if (firstTick && variant == Variant.FERAL_LYCAN && !level().isClientSide() && !canStandUpright()) {
            setPresentationFleeing(true);
        }
        super.tick();
    }

    @Override
    public EntityDimensions getDefaultDimensions(final Pose pose) {
        final EntityDimensions standing = super.getDefaultDimensions(pose);
        return variant == Variant.FERAL_LYCAN && presentationFleeing()
            ? standing.scale(1.0F, 1.25F / standing.height()) : standing;
    }

    @Override
    public void onSyncedDataUpdated(final EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_PRESENTATION_FLEEING.equals(key)) {
            refreshDimensions();
        }
    }

    public LycanPackRules.ActionKind presentationAction() {
        return EntityPresentationSync.decode(entityData.get(DATA_PRESENTATION_ACTION),
            LycanPackRules.ActionKind.NONE);
    }

    private void syncPresentationFromRuntime() {
        final int hunger = packState.needs().hunger();
        final int fear = packState.needs().fear();
        final byte action = EntityPresentationSync.encode(packState.action().kind());
        if (entityData.get(DATA_PRESENTATION_HUNGER) != hunger) entityData.set(DATA_PRESENTATION_HUNGER, hunger);
        if (entityData.get(DATA_PRESENTATION_FEAR) != fear) entityData.set(DATA_PRESENTATION_FEAR, fear);
        if (entityData.get(DATA_PRESENTATION_ACTION) != action) entityData.set(DATA_PRESENTATION_ACTION, action);
    }

    public LycanPackRuntime.Counters packCounters() {
        return packCounters;
    }

    /**
     * The synchronized villager appearance is visual state only. It lets a temporary full-moon
     * body keep the originating villager's biome, profession and badge layers without changing
     * the werewolf combat/runtime contract.
     */
    public Optional<VillagerData> transformedVillagerData() {
        return entityData.get(DATA_TRANSFORMED_VILLAGER)
            ? Optional.of(entityData.get(DATA_TRANSFORMED_VILLAGER_APPEARANCE))
            : Optional.empty();
    }

    public void setTransformedVillagerData(final @Nullable VillagerData data) {
        entityData.set(DATA_TRANSFORMED_VILLAGER, data != null);
        entityData.set(
            DATA_TRANSFORMED_VILLAGER_APPEARANCE,
            data == null ? Villager.createDefaultVillagerData() : data
        );
    }

    public @Nullable UUID transientAttackerId(final long now) {
        return transientAttackerUntil > now ? transientAttackerId : null;
    }

    public void rememberTransientAttacker(final @Nullable UUID attackerId, final long until) {
        transientAttackerId = attackerId;
        transientAttackerUntil = attackerId == null ? 0L : until;
    }

    public @Nullable UUID transientCarrionId() {
        return transientCarrionId;
    }

    public void setTransientCarrionId(final @Nullable UUID itemId) {
        transientCarrionId = itemId;
    }

    @Override
    protected InteractionResult mobInteract(final Player player, final InteractionHand hand) {
        // The captive's hitbox covers the trap, so let the player reach it through the wolf.
        if (hand == InteractionHand.MAIN_HAND && player.getMainHandItem().isEmpty()
            && level().getBlockEntity(blockPosition()) instanceof WolfTrapBlockEntity trap
            && trap.useCaptive(player, this)) {
            return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public boolean canAttack(final LivingEntity target) {
        return LycanPackRuntime.eligibleTarget(this, target);
    }

    boolean lycanBaseMayAttack(final LivingEntity target) {
        return super.canAttack(target);
    }

    @Override
    public boolean doHurtTarget(final ServerLevel level, final Entity target) {
        final int fireBefore = target.getRemainingFireTicks();
        final boolean hurt = super.doHurtTarget(level, target);
        if (hurt) {
            suppressInheritedBurningMelee(target, fireBefore);
            LycanPackRuntime.afterSuccessfulAttack(this, target, level.getGameTime());
        }
        return hurt;
    }

    private void suppressInheritedBurningMelee(final Entity target, final int fireBefore) {
        if (isOnFire() && getMainHandItem().isEmpty() && target.getRemainingFireTicks() > fireBefore) {
            target.setRemainingFireTicks(fireBefore);
        }
    }

    @Override
    public boolean hurtServer(final ServerLevel level, final DamageSource source, final float amount) {
        final boolean hurt = super.hurtServer(level, source, amount);
        if (hurt) LycanPackRuntime.afterHurt(this, level, source, amount);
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
        LycanPackRuntime.afterKill(this, level, entity);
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
        selectWolfVariant(level);
        normalizeLifecycle();
        for (final EquipmentSlot slot : EquipmentSlot.values()) setItemSlot(slot, ItemStack.EMPTY);
        return result;
    }

    public void selectWolfVariant(final ServerLevelAccessor level) {
        VariantUtils.selectVariantToSpawn(SpawnContext.create(level, blockPosition()), Registries.WOLF_VARIANT)
            .ifPresent(this::setWolfVariant);
    }

    private void normalizeLifecycle() {
        setBaby(false);
        setCanBreakDoors(false);
        setCanPickUpLoot(false);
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
        VariantUtils.writeVariant(output, wolfVariant());
        output.store(STATE_KEY, CompoundTag.CODEC, packState.write());
        transformedVillagerData().ifPresent(data ->
            output.store(TRANSFORMED_VILLAGER_DATA_KEY, VillagerData.CODEC, data)
        );
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput input) {
        super.readAdditionalSaveData(input);
        VariantUtils.readVariant(input, Registries.WOLF_VARIANT).ifPresent(this::setWolfVariant);
        packState = input.read(STATE_KEY, CompoundTag.CODEC)
            .map(tag -> LycanPackState.read(tag, variant(), level().getGameTime()))
            .orElse(LycanPackState.empty(variant(), level().getGameTime()));
        setTransformedVillagerData(null);
        input.read(TRANSFORMED_VILLAGER_DATA_KEY, VillagerData.CODEC)
            .ifPresent(this::setTransformedVillagerData);
        transientCarrionId = null;
        transientAttackerId = null;
        transientAttackerUntil = 0L;
        setPresentationFleeing(false);
        normalizeLifecycle();
        syncPresentationFromRuntime();
    }

    public static final ResourceKey<DamageType> HARM_WEREWOLVES = ResourceKey.create(
        Registries.DAMAGE_TYPE,
        Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "harm_werewolves")
    );

    public static DamageSource harmWerewolvesSource(
        final ServerLevel level,
        final @Nullable Entity directEntity,
        final @Nullable Entity causingEntity
    ) {
        return new DamageSource(
            level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(HARM_WEREWOLVES),
            directEntity,
            causingEntity
        );
    }

    public static boolean isHarmWerewolves(final DamageSource source) {
        return source.is(HARM_WEREWOLVES);
    }
}
