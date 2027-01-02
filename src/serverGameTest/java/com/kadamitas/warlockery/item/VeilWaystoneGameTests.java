package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.entity.AltarBlockEntity;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.util.GameTestAltars;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.crafting.AltarPowerNetwork;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class VeilWaystoneGameTests {

    private VeilWaystoneGameTests() {
    }

    public static void veilRingTransposesLivingAndDroppedTravellers(final GameTestHelper helper) {
        final BlockPos center = new BlockPos(1, 2, 1);
        final BlockPos destination = new BlockPos(12, 2, 4);
        helper.setBlock(destination.below(), Blocks.STONE);
        GameTestAltars.place(helper, altarPositions());
        helper.setBlock(altarPositions().getFirst().above(), ModBlocks.ALL.get("paradox_egg").get());
        helper.runAfterDelay(45, () -> {
            powerAltars(helper);
            placeSupportedRing(helper, center, VeilWaystoneRules.transpositionRing());
            final ItemStack bound = new ItemStack(ModItems.ALL.get("ingredient_waystone_bound").get());
            WaystoneState.write(bound, helper.getLevel().dimension().identifier(), helper.absolutePos(destination));
            final ItemEntity waystone = drop(helper, center, bound);
            final ItemEntity offering = drop(helper, center.offset(1, 0, 0), new ItemStack(
                net.minecraft.world.item.Items.AMETHYST_SHARD
            ));
            final Villager traveller = helper.spawn(EntityTypes.VILLAGER, center.offset(0, 1, 1));
            traveller.setNoAi(true);
            helper.runAfterDelay(VeilWaystoneRules.ATTUNEMENT_TICKS + 10, () -> {
                final BlockPos arrival = helper.absolutePos(destination);
                helper.assertTrue(waystone.distanceToSqr(
                    arrival.getX() + 0.5D,
                    arrival.getY(),
                    arrival.getZ() + 0.5D
                ) < 4.0D, "the bound waystone must travel with the group; attempted="
                    + VeilWaystoneRuntime.attempted(waystone) + ", power="
                    + AltarPowerNetwork.available(helper.getLevel(), helper.absolutePos(center)));
                helper.assertTrue(offering.distanceToSqr(
                    arrival.getX() + 0.5D,
                    arrival.getY(),
                    arrival.getZ() + 0.5D
                ) < 4.0D, "loose offerings inside the ring must travel");
                helper.assertTrue(traveller.distanceToSqr(
                    arrival.getX() + 0.5D,
                    arrival.getY(),
                    arrival.getZ() + 0.5D
                ) < 4.0D, "living travellers inside the ring must travel");
                helper.succeed();
            });
        });
    }

    public static void retriesAfterRecharge(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var relative = new BlockPos(5, 2, 4);
        final var center = helper.absolutePos(relative);
        GameTestAltars.place(helper, altarPositions());
        helper.setBlock(altarPositions().getFirst().above(), ModBlocks.ALL.get("paradox_egg").get());
        placeSupportedRing(helper, relative, VeilWaystoneRules.bindingRing());
        final var mob = helper.spawn(EntityTypes.VILLAGER, relative);
        mob.setNoAi(true);
        final var stone = drop(helper, relative, new ItemStack(ModItems.ALL.get("ingredient_waystone").get()));
        stone.setPickUpDelay(140);
        helper.runAfterDelay(VeilWaystoneRules.ATTUNEMENT_TICKS + 5, () -> {
            helper.assertTrue(stone.getItem().is(ModItems.ALL.get("ingredient_waystone").get())
                && VeilWaystoneRuntime.ringCenter(level, center, WaystoneItem.Kind.BASE).isPresent(),
                "without 4,000 power the marks and plain stone must survive");
            final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
            player.setPos(Vec3.atBottomCenterOf(center.east()));
            powerAltars(helper);
            verifySingleStoneTransfer(helper, player);
            helper.assertTrue(AltarPowerNetwork.available(level, center) >= VeilWaystoneRules.CREATURE_BINDING_POWER,
                "the same offering can now draw 4,000 power");
            helper.runAfterDelay(VeilWaystoneRules.ATTUNEMENT_TICKS + 5, () -> {
                helper.assertTrue(SympatheticBinding.read(stone.getItem())
                    .filter(binding -> binding.targetId().equals(player.getUUID())).isPresent(),
                    "the waiting stone binds the nearby player before the closer mob");
                helper.assertTrue(VeilWaystoneRules.bindingRing().stream()
                    .allMatch(offset -> level.isEmptyBlock(center.offset(offset))),
                    "a successful living binding spends all eight Veil marks");
                helper.succeed();
            });
        });
    }

    private static void verifySingleStoneTransfer(final GameTestHelper helper,
                                                   final net.minecraft.server.level.ServerPlayer player) {
        final var relative = altarPositions().getFirst();
        final var altar = helper.getBlockEntity(relative, AltarBlockEntity.class);
        final var pos = helper.absolutePos(relative);
        final var hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false);
        final var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        final int before = altar.getPower();
        final var plain = new ItemStack(ModItems.ALL.get("ingredient_attuned_stone").get(), 3);
        player.setItemInHand(hand, plain);
        plain.getItem().useOn(new net.minecraft.world.item.context.UseOnContext(player, hand, hit));
        helper.assertTrue(plain.getCount() == 2 && AttunedStoneItem.storedPower(plain) == 0,
            "the two untouched stones remain empty and stacked");
        helper.assertValueEqual(altar.getPower(), before - 250, "one transfer draws exactly 250 altar power");
        final var inventory = player.getInventory();
        final int chargedSlot = java.util.stream.IntStream.range(0, inventory.getContainerSize())
            .filter(slot -> AttunedStoneItem.storedPower(inventory.getItem(slot)) == 250).findFirst().orElseThrow();
        final var charged = inventory.removeItem(chargedSlot, 1);
        player.setItemInHand(hand, charged);
        player.setShiftKeyDown(true);
        charged.getItem().useOn(new net.minecraft.world.item.context.UseOnContext(player, hand, hit));
        player.setShiftKeyDown(false);
        helper.assertTrue(AttunedStoneItem.storedPower(charged) == 0 && altar.getPower() == before,
            "depositing the separate stone restores the original altar balance");
    }

    public static void protectsFailedOfferings(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var relative = new BlockPos(8, 2, 8);
        final var center = helper.absolutePos(relative);
        placeSupportedRing(helper, relative, VeilWaystoneRules.transpositionRing());
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                helper.assertTrue(VeilWaystoneRuntime.ringCenter(level, center.offset(x, 0, z), WaystoneItem.Kind.CREATURE)
                    .filter(center::equals).isPresent(), "each interior block points at the same ring center");
            }
        }
        helper.setBlock(relative.west(2), Blocks.AIR);
        helper.assertTrue(VeilWaystoneRuntime.ringCenter(level, center, WaystoneItem.Kind.CREATURE).isEmpty(),
            "an incomplete ring cannot move a party");
        helper.setBlock(relative.west(2), ModBlocks.ALL.get("circleglyph_veil").get());
        final var overworld = Level.OVERWORLD.identifier();
        helper.assertTrue(WaystoneTravel.allowsCrossing(overworld, Level.NETHER.identifier()),
            "open circles allow passage between ordinary realms");
        for (final var protectedRealm : List.of(AbyssalBanishment.DIMENSION.identifier(),
                com.kadamitas.warlockery.block.MirrorWorld.DIMENSION.identifier(),
                com.kadamitas.warlockery.dream.SpiritWorldRuntime.SPIRIT_WORLD.identifier())) {
            helper.assertTrue(!WaystoneTravel.allowsCrossing(overworld, protectedRealm)
                && !WaystoneTravel.allowsCrossing(protectedRealm, overworld)
                && WaystoneTravel.allowsCrossing(protectedRealm, protectedRealm),
                "a restricted boundary works both ways without blocking local travel");
        }

        final var target = helper.spawn(EntityTypes.VILLAGER, relative.east(8));
        final var focus = new ItemStack(ModItems.ALL.get("ingredient_waystone_creature_bound").get());
        SympatheticBinding.from(target).write(focus);
        final var stone = drop(helper, relative.north().west(), focus);
        final var traveller = helper.spawn(EntityTypes.VILLAGER, relative);
        traveller.setNoAi(true);
        helper.runAfterDelay(12, target::discard);
        helper.runAfterDelay(VeilWaystoneRules.ATTUNEMENT_TICKS + 6, () -> {
            helper.assertTrue(stone.isAlive() && VeilWaystoneRuntime.attempted(stone)
                && traveller.blockPosition().equals(center), "a vanished creature leaves both stone and party here");
            helper.assertTrue(VeilWaystoneRuntime.ringCenter(level, center, WaystoneItem.Kind.CREATURE).isPresent(),
                "the travel ring remains intact");
            helper.succeed();
        });
    }

    static void placeSupportedRing(
        final GameTestHelper helper,
        final BlockPos center,
        final List<BlockPos> offsets
    ) {
        final int radius = offsets.stream()
            .mapToInt(offset -> Math.max(Math.abs(offset.getX()), Math.abs(offset.getZ())))
            .max()
            .orElseThrow();
        BlockPos.betweenClosedStream(
            center.offset(-radius, -1, -radius),
            center.offset(radius, -1, radius)
        ).forEach(position -> helper.setBlock(position, Blocks.STONE));
        offsets.forEach(offset -> {
            helper.setBlock(center.offset(offset), ModBlocks.ALL.get("circleglyph_veil").get());
        });
    }

    static ItemEntity drop(
        final GameTestHelper helper,
        final BlockPos relativePosition,
        final ItemStack stack
    ) {
        final BlockPos position = helper.absolutePos(relativePosition);
        final ItemEntity entity = new ItemEntity(
            helper.getLevel(),
            position.getX() + 0.5D,
            position.getY() + 0.1D,
            position.getZ() + 0.5D,
            stack
        );
        entity.setDeltaMovement(0.0D, 0.0D, 0.0D);
        helper.getLevel().addFreshEntity(entity);
        return entity;
    }

    private static void powerAltars(final GameTestHelper helper) {
        altarPositions().forEach(position -> {
            final AltarBlockEntity altar = helper.getBlockEntity(position, AltarBlockEntity.class);
            helper.assertTrue(altar.isMultiblockValid(), "the nearby 3 by 2 altar must be valid");
            altar.receivePower(altar.getCapacity());
        });
    }

    private static List<BlockPos> altarPositions() {
        return List.of(
            new BlockPos(8, 1, 2),
            new BlockPos(9, 1, 2),
            new BlockPos(10, 1, 2),
            new BlockPos(8, 1, 3),
            new BlockPos(9, 1, 3),
            new BlockPos(10, 1, 3)
        );
    }
}
