package com.kadamitas.warlockery.transformation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kadamitas.warlockery.client.PlayerWolfVisualState;
import com.kadamitas.warlockery.network.ModNetwork.PlayerWolfVisualPayload;
import java.util.UUID;
import net.minecraft.world.entity.animal.wolf.WolfVariants;
import org.junit.jupiter.api.Test;

class PlayerWolfVisualLedgerTest {
    @Test
    void broadcastsWhenEitherFormOrCoatChangesAndAfterRejoining() {
        final var ledger = new PlayerWolfVisualSync.StateLedger();
        final UUID player = UUID.randomUUID();
        final var rusty = new PlayerWolfVisualPayload(player, WerewolfShape.WOLF, WolfVariants.RUSTY);
        final var woods = new PlayerWolfVisualPayload(player, WerewolfShape.WOLF, WolfVariants.WOODS);
        final var upright = new PlayerWolfVisualPayload(player, WerewolfShape.WOLFMAN, WolfVariants.WOODS);

        final var human = new PlayerWolfVisualPayload(player, WerewolfShape.HUMAN);
        assertTrue(ledger.changed(human));
        assertFalse(ledger.changed(human));
        assertTrue(ledger.changed(rusty));
        assertFalse(ledger.changed(new PlayerWolfVisualPayload(player, WerewolfShape.WOLF, WolfVariants.RUSTY)));
        assertTrue(ledger.changed(woods));
        assertTrue(ledger.changed(upright));
        assertFalse(ledger.changed(upright));
        ledger.remove(player);
        assertTrue(ledger.changed(upright));
        assertTrue(ledger.changed(human));
    }

    @Test
    void clientKeepsEachPlayersCoatAndClearsItOnReversionOrDisconnect() {
        final UUID first = UUID.randomUUID();
        final UUID second = UUID.randomUUID();
        try {
            assertEquals(WerewolfShape.HUMAN, PlayerWolfVisualState.shape(first));
            assertEquals(WolfVariants.DEFAULT, PlayerWolfVisualState.wolfVariant(first));
            final var wolf = new PlayerWolfVisualPayload(first, WerewolfShape.WOLF);
            PlayerWolfVisualState.update(wolf);
            PlayerWolfVisualState.update(wolf);
            assertEquals(WerewolfShape.WOLF, PlayerWolfVisualState.shape(first));
            assertEquals(WolfVariants.DEFAULT, PlayerWolfVisualState.wolfVariant(first));
            PlayerWolfVisualState.update(new PlayerWolfVisualPayload(first, WerewolfShape.WOLF, WolfVariants.BLACK));
            PlayerWolfVisualState.update(new PlayerWolfVisualPayload(second, WerewolfShape.WOLFMAN, WolfVariants.ASHEN));
            assertTrue(PlayerWolfVisualState.isWolf(first));
            assertFalse(PlayerWolfVisualState.isWolf(second));
            assertEquals(WolfVariants.BLACK, PlayerWolfVisualState.wolfVariant(first));
            PlayerWolfVisualState.update(new PlayerWolfVisualPayload(first, WerewolfShape.WOLF, WolfVariants.SNOWY));
            assertEquals(WolfVariants.SNOWY, PlayerWolfVisualState.wolfVariant(first));

            PlayerWolfVisualState.update(new PlayerWolfVisualPayload(first, WerewolfShape.HUMAN));
            assertEquals(WerewolfShape.HUMAN, PlayerWolfVisualState.shape(first));
            assertEquals(WolfVariants.DEFAULT, PlayerWolfVisualState.wolfVariant(first));
            assertEquals(WerewolfShape.WOLFMAN, PlayerWolfVisualState.shape(second));
            assertEquals(WolfVariants.ASHEN, PlayerWolfVisualState.wolfVariant(second));
        } finally {
            PlayerWolfVisualState.clear();
        }
        assertEquals(WerewolfShape.HUMAN, PlayerWolfVisualState.shape(second));
        assertEquals(WolfVariants.DEFAULT, PlayerWolfVisualState.wolfVariant(second));
    }
}
