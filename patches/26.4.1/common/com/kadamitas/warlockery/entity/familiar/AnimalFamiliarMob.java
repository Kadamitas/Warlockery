package com.kadamitas.warlockery.entity.familiar;

import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.ArcaneMob;
import com.kadamitas.warlockery.entity.EntityPresence;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.ritual.hex.HexEntityMarkers;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Shared familiar lifecycle. ArcaneMob supplies contract binding and environmental immunity. */
public final class AnimalFamiliarMob extends ArcaneMob {

    public static final String STATE_KEY = "WarlockeryAnimalFamiliar";

    private final AnimalFamiliarRuntime.Counters familiarCounters = new AnimalFamiliarRuntime.Counters();
    private AnimalFamiliarState familiarState;

    // Seed from the entity ID after load so short visits still sample distant home positions.
    private transient int homeScanCursor = UNSEEDED_CURSOR;
    private transient boolean homeValidity;
    private transient long homeValidityCheckedAt;

    /** Sentinel meaning "seed me from this entity's identity on the next scan". */
    public static final int UNSEEDED_CURSOR = -1;

    // Binding is reversible, but vanilla persistence from a name tag must survive unbinding.
    private transient boolean suppressContractPersistenceLatch;
    private transient boolean returningToBond;

    public static final double OWL_FLYING_SPEED = 0.6;

    public AnimalFamiliarMob(
        final EntityType<? extends Zombie> type,
        final Level level,
        final CreatureKind species
    ) {
        super(type, level, species);
        familiarState = AnimalFamiliarState.empty(species, getUUID(), level.getGameTime());
        xpReward = 1;
        if (species == CreatureKind.OWL) {
            // Zombie constructs a door goal using ground navigation before flight can be installed.
            moveControl = new FlyingMoveControl<>(this, 20, true);
            navigation = ArcaneCreature.flightNavigation(this, level);
            setNoGravity(true);
        }
    }

    @Override
    public EntityDimensions getDefaultDimensions(final Pose pose) {
        // Zombie hardcodes a baby zombie's body. LivingEntity applies the scale attribute afterward.
        return isBaby() ? getType().getDimensions().scale(getAgeScale()) : super.getDefaultDimensions(pose);
    }

    @Override
    protected void checkFallDamage(boolean onGround, BlockState state, BlockPos pos) {
        if (creatureKind() != CreatureKind.OWL) {
            super.checkFallDamage(onGround, state, pos);
        }
    }

