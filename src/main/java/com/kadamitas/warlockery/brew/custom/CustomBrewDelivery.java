package com.kadamitas.warlockery.brew.custom;

import com.kadamitas.warlockery.util.EnumLookup;
import com.kadamitas.warlockery.util.StringIdentified;
import com.mojang.serialization.Codec;
import java.util.Optional;

public enum CustomBrewDelivery implements StringIdentified {
    DRINKABLE("drinkable"),
    THROWABLE("throwable"),
    GAS("gas"),
    LIQUID("liquid"),
    TRIGGER("trigger");

    private static final EnumLookup<CustomBrewDelivery> LOOKUP = EnumLookup.create("custom brew delivery", values());
    public static final Codec<CustomBrewDelivery> CODEC = LOOKUP.codec();

    private final String id;
    CustomBrewDelivery(final String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static Optional<CustomBrewDelivery> find(final String id) {
        return LOOKUP.find(id);
    }

    public boolean lingering() {
        return this == GAS || this == LIQUID;
    }

    public boolean triggered() {
        return this == TRIGGER;
    }

    public float cloudRadius(final float formulaRadius) {
        return lingering() ? Math.clamp(formulaRadius + 1.0F, 1.0F, 10.0F) : 0.0F;
    }

    public int expiryRoll(final int lingeringLevel) {
        final int lifetime = Math.clamp(lingeringLevel - 1, 0, 3);
        return 5 + 5 * lifetime * lifetime;
    }

    public int cloudWaitTime() {
        return 0;
    }
}
