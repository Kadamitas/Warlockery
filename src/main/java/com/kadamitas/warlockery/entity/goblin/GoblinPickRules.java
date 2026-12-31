package com.kadamitas.warlockery.entity.goblin;

final class GoblinPickRules {
    private GoblinPickRules() {}

    static double dustChance(final boolean enhanced, final boolean ore) {
        if (ore) return enhanced ? 0.08 : 0.05;
        return enhanced ? 0.02 : 0.01;
    }
}