    /** The inherited village goal requires ground navigation, which owls lack. */
    @Override
    protected final void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 8.0F));
    }

    public static boolean eligible(final Mob source, final UUID caster) {
        if (source.isLeashed() || source.isPassenger() || source.isVehicle()) {
            return false;
        }
        return !(source instanceof Cat cat) || !cat.isTame() || cat.getOwnerReference() == null
            || caster.equals(cat.getOwnerReference().getUUID());
    }

    public static boolean bind(final ServerLevel level, final Mob source, final Player caster, final int duration) {
        return bind(level, source, caster, duration, level::addFreshEntity);
    }

    static boolean bind(
        final ServerLevel level, final Mob source, final Player caster, final int duration,
        final Predicate<Mob> addReplacement
    ) {
        final UUID owner = caster.getUUID();
        if (!eligible(source, owner)) {
            return false;
        }
        if (source instanceof Cat) {
            return replace(level, source, owner, duration, "familiar_cat", addReplacement);
        }
        if (source instanceof Frog) {
            return replace(level, source, owner, duration, "toad", addReplacement);
        }
        return finishBinding(source, owner, duration);
    }

    private static boolean replace(
        final ServerLevel level, final Mob source, final UUID owner, final int duration, final String id,
        final Predicate<Mob> addReplacement
    ) {
        final var created = ModEntities.ALL.get(id).get().create(level, EntitySpawnReason.CONVERSION);
        if (!(created instanceof Mob replacement)) return false;
        replacement.setPos(source.position());
        replacement.setYRot(source.getYRot());
        replacement.setXRot(source.getXRot());
        replacement.setDeltaMovement(source.getDeltaMovement());
        replacement.setCustomName(source.getCustomName());
        replacement.setCustomNameVisible(source.isCustomNameVisible());
        replacement.setBaby(source.isBaby());
        if (source.isPersistenceRequired()) replacement.setPersistenceRequired();
        if (!finishBinding(replacement, owner, duration) || !addReplacement.test(replacement)) return false;
        source.discard();
        return true;
    }

    private static boolean finishBinding(final Mob entity, final UUID owner, final int duration) {
        if (!CreatureBehaviorState.bind(entity, owner)) return false;
        entity.setPersistenceRequired();
        entity.setTarget(null);
        entity.addEffect(new MobEffectInstance(MobEffects.REGENERATION, duration, 1));
        entity.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, duration, 0));
        return true;
    }

    @Override
    public void die(final DamageSource source) {
        if (returningToBond) return;
        returningToBond = true;
        try {
            if (!EntityPresence.interceptFamiliarDeath(this)) super.die(source);
        } finally {
            returningToBond = false;
        }
    }

    @Override
    public void remove(final RemovalReason reason) {
        // Chunk unloads and dimension changes retain the owner's active familiar.
        if (reason.shouldDestroy() && level() instanceof ServerLevel) {
            CreatureBehaviorState.owner(this).ifPresent(owner -> EntityPresence.onBondChange(this, owner, false));
        }
        super.remove(reason);
    }

    public final AnimalFamiliarState familiarState() {
        return familiarState;
    }

    public final void setFamiliarState(final AnimalFamiliarState state) {
        familiarState = state == null
            ? AnimalFamiliarState.empty(creatureKind(), getUUID(), level().getGameTime())
            : state;
    }

    public final AnimalFamiliarRuntime.Counters familiarCounters() {
        return familiarCounters;
    }

    final int homeScanCursor() {
        return homeScanCursor;
    }

    final void setHomeScanCursor(final int cursor) {
        homeScanCursor = cursor;
    }

    final boolean homeValidity() {
        return homeValidity;
    }

    final long homeValidityCheckedAt() {
        return homeValidityCheckedAt;
    }

    final void setHomeValidity(final boolean valid, final long checkedAt) {
        homeValidity = valid;
        homeValidityCheckedAt = checkedAt;
    }

    @Override
    protected final void customServerAiStep(final ServerLevel level) {
        if (delivery.tick(this, level)) return;
        super.customServerAiStep(level);
        if (!com.kadamitas.warlockery.item.divination.FortuneEncounters.tickRescuer(level, this)) {
            AnimalFamiliarRuntime.tick(this, level);
        }
    }

    @Override
    protected final void tickProfiledBehavior(final ServerLevel level) {
        // AnimalFamiliarRuntime handles owner follow, recall, aura and defence.
    }

    @Override
    protected final void tickSpecializedActivity(final ServerLevel level) {
        // Generic tactical and ambient movement would overwrite the familiar path.
    }

    @Override
    protected final InteractionResult mobInteract(final Player player, final InteractionHand hand) {
        final ItemStack held = player.getItemInHand(hand);
        final var gear = held.get(DataComponents.EQUIPPABLE);
        final boolean headgear = gear != null && gear.slot() == EquipmentSlot.HEAD;
        // Leave normal clicks to the owl's parcel and waystone controls.
        if (player.isSecondaryUseActive() && (headgear
            || hand == InteractionHand.MAIN_HAND && held.isEmpty() && hasItemInSlot(EquipmentSlot.HEAD))) {
            return changeHeadgear(player, hand, held);
        }
        suppressContractPersistenceLatch = true;
        try {
            final InteractionResult result = super.mobInteract(player, hand);
            // Falling through to ItemStack.interactLivingEntity would bypass the owner check.
            return !result.consumesAction() && headgear && gear.equipOnInteract()
                ? InteractionResult.CONSUME : result;
        } finally {
            suppressContractPersistenceLatch = false;
        }
    }

    private InteractionResult changeHeadgear(final Player player, final InteractionHand hand, final ItemStack held) {
        // The owner lives in server data. Claim the client click before it can equip the player.
        if (!(level() instanceof ServerLevel)) return InteractionResult.SUCCESS;
        if (!CreatureBehaviorState.isOwnedBy(this, player.getUUID())) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.creature.owner_required", getDisplayName()));
            return InteractionResult.CONSUME;
        }
        final ItemStack worn = getItemBySlot(EquipmentSlot.HEAD);
        if (!isAlive() || player.isSpectator()
            || (!held.isEmpty() && !canWearHeadgear(held))
            || (!player.isCreative() && EnchantmentHelper.has(worn, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE))
            || ItemStack.isSameItemSameComponents(held, worn)) {
            return InteractionResult.CONSUME;
        }

        final ItemStack next = held.isEmpty() ? ItemStack.EMPTY : held.consumeAndReturn(1, player);
        setItemSlot(EquipmentSlot.HEAD, next);
        if (!next.isEmpty()) setGuaranteedDrop(EquipmentSlot.HEAD);
        if (held.isEmpty()) {
            player.setItemInHand(hand, worn);
        } else if (!worn.isEmpty()) {
            player.getInventory().placeItemBackInInventory(worn, Prediction.SERVER_ONLY);
        }
        return InteractionResult.SUCCESS;
    }

    private boolean canWearHeadgear(final ItemStack stack) {
        // A rescue owl or a conjured toad can disappear on a timer without dropping its equipment.
        return isEquippableInSlot(stack, EquipmentSlot.HEAD) && !HexEntityMarkers.isTemporary(this)
            && !entityTags().contains("warlockery_fortune_rescue") && !entityTags().contains("warlockery_poison_toad");
    }

    @Override
    protected boolean canDispenserEquipIntoSlot(final EquipmentSlot slot) {
        return slot != EquipmentSlot.HEAD && super.canDispenserEquipIntoSlot(slot);
    }

    @Override
    public boolean canHoldItem(final ItemStack stack) {
        // Zombie spawn logic can turn loot pickup back on. Never trade the owner's hat for ground loot.
        return getEquipmentSlotForItem(stack) != EquipmentSlot.HEAD && super.canHoldItem(stack);
    }

    /** Ignore the permanent persistence flag only during contract binding. */
    @Override
    public final void setPersistenceRequired() {
        if (suppressContractPersistenceLatch) {
            return;
        }
        super.setPersistenceRequired();
    }

    @Override
    public final boolean isPersistenceRequired() {
        return super.isPersistenceRequired() || CreatureBehaviorState.owner(this).isPresent();
    }

    /** Unbound familiars stay in the world and still count toward the creature spawn cap. */
    @Override
    public final boolean removeWhenFarAway(final double distanceToClosestPlayerSquared) {
        return false;
    }

    /** Prevent zombie spawn and load hooks from installing a door-breaking goal. */
    @Override
    public final void setCanBreakDoors(final boolean canBreakDoors) {
    }

    // Familiars inherit Zombie movement but must keep their species and owner in water.
    @Override
    public final boolean convertsInWater() {
        return false;
    }

    @Override
    public final boolean canAttack(final LivingEntity target) {
        return AnimalFamiliarRuntime.canAttack(this, target) && super.canAttack(target);
    }

    @Override
    public boolean hurtServer(final ServerLevel level, final DamageSource source, final float amount) {
        return recordDamage(level, source, super.hurtServer(level, source, amount));
    }

    public void shareOwnerDamage(final DamageSource source, final float amount) {
        // The backlash from a familiar's own death must not kill it a second time.
        if (!returningToBond && level() instanceof ServerLevel level) {
            recordDamage(level, source, acceptDamage(level, source, amount));
        }
    }

    private boolean recordDamage(final ServerLevel level, final DamageSource source, final boolean hurt) {
        if (hurt) {
            AnimalFamiliarRuntime.onAcceptedDamage(this, level, source);
        }
        return hurt;
    }

    private final FamiliarDelivery delivery = new FamiliarDelivery();

    public FamiliarDelivery delivery() {
        return delivery;
    }

    @Override
    protected void dropCustomDeathLoot(final ServerLevel level, final DamageSource source, final boolean playerKill) {
        super.dropCustomDeathLoot(level, source, playerKill);
        delivery.drop(this, level);
    }

    @Override
    protected void addAdditionalSaveData(final ValueOutput output) {
        super.addAdditionalSaveData(output);
        delivery.save(output);
        output.store(STATE_KEY, CompoundTag.CODEC, familiarState.write());
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput input) {
        super.readAdditionalSaveData(input);
        delivery.load(input);
        final long now = level().getGameTime();
        familiarState = input.read(STATE_KEY, CompoundTag.CODEC)
            .map(tag -> AnimalFamiliarState.read(tag, creatureKind(), getUUID(), now))
            .orElseGet(() -> AnimalFamiliarState.empty(creatureKind(), getUUID(), now));
        // Rebuild targets, paths and home validity from the loaded world.
        setTarget(null);
        getNavigation().stop();
        homeScanCursor = UNSEEDED_CURSOR;
        homeValidity = false;
        homeValidityCheckedAt = 0L;
    }
}
