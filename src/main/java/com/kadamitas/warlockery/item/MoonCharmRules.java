package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.transformation.WerewolfShape;
import java.util.Optional;

final class MoonCharmRules {
    static final int DRAW_TICKS = 60;

    private MoonCharmRules() {
    }

    static int triggerRemaining(final int rank) {
        return Math.max(1, (rank - 1) * 4);
    }

    static Optional<WerewolfShape> shift(final int rank, final boolean blocked,
                                         final WerewolfShape current, final boolean crouching) {
        if (blocked || rank < 2) return Optional.empty();
        if (current == WerewolfShape.WOLFMAN) {
            return Optional.of(crouching ? WerewolfShape.HUMAN : WerewolfShape.WOLF);
        }
        if (crouching && rank >= 5) return Optional.of(WerewolfShape.WOLFMAN);
        return Optional.of(current == WerewolfShape.WOLF ? WerewolfShape.HUMAN : WerewolfShape.WOLF);
    }
}
