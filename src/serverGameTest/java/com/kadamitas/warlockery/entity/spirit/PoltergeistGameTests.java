package com.kadamitas.warlockery.entity.spirit;

import com.kadamitas.warlockery.entity.spirit.PoltergeistRules.Phase;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class PoltergeistGameTests {
    private static final BlockPos ORIGIN = new BlockPos(13, 2, 15);

    private PoltergeistGameTests() {
    }

    public static void throwsDropsBeforeOrbitingProps(final GameTestHelper helper) {
        BlockPos.betweenClosedStream(ORIGIN.offset(-3, -1, -3), ORIGIN.offset(6, -1, 3))
            .forEach(pos -> helper.setBlock(pos, Blocks.STONE));
        final ServerPlayer player = connectTarget(helper);
        // This unowned stack starts a quarter block from the ghost, closer than the player's emeralds.
        final Vec3 near = Vec3.atBottomCenterOf(helper.absolutePos(ORIGIN)).add(0.25, 0, 0);
        final ItemEntity loose = new ItemEntity(helper.getLevel(), near.x, near.y, near.z,
            new ItemStack(Items.COBBLESTONE, 2));
        loose.setDeltaMovement(Vec3.ZERO);
        helper.assertTrue(helper.getLevel().addFreshEntity(loose) && loose.getOwner() == null,
            "the nearer stack must have no player thrower");
        checkPlayerDrop(helper, player, Phase.LURK);
        helper.assertTrue(loose.isAlive() && loose.getDeltaMovement().lengthSqr() == 0
            && loose.getItem().is(Items.COBBLESTONE) && loose.getItem().getCount() == 2,
            "a player drop takes priority over closer unowned loot");
        loose.discard();
        checkPlayerDrop(helper, player, Phase.RATTLE);
        checkPlayerDrop(helper, player, Phase.THROW);
        checkOrbitThrow(helper, player, true);
        checkOrbitThrow(helper, player, false);
        helper.succeed();
    }

    private static void checkPlayerDrop(
        final GameTestHelper helper, final ServerPlayer player, final Phase dropPhase
    ) {
        final PoltergeistEntity ghost = spawnGhost(helper);
        advanceTo(helper, ghost, dropPhase);
        if (dropPhase == Phase.THROW) {
            helper.assertTrue(ghost.propIndex() >= 0,
                "the last-moment drop must arrive after an orbiting prop has been selected");
        }
        final ItemEntity drop = player.drop(new ItemStack(Items.EMERALD, 3), true, Prediction.SERVER_ONLY);
        helper.assertTrue(drop != null, "the player must be able to drop an item");
        final BlockPos pos = helper.absolutePos(ORIGIN.north());
        drop.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        drop.setDeltaMovement(Vec3.ZERO);
        drop.setDefaultPickUpDelay();
        final int age = drop.getAge();
        advanceTo(helper, ghost, Phase.THROW);
        if (dropPhase == Phase.RATTLE) {
            helper.assertTrue(ghost.propIndex() == -1 && ghost.poltergeistTransient().markedProp()
                .filter(drop.getUUID()::equals).isPresent(),
                "a drop landing during the warning must be selected before release");
        }
        PoltergeistRuntime.tick(ghost, helper.getLevel());
        helper.assertTrue(drop.getDeltaMovement().dot(player.position().subtract(drop.position())) > 0,
            "the ghost must throw the player drop that arrived during " + dropPhase);
        helper.assertTrue(drop.isAlive() && drop.getOwner() == player && drop.hasPickUpDelay()
            && drop.getAge() == age && drop.getItem().is(Items.EMERALD) && drop.getItem().getCount() == 3,
            "the thrown stack keeps its contents, thrower, age and pickup protection");
        helper.assertTrue(ghost.propIndex() == -1 && !ghost.propHidden() && projectiles(helper, ghost).isEmpty(),
            "using a player drop must leave the orbit intact and create no extra projectile");
        drop.discard();
        PoltergeistRuntime.tick(ghost, helper.getLevel());
        helper.assertTrue(projectiles(helper, ghost).isEmpty() && !ghost.propHidden(),
            "a drop removed after launch cannot give the ghost a second throw");
        ghost.discard();
    }

    private static void checkOrbitThrow(
        final GameTestHelper helper, final ServerPlayer player, final boolean blocked
    ) {
        final PoltergeistEntity ghost = spawnGhost(helper);
        advanceTo(helper, ghost, Phase.THROW);
        final int prop = ghost.propIndex();
        helper.assertTrue(prop >= 0 && !ghost.propHidden(), "an empty room must wind up a visible orbiting prop");
        final float health = player.getHealth();
        player.damageCooldownTime = 0;
        PoltergeistRuntime.tick(ghost, helper.getLevel());
        final List<PoltergeistDebris> shots = projectiles(helper, ghost);
        helper.assertValueEqual(shots.size(), 1, "one throw produces one flying prop");
        final PoltergeistDebris shot = shots.getFirst();
        helper.assertTrue(ghost.propHidden() && shot.propIndex() == prop && shot.getOwner() == ghost,
            "the displayed prop disappears and its matching projectile belongs to the ghost");
        helper.assertValueEqual(player.getHealth(), health, "launch alone cannot deal damage");

        // Raise the wall after launch so this exercises flight collision, not target selection.
        final BlockPos wall = ORIGIN.east();
        if (blocked) {
            helper.setBlock(wall.above(), Blocks.STONE);
            helper.setBlock(wall, Blocks.STONE);
        }
        final Vec3 start = shot.position();
        for (int tick = 0; tick < 10 && !shot.isRemoved(); tick++) {
            shot.tickCount++;
            shot.tick();
            PoltergeistRuntime.tick(ghost, helper.getLevel());
        }
        helper.assertTrue(shot.isRemoved() && ghost.propHidden(),
            "impact must remove the projectile before the prop reappears");
        if (blocked) {
            helper.setBlock(wall, Blocks.AIR);
            helper.setBlock(wall.above(), Blocks.AIR);
            helper.assertValueEqual(player.getHealth(), health, "a solid wall stops the flying prop");
        } else {
            final var damage = player.getLastDamageSource();
            helper.assertTrue(shot.position().distanceToSqr(start) > 1 && player.getHealth() < health
                && damage != null && damage.getDirectEntity() == shot && damage.getEntity() == ghost,
                "the flying prop reaches and damages the marked player with the ghost as its cause");
        }

        helper.assertValueEqual(ghost.poltergeistState().episode().hits(), blocked ? 0 : 1,
            "only a collision with the player spends the episode hit");
        final float afterImpact = player.getHealth();
        // The impact tick above already advanced the return timer once.
        for (int tick = 2; tick <= PoltergeistRules.THROW_TICKS; tick++) {
            player.damageCooldownTime = 0;
            PoltergeistRuntime.tick(ghost, helper.getLevel());
            helper.assertTrue(projectiles(helper, ghost).isEmpty(), "the throw cannot replay during recovery");
            helper.assertTrue(ghost.propHidden() == (tick < PoltergeistRules.PROP_RETURN_TICKS),
                "the missing prop must reappear after the return delay");
        }
        helper.assertValueEqual(player.getHealth(), afterImpact, "one prop cannot damage the player twice");
        helper.assertTrue(!ghost.propHidden() && ghost.propIndex() == prop, "the same orbiting prop returns");
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(ItemEntity.class,
            ghost.getBoundingBox().inflate(6)).isEmpty(), "a spectral throw never becomes a loot drop");
        ghost.discard();
    }

    private static PoltergeistEntity spawnGhost(final GameTestHelper helper) {
        @SuppressWarnings("unchecked")
        final EntityType<PoltergeistEntity> type =
            (EntityType<PoltergeistEntity>) ModEntities.ALL.get("poltergeist").get();
        final PoltergeistEntity ghost = helper.spawn(type, ORIGIN, EntitySpawnReason.EVENT);
        ghost.setNoAi(true);
        final BlockPos start = helper.absolutePos(ORIGIN);
        ghost.snapTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5, 0, 0);
        return ghost;
    }

    // Stop at phase entry so a late drop can arrive before the first tick of the new phase.
    private static void advanceTo(final GameTestHelper helper, final PoltergeistEntity ghost, final Phase phase) {
        for (int tick = 0; tick < PoltergeistRules.EPISODE_TICKS; tick++) {
            if (ghost.poltergeistState().phase() == phase) {
                return;
            }
            PoltergeistRuntime.tick(ghost, helper.getLevel());
        }
        throw helper.assertionException("the episode must reach " + phase);
    }

    private static List<PoltergeistDebris> projectiles(final GameTestHelper helper, final PoltergeistEntity ghost) {
        return helper.getLevel().getEntitiesOfClass(PoltergeistDebris.class, ghost.getBoundingBox().inflate(6));
    }

    private static ServerPlayer connectTarget(final GameTestHelper helper) {
        final ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        final CommonListenerCookie cookie = CommonListenerCookie.createInitial(player.getGameProfile(), false);
        helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        player.setGameMode(GameType.SURVIVAL);
        final BlockPos target = helper.absolutePos(ORIGIN.east(3));
        player.teleportTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
        return GameTestMockPlayers.autoDisconnect(helper, player);
    }
}
