package com.kadamitas.warlockery.entity;

import com.kadamitas.warlockery.registry.ModSounds;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Common movement and spawn cleanup for monsters with their own AI. */
public abstract class ArcaneMonster extends Monster implements ArcaneCreature {
    private static final Identifier BABY_MODIFIER = Identifier.withDefaultNamespace("baby");
    private static final Identifier ZOMBIE_RANDOM_SPAWN_BONUS = Identifier.withDefaultNamespace("zombie_random_spawn_bonus");
    private static final Identifier LEADER_ZOMBIE_BONUS = Identifier.withDefaultNamespace("leader_zombie_bonus");
    private static final Identifier REINFORCEMENT_CALLER_CHARGE = Identifier.withDefaultNamespace("reinforcement_caller_charge");
    private static final Identifier REINFORCEMENT_CALLEE_CHARGE = Identifier.withDefaultNamespace("reinforcement_callee_charge");

    private final CreatureKind kind;

    protected ArcaneMonster(final EntityType<? extends Monster> type, final Level level, final CreatureKind kind) {
        super(type, level);
        this.kind = kind;
    }

    @Override
    public final CreatureKind creatureKind() {
        return kind;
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

    @Override
    protected void checkSupportingBlock(final boolean grounded, final @Nullable Vec3 movement) {
        if (!grounded || !ArcaneCreature.stillSupported(this)) {
            super.checkSupportingBlock(grounded, movement);
        }
    }

    /** Strip modifiers carried over from saves where this mob used the zombie lifecycle. */
    protected final void restoreLegacyBase(final Holder<Attribute> attribute, final @Nullable Double base) {
        final AttributeInstance instance = getAttribute(attribute);
        if (instance == null) return;
        instance.removeModifier(BABY_MODIFIER);
        instance.removeModifier(RANDOM_SPAWN_BONUS_ID);
        instance.removeModifier(ZOMBIE_RANDOM_SPAWN_BONUS);
        instance.removeModifier(LEADER_ZOMBIE_BONUS);
        if (kind != CreatureKind.IRONBOUND_SENTINEL) {
            instance.removeModifier(REINFORCEMENT_CALLER_CHARGE);
            instance.removeModifier(REINFORCEMENT_CALLEE_CHARGE);
        }
        if (base != null) instance.setBaseValue(base);
    }
}
