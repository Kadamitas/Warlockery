package com.kadamitas.warlockery.entity.undead;

import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.ArcaneMob;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class CorpseGameTests {
    private CorpseGameTests() {
    }

    public static void corpseRaiseDeadIdentityOwnerAndAcquisitionArePreserved(final GameTestHelper helper) {
        buildFloor(helper);
        final Fixture fixture = new Fixture(helper);
        try {
            final CorpseEntity body = fixture.spawnBody(new BlockPos(1, 1, 1));
            helper.assertValueEqual(
                BuiltInRegistries.ENTITY_TYPE.getKey(body.getType()).toString(),
                "warlockery:corpse",
                "the dedicated shell keeps the exact registry identity"
            );
            helper.assertTrue(!Zombie.class.isAssignableFrom(CorpseEntity.class)
                    && !ArcaneMob.class.isAssignableFrom(CorpseEntity.class)
                    && Monster.class.isAssignableFrom(CorpseEntity.class),
                "the Body is a dedicated Monster, not a Zombie or ArcaneMob");
            helper.assertValueEqual(body.creatureKind(), ArcaneCreature.CreatureKind.CORPSE,
                "creatureKind stays CORPSE");
            helper.assertValueEqual(body.operationalTargetGoalCount(), 0,
                "the target selector is empty");
            helper.assertTrue(body.operationalGoalNames().stream()
                .allMatch(name -> name.contains("Look")), "goal selector is LOOK-only");
            for (final EquipmentSlot slot : EquipmentSlot.values()) {
                helper.assertTrue(body.getItemBySlot(slot).isEmpty(),
                    "every equipment slot stays empty: " + slot);
            }
            final ServerPlayer owner = fixture.connectedPlayer(new BlockPos(0, 1, 0));
            CreatureBehaviorState.bind(body, owner.getUUID());
            helper.runAfterDelay(5, () -> fixture.step(() -> {
                helper.assertTrue(CreatureBehaviorState.isOwnedBy(body, owner.getUUID()),
                    "the existing Raise owner key is the loyalty source");
                helper.assertTrue(!CorpseRuntime.legalTarget(body, owner),
                    "the Raise owner is an absolute target exclusion");
                helper.assertTrue(body.isAlive() && !body.corpseState().dormant(),
                    "a fresh Body is active with full cohesion");
                helper.assertValueEqual(body.corpseState().cohesion(), 1_200,
                    "new cohesion starts at the maximum");
                final BlockPos corner = helper.absolutePos(new BlockPos(2, 1, 2));
                body.snapTo(Vec3.atBottomCenterOf(corner));
                body.setDeltaMovement(Vec3.ZERO);
                helper.assertTrue(body.distanceTo(owner) <= CorpseRules.FOLLOW_STOP_DISTANCE,
                    "the sealed 3x3 cell keeps the loaded living Raise owner inside the 4-block stop envelope");
                helper.runAfterDelay(100, () -> fixture.step(() -> {
                    final double distance = body.distanceTo(owner);
                    helper.assertTrue(distance <= CorpseRules.FOLLOW_STOP_DISTANCE + 1.0D,
                        "inside the stop envelope the self-ticking Body holds beside its Raise owner");
                    helper.assertTrue(body.getNavigation().isDone(),
                        "inside the stop distance the follow stage keeps navigation halted"
                            + " through the cancellation sequence");
                    fixture.close();
                    helper.succeed();
                }));
            }));
        } catch (final Throwable failure) {
            fixture.close();
            throw failure;
        }
    }

    private static void buildFloor(final GameTestHelper helper) {
        BlockPos.betweenClosedStream(new BlockPos(0, 0, 0), new BlockPos(2, 0, 2))
            .forEach(position -> helper.setBlock(position, Blocks.STONE));
    }

    private static final class Fixture {
        private final GameTestHelper helper;
        private final List<Entity> entities = new ArrayList<>();
        private boolean closed;

        private Fixture(final GameTestHelper helper) {
            this.helper = helper;
        }

        private CorpseEntity spawnBody(final BlockPos position) {
            @SuppressWarnings("unchecked")
            final EntityType<? extends Monster> type =
                (EntityType<? extends Monster>) ModEntities.ALL.get("corpse").get();
            final CorpseEntity body = new CorpseEntity(type, helper.getLevel());
            final BlockPos absolute = helper.absolutePos(position);
            body.snapTo(Vec3.atBottomCenterOf(absolute));
            body.setDeltaMovement(Vec3.ZERO);
            body.setPersistenceRequired();
            helper.getLevel().addFreshEntity(body);
            return track(body);
        }

        private <T extends Entity> T spawn(final EntityType<T> type, final BlockPos position) {
            final T entity = helper.spawn(type, position, EntitySpawnReason.EVENT);
            entity.setDeltaMovement(Vec3.ZERO);
            return track(entity);
        }

        private ItemEntity dropItem(final BlockPos position, final net.minecraft.world.item.Item item, final int count) {
            final BlockPos absolute = helper.absolutePos(position);
            final ItemEntity dropped = new ItemEntity(
                helper.getLevel(),
                absolute.getX() + 0.5D,
                absolute.getY() + 0.1D,
                absolute.getZ() + 0.5D,
                new ItemStack(item, count)
            );
            dropped.setDeltaMovement(Vec3.ZERO);
            dropped.setNeverPickUp();
            helper.getLevel().addFreshEntity(dropped);
            return track(dropped);
        }

        private ServerPlayer connectedPlayer(final BlockPos position) {
            return connectedPlayer(position, GameType.SURVIVAL);
        }

        private ServerPlayer connectedPlayer(final BlockPos position, final GameType mode) {
            final ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(mode);
            final net.minecraft.network.Connection connection =
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
            new io.netty.channel.embedded.EmbeddedChannel(connection);
            final net.minecraft.server.network.CommonListenerCookie cookie =
                net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false);
            helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
            player.setGameMode(mode);
            final BlockPos absolute = helper.absolutePos(position);
            player.teleportTo(absolute.getX() + 0.5D, absolute.getY(), absolute.getZ() + 0.5D);
            return track(player);
        }

        private void step(final Runnable stage) {
            if (closed) {
                return;
            }
            try {
                stage.run();
            } catch (final Throwable failure) {
                close();
                throw failure;
            }
        }

        private <T extends Entity> T track(final T entity) {
            entities.add(entity);
            return entity;
        }

        private void close() {
            if (closed) {
                return;
            }
            closed = true;
            entities.forEach(entity -> {
                if (entity instanceof ServerPlayer player) {
                    player.getInventory().clearContent();
                    player.removeAllEffects();
                }
                GameTestMockPlayers.release(entity);
            });
            entities.clear();
        }
    }

}
