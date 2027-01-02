package com.kadamitas.warlockery.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class BatBallTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void countClampsBothEndsAndLeavesOtherDataAlone() {
        final var data = new CompoundTag();
        data.putString("test", "kept");
        BatBallItem.setCaptured(data, -1);
        assertEquals(0, BatBallItem.captured(data));
        BatBallItem.setCaptured(data, Integer.MAX_VALUE);
        assertEquals(8, BatBallItem.captured(data));
        BatBallItem.setCaptured(data, 0);
        assertEquals("kept", data.getStringOr("test", ""));
    }

    @Test
    void failedSpawnsRemainInTheBall() {
        final var tag = new CompoundTag();
        BatBallItem.setCaptured(tag, 12);
        assertEquals(8, BatBallItem.captured(tag));
        final int captured = BatBallItem.captured(tag);
        final int released = BatBallItem.releaseBats(captured, index -> index % 3 == 0);
        BatBallItem.setCaptured(tag, captured - released);
        assertEquals(5, BatBallItem.captured(tag));
        assertEquals(0, BatBallItem.releaseBats(5, index -> false));
        assertEquals(5, BatBallItem.releaseBats(5, index -> true));
        BatBallItem.setCaptured(tag, 0);
        assertTrue(tag.isEmpty());
    }
}
