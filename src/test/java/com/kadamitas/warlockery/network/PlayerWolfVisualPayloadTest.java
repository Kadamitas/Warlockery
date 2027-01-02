package com.kadamitas.warlockery.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.kadamitas.warlockery.network.ModNetwork.PlayerWolfVisualPayload;
import com.kadamitas.warlockery.transformation.WerewolfShape;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.animal.wolf.WolfVariants;
import org.junit.jupiter.api.Test;

class PlayerWolfVisualPayloadTest {
    @Test
    void roundTripsEveryCoatInBothWolfForms() {
        final var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            for (final var shape : List.of(WerewolfShape.WOLF, WerewolfShape.WOLFMAN)) {
                for (final var variant : List.of(
                    WolfVariants.PALE, WolfVariants.SPOTTED, WolfVariants.SNOWY, WolfVariants.BLACK,
                    WolfVariants.ASHEN, WolfVariants.RUSTY, WolfVariants.WOODS, WolfVariants.CHESTNUT,
                    WolfVariants.STRIPED
                )) {
                    final var visual = new PlayerWolfVisualPayload(UUID.randomUUID(), shape, variant);
                    PlayerWolfVisualPayload.STREAM_CODEC.encode(buffer, visual);
                    assertEquals(visual, PlayerWolfVisualPayload.STREAM_CODEC.decode(buffer));
                    assertEquals(0, buffer.readableBytes());
                }
            }
        } finally {
            buffer.release();
        }
    }

    @Test
    void humanShapeDoesNotTransmitTheSavedCoat() {
        final var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            final UUID player = UUID.randomUUID();
            final var human = new PlayerWolfVisualPayload(player, WerewolfShape.HUMAN, WolfVariants.RUSTY);
            assertEquals(WolfVariants.DEFAULT, human.wolfVariant());
            PlayerWolfVisualPayload.STREAM_CODEC.encode(buffer, human);
            assertEquals(player, buffer.readUUID());
            assertEquals(WerewolfShape.HUMAN.ordinal(), buffer.readVarInt());
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void unrecognizedShapeClearsBothFormAndCoat() {
        final var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            final UUID player = UUID.randomUUID();
            buffer.writeUUID(player);
            buffer.writeVarInt(99);
            final var decoded = PlayerWolfVisualPayload.STREAM_CODEC.decode(buffer);
            assertEquals(new PlayerWolfVisualPayload(player, WerewolfShape.HUMAN, WolfVariants.DEFAULT), decoded);
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }
}
