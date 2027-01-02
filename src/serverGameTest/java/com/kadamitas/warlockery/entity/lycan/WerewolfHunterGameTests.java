package com.kadamitas.warlockery.entity.lycan;

import com.kadamitas.warlockery.entity.lycan.WerewolfHunterRules.EvidenceType;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import com.kadamitas.warlockery.world.CreatureWorldIntegration;
import com.kadamitas.warlockery.world.SilverHuntData;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

public final class WerewolfHunterGameTests {
    private WerewolfHunterGameTests() {
    }

    public static void silverHuntTransactionDeduplicatesAndRollsBack(final GameTestHelper helper) {
        final FixtureScope fixture = new FixtureScope(helper);
        try {
            // Keep both spawn columns and their search offsets inside the loaded test structure.
            final BlockPos localAnchor = new BlockPos(10, 2, 12);
            helper.setBlock(localAnchor.below(), Blocks.STONE);
            helper.setBlock(localAnchor.offset(9, -1, 2), Blocks.STONE);
            final BlockPos anchor = helper.absolutePos(localAnchor);
            // Ambient hunts can occupy this area before the fixture starts. Only swap the
            // ledger for this synchronous transaction and restore it before the next tick.
            final var level = helper.getLevel();
            final SilverHuntData original = SilverHuntData.get(level);
            final SilverHuntData hunts = new SilverHuntData();
            fixture.onClose(() -> level.getDataStorage().set(SilverHuntData.TYPE, original));
            level.getDataStorage().set(SilverHuntData.TYPE, hunts);

            // Exercise rollback on the same prepared site, then prove it can be reserved again.
            final CreatureWorldIntegration.SilverHuntReport rolledBack =
                CreatureWorldIntegration.runSilverHuntTransaction(helper.getLevel(), anchor, true);
            helper.assertTrue(rolledBack.reserved() && !rolledBack.committed(),
                "an injected construction failure aborts the reserved transaction");
            helper.assertValueEqual(rolledBack.constructedParticipants(), 1,
                "injected failure must occur after the quarry spawns");
            helper.assertTrue(hunts.record(rolledBack.huntId().orElseThrow()).isEmpty(),
                "rollback removes the reserved record in the same tick");
            helper.assertValueEqual(
                helper.getLevel().getEntitiesOfClass(
                    WerewolfEntity.class, new net.minecraft.world.phys.AABB(anchor).inflate(8.0D)
                ).size(),
                0,
                "rollback discards every participant the failed transaction added");

            final CreatureWorldIntegration.SilverHuntReport committed =
                CreatureWorldIntegration.runSilverHuntTransaction(helper.getLevel(), anchor, false);
            helper.assertTrue(committed.reserved() && committed.committed(),
                "a clear anchor reserves and commits one hunt, got " + committed);
            helper.assertValueEqual(committed.constructedParticipants(),
                WerewolfHunterRules.HUNT_PARTICIPANT_CONSTRUCTIONS,
                "the transaction constructs exactly one hunter and one Werewolf quarry, no ordinary Pillager");
            final SilverHuntData.HuntRecord record = hunts.record(committed.huntId().orElseThrow()).orElseThrow();
            helper.assertValueEqual(record.stage(), WerewolfHunterRules.HuntStage.ACTIVE,
                "the record activates only after both participant UUIDs are confirmed");
            final WerewolfHunterEntity hunter = (WerewolfHunterEntity) helper.getLevel()
                .getEntity(record.hunterId().orElseThrow());
            final WerewolfEntity quarry = (WerewolfEntity) helper.getLevel()
                .getEntity(record.quarryId().orElseThrow());
            helper.assertTrue(hunter != null && quarry != null, "both participants exist after commit");
            fixture.track(hunter);
            fixture.track(quarry);
            helper.assertTrue(quarry.getTarget() == null,
                "the event quarry keeps full neutrality: no forced target or doctrine");
            helper.assertValueEqual(hunter.hunterState().huntId().orElseThrow(),
                committed.huntId().orElseThrow(), "event evidence binds the hunter to the exact hunt UUID");
            helper.assertTrue(hunter.hunterState().evidence().stream().anyMatch(entry ->
                    entry.type() == EvidenceType.EVENT_QUARRY
                        && entry.targetId().map(quarry.getUUID()::equals).orElse(false)),
                "only the hunter receives the authored event warrant");

            final CreatureWorldIntegration.SilverHuntReport deduplicated =
                CreatureWorldIntegration.runSilverHuntTransaction(helper.getLevel(), anchor.offset(4, 0, 4), false);
            helper.assertFalse(deduplicated.reserved(),
                "a second hunt within one hundred twenty-eight blocks is rejected before construction");

            helper.succeed();
        } finally {
            fixture.close();
        }
    }

    private static final class FixtureScope implements AutoCloseable {
        private final GameTestHelper helper;
        private final List<Entity> entities = new ArrayList<>();
        private final List<Runnable> cleanupActions = new ArrayList<>();
        private boolean closed;

        private FixtureScope(final GameTestHelper helper) {
            this.helper = helper;
        }

        private <T extends Entity> T spawn(
            final EntityType<T> type,
            final BlockPos position,
            final EntitySpawnReason reason
        ) {
            return track(helper.spawn(type, position, reason));
        }

        private <T extends Entity> T track(final T entity) {
            entities.add(entity);
            return entity;
        }

        private ServerPlayer connectedPlayer(final BlockPos position) {
            final ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
            final net.minecraft.network.Connection connection =
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
            new io.netty.channel.embedded.EmbeddedChannel(connection);
            final net.minecraft.server.network.CommonListenerCookie cookie =
                net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false);
            helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
            player.setGameMode(GameType.SURVIVAL);
            final BlockPos absolute = helper.absolutePos(position);
            player.teleportTo(absolute.getX() + 0.5D, absolute.getY(), absolute.getZ() + 0.5D);
            return track(player);
        }

        private void onClose(final Runnable action) {
            cleanupActions.add(action);
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            entities.forEach(GameTestMockPlayers::release);
            entities.clear();
            cleanupActions.forEach(Runnable::run);
            cleanupActions.clear();
        }
    }
}
