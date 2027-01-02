package com.kadamitas.warlockery.entity.infernal;

import com.kadamitas.warlockery.entity.ArcaneMob;
import com.kadamitas.warlockery.entity.EntityPresentationSync;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.infernal.HellhoundLifeRules.PackOrigin;
import com.kadamitas.warlockery.item.InfernalPactEffects;
import com.kadamitas.warlockery.registry.ModSounds;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.control.SmoothSwimmingLookControl;
import net.minecraft.world.entity.ai.control.SmoothSwimmingMoveControl;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.navigation.AmphibiousPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.wolf.WolfSoundVariant;
import net.minecraft.world.entity.animal.wolf.WolfSoundVariants;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fluids.FluidType;
import org.jspecify.annotations.Nullable;

/**
 * Seawolves retain the {@code warlockery:hellhound} save ID. This clears inherited Zombie
 * selectors, installs amphibious movement and controller-gated attack execution, owns the specialized
 * activity seam, normalizes every acquisition route, disables reinforcement, villager and Drowned
 * conversion, egg breaking, equipment, babies, jockeys, doors, and pickup, records the damage and
 * bite lifecycle, persists semantic state, and performs terminal cleanup.
 */
public final class HellhoundEntity extends ArcaneMob implements OwnableEntity {
    private static final String STATE_KEY = "WarlockeryHellhoundLife";
    private static final String SEAWOLF_OWNER = "WarlockerySeawolfOwner";
    private static final String SEAWOLF_SITTING = "WarlockerySeawolfSitting";
    private static final EntityDataAccessor<Optional<EntityReference<LivingEntity>>> DATA_SEAWOLF_OWNER =
        SynchedEntityData.defineId(HellhoundEntity.class, EntityDataSerializers.OPTIONAL_LIVING_ENTITY_REFERENCE);
    private static final int PRESENTATION_SITTING = 1 << 4;
    private static final int PRESENTATION_BOUND = 1;
    private static final int PRESENTATION_WARNING = 1 << 1;
    private static final int PRESENTATION_BITING = 1 << 2;
    private static final int PRESENTATION_RETREATING = 1 << 3;
    private static final EntityDataAccessor<Byte> DATA_PRESENTATION_FLAGS =
        SynchedEntityData.defineId(HellhoundEntity.class, EntityDataSerializers.BYTE);

    private HellhoundLifeState lifeState;
    private @Nullable SeawolfCompanion companion;
    private final MoveControl<HellhoundEntity> swimmingControl;
    private final MoveControl<HellhoundEntity> walkingControl;
    /**
     * Transient pack-cadence snapshot: never persisted, refreshed only by the bounded 40-tick
     * pack queries so tiny decisions perform no spatial work of their own.
     */
    private int loadedPackCountSnapshot = 1;
    private java.util.Optional<net.minecraft.core.BlockPos> nearestPackmateSnapshot =
        java.util.Optional.empty();

