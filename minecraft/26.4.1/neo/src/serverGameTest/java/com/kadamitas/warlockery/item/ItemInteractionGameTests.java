package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.entity.AltarBlockEntity;
import com.kadamitas.warlockery.item.divination.ScryingEye;
import com.kadamitas.warlockery.magic.MagicPath;
import com.kadamitas.warlockery.magic.MagicPathState;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestAltars;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public final class ItemInteractionGameTests {
    private ItemInteractionGameTests() {}

    public static void crystalBallViewsWithoutMoving(final GameTestHelper helper) {
        final var altarPos = new BlockPos(4, 1, 4);
        GameTestAltars.place(helper, altarPos);
        helper.setBlock(altarPos.above(), ModBlocks.ALL.get("paradox_egg").get());
        final var ballPos = new BlockPos(7, 1, 6);
        helper.setBlock(ballPos.below(), Blocks.STONE);
        helper.setBlock(ballPos, ModBlocks.ALL.get("crystalball").get());
        helper.runAfterDelay(165, () -> {
            final var level = helper.getLevel();
            final var altar = helper.getBlockEntity(altarPos, AltarBlockEntity.class);
            altar.consumePower(altar.availablePower());
            final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
            final var ball = helper.absolutePos(ballPos);
            final var hit = new BlockHitResult(Vec3.atCenterOf(ball), Direction.NORTH, ball, false);
            final var start = Vec3.atBottomCenterOf(ball.north(2));
            final var target = ball.east(14);
            player.setPos(start);
            final var stone = new ItemStack(ModItems.ALL.get("ingredient_waystone_bound").get());
            final var dimension = level.dimension().identifier();
            WaystoneState.write(stone, dimension, target);
            player.setItemInHand(InteractionHand.MAIN_HAND, stone);
            player.gameMode.useItemOn(player, level, stone, InteractionHand.MAIN_HAND, hit);
            helper.assertFalse(player.isUsingItem(), "an unpowered ball cannot reveal a destination");
            helper.assertValueEqual(altar.receivePower(500), 500, "charge the ball for a single reading");
            player.gameMode.useItemOn(player, level, stone, InteractionHand.MAIN_HAND, hit);
            helper.assertTrue(player.isUsingItem() && player.getUseItemRemainingTicks() == 1200, "start a one-minute view");
            helper.assertValueEqual(altar.getPower(), 0, "a reading consumes exactly 500 power");
            altar.receivePower(500);
            player.gameMode.useItemOn(player, level, stone, InteractionHand.MAIN_HAND, hit);
            helper.assertValueEqual(altar.getPower(), 500, "overlapping starts cannot charge a second reading");
            final var view = new ScryingEye();
            final var eye = view.update(player, player);
            helper.assertTrue(eye != null && eye != player && eye.getEyePosition().equals(Vec3.atBottomCenterOf(target.above(8)))
                && eye.getXRot() == 90.0F,
                "the camera looks down at the bound position");
            for (int tick = 1; tick < 220; tick++) view.update(player, eye);
            helper.assertValueEqual(eye.getEyeY(), target.getY() + 8.0, "the lens stays eight blocks above the mark for 220 ticks");
            level.setBlockAndUpdate(target.above(4), Blocks.STONE.defaultBlockState());
            final var sheltered = new ScryingEye().update(player, player);
            helper.assertTrue(sheltered != null && sheltered.getEyeY() > target.getY() + 3
                && sheltered.getEyeY() < target.getY() + 4, "a low ceiling keeps the camera inside");
            level.removeBlock(target.above(4), false);
            helper.assertTrue(player.position().equals(start) && player.getCamera() == player, "body stays at the ball");
            player.releaseUsingItem();
            helper.assertTrue(view.update(player, eye) == player && stone.getCount() == 1, "release restores normal view");
            WaystoneState.write(stone, dimension, ball.east(160));
            altar.receivePower(500);
            player.setShiftKeyDown(true);
            player.gameMode.useItemOn(player, level, stone, InteractionHand.MAIN_HAND, hit);
            helper.assertTrue(!player.isUsingItem() && WaystoneState.read(stone).orElseThrow().position().equals(ball.east(160)),
                "out-of-range crouch-use neither starts viewing nor rebinds the stone");
            helper.succeed();
        });
    }

    public static void cameraRecoveryIsIsolated(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var owner = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var other = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var start = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(8, 4, 8)));
        owner.setPos(start);
        final var target = owner.blockPosition().south(8);
        final var stone = new ItemStack(ModItems.ALL.get("ingredient_waystone_bound").get());
        WaystoneState.write(stone, level.dimension().identifier(), target);
        owner.setItemInHand(InteractionHand.MAIN_HAND, stone);
        other.setItemInHand(InteractionHand.OFF_HAND, stone.copy());
        owner.startUsingItem(InteractionHand.MAIN_HAND);
        other.startUsingItem(InteractionHand.OFF_HAND);
        final var first = new ScryingEye();
        final var second = new ScryingEye();
        final var a = first.update(owner, owner);
        final var b = second.update(other, other);
        helper.assertTrue(first.owns(a) && second.owns(b) && a != b, "two readers have independent cameras");
        final var commands = level.getServer().getCommands();
        final var source = owner.createCommandSourceStackForNameResolution(level);
        final var parser = commands.parseBox();
        final var reader = net.minecraft.commands.ParseContext.of(source);
        final var admin = net.minecraft.commands.ParseContext.of(
            source.withPermission(net.minecraft.server.permissions.PermissionSet.ALL_PERMISSIONS));
        final var root = parser.parse("warlockery", reader);
        final var allowed = parser.getSmartUsage(root, reader).keySet().stream().map(node -> node.getName()).toList();
        helper.assertTrue(allowed.contains("camerafix") && !allowed.contains("test")
            && parser.getSmartUsage(root, admin).keySet().stream().anyMatch(node -> node.getName().equals("test")),
            "camera recovery is public while testing commands still require gamemaster permission");
        commands.performPrefixedCommand(source, "warlockery camerafix");
        helper.assertTrue(!owner.isUsingItem() && first.update(owner, a) == owner && !first.active(),
            "the command ends the caller's view");
        helper.assertTrue(owner.position().equals(start) && owner.getCamera() == owner && stone.getCount() == 1,
            "recovery leaves the body and waystone in place");
        helper.assertTrue(other.isUsingItem() && second.update(other, b) == b, "another reader is unaffected");
        commands.performPrefixedCommand(source, "warlockery camerafix");
        helper.assertTrue(owner.position().equals(start), "recovery is safe even when called twice");

        owner.startUsingItem(InteractionHand.MAIN_HAND);
        final var c = first.update(owner, owner);
        helper.assertTrue(c != a && first.update(owner, other) == other && !first.active(),
            "a competing camera must never be overwritten");
        helper.assertTrue(first.close(owner, other) == other, "closing twice cannot steal a camera");
        final var d = first.update(owner, owner);
        helper.assertTrue(first.update(owner, owner) == owner && !first.active() && d != owner,
            "a server reset to the reader cannot start another eye");
        final var e = first.update(owner, owner);
        owner.setPos(start.add(2.0, 0.0, 0.0));
        helper.assertTrue(first.update(owner, e) == owner && !first.active(), "moving the body ends the view");
        owner.setPos(start);
        final var f = first.update(owner, owner);
        WaystoneState.write(stone, level.dimension().identifier(), target.east(2));
        helper.assertTrue(first.update(owner, f) == owner && !first.active(), "a changed binding ends the old view");
        final var g = first.update(owner, owner);
        helper.assertTrue(first.close(null, g) == null && !first.active(), "logout clears a missing reader and eye");
        helper.assertTrue(first.close(null, null) == null && !first.active(), "repeated disconnect cleanup is safe");
        helper.assertTrue(second.update(other, b) == b, "the remaining reader stays attached");
        final var h = first.update(owner, owner);
        helper.assertTrue(first.update(other, h) == other && !first.active(), "a replacement player cannot inherit a session");
        other.stopUsingItem();
        helper.assertTrue(second.update(other, b) == other && !second.active(), "offhand release clears the view");
        owner.stopUsingItem();
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.BOW));
        owner.startUsingItem(InteractionHand.MAIN_HAND);
        commands.performPrefixedCommand(source, "warlockery camerafix");
        helper.assertTrue(owner.isUsingItem(), "resetting the view cannot interrupt a different item");
        helper.succeed();
    }

    public static void quicklimeThrowsBlindsAndRecovers(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var origin = helper.absolutePos(new BlockPos(5, 3, 5));
        player.setPos(Vec3.atBottomCenterOf(origin));
        final var stack = new ItemStack(ModItems.ALL.get("ingredient_quicklime").get(), 4);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        final var cow = helper.spawn(EntityTypes.COW, new BlockPos(7, 3, 5));
        stack.use(level, player, InteractionHand.MAIN_HAND);
        final var thrown = level.getEntitiesOfClass(QuicklimeItem.Powder.class, new AABB(origin).inflate(4));
        helper.assertTrue(thrown.size() == 1 && stack.getCount() == 3, "one powder projectile per throw");
        thrown.getFirst().onHit(new EntityHitResult(cow));
        helper.assertTrue(cow.getHealth() == cow.getMaxHealth() - 0.5F && cow.getEffect(MobEffects.BLINDNESS).getDuration() == 60,
            "a full-health target loses half a point and is blinded");
        cow.removeEffect(MobEffects.BLINDNESS);
        cow.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 10));
        new QuicklimeItem.Powder(level, player, stack).onHit(new EntityHitResult(cow));
        helper.assertValueEqual(cow.getEffect(MobEffects.BLINDNESS).getDuration(), 10, "do not refresh existing blindness");
        final var wall = origin.south(6);
        for (final var side : new Direction[] {Direction.DOWN, Direction.EAST}) {
            final var powder = new QuicklimeItem.Powder(level, player, stack);
            powder.onHit(new BlockHitResult(Vec3.atCenterOf(wall), side, wall, false));
            final var box = new AABB(side == Direction.DOWN ? wall.below() : wall.above());
            final var drops = level.getEntitiesOfClass(ItemEntity.class, box, item -> item.getItem().is(stack.getItem()));
            helper.assertTrue(powder.isRemoved() && drops.size() == 1 && drops.getFirst().getItem().getCount() == 1,
                "a miss returns exactly one powder on the correct side");
        }
        helper.succeed();
    }

    public static void rubySlippersTravelOnlyOnSuccess(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var start = helper.absolutePos(new BlockPos(6, 3, 6));
        player.setPos(Vec3.atBottomCenterOf(start));
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(ModItems.ALL.get("ruby_slippers").get()));
        MagicPathState.infuse(player, MagicPath.OTHERWHERE);
        final int reserve = MagicPathState.reserve(player, MagicPath.OTHERWHERE);
        final var stone = new ItemStack(ModItems.ALL.get("ingredient_waystone_bound").get());
        final var destination = start.east(10);
        WaystoneState.write(stone, Identifier.fromNamespaceAndPath("warlockery", "missing"), destination);
        final var dropped = new ItemEntity(level, player.getX(), player.getY(), player.getZ(), stone);
        level.addFreshEntity(dropped);
        HomewardSlippersItem.chant(player, "There's no place like home");
        helper.assertTrue(dropped.isAlive() && MagicPathState.reserve(player, MagicPath.OTHERWHERE) == reserve,
            "unreachable destinations preserve both the stone and reserve");
        WaystoneState.write(dropped.getItem(), level.dimension().identifier(), destination);
        HomewardSlippersItem.chant(player, "Theres no place like home!");
        helper.assertTrue(player.blockPosition().equals(destination.above()) && dropped.isRemoved(),
            "the next attempt goes to the actual binding with no misfire or penalty");
        helper.assertValueEqual(MagicPathState.reserve(player, MagicPath.OTHERWHERE), reserve - 40, "only successful travel costs magic");
        helper.succeed();
    }
}
