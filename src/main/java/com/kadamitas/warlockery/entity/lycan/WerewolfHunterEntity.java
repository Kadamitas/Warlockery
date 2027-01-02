package com.kadamitas.warlockery.entity.lycan;

import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.behavior.AmbientActivityRuntime;
import com.kadamitas.warlockery.entity.behavior.TacticalCombatRuntime;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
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
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedCrossbowAttackGoal;
import net.minecraft.world.entity.monster.creaking.Creaking;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class WerewolfHunterEntity extends Pillager implements ArcaneCreature {
    private static final String STATE_KEY = "WarlockeryWerewolfHunter";
    private static final EntityDataAccessor<Byte> DATA_PRESENTATION_INTENT =
        SynchedEntityData.defineId(WerewolfHunterEntity.class, EntityDataSerializers.BYTE);

    private WerewolfHunterState hunterState;
    private float shotPower = 1.0F;

    float shotPower() {
        return shotPower;
    }
    private net.minecraft.core.BlockPos lastQuarrySeen;

    public WerewolfHunterEntity(final EntityType<? extends Pillager> type, final Level level) {
        super(type, level);
        hunterState = WerewolfHunterState.empty(getUUID(), level.getGameTime());
        normalizeRaidState();
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(DATA_PRESENTATION_INTENT, (byte) WerewolfHunterRules.Intent.IDLE.ordinal());
    }

    public WerewolfHunterRules.Intent presentationIntent() {
        final int stored = entityData.get(DATA_PRESENTATION_INTENT);
        final WerewolfHunterRules.Intent[] intents = WerewolfHunterRules.Intent.values();
        return stored >= 0 && stored < intents.length ? intents[stored] : WerewolfHunterRules.Intent.IDLE;
    }

    private void syncPresentation(final WerewolfHunterRules.Intent intent) {
        final byte encoded = (byte) intent.ordinal();
        if (entityData.get(DATA_PRESENTATION_INTENT) != encoded) {
            entityData.set(DATA_PRESENTATION_INTENT, encoded);
        }
    }

    @Override
    public CreatureKind creatureKind() {
        return CreatureKind.WEREWOLF_HUNTER;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ModSounds.voice(creatureKind()).ambient().get();
    }

    @Override
    protected SoundEvent getHurtSound(final DamageSource source) {
        return ModSounds.voice(creatureKind()).hurt().get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.voice(creatureKind()).death().get();
    }

    public WerewolfHunterState hunterState() {
        return hunterState;
    }

    public void setHunterState(final WerewolfHunterState state) {
        hunterState = state == null ? WerewolfHunterState.empty(getUUID(), level().getGameTime()) : state;
        syncPresentation(hunterState.intent());
    }

    public java.util.Optional<net.minecraft.core.BlockPos> lastQuarrySeen() {
        return java.util.Optional.ofNullable(lastQuarrySeen);
    }

    public void rememberQuarrySeen(final net.minecraft.core.BlockPos position) {
        lastQuarrySeen = position == null ? null : position.immutable();
    }

    @Override
    public void performRangedAttack(final LivingEntity target, final float power) {
        if (!(level() instanceof ServerLevel serverLevel)
            || !WerewolfHunterRuntime.mayFireNow(this, serverLevel, target)
            || !HunterBoltItem.prepareShot(this, target)) {
            setTarget(null);
            stopUsingItem();
            setChargingCrossbow(false);
            return;
        }
        shotPower = power;
        super.performRangedAttack(target, power);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new AvoidEntityGoal<>(this, Creaking.class, 8.0F, 1.0, 1.2));
        goalSelector.addGoal(3, new RangedCrossbowAttackGoal<>(this, 1.0, 14.0F));
        goalSelector.addGoal(4, new MeleeAttackGoal(this, 1.0, false));
        goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 15.0F, 1.0F));
        goalSelector.addGoal(10, new RandomLookAroundGoal(this));
    }

    @Override
    public boolean canJoinRaid() {
        return false;
    }

    @Override
    public boolean canJoinPatrol() {
        return false;
    }

    @Override
    public boolean canBeLeader() {
        return false;
    }

    @Override
    public boolean canAttack(final LivingEntity target) {
        return super.canAttack(target) && WerewolfHunterRuntime.eligibleTarget(this, target);
    }

    @Override
    protected void customServerAiStep(final ServerLevel level) {
        super.customServerAiStep(level);
        normalizeRaidState();
        TacticalCombatRuntime.tick(this, level, CreatureKind.WEREWOLF_HUNTER);
        AmbientActivityRuntime.tick(this, level, CreatureKind.WEREWOLF_HUNTER);
        WerewolfHunterRuntime.tick(this, level);
        syncPresentation(hunterState.intent());
    }

    @Override
    public boolean hurtServer(final ServerLevel level, final DamageSource source, final float amount) {
        final boolean hurt = super.hurtServer(level, source, amount);
        if (hurt) {
            TacticalCombatRuntime.rememberIncomingThreat(this, level, source);
            WerewolfHunterRuntime.recordDirectAttack(this, level, source);
        }
        return hurt;
    }

    @Override
    public boolean canUseNonMeleeWeapon(final ItemStack item) {
        return item.getItem() instanceof CrossbowItem;
    }

    @Override
    public ItemStack getProjectile(final ItemStack weapon) {
        return weapon.getItem() instanceof CrossbowItem ? HunterBoltItem.ammunition(this) : ItemStack.EMPTY;
    }

    public int silverBoltCount() {
        final ItemStack offhand = getOffhandItem();
        return offhand.is(silverBolt()) ? offhand.getCount() : 0;
    }

    @Override
    protected InteractionResult mobInteract(final Player player, final InteractionHand hand) {
        final ItemStack offered = player.getItemInHand(hand);
        if (!offered.is(silverBolt())) {
            return super.mobInteract(player, hand);
        }
        if (!(level() instanceof ServerLevel)) {
            return InteractionResult.CONSUME;
        }
        if (WerewolfHunterRules.resupplyRefused(
            isChargingCrossbow(),
            hunterState.intent() == WerewolfHunterRules.Intent.ENGAGE,
            hunterState.intent() == WerewolfHunterRules.Intent.RETREAT,
            hunterState.evidence().stream().anyMatch(entry ->
                entry.type() == WerewolfHunterRules.EvidenceType.DIRECT_ATTACK
                    && entry.valid(level().getGameTime())
                    && entry.sourceId().map(player.getUUID()::equals).orElse(false))
        )) {
            return InteractionResult.FAIL;
        }
        final int accepted = WerewolfHunterRules.acceptedResupply(offered.getCount(), silverBoltCount());
        if (accepted <= 0) {
            return InteractionResult.FAIL;
        }
        final ItemStack offhand = getOffhandItem();
        if (offhand.is(silverBolt())) {
            offhand.grow(accepted);
        } else if (offhand.isEmpty()) {
            setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(silverBolt(), accepted));
        } else {
            return InteractionResult.FAIL;
        }
        if (!player.hasInfiniteMaterials()) {
            offered.shrink(accepted);
        }
        return InteractionResult.SUCCESS;
    }

    private net.minecraft.world.item.Item silverBolt() {
        return ModItems.ALL.get("ingredient_bolt_silver").get();
    }

    @Override
    protected void populateDefaultEquipmentSlots(final RandomSource random, final DifficultyInstance difficulty) {
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
        this.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(
            ModItems.ALL.get("ingredient_bolt_silver").get(), WerewolfHunterRules.DEFAULT_SILVER_BOLTS
        ));
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(
        final ServerLevelAccessor level,
        final DifficultyInstance difficulty,
        final EntitySpawnReason reason,
        final @Nullable SpawnGroupData groupData
    ) {
        final SpawnGroupData result = super.finalizeSpawn(level, difficulty, reason, groupData);
        normalizeRaidState();
        return result;
    }

    private void normalizeRaidState() {
        final var followRange = getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE);
        if (followRange != null) {
            followRange.removeModifier(RANDOM_SPAWN_BONUS_ID);
        }
        setCanJoinRaid(false);
        setPatrolLeader(false);
        setCanPickUpLoot(false);
        setCelebrating(false);
        final Raid legacyRaid = getCurrentRaid();
        if (legacyRaid != null && level() instanceof ServerLevel serverLevel) {
            legacyRaid.removeFromRaid(serverLevel, this, false);
            setCurrentRaid(null);
        }
        final ItemStack offhand = getOffhandItem();
        if (offhand.is(silverBolt()) && offhand.getCount() > WerewolfHunterRules.MAX_SILVER_BOLTS) {
            offhand.setCount(WerewolfHunterRules.MAX_SILVER_BOLTS);
        }
    }

    @Override
    protected void addAdditionalSaveData(final ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.store(STATE_KEY, CompoundTag.CODEC, hunterState.write());
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput input) {
        super.readAdditionalSaveData(input);
        setHunterState(input.read(STATE_KEY, CompoundTag.CODEC)
            .map(tag -> WerewolfHunterState.read(tag, getUUID(), level().getGameTime()))
            .orElse(WerewolfHunterState.empty(getUUID(), level().getGameTime())));
        setChargingCrossbow(false);
        lastQuarrySeen = null;
        normalizeRaidState();
    }

    @Override
    protected void checkSupportingBlock(final boolean grounded, final @Nullable Vec3 movement) {
        if (!grounded || !ArcaneCreature.stillSupported(this)) {
            super.checkSupportingBlock(grounded, movement);
        }
    }
}
