package com.kadamitas.warlockery.entity.wildlife;

import com.kadamitas.warlockery.brew.BrewMarkerKind;
import com.kadamitas.warlockery.brew.BrewMarkerState;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.item.WaystoneState;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class StormSimianWaystoneGameTests {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    private StormSimianWaystoneGameTests() {}

    public static void stormSimianWaystoneTravel(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var owner = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var start = new BlockPos(5, 9, 6);
        final var end = new BlockPos(22, 9, 22);
        final var simian = (StormSimianEntity) helper.spawn(ModEntities.ALL.get("storm_simian").get(), start,
            EntitySpawnReason.EVENT);
        owner.setPos(Vec3.atBottomCenterOf(helper.absolutePos(start.west())));
        final var recipient = helper.spawn(EntityTypes.COW, start.south(2));
        final var base = new ItemStack(ModItems.ALL.get("ingredient_waystone").get());
        owner.setItemInHand(HAND, base);
        base.interactLivingEntity(owner, recipient, HAND);
        final var blooded = owner.getItemInHand(HAND);
        helper.assertTrue(blooded.is(ModItems.ALL.get("ingredient_waystone_creature_bound").get())
            && SympatheticBinding.read(blooded).orElseThrow().targets(recipient), "the creature binds to a fresh waystone");
        final var original = blooded.copy();
        final Vec3 destination = Vec3.atBottomCenterOf(helper.absolutePos(end));
        // Only the occupied center and the two side tiles can support a landing, even in a reused test area.
        for (final var pos : BlockPos.betweenClosed(end.offset(-2, -2, -2), end.offset(2, 2, 2))) {
            helper.setBlock(pos, Blocks.AIR);
        }
        recipient.snapTo(destination);
        helper.setBlock(end.below(), Blocks.STONE);
        helper.setBlock(end.east().below(), Blocks.STONE);
        helper.setBlock(end.west().below(), Blocks.STONE);
        refused(helper, owner, simian, "the waystone cannot take an unbound Simian");
        owner.setItemInHand(HAND, new ItemStack(Items.STRING));
        helper.assertTrue(simian.interact(owner, HAND, Vec3.ZERO).consumesAction()
            && CreatureBehaviorState.isOwnedBy(simian, owner.getUUID()), "the ordinary binding action chooses the owner");
        owner.setItemInHand(HAND, blooded);
        BrewMarkerState.apply(owner, BrewMarkerKind.ENDER_INHIBITION, 80, 1);
        refused(helper, owner, simian, "an inhibited owner cannot travel");
        BrewMarkerState.remove(owner, BrewMarkerKind.ENDER_INHIBITION);
        helper.setBlock(end.east(), Blocks.WATER);
        helper.assertTrue(!level.getFluidState(helper.absolutePos(end.east())).isEmpty()
            && recipient.getBoundingBox().contains(destination.add(0, 0.2, 0)),
            "the living recipient occupies the center and water occupies the east tile");
        refused(helper, owner, simian, "a single dry spot cannot hold two travellers");
        helper.setBlock(end.east(), Blocks.AIR);
        final var wrongType = blooded.copy();
        new SympatheticBinding(recipient.getUUID(), "Cow", "minecraft:pig").write(wrongType);
        owner.setItemInHand(HAND, wrongType);
        refused(helper, owner, simian, "the target type must agree with the bound UUID");
        owner.setItemInHand(HAND, blooded);
        helper.assertTrue(simian.interact(owner, HAND, Vec3.ZERO).consumesAction()
            && owner.position().distanceToSqr(destination) == 1.0 && simian.position().distanceToSqr(destination) == 1.0
            && !simian.getBoundingBox().intersects(owner.getBoundingBox())
            && !owner.isPassenger() && recipient.position().equals(destination)
            && ItemStack.matches(original, owner.getItemInHand(HAND)),
            "the owner and Simian land separately beside the moved creature and keep their Blooded Waystone");

        final var place = new ItemStack(ModItems.ALL.get("ingredient_waystone_bound").get());
        final var anchor = helper.absolutePos(start.below());
        WaystoneState.write(place, level.dimension().identifier(), anchor);
        helper.setBlock(start.below(), Blocks.STONE);
        helper.setBlock(start.east().below(), Blocks.STONE);
        owner.setItemInHand(HAND, place);
        helper.assertTrue(simian.interact(owner, HAND, Vec3.ZERO).consumesAction()
            && owner.blockPosition().equals(anchor.above()) && simian.blockPosition().equals(anchor.above().east()),
            "a location waystone still carries both travellers to its fixed destination");

        owner.setItemInHand(HAND, new ItemStack(Items.FEATHER));
        helper.assertTrue(simian.interact(owner, HAND, Vec3.ZERO).consumesAction() && owner.getItemInHand(HAND).isEmpty(),
            "the Simian accepts a staged parcel");
        owner.setItemInHand(HAND, blooded);
        final var home = owner.position();
        helper.assertTrue(simian.interact(owner, HAND, Vec3.ZERO).consumesAction() && owner.position().equals(home)
            && simian.delivery().tick(simian, level), "a parcel takes precedence over a ride on the same Blooded Waystone");
        owner.setItemInHand(HAND, ItemStack.EMPTY);
        simian.interact(owner, HAND, Vec3.ZERO);
        recipient.discard();
        owner.setItemInHand(HAND, blooded);
        refused(helper, owner, simian, "a lost creature cannot send either traveller to a stale location");
        helper.succeed();
    }

    private static void refused(final GameTestHelper helper, final ServerPlayer owner, final StormSimianEntity simian,
                                final String message) {
        final var start = owner.position();
        final var companion = simian.position();
        final var stone = owner.getItemInHand(HAND).copy();
        final var result = simian.interact(owner, HAND, Vec3.ZERO);
        helper.assertTrue(!result.consumesAction() && start.equals(owner.position()) && companion.equals(simian.position()),
            message + " (owner " + owner.blockPosition() + ", Simian " + simian.blockPosition() + ", result " + result + ")");
        helper.assertTrue(ItemStack.matches(stone, owner.getItemInHand(HAND)), "a rejected trip preserves its waystone");
    }
}
