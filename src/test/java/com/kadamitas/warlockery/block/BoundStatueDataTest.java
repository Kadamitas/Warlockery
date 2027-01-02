package com.kadamitas.warlockery.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kadamitas.warlockery.item.SympatheticBinding;
import com.mojang.serialization.JsonOps;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class BoundStatueDataTest {
    private static final BlockPos HEART = new BlockPos(-32, 9, 25);
    private static final SympatheticBinding OWNER = new SympatheticBinding(UUID.randomUUID(), "Witch", "minecraft:player");

    @Test
    void oldBindingsStartDisabledAndRequireAPlayerOwner() {
        final var data = new BoundStatueData();
        data.enableQuarry(HEART);
        assertFalse(data.isQuarryEnabled(HEART));
        data.bind(HEART, new SympatheticBinding(UUID.randomUUID(), "Sheep", "minecraft:sheep"));
        data.enableQuarry(HEART);
        assertFalse(data.isQuarryEnabled(HEART));
        data.bind(HEART, OWNER);
        final var codec = BoundStatueData.TYPE.codec();
        final var encoded = codec.encodeStart(JsonOps.INSTANCE, data).getOrThrow();
        assertFalse(encoded.getAsJsonObject().getAsJsonArray("bindings").get(0).getAsJsonObject().has("quarry_mana"));
        final var restored = codec.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        assertFalse(restored.isQuarryEnabled(HEART));
        restored.enableQuarry(HEART);
        assertTrue(restored.isQuarryEnabled(HEART));
        assertFalse(restored.spendQuarryMana(HEART, 0));
    }

    @Test
    void standaloneShrineCountsEachWorkerUpToFiveAndCapsItsReserve() {
        final var data = new BoundStatueData();
        final UUID owner = OWNER.targetId();
        assertFalse(data.routeQuarryPrayer(HEART, owner, 1));
        data.bind(HEART, OWNER);
        assertFalse(data.routeQuarryPrayer(HEART, owner, 1));
        data.enableQuarry(HEART);
        assertFalse(data.routeQuarryPrayer(HEART, UUID.randomUUID(), 1));
        assertFalse(data.routeQuarryPrayer(HEART, owner, -1));
        assertFalse(data.routeQuarryPrayer(HEART, owner, 0));
        assertEquals(0, data.quarryMana(HEART));
        assertTrue(data.routeQuarryPrayer(HEART, owner, 1));
        assertEquals(6, data.quarryMana(HEART));
        assertTrue(data.routeQuarryPrayer(HEART, owner, 2));
        assertEquals(18, data.quarryMana(HEART));
        assertTrue(data.routeQuarryPrayer(HEART, owner, 5));
        assertEquals(48, data.quarryMana(HEART));
        assertTrue(data.routeQuarryPrayer(HEART, owner, 6));
        assertEquals(78, data.quarryMana(HEART));
        for (int i = 0; i < 10; i++) assertTrue(data.routeQuarryPrayer(HEART, owner, 15));
        assertEquals(300, data.quarryMana(HEART));
        data.bind(HEART, new SympatheticBinding(UUID.randomUUID(), "Another witch", "minecraft:player"));
        assertFalse(data.isQuarryEnabled(HEART));
        assertEquals(0, data.quarryMana(HEART));
    }

    @Test
    void manaIsExclusiveToOneBindingAndOnlySuccessfulDebitsSpendIt() {
        final var codec = BoundStatueData.TYPE.codec();
        final var data = new BoundStatueData();
        data.bind(HEART, OWNER);
        data.enableQuarry(HEART);
        assertTrue(data.routeQuarryPrayer(HEART, OWNER.targetId(), 5));
        final var encoded = codec.encodeStart(JsonOps.INSTANCE, data).getOrThrow();
        final var restored = codec.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        restored.enableQuarry(HEART);
        assertTrue(restored.spendQuarryMana(HEART, 0));
        assertFalse(restored.spendQuarryMana(HEART, -1));
        assertFalse(restored.spendQuarryMana(HEART, 31));
        assertFalse(restored.spendQuarryMana(HEART.above(), 1));
        assertEquals(30, restored.quarryMana(HEART));
        assertTrue(restored.spendQuarryMana(HEART, 1));
        final var saved = codec.parse(JsonOps.INSTANCE, codec.encodeStart(JsonOps.INSTANCE, restored).getOrThrow()).getOrThrow();
        assertEquals(29, saved.quarryMana(HEART));
        assertTrue(saved.spendQuarryMana(HEART, 29));
        assertFalse(saved.spendQuarryMana(HEART, 0));
        restored.disableQuarry(HEART);
        assertFalse(restored.isQuarryEnabled(HEART));
        assertEquals(0, restored.quarryMana(HEART));
        assertEquals(OWNER, restored.binding(HEART).orElseThrow());
        saved.remove(HEART);
        assertFalse(saved.isQuarryEnabled(HEART));
        assertTrue(saved.binding(HEART).isEmpty());
    }
}
