package com.kadamitas.warlockery.entity.plant;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.ArcaneMonster;
import com.kadamitas.warlockery.entity.behavior.CreatureBehavior;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

public final class DreamrootEntity extends ArcaneMonster implements OwnableEntity {
    private static final String STATE_KEY = "WarlockeryDreamrootState";
    private final CreatureBehavior interaction = CreatureBehavior.forKind(CreatureKind.DREAMROOT);
    int dreamCooldown, episodeCooldown, sustainRemainder;
    private final DreamrootRuntime.TransientState transientState = new DreamrootRuntime.TransientState();
    public DreamrootEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level, CreatureKind.DREAMROOT);
        xpReward = LivingRootsRules.XP_REWARD;
        LivingRootsRules.normalizeLifecycle(this);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return LivingRootsRules.createAttributes();
    }

    public DreamrootRuntime.TransientState dreamrootTransient() {
        return transientState;
    }

    public void tameFromBulb(final UUID owner) {
        if (CreatureBehaviorState.bind(this, owner)) setPersistenceRequired();
    }

    @Override
    public @Nullable EntityReference<LivingEntity> getOwnerReference() {
        final UUID owner = CreatureBehaviorState.owner(this).orElse(null);
        return owner == null ? null : EntityReference.of(owner);
    }

    @Override
    protected boolean considersEntityAsAlly(final Entity other) {
        final var bulbOwner = getOwnerReference();
        if (bulbOwner != null) {
            if (bulbOwner.getUUID().equals(other.getUUID())) return true;
            if (other instanceof OwnableEntity pet && pet.getOwnerReference() != null
                && bulbOwner.getUUID().equals(pet.getOwnerReference().getUUID())) return true;
        }
        return super.considersEntityAsAlly(other);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(10, ArcaneCreature.lookOnly(this));
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        DreamrootRuntime.tick(this, level);
    }

    @Override
    protected InteractionResult mobInteract(Player p, InteractionHand h) {
        var r = interaction.interact(this, p, h);
        return r == InteractionResult.PASS ? super.mobInteract(p, h) : r;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        float healthBefore = getHealth() + getAbsorptionAmount();
        boolean accepted = super.hurtServer(level, source, amount);
        if (accepted && getHealth() + getAbsorptionAmount() < healthBefore
            && source.getEntity() instanceof LivingEntity attacker)
            DreamrootRuntime.acceptedDamage(this, attacker);
        return accepted;
    }

    @Override
    public boolean isPreventingPlayerRest(ServerLevel level, Player player) {
        return !transientState.rooted() && super.isPreventingPlayerRest(level, player);
    }

    @Override
    protected void populateDefaultEquipmentSlots(net.minecraft.util.RandomSource r, DifficultyInstance d) {}

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(
        ServerLevelAccessor l, DifficultyInstance d, EntitySpawnReason r, @Nullable SpawnGroupData g) {
        var result = super.finalizeSpawn(l, d, r, g);
        LivingRootsRules.normalizeLifecycle(this);
        return result;
    }

    private CompoundTag saveTimers() {
        var tag = LivingRootsRules.saveCooldowns("DreamCooldownRemaining", dreamCooldown, episodeCooldown);
        tag.putInt("SustainRemainder", sustainRemainder);
        return tag;
    }

    private CompoundTag legacyTimers() {
        var owner = WarlockeryEntityData.get(this);
        String legacyKey = "WarlockeryMinedrakeLastBlast";
        if (owner.contains(STATE_KEY) || !owner.contains(legacyKey)) {
            return owner.getCompoundOrEmpty(STATE_KEY);
        }
        int remaining = owner.getLongOr(legacyKey, 0L) > 0L ? DreamrootRuntime.DREAM_COOLDOWN_TICKS : 0;
        var tag = LivingRootsRules.saveCooldowns("DreamCooldownRemaining", remaining, 0);
        tag.putInt("SustainRemainder", 0);
        owner.put(STATE_KEY, tag);
        owner.remove(legacyKey);
        return tag;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.store(STATE_KEY, CompoundTag.CODEC, saveTimers());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        var tag = input.read(STATE_KEY, CompoundTag.CODEC).orElseGet(this::legacyTimers);
        dreamCooldown = LivingRootsRules.readTimer(tag, "DreamCooldownRemaining", DreamrootRuntime.DREAM_COOLDOWN_TICKS);
        sustainRemainder = LivingRootsRules.readTimer(tag, "SustainRemainder", DreamrootRuntime.SUSTAIN_CADENCE_TICKS - 1);
        episodeCooldown = LivingRootsRules.readTimer(tag, "EpisodeCooldownRemaining", 200);
        transientState.resetForLoad();
        LivingRootsRules.normalizeLifecycle(this);
    }

    @Override
    public void remove(RemovalReason reason) {
        DreamrootRuntime.cancel(this);
        super.remove(reason);
    }
}
