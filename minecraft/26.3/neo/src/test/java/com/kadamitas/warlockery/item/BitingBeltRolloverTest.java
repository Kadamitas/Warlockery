package com.kadamitas.warlockery.item;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

final class BitingBeltRolloverTest {
    @Test
    void thirdDoseKeepsThePreviousSecondDoseAndTheNewDoseAcrossReload() {
        final var first = new BitingBeltState.StoredEffect(Identifier.parse("minecraft:speed"), 80, 0);
        final var second = new BitingBeltState.StoredEffect(Identifier.parse("minecraft:slowness"), 140, 1);
        final var third = new BitingBeltState.StoredEffect(Identifier.parse("minecraft:poison"), 200, 0);
        final var data = new CompoundTag();
        BitingBeltState.EMPTY.append(first).append(second).append(third).write(data);
        final var restored = BitingBeltState.read(data);
        assertEquals(second, restored.helpful().orElseThrow());
        assertEquals(third, restored.harmful().orElseThrow());
    }
}
