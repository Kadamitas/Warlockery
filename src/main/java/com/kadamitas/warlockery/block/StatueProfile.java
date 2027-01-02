package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.item.UtilityDecision;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

public record StatueProfile(String id, Effect effect) {
    private static final List<StatueProfile> PROFILES = List.of(
        new StatueProfile("broken_hexes_statue", Effect.CLEANSE),
        new StatueProfile("statuegoddess", Effect.CLEANSE),
        new StatueProfile("statueofworship", Effect.PATRON_BLESSING),
        new StatueProfile("occluded_summons_statue", Effect.OCCLUDE_RITUALS)
    );
    private static final Map<String, StatueProfile> BY_ID = PROFILES.stream()
        .collect(Collectors.toUnmodifiableMap(StatueProfile::id, Function.identity()));

    public StatueProfile {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("A statue profile requires an id");
        }
        id = id.strip();
    }

    public static Optional<StatueProfile> find(final String id) {
        return Optional.ofNullable(BY_ID.get(id));
    }

    public static Set<String> ids() {
        return BY_ID.keySet();
    }

    public enum Effect {
        CLEANSE,
        PATRON_BLESSING,
        OCCLUDE_RITUALS
    }

    static UtilityDecision diagnose(
        final Effect effect,
        final boolean hasHex,
        final boolean hasOffering,
        final boolean active
    ) {
        return switch (effect) {
            case CLEANSE -> hasHex
                ? UtilityDecision.success("cleansing_ready")
                : UtilityDecision.failure("no_hexes");
            case PATRON_BLESSING -> hasOffering
                ? UtilityDecision.success("offering_ready")
                : UtilityDecision.failure("missing_offering");
            case OCCLUDE_RITUALS -> UtilityDecision.success(active ? "occlusion_active" : "occlusion_inactive");
        };
    }

    static UtilityDecision patron(
        final boolean bound,
        final boolean targetAvailable,
        final boolean hasOffering
    ) {
        if (!bound) {
            return UtilityDecision.failure("missing_binding");
        }
        if (!targetAvailable) {
            return UtilityDecision.failure("missing_bound_target");
        }
        return hasOffering
            ? UtilityDecision.success("offering_ready")
            : UtilityDecision.failure("missing_offering");
    }
}
