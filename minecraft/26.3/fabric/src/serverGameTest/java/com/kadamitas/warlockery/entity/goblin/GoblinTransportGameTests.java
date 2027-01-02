package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.item.WaystoneState;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestCleanup;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class GoblinTransportGameTests {
    private GoblinTransportGameTests() {}

    public static void rideAndBind(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final BlockPos origin = new BlockPos(15, 6, 15);
        final BlockPos center = helper.absolutePos(origin);
        // The diagonal puts both pickup points more than 32 blocks from the statue inside a 32³ fixture.
        final BlockPos heart = center.offset(-13, 0, -13);
        final BlockPos ice = center.offset(12, 0, 9);
        final BlockPos track = center.offset(12, 0, 13);
        buildLanes(level, center);
        level.setBlockAndUpdate(heart.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(heart.east().below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(heart, ModBlocks.ALL.get("statueofworship").get().defaultBlockState());
        final ServerPlayer owner = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var data = BoundStatueData.get(level);
        data.bind(heart, SympatheticBinding.from(owner));
        GameTestCleanup.add(helper, passed -> data.remove(heart));

        final var goblin = helper.spawn(ModEntities.GOBLIN.get(), origin, EntitySpawnReason.EVENT);
        final var hobgoblin = helper.spawn(ModEntities.HOBGOBLIN.get(), origin, EntitySpawnReason.EVENT);
        final var first = tryOutsideRange(helper, owner, heart, goblin, ice);
        final var second = tryOutsideRange(helper, owner, heart, hobgoblin, track);
        owner.snapTo(Vec3.atBottomCenterOf(heart.east()));
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));

        final var boat = helper.spawn(EntityTypes.OAK_BOAT, origin);
        final var cart = helper.spawn(EntityTypes.MINECART, origin);
        boat.snapTo(Vec3.atBottomCenterOf(ice.east(2)));
        cart.snapTo(Vec3.atBottomCenterOf(track.east(2)));
        helper.assertTrue(!boat.isVehicle() && !cart.isVehicle(), "both vehicles start empty");
        // Vanilla vehicle ticks do the pickup. The boat slides on ice and powered rails carry the cart.
        boat.setDeltaMovement(-0.4, 0, 0);
        cart.setDeltaMovement(-0.4, 0, 0);
        helper.runAfterDelay(8, () -> {
            helper.assertTrue(goblin.getVehicle() == boat, "the passing oak boat picks up the free Goblin");
            helper.assertTrue(hobgoblin.getVehicle() == cart, "the moving minecart picks up the free Hobgoblin");
        });
        helper.onEachTick(() -> {
            // Give a slow occupied boat another push while it is still on the far side of the line.
            if (goblin.getVehicle() == boat && !heart.closerToCenterThan(goblin.position(), 29)
                && boat.getDeltaMovement().x > -0.15) boat.push(-0.3, 0, 0);
        });
        helper.runAfterDelay(65, () -> {
            unloadAndFit(helper, owner, heart, goblin, boat, first);
            unloadAndFit(helper, owner, heart, hobgoblin, cart, second);
            helper.assertTrue(goblin.colony().prayingAt(heart) && hobgoblin.colony().prayingAt(heart),
                "both former passengers serve the same statue");
            helper.succeed();
        });
    }

    private static void buildLanes(final ServerLevel level, final BlockPos center) {
        for (int x = -9; x <= 14; x++) {
            for (int z = 7; z <= 14; z++) {
                final BlockPos pos = center.offset(x, 0, z);
                final boolean powered = z == 13 && x >= -5;
                final var floor = powered ? Blocks.REDSTONE_BLOCK : z >= 8 && z <= 10 ? Blocks.BLUE_ICE : Blocks.STONE;
                level.setBlockAndUpdate(pos.below(), floor.defaultBlockState());
                if (x == -9) level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
                else if (powered) level.setBlockAndUpdate(pos, Blocks.POWERED_RAIL.defaultBlockState()
                    .setValue(PoweredRailBlock.SHAPE, RailShape.EAST_WEST).setValue(PoweredRailBlock.POWERED, true));
                else if (z == 13) level.setBlockAndUpdate(pos, Blocks.RAIL.defaultBlockState()
                    .setValue(RailBlock.SHAPE, RailShape.EAST_WEST));
            }
        }
    }

    private static ItemStack tryOutsideRange(final GameTestHelper helper, final ServerPlayer owner, final BlockPos heart,
                                             final AbstractGoblinMerchantEntity worker, final BlockPos pickup) {
        worker.setAge(0);
        worker.setNoAi(true);
        worker.snapTo(Vec3.atBottomCenterOf(pickup));
        helper.assertTrue(!worker.colony().assigned() && !worker.isPassenger() && !worker.isBaby()
            && !heart.closerToCenterThan(worker.position(), 32), "the free adult starts beyond collar range");
        owner.snapTo(Vec3.atBottomCenterOf(heart.east()));
        final ItemStack collar = new ItemStack(ModItems.ALL.get("servitude_collar").get());
        owner.setItemInHand(InteractionHand.MAIN_HAND, collar);
        owner.gameMode.useItemOn(owner, helper.getLevel(), collar, InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(heart), Direction.EAST, heart, false));
        helper.assertTrue(WaystoneState.read(collar).filter(target -> target.position().equals(heart)).isPresent(),
            "the statue attunes the collar");
        owner.snapTo(Vec3.atBottomCenterOf(pickup.north()));
        owner.interactOn(worker, InteractionHand.MAIN_HAND, Vec3.ZERO);
        helper.assertTrue(collar.getCount() == 1 && !worker.colony().assigned()
            && worker.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), "a distant fitting leaves the collar in hand");
        return collar;
    }

    private static void unloadAndFit(final GameTestHelper helper, final ServerPlayer owner, final BlockPos heart,
                                     final AbstractGoblinMerchantEntity worker, final Entity vehicle,
                                     final ItemStack collar) {
        helper.assertTrue(worker.getVehicle() == vehicle && heart.closerToCenterThan(worker.position(), 30),
            "the occupied " + vehicle.getType() + " must cross into range, at " + worker.position() + " for " + heart);
        owner.snapTo(vehicle.getX(), heart.getY(), vehicle.getZ() - 1.5);
        if (!owner.getMainHandItem().is(Items.IRON_AXE)) {
            owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        }
        // Apply one player hit through the normal damage path, independent of mock-player cooldown ticks.
        vehicle.hurtServer(helper.getLevel(), owner.damageSources().playerAttack(owner), 6.0F);
        helper.assertTrue(vehicle.isRemoved(), "the player's hit must break " + vehicle.getType());
        helper.assertTrue(worker.isAlive() && !worker.isPassenger() && heart.closerToCenterThan(worker.position(), 32),
            "breaking the vehicle releases the passenger within range");
        owner.setItemInHand(InteractionHand.MAIN_HAND, collar);
        owner.interactOn(worker, InteractionHand.MAIN_HAND, Vec3.ZERO);
        helper.assertTrue(collar.isEmpty() && worker.colony().prayingAt(heart)
            && worker.colony().owner().filter(owner.getUUID()::equals).isPresent()
            && worker.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.ALL.get("servitude_collar").get()),
            "survival use fits the same collar after transport");
    }
}
