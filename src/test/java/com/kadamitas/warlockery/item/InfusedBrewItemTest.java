package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.transformation.SupernaturalForm;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InfusedBrewItemTest {
    @BeforeAll
    static void bootstrapMinecraftRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void redstoneSoupAlwaysBoostsHealthAndRewardsAFullFoodBar() {
        final var hungry = RedstoneSoupItem.healthBoost(false);
        final var full = RedstoneSoupItem.healthBoost(true);
        assertEquals(MobEffects.HEALTH_BOOST, hungry.getEffect());
        assertEquals(MobEffects.HEALTH_BOOST, full.getEffect());
        assertEquals(1, hungry.getAmplifier());
        assertEquals(1, full.getAmplifier());
        assertEquals(2400, hungry.getDuration());
        assertEquals(3600, full.getDuration());
    }

    @Test
    void warmBloodOnlyRestoresVampireReserve() {
        assertEquals(500, WarmBloodItem.reserveRestored(SupernaturalForm.VAMPIRE));
        assertEquals(0, WarmBloodItem.reserveRestored(SupernaturalForm.NONE));
        assertEquals(0, WarmBloodItem.reserveRestored(SupernaturalForm.WEREWOLF));
    }

    @Test
    void purifiedMilkMayFailOrChooseEitherHelpfulOrHarmfulEffects() {
        final var effects = List.of(
            new MobEffectInstance(MobEffects.REGENERATION, 100),
            new MobEffectInstance(MobEffects.POISON, 100)
        );
        assertTrue(PurifiedMilkItem.selectEffect(List.of(), rolls()).isEmpty());
        assertTrue(PurifiedMilkItem.selectEffect(effects, rolls(1)).isEmpty());
        assertEquals(MobEffects.REGENERATION, PurifiedMilkItem.selectEffect(effects, rolls(0, 0)).orElseThrow());
        assertEquals(MobEffects.POISON, PurifiedMilkItem.selectEffect(effects, rolls(0, 1)).orElseThrow());
    }

    @Test
    void soaringStacksWithOwlAndRetainsItsSteeringBonus() {
        final var soaring = FlyingBroomRules.decide(true, true, false, true, false);
        final var both = FlyingBroomRules.decide(true, true, false, true, true);
        final var owl = FlyingBroomRules.decide(true, true, false, false, true);
        assertEquals(0.2D, soaring.thrust(), 1e-9);
        assertEquals(1.2D, soaring.maxSpeed(), 1e-9);
        assertEquals(0.22D, soaring.torque(), 1e-9);
        assertEquals(0.4D, both.thrust(), 1e-9);
        assertEquals(1.5D, both.maxSpeed(), 1e-9);
        assertEquals(0.22D, both.torque(), 1e-9);
        assertEquals(0.3D, owl.thrust(), 1e-9);
        assertEquals(1.2D, owl.maxSpeed(), 1e-9);
        assertEquals(0.08D, owl.torque(), 1e-9);
    }

    private static LegacyRandomSource rolls(final int... values) {
        return new LegacyRandomSource(0L) {
            private int next;

            @Override
            public int nextInt(final int bound) {
                assertEquals(2, bound);
                return values[next++];
            }
        };
    }
}
