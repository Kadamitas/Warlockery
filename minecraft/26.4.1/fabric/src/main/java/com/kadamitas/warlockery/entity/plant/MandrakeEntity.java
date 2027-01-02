package com.kadamitas.warlockery.entity.plant;

import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.ArcaneMonster;
import net.minecraft.core.particles.ShriekParticleOption;
import net.minecraft.core.particles.TrailParticleOption;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class MandrakeEntity extends ArcaneMonster {
    private static final String STATE_KEY = "WarlockeryMandrakeState";
    static final byte WAIL_EVENT = 91;
    private static final int RELEASE_TICKS = 18;
    private static final long IDLE = Long.MIN_VALUE;
    private static final EntityDataAccessor<Long> WINDUP_START =
        SynchedEntityData.defineId(MandrakeEntity.class, EntityDataSerializers.LONG);

    private int lastWailTick = -RELEASE_TICKS;
    private Vec3 waveOrigin = Vec3.ZERO;
    int wailCooldown, episodeCooldown;
    private final MandrakeRuntime.TransientState transientState = new MandrakeRuntime.TransientState();
    private boolean extractionBorn;

    public MandrakeEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level, CreatureKind.MANDRAKE);
        xpReward = LivingRootsRules.XP_REWARD;
        LivingRootsRules.normalizeLifecycle(this);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(WINDUP_START, IDLE);
    }

    void setWindingUp(boolean active) {
        // This timestamp is for late trackers only. Loaded AI ticks still decide when to scream.
        entityData.set(WINDUP_START, active ? level().getGameTime() - 1 : IDLE);
    }

    public float windup(float partialTick) {
        long start = entityData.get(WINDUP_START);
        if (start == IDLE || !isAlive() || tickCount - lastWailTick < RELEASE_TICKS) return 0;
        float t = Math.clamp((level().getGameTime() - start + partialTick) / MandrakeRuntime.TELEGRAPH_TICKS, 0F, 1F);
        return t * t * (3 - 2 * t);
    }

    public float wailAge(float partialTick) {
        float age = tickCount - lastWailTick + partialTick;
        return isAlive() && age >= 0 && age < RELEASE_TICKS ? age : -1;
    }

    public float wail(float partialTick) {
        float age = wailAge(partialTick);
        if (age < 0) return 0;
        float t = Math.min(Math.min(age / 2, 1), (RELEASE_TICKS - age) / 8);
        return t * t * (3 - 2 * t);
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event != WAIL_EVENT) {
            super.handleEntityEvent(event);
            return;
        }
        if (!level().isClientSide() || !isAlive()) return;
        lastWailTick = tickCount;
        waveOrigin = position().add(0, getBbHeight() * 0.70, 0);
        level().addParticle(new ShriekParticleOption(0), waveOrigin.x, waveOrigin.y, waveOrigin.z, 0, 0, 0);
        soundRing(26, 2.3, -0.12, 12, 0xAEFFCB);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide() || !isAlive()) return;
        // Leave both echoes anchored where the sound was made, even if the root starts flailing.
        int age = tickCount - lastWailTick;
        if (age == 5) soundRing(20, 1.75, 0.48, 10, 0xFFE69D);
        long start = entityData.get(WINDUP_START);
        if (start == IDLE || age < RELEASE_TICKS) return;
        long elapsed = level().getGameTime() - start;
        if (elapsed < 1 || elapsed > 15 || elapsed % 3 != 0) return;
        // Ten flecks draw inward over the warning. There is no outward wave until the server event.
        Vec3 center = position().add(0, getBbHeight() * 0.70, 0);
        for (int side = 0; side < 2; side++) {
            float angle = elapsed * 0.43F + side * Mth.PI;
            level().addParticle(new TrailParticleOption(center, 0xFFCB65, 5),
                center.x + Mth.cos(angle) * 0.67, center.y + (side == 0 ? 0.40 : -0.33),
                center.z + Mth.sin(angle) * 0.67, 0, 0, 0);
        }
    }

    private void soundRing(int points, double radius, double rise, int duration, int color) {
        for (int i = 0; i < points; i++) {
            float angle = Mth.TWO_PI * i / points;
            double x = Mth.cos(angle);
            double z = Mth.sin(angle);
            Vec3 destination = waveOrigin.add(x * radius, rise, z * radius);
            level().addParticle(new TrailParticleOption(destination, color, duration),
                waveOrigin.x + x * 0.32, waveOrigin.y, waveOrigin.z + z * 0.32, 0, 0, 0);
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return LivingRootsRules.createAttributes();
    }

    public MandrakeRuntime.TransientState mandrakeTransient() {
        return transientState;
    }

    public void markExtractionBorn() {
        extractionBorn = true;
    }
    boolean consumeExtractionBorn() {
        boolean result = extractionBorn;
        extractionBorn = false;
        return result;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(10, ArcaneCreature.lookOnly(this));
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        MandrakeRuntime.tick(this, level);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        float healthBefore = getHealth() + getAbsorptionAmount();
        boolean accepted = super.hurtServer(level, source, amount);
        if (accepted && getHealth() + getAbsorptionAmount() < healthBefore
            && source.getEntity() instanceof LivingEntity attacker)
            MandrakeRuntime.acceptedDamage(this, attacker);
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
        ServerLevelAccessor level, DifficultyInstance d, EntitySpawnReason reason, @Nullable SpawnGroupData data) {
        var result = super.finalizeSpawn(level, d, reason, data);
        LivingRootsRules.normalizeLifecycle(this);
        return result;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.store(STATE_KEY, CompoundTag.CODEC,
            LivingRootsRules.saveCooldowns("WailCooldownRemaining", wailCooldown, episodeCooldown));
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        var tag = input.read(STATE_KEY, CompoundTag.CODEC).orElseGet(CompoundTag::new);
        wailCooldown = LivingRootsRules.readTimer(tag, "WailCooldownRemaining", MandrakeRuntime.WAIL_COOLDOWN_TICKS);
        episodeCooldown = LivingRootsRules.readTimer(tag, "EpisodeCooldownRemaining", MandrakeRuntime.EPISODE_TICKS);
        transientState.resetForLoad();
        setWindingUp(false);
        lastWailTick = -RELEASE_TICKS;
        LivingRootsRules.normalizeLifecycle(this);
    }

    @Override
    public void remove(RemovalReason reason) {
        MandrakeRuntime.cancel(this);
        super.remove(reason);
    }
}
