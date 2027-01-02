package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.item.divination.SeerCovenRuntime;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public final class SeerCovenGameTests {
    private SeerCovenGameTests() {
    }

    public static void aRiteCountsOnlyTheCovenOfThePlayerWhoStartedIt(final GameTestHelper helper) {
        final BlockPos center = helper.absolutePos(new BlockPos(1, 1, 1));
        final ServerPlayer caster = connectedSurvivalPlayer(helper);
        caster.teleportTo(center.getX() + 0.5, center.getY() + 1.0, center.getZ() + 0.5);
        final UUID stranger = UUID.randomUUID();

        final Mob own = circleMage(helper, center.offset(2, 0, 0));
        CreatureBehaviorState.bind(own, caster.getUUID());
        final Mob borrowed = circleMage(helper, center.offset(-2, 0, 0));
        CreatureBehaviorState.bind(borrowed, stranger);
        final Mob unbound = circleMage(helper, center.offset(0, 0, 2));

        helper.assertTrue(
            SeerCovenRuntime.isBoundCircleMage(borrowed),
            "the borrowed Mage must be a bound Circle Mage, or this proves nothing"
        );
        helper.assertFalse(SeerCovenRuntime.isBoundCircleMage(unbound), "the unbound Mage answers to nobody");

        helper.assertValueEqual(
            SeerCovenRuntime.countParticipants(
                helper.getLevel(), center, SeerCovenRuntime.PARTICIPANT_RADIUS, caster.getUUID()
            ),
            2,
            "a rite must count its caster and the caster's own Mage, and nobody else's"
        );
        helper.assertValueEqual(
            SeerCovenRuntime.countParticipants(
                helper.getLevel(), center, SeerCovenRuntime.PARTICIPANT_RADIUS, stranger
            ),
            2,
            "the same circle counts the other player's Mage only for that other player"
        );
        helper.assertValueEqual(
            SeerCovenRuntime.countParticipants(
                helper.getLevel(), center, SeerCovenRuntime.PARTICIPANT_RADIUS, null
            ),
            1,
            "a caster who cannot be resolved has no coven, though the players present still stand there"
        );
        helper.succeed();
    }

    private static Mob circleMage(final GameTestHelper helper, final BlockPos position) {
        final Mob mage = (Mob) ModEntities.ALL.get("circle_mage").get()
            .create(helper.getLevel(), EntitySpawnReason.TRIGGERED);
        if (mage == null) {
            throw new IllegalStateException("Circle Mage entity creation failed");
        }
        mage.setPos(Vec3.atBottomCenterOf(position));
        mage.setPersistenceRequired();
        helper.getLevel().addFreshEntity(mage);
        return mage;
    }

    private static ServerPlayer connectedSurvivalPlayer(final GameTestHelper helper) {
        final ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        final CommonListenerCookie cookie = CommonListenerCookie.createInitial(player.getGameProfile(), false);
        helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        return GameTestMockPlayers.autoDisconnect(helper, player);
    }
}
