package com.kadamitas.warlockery.entity.behavior;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.entity.EntityPresence;
import com.kadamitas.warlockery.util.DataParsing;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;

public final class CreatureBehaviorState {
    public static final String NO_DROPS = "warlockery_no_drops";
    private static final int MAX_EMPOWERMENT = 5;
    private static final String OWNER = "WarlockeryCreatureOwner";
    private static final String EMPOWERMENT = "WarlockeryCreatureEmpowerment";
    private static final String SAMPLE_BLOCK = "WarlockeryCreatureSampleBlock";
    private static final String STORED_EFFECT = "WarlockeryCreatureStoredEffect";
    private static final String STORED_EFFECT_DURATION = "WarlockeryCreatureStoredEffectDuration";
    private static final String STORED_EFFECT_AMPLIFIER = "WarlockeryCreatureStoredEffectAmplifier";
    private static final String IMP_FAVOR = "WarlockeryImpFavor";

    private CreatureBehaviorState() {
    }

    public static Optional<UUID> owner(final Entity entity) {
        final var data = WarlockeryEntityData.getIfPresent(entity);
        return data == null ? Optional.empty() : DataParsing.uuid(data.getStringOr(OWNER, ""));
    }

    public static boolean bind(final Entity entity, final UUID ownerId) {
        final Optional<UUID> current = owner(entity);
        if (current.isPresent() && !current.orElseThrow().equals(ownerId)) {
            return false;
        }
        WarlockeryEntityData.get(entity).putString(OWNER, ownerId.toString());
        EntityPresence.onBondChange(entity, ownerId, true);
        return true;
    }

    public static boolean isOwnedBy(final Entity entity, final UUID ownerId) {
        return ownerId.equals(owner(entity).orElse(null));
    }

    public static void unbind(final Entity entity) {
        owner(entity).ifPresent(owner -> EntityPresence.onBondChange(entity, owner, false));
        WarlockeryEntityData.get(entity).remove(OWNER);
    }

    public static int empowerment(final Entity entity) {
        final var data = WarlockeryEntityData.getIfPresent(entity);
        return data == null ? 0 : Math.clamp(
            data.getIntOr(EMPOWERMENT, 0),
            0,
            MAX_EMPOWERMENT
        );
    }

    public static EmpowermentResult empower(final Entity entity, final int amount) {
        final int before = empowerment(entity);
        if (amount < 0) throw new IllegalArgumentException("Empowerment amount must be nonnegative");
        final int after = Math.clamp((long) before + amount, 0, MAX_EMPOWERMENT);
        WarlockeryEntityData.get(entity).putInt(EMPOWERMENT, after);
        return new EmpowermentResult(before, after);
    }

    public static void setSampleBlock(final Entity entity, final Identifier blockId) {
        WarlockeryEntityData.get(entity).putString(SAMPLE_BLOCK, blockId.toString());
    }

    public static Optional<Identifier> sampleBlock(final Entity entity) {
        final var data = WarlockeryEntityData.getIfPresent(entity);
        return data == null ? Optional.empty() : DataParsing.identifier(data.getStringOr(SAMPLE_BLOCK, ""));
    }

    public static void storeEffect(final Entity entity, final StoredEffect effect) {
        final var data = WarlockeryEntityData.get(entity);
        data.putString(STORED_EFFECT, effect.effectId().toString());
        data.putInt(STORED_EFFECT_DURATION, effect.durationTicks());
        data.putInt(STORED_EFFECT_AMPLIFIER, effect.amplifier());
    }

    public static Optional<StoredEffect> storedEffect(final Entity entity) {
        final var data = WarlockeryEntityData.getIfPresent(entity);
        if (data == null) {
            return Optional.empty();
        }
        return DataParsing.identifier(data.getStringOr(STORED_EFFECT, ""))
            .map(id -> new StoredEffect(
                id,
                Math.max(20, data.getIntOr(STORED_EFFECT_DURATION, 200)),
                Math.max(0, data.getIntOr(STORED_EFFECT_AMPLIFIER, 0))
            ));
    }

    public static void clearStoredEffect(final Entity entity) {
        final var data = WarlockeryEntityData.getIfPresent(entity);
        if (data == null) {
            return;
        }
        data.remove(STORED_EFFECT);
        data.remove(STORED_EFFECT_DURATION);
        data.remove(STORED_EFFECT_AMPLIFIER);
    }

    public static int impFavor(final Entity entity) {
        final var data = WarlockeryEntityData.getIfPresent(entity);
        return data == null ? 0 : Math.clamp(data.getIntOr(IMP_FAVOR, 0), 0, 6);
    }

    public static int impressImp(final Entity entity) {
        final int next = Math.min(6, impFavor(entity) + 1);
        WarlockeryEntityData.get(entity).putInt(IMP_FAVOR, next);
        return next;
    }

    public record EmpowermentResult(int before, int after) {
        public boolean changed() {
            return after > before;
        }
    }

    public record StoredEffect(Identifier effectId, int durationTicks, int amplifier) {
        public StoredEffect {
            if (durationTicks < 1 || amplifier < 0) {
                throw new IllegalArgumentException("Stored effects require positive duration and nonnegative amplifier");
            }
        }
    }
}
