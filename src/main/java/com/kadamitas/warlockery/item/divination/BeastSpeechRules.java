package com.kadamitas.warlockery.item.divination;

final class BeastSpeechRules {
    static final int DURABILITY = 50;
    static final int DEMON_TRADE_WEAR = 5;

    private BeastSpeechRules() {}

    enum Currency {
        BLAZE_ROD(4, 1), MAGMA_CREAM(4, 1), DIAMOND(5, 0), EMERALD(3, 2), GOLD(1, 5);

        private final int divisor;
        private final int discount;

        Currency(final int divisor, final int discount) {
            this.divisor = divisor;
            this.discount = discount;
        }

        int price(final int base) {
            return Math.max(1, base / divisor);
        }

        int heartPrice() {
            return this == GOLD ? 30 : 3;
        }

        int reduction(final int price) {
            return Math.min(discount, Math.max(0, price - 1));
        }

        static Currency roll(final int percentile) {
            if (percentile < 20) return BLAZE_ROD;
            if (percentile < 40) return MAGMA_CREAM;
            if (percentile < 50) return DIAMOND;
            return percentile < 75 ? EMERALD : GOLD;
        }
    }

    static boolean animalEligible(final boolean adult, final boolean calm, final boolean excluded,
                                  final boolean beast, final boolean creeper, final boolean undead,
                                  final boolean warlockRobe, final boolean necromancerRobe) {
        return adult && calm && !excluded && (beast || creeper && warlockRobe || undead && necromancerRobe);
    }
}
