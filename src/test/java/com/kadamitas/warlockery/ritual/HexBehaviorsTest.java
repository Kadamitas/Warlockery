package com.kadamitas.warlockery.ritual;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class HexBehaviorsTest {
    @BeforeAll
    static void bootstrapMinecraftRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void unknownTargetsResolveToNothingRatherThanADefault() {
        assertFalse(HexBehavior.supports("unknown"));
        assertTrue(HexBehavior.find("unknown").isEmpty());
    }

    @Test
    void everyRegisteredTargetResolvesToABehavior() {
        final List<String> targets = HexBehavior.registeredTargets();
        assertFalse(targets.isEmpty());
        for (final String target : targets) {
            assertTrue(HexBehavior.supports(target), target);
            assertTrue(HexBehavior.find(target).isPresent(), target);
        }
    }

    @Test
    void onlyHexKindBackedTargetsArePersistent() {
        assertTrue(HexBehavior.isPersistent("heat_metal"));
        assertTrue(HexBehavior.isPersistent("misfortune"));
        assertFalse(HexBehavior.isPersistent("blindness"));
        assertFalse(HexBehavior.isPersistent("corrupt_doll"));
    }
}
