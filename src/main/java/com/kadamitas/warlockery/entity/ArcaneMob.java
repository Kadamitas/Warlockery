package com.kadamitas.warlockery.entity;

import com.kadamitas.warlockery.entity.behavior.AmbientActivityRuntime;
import com.kadamitas.warlockery.entity.behavior.CreatureBehavior;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.behavior.TacticalCombatRuntime;
import com.kadamitas.warlockery.entity.familiar.FamiliarBondRules;
import com.kadamitas.warlockery.entity.spectral.SpectralSteedRules;
import com.kadamitas.warlockery.registry.ModSounds;
import java.util.EnumSet;
import java.util.function.Predicate;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class ArcaneMob extends Zombie implements ArcaneCreature {
    private static final EntityDataAccessor<Boolean> DATA_HOBGOBLIN_ASSAULT_VARIANT = SynchedEntityData.defineId(
        ArcaneMob.class,
        EntityDataSerializers.BOOLEAN
    );
    private final CreatureKind kind;
    private final CreatureBehavior behavior;

    public ArcaneMob(final EntityType<? extends Zombie> type, final Level level, final CreatureKind kind) {
        super(type, level);
        this.kind = kind;
        this.behavior = CreatureBehavior.forKind(kind);
        this.setCanPickUpLoot(false);
    }

    @Override
    public CreatureKind creatureKind() {
        return this.kind;
    }

    protected ModSounds.Voice voice() {
        return ModSounds.voice(creatureKind());
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return voice().ambient().get();
    }

    @Override
    protected SoundEvent getHurtSound(final DamageSource source) {
        return voice().hurt().get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return voice().death().get();
    }

    public boolean isHobgoblinAssaultVariant() {
        return entityData.get(DATA_HOBGOBLIN_ASSAULT_VARIANT);
    }

    public void setHobgoblinAssaultVariant(final boolean variant) {
        entityData.set(DATA_HOBGOBLIN_ASSAULT_VARIANT, variant);
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_HOBGOBLIN_ASSAULT_VARIANT, false);
    }

    @Override
    protected void customServerAiStep(final ServerLevel level) {
        super.customServerAiStep(level);
        tickProfiledBehavior(level);
        tickSpecializedActivity(level);
    }

    /**
     * Narrow specialization seam for bodies whose dedicated runtime replaces the generic profiled
     * companion layer. That layer writes owner follow, emergency owner teleport, the owner aura and
     * the owner's attacker as a target, so a body that owns those decisions itself has to be able
     * to decline it rather than compete with it for the same tick. Behaviour is unchanged for every
     * body that does not override this.
     */
    protected void tickProfiledBehavior(final ServerLevel level) {
        behavior.tick(this, level);
    }

    /**
     * Narrow specialization seam for mobs whose runtime replaces the generic tactical and ambient layers.
     */
    protected void tickSpecializedActivity(final ServerLevel level) {
        TacticalCombatRuntime.tick(this, level, kind);
        AmbientActivityRuntime.tick(this, level, kind);
    }

    @Override
    protected InteractionResult mobInteract(final Player player, final InteractionHand hand) {
        final InteractionResult result = behavior.interact(this, player, hand);
        return result == InteractionResult.PASS ? super.mobInteract(player, hand) : result;
    }

    @Override
    public boolean canAttack(final LivingEntity target) {
        return behavior.canAttack(this, target) && super.canAttack(target);
    }

    @Override
    public boolean doHurtTarget(final ServerLevel level, final Entity target) {
        final boolean hurt = PrimaryAttackModifier.withDamageBonus(
            this,
            behavior.attackDamageBonus(this, level),
            () -> super.doHurtTarget(level, target)
        );
        if (hurt) {
            behavior.afterAttack(this, level, target);
        }
        return hurt;
    }

    @Override
    public boolean hurtServer(final ServerLevel level, final DamageSource source, final float amount) {
        if (isEnvironmentallyImmuneFamiliar()
            && (FamiliarBondRules.ignoresEnvironmentalDamage(source)
                || source.getEntity() == null && source.getDirectEntity() == null)) {
            return false;
        }
        return acceptDamage(level, source, amount);
    }

    /** Shared damage belongs to the owner, so direct environmental immunity does not intercept it. */
    protected final boolean acceptDamage(final ServerLevel level, final DamageSource source, final float amount) {
        final boolean hurt = super.hurtServer(level, source, amount);
        if (hurt) {
            TacticalCombatRuntime.rememberIncomingThreat(this, level, source);
            behavior.afterHurt(this, level, source, amount);
        }
        return hurt;
    }

    private boolean isEnvironmentallyImmuneFamiliar() {
        return FamiliarBondRules.isClassicFamiliar(kind) || kind == CreatureKind.FAMILIAR;
    }

    @Override
    protected boolean isSunSensitive() {
        return false;
    }

    @Override
    protected boolean canAddPassenger(final Entity passenger) {
        return passenger instanceof Player player
            && SpectralSteedRules.canControl(kind, CreatureBehaviorState.owner(this), player.getUUID())
            && super.canAddPassenger(passenger);
    }

    @Override
    public @Nullable LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof Player player
            && SpectralSteedRules.canControl(kind, CreatureBehaviorState.owner(this), player.getUUID())
                ? player
                : super.getControllingPassenger();
    }

    @Override
    protected void tickRidden(final Player controller, final Vec3 riddenInput) {
        super.tickRidden(controller, riddenInput);
        setRot(controller.getYRot(), controller.getXRot() * 0.5F);
        yRotO = yBodyRot = yHeadRot = getYRot();
    }

    @Override
    protected Vec3 getRiddenInput(final Player controller, final Vec3 selfInput) {
        return SpectralSteedRules.input(controller.xxa, controller.zza);
    }

    @Override
    protected float getRiddenSpeed(final Player controller) {
        return SpectralSteedRules.speed(kind, getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED));
    }

    @Override
    protected void addAdditionalSaveData(final ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("WarlockeryHobgoblinAssaultVariant", isHobgoblinAssaultVariant());
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput input) {
        super.readAdditionalSaveData(input);
        setHobgoblinAssaultVariant(input.getBooleanOr("WarlockeryHobgoblinAssaultVariant", false));
    }

    /** The species runtime owns target selection and movement. The goal handles facing and hits. */
    protected static <T extends ArcaneMob> void registerMeleeGoals(final T mob, final Predicate<T> mayRun) {
        mob.goalSelector.addGoal(0, new FloatGoal(mob));
        mob.goalSelector.addGoal(2, new MeleeGoal<>(mob, mayRun));
        mob.goalSelector.addGoal(7, new LookAtPlayerGoal(mob, Player.class, 12.0F));
        mob.goalSelector.addGoal(8, new RandomLookAroundGoal(mob));
    }

    private static final class MeleeGoal<T extends ArcaneMob> extends Goal {
        private final T member;
        private final Predicate<T> mayRun;
        private int attackCooldown;

        private MeleeGoal(final T member, final Predicate<T> mayRun) {
            this.mayRun = mayRun;
            this.member = member;
            setFlags(EnumSet.of(Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return mayRun.test(member);
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void start() {
            member.setAggressive(true);
        }

        @Override
        public void stop() {
            member.setAggressive(false);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            final LivingEntity target = member.getTarget();
            if (target == null) return;
            member.getLookControl().setLookAt(target, 30.0F, 30.0F);
            attackCooldown = Math.max(0, attackCooldown - 1);
            if (attackCooldown == 0 && member.isWithinMeleeAttackRange(target)
                && member.getSensing().hasLineOfSight(target)) {
                attackCooldown = adjustedTickDelay(20);
                member.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
                member.doHurtTarget((ServerLevel) member.level(), target);
            }
        }
    }

    @Override
    protected void checkSupportingBlock(final boolean grounded, final @Nullable Vec3 movement) {
        if (!grounded || !ArcaneCreature.stillSupported(this)) {
            super.checkSupportingBlock(grounded, movement);
        }
    }
}
