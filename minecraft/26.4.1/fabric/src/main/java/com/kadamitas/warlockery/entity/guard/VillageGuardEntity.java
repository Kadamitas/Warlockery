package com.kadamitas.warlockery.entity.guard;

import com.kadamitas.warlockery.brew.BrewMarkerKind;
import com.kadamitas.warlockery.brew.BrewMarkerState;
import com.kadamitas.warlockery.entity.coven.CircleMageEntity;
import com.kadamitas.warlockery.entity.goblin.GoblinEntity;
import com.kadamitas.warlockery.entity.goblin.HobgoblinEntity;
import com.kadamitas.warlockery.entity.guardian.IronboundSentinelEntity;
import com.kadamitas.warlockery.entity.lycan.WerewolfHunterEntity;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveThroughVillageGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

public final class VillageGuardEntity extends PathfinderMob implements RangedAttackMob {
    private static final int MAX_BLOOD = 500;
    private static final EntityDataAccessor<Integer> BLOOD =
        SynchedEntityData.defineId(VillageGuardEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> GUARD_TYPE =
        SynchedEntityData.defineId(VillageGuardEntity.class, EntityDataSerializers.BYTE);
    private int homeCheck;
    private boolean beingBitten;

    public VillageGuardEntity(EntityType<? extends VillageGuardEntity> type, Level level) {
        super(type, level);
        xpReward = 5;
        setPersistenceRequired();
        getNavigation().setCanOpenDoors(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes()
            .add(Attributes.FOLLOW_RANGE, 40.0)
            .add(Attributes.MOVEMENT_SPEED, 0.3)
            .add(Attributes.MAX_HEALTH, 40.0)
            .add(Attributes.ATTACK_DAMAGE, 4.0);
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                                  EntitySpawnReason reason, @Nullable SpawnGroupData group) {
        var result = super.finalizeSpawn(level, difficulty, reason, group);
        equipForDuty();
        return result;
    }

    public void equipForDuty() {
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
        setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.LEATHER_LEGGINGS));
        setItemSlot(EquipmentSlot.CHEST, new ItemStack(level().getRandom().nextInt(5) == 0 ? Items.IRON_CHESTPLATE : Items.LEATHER_CHESTPLATE));
        setItemSlot(EquipmentSlot.HEAD, new ItemStack(level().getRandom().nextInt(5) == 0 ? Items.IRON_HELMET : Items.LEATHER_HELMET));
    }

