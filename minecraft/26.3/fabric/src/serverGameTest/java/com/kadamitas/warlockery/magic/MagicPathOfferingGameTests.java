package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class MagicPathOfferingGameTests {
    private MagicPathOfferingGameTests() { }

    public static void paidExtractionPreservesOfferingsAndResumesAfterHeartRemoval(final GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(20, 1, 16)))
            helper.setBlock(pos, Blocks.STONE);
        final BlockPos heart = new BlockPos(5, 2, 8);
        helper.setBlock(heart, ModBlocks.ALL.get("circle").get());
        final ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player,
            CommonListenerCookie.createInitial(player.getGameProfile(), false));
        player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        GameTestMockPlayers.autoDisconnect(helper, player);
        // EmbeddedChannel is not registered in the server connection listener. Supply its normal
        // network tick so player events and pickup run; exercise the real held Focus.
        helper.onEachTick(() -> player.connection.tick());
        final BlockPos stance = helper.absolutePos(new BlockPos(11, 2, 8));
        player.teleportTo(stance.getX() + .5, stance.getY(), stance.getZ() + .5);
        MagicPathState.grantPermanent(player, MagicPath.OVERWORLD);
        checkRockLaunch(helper, player);
        final ItemEntity offering = drop(helper, heart, Items.GLOWSTONE_DUST);
        final ItemEntity ordinary = drop(helper, new BlockPos(15, 2, 8), Items.IRON_INGOT);
        final double offeringX = offering.getX(), ordinaryX = ordinary.getX();
        helper.assertTrue(offering.getItem().is(MagicCompatibilityTags.METAL_DROPS), "Glowstone qualifies for extraction");
        final int reserve = MagicPathState.reserve(player, MagicPath.OVERWORLD);
        final var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        final ItemStack focus = new ItemStack(com.kadamitas.warlockery.registry.ModItems.ALL.get("arcane_focus").get());
        player.setItemInHand(hand, focus);
        player.setShiftKeyDown(true);
        focus.use(helper.getLevel(), player, hand);
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(player.isUsingItem() && Math.abs(ordinary.getX() - ordinaryX) < .1,
                "Earth does not pull loose metal before the Focus has charged");
            helper.assertValueEqual(MagicPathState.reserve(player, MagicPath.OVERWORLD), reserve,
                "Charging the Focus is free");
        });
        helper.runAfterDelay(55, () -> {
            helper.assertTrue(offering.isAlive() && Math.abs(offering.getX() - offeringX) < .1,
                "Extraction leaves the heart's Glowstone offering in place");
            helper.assertTrue(!ordinary.isAlive() || ordinary.getX() < ordinaryX - .5,
                "Earth draws ordinary metal outside the offering zone");
            helper.assertTrue(MagicPathState.reserve(player, MagicPath.OVERWORLD) < reserve,
                "Held extraction spends Earth reserve");
            helper.setBlock(heart, Blocks.AIR);
        });
        helper.runAfterDelay(120, () -> {
            player.stopUsingItem();
            helper.assertTrue(!offering.isAlive() && player.getInventory().countItem(Items.GLOWSTONE_DUST) == 1,
                "Removing the heart lets the held Focus pull and collect the former offering");
            helper.succeed();
        });
    }

    private static void checkRockLaunch(final GameTestHelper helper, final ServerPlayer player) {
        for (final var block : List.of(Blocks.GRASS_BLOCK, Blocks.PODZOL, Blocks.MYCELIUM, Blocks.COAL_BLOCK,
            Blocks.CUT_SANDSTONE, Blocks.CHISELED_SANDSTONE, Blocks.COBBLESTONE_STAIRS, Blocks.BRICK_STAIRS,
            Blocks.STONE_BRICK_STAIRS, Blocks.NETHER_BRICK_STAIRS, Blocks.SANDSTONE_STAIRS, Blocks.SMOOTH_STONE_SLAB,
            Blocks.SANDSTONE_SLAB, Blocks.PETRIFIED_OAK_SLAB, Blocks.COBBLESTONE_SLAB, Blocks.BRICK_SLAB,
            Blocks.STONE_BRICK_SLAB, Blocks.NETHER_BRICK_SLAB, Blocks.QUARTZ_SLAB, Blocks.OBSIDIAN, Blocks.TUFF)) {
            helper.assertTrue(block.defaultBlockState().is(MagicCompatibilityTags.THROWABLE_ROCKS),
                "Missing throwable rock material " + block);
        }

        final var level = helper.getLevel();
        final BlockPos source = helper.absolutePos(new BlockPos(11, 3, 5));
        final int before = MagicPathState.reserve(player, MagicPath.OVERWORLD);
        final var slab = Blocks.SMOOTH_STONE_SLAB.defaultBlockState();
        level.setBlockAndUpdate(source, slab.setValue(SlabBlock.TYPE, SlabType.DOUBLE));
        helper.assertTrue(MagicPathRuntime.useBlock(player, source, Direction.SOUTH, false) == InteractionResult.FAIL
            && level.getBlockState(source).getValue(SlabBlock.TYPE) == SlabType.DOUBLE, "Double slabs stay in place");
        level.setBlockAndUpdate(source, slab.setValue(SlabBlock.TYPE, SlabType.TOP));
        level.setBlockAndUpdate(source.west(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(source.north(), Blocks.STONE.defaultBlockState());
        helper.assertTrue(MagicPathRuntime.useBlock(player, source, Direction.SOUTH, false) == InteractionResult.FAIL
            && level.getBlockState(source).is(Blocks.SMOOTH_STONE_SLAB), "An enclosed rock stays in place");
        level.setBlockAndUpdate(source.north(), Blocks.AIR.defaultBlockState());
        final boolean mayBuild = player.getAbilities().mayBuild;
        try {
            player.getAbilities().mayBuild = false;
            helper.assertTrue(MagicPathRuntime.useBlock(player, source, Direction.SOUTH, false) == InteractionResult.FAIL
                && level.getBlockState(source).is(Blocks.SMOOTH_STONE_SLAB), "Rock casting respects building permissions");
        } finally {
            player.getAbilities().mayBuild = mayBuild;
        }
        helper.assertValueEqual(MagicPathState.reserve(player, MagicPath.OVERWORLD), before, "Rejected casts are free");
        helper.assertTrue(MagicPathRuntime.useBlock(player, source, Direction.SOUTH, false) == InteractionResult.SUCCESS
            && level.isEmptyBlock(source), "A single slab launches through the original opening behind the block");
        level.setBlockAndUpdate(source, Blocks.COAL_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(source.north(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(source.west(), Blocks.AIR.defaultBlockState());
        helper.assertTrue(MagicPathRuntime.useBlock(player, source, Direction.SOUTH, false) == InteractionResult.SUCCESS
            && level.isEmptyBlock(source), "The clockwise opening still works");
        level.setBlockAndUpdate(source.north(), Blocks.AIR.defaultBlockState());
        helper.assertValueEqual(MagicPathState.reserve(player, MagicPath.OVERWORLD), before - 6, "Each Rock costs three");
        final var rocks = level.getEntitiesOfClass(Snowball.class, new AABB(source),
            rock -> rock.getOwner() == player && rock.getItem().is(ModItems.ALL.get("ingredient_rock").get()));
        helper.assertTrue(rocks.size() == 2, "Each cast launches one player-owned Rock");
        rocks.forEach(Snowball::discard);
    }

    private static ItemEntity drop(final GameTestHelper helper, final BlockPos relative, final net.minecraft.world.item.Item item) {
        final BlockPos pos = helper.absolutePos(relative);
        final ItemEntity drop = new ItemEntity(helper.getLevel(), pos.getX() + .5, pos.getY() + .25, pos.getZ() + .5,
            new ItemStack(item));
        drop.setDeltaMovement(Vec3.ZERO);
        drop.setPickUpDelay(0);
        helper.getLevel().addFreshEntity(drop);
        return drop;
    }
}
