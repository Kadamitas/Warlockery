package com.kadamitas.warlockery.entity.guardian;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.ArcaneMonster;
import com.kadamitas.warlockery.entity.EntityPresentationSync;
import com.kadamitas.warlockery.entity.boss.BossAction;
import com.kadamitas.warlockery.entity.boss.BossFighter;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.behavior.Ticks;
import com.kadamitas.warlockery.item.ResourceCompatibilityTags;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public final class BrambleColossusEntity extends ArcaneMonster implements BossFighter {
    private static final EntityDataAccessor<Long> DATA_MOVE =
        SynchedEntityData.defineId(BrambleColossusEntity.class, EntityDataSerializers.LONG);
    private final BossAction action = new BossAction(this, DATA_MOVE);

    @Override
    public BossAction bossAction() {
        return action;
    }

    public static final double BASE_MAX_HEALTH = 36.0D;
    public static final double BASE_ATTACK_DAMAGE = 7.0D;
    public static final double BASE_MOVEMENT_SPEED = 0.3D;
    public static final int XP_REWARD = 5;
    static final String STATE_KEY = "WarlockeryColossusState";
    private static final EntityDataAccessor<Boolean> DATA_PRESENTATION_POSTED =
        SynchedEntityData.defineId(BrambleColossusEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_PRESENTATION_NERVE =
        SynchedEntityData.defineId(BrambleColossusEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_PRESENTATION_LEG =
        SynchedEntityData.defineId(BrambleColossusEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> DATA_PRESENTATION_PHASE =
        SynchedEntityData.defineId(BrambleColossusEntity.class, EntityDataSerializers.BYTE);

    // Keep the original Treefyd keys for existing worlds.
    static final int MAX_ALLOWLIST = 8;
    private static final String WANDERING = "WarlockeryTreefydWandering";
    BlockPos post;
    int nerve = 100;
    int leg, displayCooldown, circuitCooldown;
    private final BrambleColossusRuntime.TransientState transientState = new BrambleColossusRuntime.TransientState();

    public BrambleColossusEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level, CreatureKind.BRAMBLE_COLOSSUS); xpReward = XP_REWARD;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_MOVE, 0L);
        builder.define(DATA_PRESENTATION_POSTED, false);
        builder.define(DATA_PRESENTATION_NERVE, 100);
        builder.define(DATA_PRESENTATION_LEG, 0);
        builder.define(DATA_PRESENTATION_PHASE,
            EntityPresentationSync.encode(BrambleColossusRules.Phase.KEEPING));
    }

    public void recordPost(BlockPos position) {
        post = position.immutable();
        syncPresentationFromRuntime();
    }

    BlockPos postOrCurrent() {
        return post == null ? blockPosition() : post;
    }

    public BrambleColossusRuntime.TransientState colossusTransient() { return transientState; }
    public boolean presentationPosted() { return entityData.get(DATA_PRESENTATION_POSTED); }
    public int presentationNerve() { return entityData.get(DATA_PRESENTATION_NERVE); }
    public int presentationLeg() { return entityData.get(DATA_PRESENTATION_LEG); }
    public BrambleColossusRules.Phase presentationPhase() {
        return EntityPresentationSync.decode(entityData.get(DATA_PRESENTATION_PHASE),
            BrambleColossusRules.Phase.KEEPING);
    }
    void syncPresentationFromRuntime() {
        final boolean posted = post != null;
        final byte phase = EntityPresentationSync.encode(transientState.phase());
        if (entityData.get(DATA_PRESENTATION_POSTED) != posted) entityData.set(DATA_PRESENTATION_POSTED, posted);
        if (entityData.get(DATA_PRESENTATION_NERVE) != nerve) entityData.set(DATA_PRESENTATION_NERVE, nerve);
        if (entityData.get(DATA_PRESENTATION_LEG) != leg) entityData.set(DATA_PRESENTATION_LEG, leg);
        if (entityData.get(DATA_PRESENTATION_PHASE) != phase) entityData.set(DATA_PRESENTATION_PHASE, phase);
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(9, ArcaneCreature.lookOnly(this));
    }

    @Override protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        BrambleColossusRuntime.tick(this, level);
        syncPresentationFromRuntime();
    }
    @Override public boolean canAttack(LivingEntity target) { return super.canAttack(target) && BrambleColossusRuntime.legalSubject(this, target); }
    @Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        float before = getHealth() + getAbsorptionAmount();
        boolean result = super.hurtServer(level, source, amount);
        float accepted = before - (getHealth() + getAbsorptionAmount());
        if (result && accepted > 0 && source.getEntity() instanceof LivingEntity attacker) BrambleColossusRuntime.onAcceptedDamage(this, level, attacker, accepted);
        return result;
    }
    @Override protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return super.mobInteract(player, hand);
        if (!CreatureBehaviorState.isOwnedBy(this, player.getUUID())) { player.sendOverlayMessage(Component.translatable("message.warlockery.creature.owner_required", getDisplayName())); return InteractionResult.FAIL; }
        ItemStack held = player.getItemInHand(hand);
        var binding = SympatheticBinding.read(held);
        if (binding.isPresent()) return toggleAllowed(player, binding.orElseThrow());
        if (held.is(ResourceCompatibilityTags.Items.SAFE_MAGICAL_PLANT_TOOLS)) {
            boolean wandering = !wandering();
            treefydData().putBoolean(WANDERING, wandering);
            if (!wandering) BrambleColossusRuntime.cancelMovement(this);
            player.sendOverlayMessage(Component.translatable(wandering ? "message.warlockery.creature.treefyd.wandering" : "message.warlockery.creature.treefyd.guardian"));
            return InteractionResult.SUCCESS;
        }
        if (held.is(WarlockeryTags.Items.HEART_OFFERINGS)) {
            var result = CreatureBehaviorState.empower(this, 1);
            if (!result.changed()) { player.sendOverlayMessage(Component.translatable("message.warlockery.creature.empowerment_full", getDisplayName())); return InteractionResult.FAIL; }
            held.consume(1, player); player.sendOverlayMessage(Component.translatable("message.warlockery.creature.empowered", getDisplayName(), result.after())); return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }

    private CompoundTag treefydData() {
        return WarlockeryEntityData.get(this);
    }

    boolean wandering() {
        return treefydData().getBooleanOr(WANDERING, true);
    }

    private static String allowedKey(int index, String field) {
        return "WarlockeryTreefydAllowed" + index + field;
    }

    UUID allowedAt(int index) {
        String stored = treefydData().getStringOr(allowedKey(index, "Uuid"), "");
        if (stored.isBlank()) return null;
        try {
            return UUID.fromString(stored);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    int allowedIndex(UUID id) {
        for (int i = 0; i < MAX_ALLOWLIST; i++) {
            if (id.equals(allowedAt(i))) return i;
        }
        return -1;
    }

    private InteractionResult toggleAllowed(Player player, SympatheticBinding binding) {
        int existing = allowedIndex(binding.targetId());
        var data = treefydData();
        if (existing >= 0) {
            int write = 0;
            for (int read = 0; read < MAX_ALLOWLIST; read++) {
                String uuid = data.getStringOr(allowedKey(read, "Uuid"), "");
                if (read == existing) {
                    clearAllowed(data, read);
                } else if (!uuid.isBlank()) {
                    if (write != read) {
                        data.putString(allowedKey(write, "Uuid"), uuid);
                        data.putString(allowedKey(write, "Name"), data.getStringOr(allowedKey(read, "Name"), "?"));
                        clearAllowed(data, read);
                    }
                    write++;
                }
            }
            player.sendOverlayMessage(Component.translatable("message.warlockery.creature.treefyd.removed", binding.targetName()));
            return InteractionResult.SUCCESS;
        }
        for (int i = 0; i < MAX_ALLOWLIST; i++) {
            if (!data.getStringOr(allowedKey(i, "Uuid"), "").isBlank()) continue;
            data.putString(allowedKey(i, "Uuid"), binding.targetId().toString());
            data.putString(allowedKey(i, "Name"), binding.targetName());
            player.sendOverlayMessage(Component.translatable("message.warlockery.creature.treefyd.allowed", binding.targetName()));
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.FAIL;
    }

    private static void clearAllowed(CompoundTag data, int index) {
        data.remove(allowedKey(index, "Uuid"));
        data.remove(allowedKey(index, "Name"));
    }

    @Override public boolean isPreventingPlayerRest(ServerLevel level, Player player) { return false; }
    @Override public Entity teleport(TeleportTransition transition) {
        if (transition.newLevel() == level()) return super.teleport(transition);
        var previous = post;
        post = null;
        action.cancel();
        transientState.resetAfterDimensionChange();
        Entity moved = super.teleport(transition);
        if (moved == null) { post = previous; return null; }
        if (moved instanceof BrambleColossusEntity colossus) {
            colossus.recordPost(colossus.blockPosition());
            colossus.transientState.resetAfterDimensionChange();
            BrambleColossusRuntime.cancelMovement(colossus);
        }
        return moved;
    }
    @Override public void remove(RemovalReason reason) { BrambleColossusRuntime.cancel(this); super.remove(reason); }

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        var tag = new CompoundTag();
        tag.putInt("SchemaVersion", 1);
        tag.putBoolean("Posted", post != null);
        BlockPos position = post == null ? BlockPos.ZERO : post;
        tag.putInt("PostX", position.getX());
        tag.putInt("PostY", position.getY());
        tag.putInt("PostZ", position.getZ());
        tag.putInt("Nerve", nerve);
        tag.putInt("Leg", leg);
        tag.putInt("DisplayCooldownRemaining", displayCooldown);
        tag.putInt("CircuitCooldownRemaining", circuitCooldown);
        output.store(STATE_KEY, CompoundTag.CODEC, tag);
    }

    @Override protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        var tag = input.read(STATE_KEY, CompoundTag.CODEC)
            .filter(saved -> saved.getIntOr("SchemaVersion", 0) == 1).orElseGet(CompoundTag::new);
        nerve = BrambleColossusRules.clampNerve(tag.getIntOr("Nerve", 100));
        leg = Math.clamp(tag.getIntOr("Leg", 0), 0, 3);
        displayCooldown = Ticks.clampRemaining(tag.getIntOr("DisplayCooldownRemaining", 0),
            BrambleColossusRules.DISPLAY_COOLDOWN_TICKS);
        circuitCooldown = Ticks.clampRemaining(tag.getIntOr("CircuitCooldownRemaining", 0),
            BrambleColossusRules.CIRCUIT_COOLDOWN_TICKS);
        post = null;
        if (tag.getBooleanOr("Posted", false)) {
            var border = level().getWorldBorder();
            post = new BlockPos(
                BrambleColossusRules.clampCoordinate(tag.getIntOr("PostX", 0), border.getMinX(), border.getMaxX()),
                BrambleColossusRules.clampBuildY(tag.getIntOr("PostY", 0), level().getMinY(), level().getMaxY()),
                BrambleColossusRules.clampCoordinate(tag.getIntOr("PostZ", 0), border.getMinZ(), border.getMaxZ()));
        }
        setCanPickUpLoot(false);
        for (EquipmentSlot slot : EquipmentSlot.values()) { setItemSlot(slot, ItemStack.EMPTY); setDropChance(slot,0.0F); }
        setHealth(Math.clamp(getHealth(),1.0F,getMaxHealth()));
        action.cancel();
        transientState.resetAfterLoad(); BrambleColossusRuntime.cancelMovement(this);
        syncPresentationFromRuntime();
    }
}