    @Override
    public int getArmorValue() {
        // The engine installs equipment attributes on the first tick. A converted guard
        // can already be hit in the tick it receives its armor.
        if (tickCount > 0) return super.getArmorValue();
        double armor = 0;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR) {
                armor = getItemBySlot(slot).getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY)
                    .compute(Attributes.ARMOR, armor, slot);
            }
        }
        return (int) armor;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        // The weapon in hand is authoritative, including after equipment changes and chunk reloads.
        goalSelector.addGoal(4, new GuardBowGoal(this));
        goalSelector.addGoal(4, new MeleeAttackGoal(this, 1.2, false) {
            @Override public boolean canUse() { return !hasBow() && getTarget() instanceof Player && super.canUse(); }
            @Override public boolean canContinueToUse() {
                return !hasBow() && getTarget() instanceof Player && super.canContinueToUse();
            }
        });
        goalSelector.addGoal(6, new MoveThroughVillageGoal(this, 0.6, true, 4, () -> false));
        goalSelector.addGoal(7, new MoveTowardsRestrictionGoal(this, 1.0));
        goalSelector.addGoal(9, new OpenDoorGoal(this, true));
        goalSelector.addGoal(10, new RandomStrollGoal(this, 1.0));
        goalSelector.addGoal(11, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(12, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new DefendVillageGoal(this));
        targetSelector.addGoal(2, new HurtByTargetGoal(this).setAlertOthers());
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 0, false, true,
            (candidate, level) -> !isProtectedMage(candidate)
                && (candidate instanceof Enemy || candidate instanceof GoblinEntity
                    || candidate instanceof Player player && VillageReputation.opposesAlly(this, player))
                && (Math.abs(candidate.getY() - getY()) <= 4 || clearShot(candidate))) {
            @Override protected AABB getTargetSearchArea(double distance) {
                return getBoundingBox().inflate(distance, GuardBowGoal.RANGE, distance);
            }

            @Override public boolean canUse() {
                // Acquisition can start behind a door. A shot still requires a clear line of sight.
                targetConditions.ignoreLineOfSight();
                return super.canUse() && (clearShot(target) || canAttack(target, targetConditions));
            }
        });
    }

    // A rampart guard can fire over a drop even when no walking path leads down to the attacker.
    private boolean clearShot(LivingEntity enemy) {
        return hasBow() && distanceToSqr(enemy) <= GuardBowGoal.RANGE * GuardBowGoal.RANGE
            && getSensing().hasLineOfSight(enemy);
    }

    @Override
    public int getMaxFallDistance() {
        // A healthy mob pursuing a target normally accepts a much longer drop.
        // A sentry should use the stairs when it loses sight of someone below.
        return hasBow() ? getComfortableFallDistance(0.0F) : super.getMaxFallDistance();
    }

    private boolean hasBow() {
        return getMainHandItem().is(Items.BOW);
    }

    /** Defending an owner from a monster does not make a Mage a threat to the village. */
    public static boolean isProtectedMage(@Nullable LivingEntity candidate) {
        if (!(candidate instanceof CircleMageEntity mage)) return false;
        LivingEntity victim = mage.getTarget();
        return victim == null || !victim.isAlive()
            || !(victim instanceof Villager || victim instanceof HobgoblinEntity
                || victim instanceof VillageGuardEntity || victim instanceof IronGolem);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        if (isProtectedMage(target)) return false;
        return !(target instanceof Creeper || target instanceof VillageGuardEntity || target instanceof Villager
            || target instanceof WerewolfHunterEntity || target instanceof IronboundSentinelEntity s && s.isRitualGuard())
            && super.canAttack(target);
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target == null || canAttack(target)) super.setTarget(target);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        Entity attacker = source.getEntity();
        return !(attacker instanceof VillageGuardEntity || attacker instanceof WerewolfHunterEntity)
            && super.hurtServer(level, source, amount);
    }

    @Override
    public void performRangedAttack(LivingEntity target, float power) {
        if (!(level() instanceof ServerLevel level) || !hasBow() || transfixed()
            || !canAttack(target) || !hasLineOfSight(target)) return;
        new VillageGuardArrow(ModEntities.VILLAGE_GUARD_ARROW.get(), level).fire(level, this, target, power);
        playSound(SoundEvents.ARROW_SHOOT, 1.0F, 1.0F / (random.nextFloat() * 0.4F + 0.8F));
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (isProtectedMage(getTarget())) setTarget(null);
        if (--homeCheck > 0) return;
        homeCheck = 70 + random.nextInt(50);
        var village = VillageReputation.villageAt(level, blockPosition());
        if (village.isEmpty()) {
            clearHome();
            return;
        }
        var home = village.get();
        setHomeTo(home.center(), (int) (home.radius() * 1.5F));
        if (getTarget() == null) {
            heal(1.0F);
            if (level.getRandom().nextInt(4) == 0) giveBlood(1);
        }
    }

    @Override
    public void die(DamageSource source) {
        Player killer = getLastHurtByPlayer();
        if (killer != null && hasHome() && level() instanceof ServerLevel level) {
            VillageReputation.guardKilled(level, this, killer);
        }
        super.die(source);
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        super.dropCustomDeathLoot(level, source, killedByPlayer);
        int looting = source.getEntity() instanceof Player player ? EnchantmentHelper.getEnchantmentLevel(
            level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.LOOTING), player) : 0;
        int arrows = random.nextInt(3) + random.nextInt(1 + looting);
        if (arrows > 0) spawnAtLocation(level, new ItemStack(Items.ARROW, arrows));
        if (killedByPlayer && random.nextInt(200) < 5 + looting) spawnAtLocation(level, Items.LEATHER_CHESTPLATE);
    }

    private boolean transfixed() {
        return BrewMarkerState.isActive(this, BrewMarkerKind.PARALYSIS)
            && BrewMarkerState.strength(this, BrewMarkerKind.PARALYSIS) >= 4;
    }

    public int getBlood() {
        return entityData.get(BLOOD);
    }

    public void setBlood(int blood) {
        entityData.set(BLOOD, Math.clamp(blood, 0, MAX_BLOOD));
    }

    public void giveBlood(int quantity) {
        setBlood(getBlood() + Math.clamp(quantity, 0, MAX_BLOOD));
    }

    public boolean isBeingBitten() {
        return beingBitten;
    }

    public int takeBlood(int quantity, LivingEntity attacker) {
        if (quantity <= 0 || !(level() instanceof ServerLevel level)) return 0;
        int before = getBlood();
        int taken = Math.min(before, (int) Math.ceil(0.66F * quantity));
        setBlood(before - taken);
        boolean depleted = before < MAX_BLOOD / 2;
        if (depleted || !transfixed()) {
            beingBitten = true;
            try {
                DamageSource bite = attacker instanceof Player player ? damageSources().playerAttack(player)
                    : damageSources().mobAttack(attacker);
                hurtServer(level, bite, depleted ? 2.0F : 0.5F);
            } finally {
                beingBitten = false;
            }
        }
        return taken;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(BLOOD, MAX_BLOOD);
        data.define(GUARD_TYPE, (byte) 0);
    }

    public int getGuardType() {
        // A loader may ask for initial dimensions before Entity has installed its data table.
        return entityData == null ? 0 : entityData.get(GUARD_TYPE);
    }

    public void setGuardType(int type) { entityData.set(GUARD_TYPE, (byte) type); }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> field) {
        super.onSyncedDataUpdated(field);
        if (GUARD_TYPE.equals(field)) refreshDimensions();
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        EntityDimensions size = super.getDefaultDimensions(pose);
        return getGuardType() == 1 ? EntityDimensions.scalable(0.72F, 2.34F).withEyeHeight(2.34F * 0.85F) : size;
    }

    @Override public boolean fireImmune() { return getGuardType() == 1 || super.fireImmune(); }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("BloodLevel", getBlood());
        output.putByte("GuardType", (byte) getGuardType());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setBlood(input.getIntOr("BloodLevel", MAX_BLOOD));
        setGuardType(input.getByteOr("GuardType", (byte) 0));
    }

    @Override protected SoundEvent getAmbientSound() { return ModSounds.VILLAGE_GUARD.ambient().get(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ModSounds.VILLAGE_GUARD.hurt().get(); }
    @Override protected SoundEvent getDeathSound() { return ModSounds.VILLAGE_GUARD.death().get(); }
    @Override protected SoundEvent getSwimSound() { return SoundEvents.HOSTILE_SWIM; }
    @Override protected SoundEvent getSwimSplashSound() { return SoundEvents.HOSTILE_SPLASH; }
    @Override public float getVoicePitch() { return 0.8F; }
    @Override public Fallsounds getFallSounds() { return new Fallsounds(SoundEvents.HOSTILE_SMALL_FALL, SoundEvents.HOSTILE_BIG_FALL); }
    @Override protected void playStepSound(BlockPos pos, BlockState state) {}
}