    public HellhoundEntity(final EntityType<? extends Zombie> type, final Level level) {
        super(type, level, CreatureKind.HELLHOUND);
        lifeState = HellhoundLifeState.solitary(getUUID(), PackOrigin.SOLITARY, level.getGameTime());
        goalSelector.removeAllGoals(goal -> true);
        targetSelector.removeAllGoals(goal -> true);
        setPathfindingMalus(PathType.WATER, 0.0F);
        // The default zombie look controller resets pitch each tick and strands vertical routes.
        lookControl = new SmoothSwimmingLookControl(this, 15);
        swimmingControl = new SmoothSwimmingMoveControl<>(this, 70, 15, 0.18F, 1.0F, false);
        walkingControl = new MoveControl<>(this);
        moveControl = swimmingControl;
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        normalizeZombieState();
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SEAWOLF_OWNER, Optional.empty());
        builder.define(DATA_PRESENTATION_FLAGS, (byte) 0);
    }

    public boolean isTameSeawolf() {
        return getOwnerReference() != null;
    }

    public boolean isSeawolfSitting() {
        return EntityPresentationSync.flag(entityData.get(DATA_PRESENTATION_FLAGS), PRESENTATION_SITTING);
    }

    @Override
    public @Nullable EntityReference<LivingEntity> getOwnerReference() {
        return entityData.get(DATA_SEAWOLF_OWNER).orElse(null);
    }

    @Override
    protected boolean considersEntityAsAlly(final Entity other) {
        final var owner = getOwnerReference();
        return owner != null && (owner.getUUID().equals(other.getUUID())
            || other instanceof OwnableEntity pet && owner.equals(pet.getOwnerReference()))
            || super.considersEntityAsAlly(other);
    }

    @Override
    public boolean isPreventingPlayerRest(final ServerLevel level, final Player player) {
        return !isTameSeawolf() && super.isPreventingPlayerRest(level, player);
    }

    @Override
    public boolean canBeSeenAsEnemy() {
        // The wild registry type is still a Monster. Village golems must ignore a cured pet.
        return !isTameSeawolf() && super.canBeSeenAsEnemy();
    }

    @Override
    public void checkDespawn() {
        // Mob checks the type's notInPeaceful flag before persistence.
        if (!isTameSeawolf()) {
            super.checkDespawn();
        }
    }

    @Override
    public boolean canBeLeashed() {
        return isTameSeawolf() || super.canBeLeashed();
    }

    @Override
    public boolean isPushedByFluid(final FluidType fluid) {
        return !isSeawolfSitting() && super.isPushedByFluid(fluid);
    }

    @Override
    protected boolean shouldDropLoot(final ServerLevel level) {
        return !isTameSeawolf() && super.shouldDropLoot(level);
    }

    @Override
    public boolean shouldDropExperience() {
        return !isTameSeawolf() && super.shouldDropExperience();
    }

    @Override
    public SoundSource getSoundSource() {
        return isTameSeawolf() ? SoundSource.NEUTRAL : super.getSoundSource();
    }

    private static WolfSoundVariant.WolfSoundSet wolfSounds() {
        return SoundEvents.WOLF_SOUNDS.get(WolfSoundVariants.SoundSet.CLASSIC).adultSounds();
    }

    @Override
    protected ModSounds.Voice voice() {
        return isTameSeawolf() || isInWater() ? ModSounds.SEAWOLF : super.voice();
    }

    @Override
    protected SoundEvent getStepSound() {
        return wolfSounds().stepSound().map(net.minecraft.core.Holder::value).orElseGet(super::getStepSound);
    }

    @Override
    protected SoundEvent getSwimSound() {
        return ModSounds.SEAWOLF_SWIM.get();
    }

    @Override
    protected SoundEvent getSwimSplashSound() {
        return ModSounds.SEAWOLF_SPLASH.get();
    }

    @Override
    protected InteractionResult mobInteract(final Player player, final InteractionHand hand) {
        final var owner = getOwnerReference();
        if (owner == null) {
            return super.mobInteract(player, hand);
        }
        if (!owner.matches(player)) {
            return InteractionResult.PASS;
        }
        final ItemStack held = player.getItemInHand(hand);
        // An unhandled item in the main hand also tries the empty offhand.
        if (held.isEmpty() && hand == InteractionHand.MAIN_HAND) {
            if (companion != null) {
                companion.setSitting(!companion.sitting());
                syncPresentationFromRuntime();
                player.sendOverlayMessage(Component.translatable(companion.sitting()
                    ? "message.warlockery.creature.seawolf.sitting"
                    : "message.warlockery.creature.seawolf.following"));
            }
            return InteractionResult.SUCCESS;
        }
        if ((held.is(Items.COD) || held.is(Items.SALMON) || held.is(Items.TROPICAL_FISH))
            && getHealth() < getMaxHealth()) {
            if (level() instanceof ServerLevel server) {
                heal(6.0F);
                consumeOne(player, held);
                playSound(ModSounds.SEAWOLF_EAT.get(), 0.8F, 1.1F);
                hearts(server);
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    private void hearts(final ServerLevel level) {
        level.sendParticles(ParticleTypes.HEART, getX(), getY() + getBbHeight(), getZ(),
            5, 0.25D, 0.15D, 0.25D, 0.02D);
    }

    private void restoreCompanion(final EntityReference<LivingEntity> owner, final boolean sitting) {
        entityData.set(DATA_SEAWOLF_OWNER, Optional.of(owner));
        setPersistenceRequired();
        companion = new SeawolfCompanion(this, sitting);
        syncPresentationFromRuntime();
    }

    public HellhoundLifeState lifeState() {
        return lifeState;
    }

    public void setLifeState(final HellhoundLifeState state) {
        lifeState = state == null
            ? HellhoundLifeState.solitary(getUUID(), PackOrigin.SOLITARY, level().getGameTime())
            : state;
        syncPresentationFromRuntime();
    }

    public boolean presentationBound() {
        return EntityPresentationSync.flag(entityData.get(DATA_PRESENTATION_FLAGS), PRESENTATION_BOUND);
    }

    public boolean presentationWarning() {
        return EntityPresentationSync.flag(entityData.get(DATA_PRESENTATION_FLAGS), PRESENTATION_WARNING);
    }

    public boolean presentationBiting() {
        return EntityPresentationSync.flag(entityData.get(DATA_PRESENTATION_FLAGS), PRESENTATION_BITING);
    }

    public boolean presentationRetreating() {
        return EntityPresentationSync.flag(entityData.get(DATA_PRESENTATION_FLAGS), PRESENTATION_RETREATING);
    }

    private void syncPresentationFromRuntime() {
        int flags = 0;
        if (companion != null && companion.sitting()) flags |= PRESENTATION_SITTING;
        if (companion != null && companion.biting()) flags |= PRESENTATION_BITING;
        if (lifeState.bound()) flags |= PRESENTATION_BOUND;
        if (lifeState.warningCommitDeadline() > 0L) flags |= PRESENTATION_WARNING;
        if (lifeState.biteWindupStartedAt() > 0L || lifeState.biteCommitDeadline() > 0L) {
            flags |= PRESENTATION_BITING;
        }
        if (lifeState.retreatLatched()) flags |= PRESENTATION_RETREATING;
        final byte encoded = (byte) flags;
        if (entityData.get(DATA_PRESENTATION_FLAGS) != encoded) {
            entityData.set(DATA_PRESENTATION_FLAGS, encoded);
        }
    }

    int loadedPackCountSnapshot() {
        return loadedPackCountSnapshot;
    }

    java.util.Optional<net.minecraft.core.BlockPos> nearestPackmateSnapshot() {
        return nearestPackmateSnapshot;
    }

    void updatePackSnapshot(
        final int loadedCount,
        final java.util.Optional<net.minecraft.core.BlockPos> nearestPackmate
    ) {
        loadedPackCountSnapshot = Math.max(1, loadedCount);
        nearestPackmateSnapshot = nearestPackmate;
    }

    /** F09 replaces the generic tactical and ambient layers with one dedicated runtime. */
    @Override
    protected void tickSpecializedActivity(final ServerLevel level) {
        if (companion == null) {
            HellhoundLifeRuntime.tick(this, level);
        } else {
            // Navigation issues the next waypoint before this hook. Keep it when walking out of the
            // surf, where the ordinary movement controller can jump up a block to follow the owner.
            final var next = isInWater() ? swimmingControl : walkingControl;
            if (next != moveControl) {
                if (moveControl.hasWanted()) {
                    next.setWantedPosition(moveControl.getWantedX(), moveControl.getWantedY(),
                        moveControl.getWantedZ(), moveControl.getSpeedModifier());
                } else {
                    next.setWait();
                }
                moveControl = next;
            }
            companion.tick(level);
        }
        syncPresentationFromRuntime();
    }

    @Override
    public boolean canAttack(final LivingEntity target) {
        return super.canAttack(target) && (isTameSeawolf()
            ? companion != null && companion.allowsAttack(target)
            : HellhoundLifeRuntime.eligibleTarget(this, target));
    }

    @Override
    public void setTarget(final @Nullable LivingEntity target) {
        if (target == null || !isTameSeawolf() || canAttack(target)) {
            super.setTarget(target);
        }
    }

    @Override
    public boolean doHurtTarget(final ServerLevel level, final Entity target) {
        if (isTameSeawolf() && (!(target instanceof LivingEntity living) || !canAttack(living))) {
            return false;
        }
        return super.doHurtTarget(level, target);
    }

    @Override
    public boolean hurtServer(final ServerLevel level, final DamageSource source, final float amount) {
        final boolean hurt = super.hurtServer(level, source, amount);
        if (hurt && companion == null) {
            HellhoundLifeRuntime.recordDirectAttack(this, level, source);
        }
        return hurt;
    }

    /** Hard damage never creates Hellhound reinforcement and villagers are never converted. */
    @Override
    public boolean killedEntity(final ServerLevel level, final LivingEntity killed, final DamageSource source) {
        return true;
    }

    @Override
    protected PathNavigation createNavigation(final Level level) {
        return new AmphibiousPathNavigation(this, level) {
            @Override
            protected void followThePath() {
                // Forge offsets its arrival check by the exact body width, while Path steers
                // to the integer footprint. Accept the steering point too to avoid circling it.
                if (companion != null && path != null && !path.isDone()
                    && path.getNextEntityPos(HellhoundEntity.this).distanceToSqr(HellhoundEntity.this.position()) < 0.16D) {
                    path.advance();
                    if (path.isDone()) return;
                }
                super.followThePath();
            }
        };
    }

    @Override
    public float getWalkTargetValue(final BlockPos pos, final LevelReader level) {
        // PathfinderMob also consults this score when spawning. Sunlit water is home.
        return level.isWaterAt(pos) ? 10.0F : super.getWalkTargetValue(pos, level);
    }

    @Override
    public boolean checkSpawnObstruction(final LevelReader level) {
        return level.isUnobstructed(this) && level.noCollision(this);
    }

    @Override
    protected void travelInWater(final Vec3 input, final double gravity, final boolean falling, final double startY) {
        moveRelative(getSpeed(), input);
        move(MoverType.SELF, getDeltaMovement());
        setDeltaMovement(getDeltaMovement().scale(0.9D));
    }

    @Override
    protected boolean convertsInWater() {
        return false;
    }

    @Override
    public boolean isBaby() {
        return false;
    }

    @Override
    public void setBaby(final boolean baby) {
        super.setBaby(false);
    }

    @Override
    public boolean canPickUpLoot() {
        return false;
    }

    @Override
    public boolean wantsToPickUp(final ServerLevel level, final ItemStack stack) {
        return false;
    }

    @Override
    public boolean canBreakDoors() {
        return false;
    }

    @Override
    protected void populateDefaultEquipmentSlots(
        final net.minecraft.util.RandomSource random,
        final DifficultyInstance difficulty
    ) {
        // Hellhounds never spawn with equipment.
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(
        final ServerLevelAccessor level,
        final DifficultyInstance difficulty,
        final EntitySpawnReason reason,
        final @Nullable SpawnGroupData groupData
    ) {
        super.finalizeSpawn(level, difficulty, reason, groupData);
        normalizeZombieState();
        setDeltaMovement(Vec3.ZERO);
        final long now = level.getLevel().getGameTime();
        final String dimension = level.getLevel().dimension().identifier().toString();
        if (isNaturalGroupSpawn(reason)) {
            final HellhoundPackSpawnData pack = groupData instanceof HellhoundPackSpawnData shared
                ? shared
                : new HellhoundPackSpawnData(UUID.randomUUID(), dimension, blockPosition().asLong());
            if (pack.dimension().equals(dimension)) {
                setLifeState(HellhoundLifeState.naturalGroup(
                    getUUID(),
                    pack.packId(),
                    pack.dimension(),
                    net.minecraft.core.BlockPos.of(pack.packedAnchor()),
                    now
                ));
            } else {
                setLifeState(HellhoundLifeState.solitary(getUUID(), PackOrigin.SOLITARY, now));
            }
            return pack;
        }
        setLifeState(HellhoundLifeState.solitary(getUUID(), PackOrigin.SOLITARY, now));
        return null;
    }

    private static boolean isNaturalGroupSpawn(final EntitySpawnReason reason) {
        return reason == EntitySpawnReason.NATURAL || reason == EntitySpawnReason.CHUNK_GENERATION;
    }

    /** Removes every inherited random Zombie variant regardless of the acquisition route. */
    private void normalizeZombieState() {
        setBaby(false);
        setCanPickUpLoot(false);
        setCanBreakDoors(false);
        if (isVehicle()) {
            ejectPassengers();
        }
        for (final EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() != EquipmentSlot.Type.ANIMAL_ARMOR && !getItemBySlot(slot).isEmpty()) {
                setItemSlot(slot, ItemStack.EMPTY);
            }
            setDropChance(slot, 0.0F);
        }
        clearRandomModifiers(Attributes.SPAWN_REINFORCEMENTS_CHANCE);
        clearRandomModifiers(Attributes.FOLLOW_RANGE);
        clearRandomModifiers(Attributes.KNOCKBACK_RESISTANCE);
        clearRandomModifiers(Attributes.MAX_HEALTH);
        final AttributeInstance reinforcements = getAttribute(Attributes.SPAWN_REINFORCEMENTS_CHANCE);
        if (reinforcements != null) {
            reinforcements.setBaseValue(0.0D);
        }
    }

    private void clearRandomModifiers(
        final net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute
    ) {
        final AttributeInstance instance = getAttribute(attribute);
        if (instance == null) {
            return;
        }
        List.copyOf(instance.getModifiers()).forEach(modifier -> instance.removeModifier(modifier.id()));
    }

    /** Terminal cleanup releases every active claim including the exact legacy hearth. */
    @Override
    public void remove(final RemovalReason reason) {
        if (reason.shouldDestroy() && level() instanceof ServerLevel serverLevel) {
            HellhoundLifeRuntime.releaseAll(this, serverLevel, true);
        }
        super.remove(reason);
    }

    @Override
    protected void addAdditionalSaveData(final ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.store(STATE_KEY, CompoundTag.CODEC, lifeState.write());
        if (isTameSeawolf()) {
            EntityReference.store(getOwnerReference(), output, SEAWOLF_OWNER);
            output.putBoolean(SEAWOLF_SITTING, isSeawolfSitting());
        }
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput input) {
        super.readAdditionalSaveData(input);
        final long now = level().getGameTime();
        lifeState = input.read(STATE_KEY, CompoundTag.CODEC)
            .map(tag -> HellhoundLifeState.read(tag, getUUID(), now))
            .orElseGet(() -> HellhoundLifeState.solitary(getUUID(), PackOrigin.LEGACY_SOLITARY, now));
        normalizeZombieState();
        final EntityReference<LivingEntity> owner = EntityReference.read(input, SEAWOLF_OWNER);
        if (owner != null) {
            restoreCompanion(owner, input.getBooleanOr(SEAWOLF_SITTING, false));
        } else {
            companion = null;
            entityData.set(DATA_SEAWOLF_OWNER, Optional.empty());
            syncPresentationFromRuntime();
        }
    }

    /** One shared natural-group datum: exact pack identity, origin dimension, first position. */
    public record HellhoundPackSpawnData(
        UUID packId,
        String dimension,
        long packedAnchor
    ) implements SpawnGroupData {
    }

    private static final int REQUIRED_PROGRESS = 3;
    static final String CURE_PROGRESS_KEY = "WarlockeryHellhoundCure";

    public static InteractionResult cure(
        final Mob creature,
        final ServerLevel level,
        final Player player,
        final ItemStack held
    ) {
        if (!(creature instanceof HellhoundEntity hound) || !hound.isAlive() || hound.isTameSeawolf()) {
            return InteractionResult.FAIL;
        }
        if (!creature.hasEffect(MobEffects.WEAKNESS)) {
            send(player, "message.warlockery.creature.hellhound_cure.needs_weakness");
            return InteractionResult.PASS;
        }
        if (held.isEmpty() || !held.is(Items.GOLDEN_APPLE)) {
            send(player, "message.warlockery.creature.hellhound_cure.needs_golden_apple");
            return InteractionResult.FAIL;
        }
        final var data = creature.getPersistentData();
        final int progress = Math.max(0, data.getIntOr(CURE_PROGRESS_KEY, 0));
        final int amount = sturdyWalls(creature, level) >= 3 ? REQUIRED_PROGRESS : 1;
        final int next = Math.min(REQUIRED_PROGRESS, progress + amount);
        if (next != REQUIRED_PROGRESS) {
            send(player, "message.warlockery.creature.hellhound_cure.progress");
            consumeOne(player, held);
            data.putInt(CURE_PROGRESS_KEY, next);
            return InteractionResult.SUCCESS;
        }
        // Cure in place, retaining the exact body, name, UUID and underwater position.
        if (!CreatureBehaviorState.bind(hound, player.getUUID())) {
            player.sendSystemMessage(Component.translatable("message.warlockery.creature.bound_elsewhere",
                hound.getDisplayName()));
            return InteractionResult.FAIL;
        }
        HellhoundLifeRuntime.releaseAll(hound, level, true);
        data.remove(InfernalPactEffects.OWNER_KEY);
        data.remove(CURE_PROGRESS_KEY);
        hound.setLifeState(HellhoundLifeState.solitary(hound.getUUID(), PackOrigin.SOLITARY, level.getGameTime()));
        hound.setLastHurtByMob(null);
        hound.removeEffect(MobEffects.WEAKNESS);
        hound.setHealth(hound.getMaxHealth());
        hound.restoreCompanion(EntityReference.of(player), false);
        consumeOne(player, held);
        hound.hearts(level);
        hound.playSound(ModSounds.SEAWOLF_BARK.get(), 0.9F, 1.0F);
        send(player, "message.warlockery.creature.hellhound_cure.cured");
        return InteractionResult.SUCCESS;
    }

    private static int sturdyWalls(final Mob creature, final ServerLevel level) {
        int walls = 0;
        for (final Direction direction : new Direction[] {
            Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST
        }) {
            final BlockPos wall = creature.blockPosition().relative(direction);
            if (level.getBlockState(wall).isFaceSturdy(level, wall, direction.getOpposite())) {
                walls++;
            }
        }
        return walls;
    }

    private static void consumeOne(final Player player, final ItemStack stack) {
        if (!player.hasInfiniteMaterials()) {
            stack.shrink(1);
        }
    }

    private static void send(final Player player, final String key) {
        player.sendSystemMessage(Component.translatable(key));
    }
}
