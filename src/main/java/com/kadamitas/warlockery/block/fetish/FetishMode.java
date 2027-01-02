package com.kadamitas.warlockery.block.fetish;

import java.util.List;
import net.minecraft.util.StringRepresentable;

public enum FetishMode implements StringRepresentable {
    DISORIENTATION("disorientation"),
    GHOST_WALKING("ghost_walking"),
    SENTINEL("sentinel"),
    SHRIEKING("shrieking"),
    VOODOO_PROTECTION("voodoo_protection"),
    IRON_SENTINEL("iron_sentinel");

    public static final List<FetishMode> VALUES = List.of(values());

    private final String id;

    FetishMode(final String id) {
        this.id = id;
    }

    public FetishMode next() {
        // The iron binding costs a golem. A focus cannot create or erase it.
        if (this == IRON_SENTINEL) return this;
        final FetishMode next = VALUES.get((ordinal() + 1) % VALUES.size());
        return next == IRON_SENTINEL ? VALUES.getFirst() : next;
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    public static final int RADIUS = 10;
    public static final int TICK_INTERVAL = 20;
    public static final int SPECTRE_LIFETIME = 20 * 30;
    public static final int SENTINEL_LIFETIME = 20 * 60;

    public static Diagnostic diagnostic(
        final boolean enabled,
        final FetishMode mode,
        final boolean alarm,
        final boolean hasFocus,
        final boolean emptyHand
    ) {
        return diagnostic(true, enabled, mode, alarm, hasFocus, emptyHand);
    }

    public static Diagnostic diagnostic(
        final boolean bound,
        final boolean enabled,
        final FetishMode mode,
        final boolean alarm,
        final boolean hasFocus,
        final boolean emptyHand
    ) {
        if (!bound) {
            return Diagnostic.UNBOUND;
        }
        if (emptyHand) {
            return enabled
                ? mode == FetishMode.SHRIEKING && alarm ? Diagnostic.ALARM : Diagnostic.READY
                : Diagnostic.DISABLED;
        }
        if (!hasFocus) {
            return Diagnostic.WRONG_FOCUS;
        }
        return enabled ? Diagnostic.WILL_DISABLE : Diagnostic.WILL_ENABLE;
    }

    public static boolean shouldAffect(final boolean enabled, final boolean alive, final boolean immune) {
        return enabled && alive && !immune;
    }

    public static boolean isPlayerThreat(final boolean armed, final boolean armored) {
        return armed || armored;
    }

    public enum Diagnostic {
        UNBOUND,
        DISABLED,
        WRONG_FOCUS,
        WILL_ENABLE,
        WILL_DISABLE,
        READY,
        ALARM
    }
}
