package com.kadamitas.warlockery.item.divination;

import static com.kadamitas.warlockery.item.divination.BeastSpeechRules.Currency;
import static com.kadamitas.warlockery.item.divination.BeastSpeechRules.animalEligible;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import org.junit.jupiter.api.Test;

final class BeastSpeechRulesTest {
    @Test
    void robesExtendTheCalmAdultRuleWithoutBypassingIt() {
        assertTrue(animalEligible(true, true, false, true, false, false, false, false));
        assertFalse(animalEligible(false, true, false, true, false, false, true, true));
        assertFalse(animalEligible(true, false, false, true, false, false, true, true));
        assertFalse(animalEligible(true, true, true, true, false, false, true, true));
        assertFalse(animalEligible(true, true, false, false, true, false, false, true));
        assertTrue(animalEligible(true, true, false, false, true, false, true, false));
        assertFalse(animalEligible(true, true, false, false, false, true, true, false));
        assertTrue(animalEligible(true, true, false, false, false, true, false, true));
    }

    @Test
    void infernalDiscountNeverMakesAnOfferFree() {
        final int[] savings = {1, 1, 0, 2, 5};
        final int[] prices = {7, 7, 6, 10, 30};
        final int[] hearts = {2, 2, 3, 1, 25};
        for (Currency currency : Currency.values()) {
            assertEquals(savings[currency.ordinal()], currency.reduction(10), currency.name());
            assertEquals(0, currency.reduction(1), currency.name());
            assertEquals(prices[currency.ordinal()], currency.price(30), currency.name());
            assertEquals(hearts[currency.ordinal()], currency.heartPrice() - currency.reduction(currency.heartPrice()), currency.name());
        }
        assertEquals(10, BeastSpeechRules.DURABILITY / BeastSpeechRules.DEMON_TRADE_WEAR);
    }

    @Test
    void infernalCustomersSeeTheSameCurrencyFrequencies() {
        final var counts = new EnumMap<Currency, Integer>(Currency.class);
        for (int i = 0; i < 100; i++) counts.merge(Currency.roll(i), 1, Integer::sum);
        assertEquals(20, counts.get(Currency.BLAZE_ROD));
        assertEquals(20, counts.get(Currency.MAGMA_CREAM));
        assertEquals(10, counts.get(Currency.DIAMOND));
        assertEquals(25, counts.get(Currency.EMERALD));
        assertEquals(25, counts.get(Currency.GOLD));
    }
}
