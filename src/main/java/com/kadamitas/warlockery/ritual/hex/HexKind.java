package com.kadamitas.warlockery.ritual.hex;

import com.kadamitas.warlockery.util.EnumLookup;
import com.kadamitas.warlockery.util.StringIdentified;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;

public enum HexKind implements StringIdentified {
    MISFORTUNE("misfortune"),
    INSANITY("insanity"),
    OVERHEATING("overheating"),
    HEAT_METAL("heat_metal", effect(MobEffects.WEAKNESS, 0)),
    SINKING("sinking"),
    WAKING_NIGHTMARE("nightmare");

    private static final EnumLookup<HexKind> LOOKUP = EnumLookup.create("hex", values());

    private final String id;
    private final List<EffectSpec> markerEffects;

    HexKind(final String id, final EffectSpec... markerEffects) {
        this.id = id;
        this.markerEffects = List.of(markerEffects);
    }

    public String id() {
        return id;
    }

    public String ritualTitleKey() {
        return "ritual.warlockery.hex_" + id + ".title";
    }

    public List<EffectSpec> markerEffects() {
        return markerEffects;
    }

    public static Optional<HexKind> find(final String id) {
        return LOOKUP.find(id);
    }

    private static EffectSpec effect(final Holder<MobEffect> effect, final int amplifier) {
        return new EffectSpec(effect, amplifier);
    }

    public record EffectSpec(Holder<MobEffect> effect, int amplifier) {
    }
}
