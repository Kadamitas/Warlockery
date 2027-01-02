package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class DivinationGameTests {
    private DivinationGameTests() {}

    private static ItemStack item(final String id) {
        return new ItemStack(ModItems.ALL.get(id).get());
    }

    public static void recordsAndKeysPreserveBindings(final GameTestHelper helper) {
        final var book = item("bookbiomes2");
        final var notes = new CopyBiomeNoteRecipe();
        final var input = CraftingInput.of(2, 1, List.of(book, new ItemStack(Items.PAPER)));
        helper.assertFalse(notes.matches(input, helper.getLevel()), "an unmarked book cannot supply a biome");
        BiomeNoteState.write(book, Biomes.DESERT.identifier());
        final var copy = CraftingInput.of(2, 1, List.of(new ItemStack(Items.PAPER), book));
        helper.assertTrue(notes.matches(copy, helper.getLevel()), "a selected book accepts paper");
        final var note = notes.assemble(copy);
        helper.assertTrue(BiomeNoteState.read(note).orElseThrow().equals(Biomes.DESERT.identifier())
            && BiomeNoteState.read(notes.getRemainingItems(copy).get(1)).equals(BiomeNoteState.read(note)),
            "the note and returned book both keep the selection");
        final var door = new RowanKeyState.Door(helper.getLevel().dimension().identifier(), BlockPos.ZERO);
        final var other = new RowanKeyState.Door(net.minecraft.world.level.Level.NETHER.identifier(), BlockPos.ZERO);
        final var key = item("ingredient_door_key");
        final var key2 = item("ingredient_door_key");
        new RowanKeyState(List.of(door)).write(key);
        new RowanKeyState(List.of(other)).write(key2);
        final var keys = new CombineRowanKeysRecipe();
        final var ring = keys.assemble(CraftingInput.of(2, 1, List.of(key2, key)));
        helper.assertTrue(ring.is(ModItems.ALL.get("ingredient_door_keyring").get())
            && RowanKeyState.read(ring).opens(door) && RowanKeyState.read(ring).opens(other),
            "identical coordinates in different realms require distinct keys");
        helper.assertTrue(keys.assemble(CraftingInput.of(2, 1, List.of(key, ring))).isEmpty(), "duplicate keys are kept");
        final var third = new RowanKeyState.Door(door.dimension(), BlockPos.ZERO.east());
        new RowanKeyState(List.of(third)).write(key);
        final var combined = keys.assemble(CraftingInput.of(2, 1, List.of(key, ring)));
        helper.assertTrue(RowanKeyState.read(combined).doors().size() == 3 && RowanKeyState.read(ring).doors().size() == 2,
            "adding a key preserves the original ring during crafting preview");
        helper.succeed();
    }

    public static void chalkAndDivinersSpendOneUse(final GameTestHelper helper) {
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var level = helper.getLevel();
        final var base = new BlockPos(6, 6, 6);
        helper.setBlock(base, Blocks.STONE);
        final var abs = helper.absolutePos(base);
        final var hand = InteractionHand.MAIN_HAND;
        final var chalk = item("chalkheart");
        helper.assertValueEqual(chalk.getMaxStackSize(), 64, "fresh sticks stack");
        chalk.setCount(4);
        player.setItemInHand(hand, chalk);
        player.setShiftKeyDown(true);
        player.setPos(Vec3.atBottomCenterOf(abs.above().north()));
        final var hit = new BlockHitResult(Vec3.atBottomCenterOf(abs.above()), Direction.UP, abs, false);
        player.gameMode.useItemOn(player, level, chalk, hand, hit);
        helper.assertTrue(level.getBlockState(abs.above()).is(ModBlocks.ALL.get("circle").get()),
            "crouching with one hand of golden chalk draws the heart");
        helper.assertTrue(chalk.getCount() == 1 && chalk.getDamageValue() == 1 && chalk.getMaxDamage() == 64,
            "drawing splits and wears one stick");
        helper.assertValueEqual(player.getInventory().countItem(chalk.getItem()), 4, "fresh sticks remain available");
        helper.assertValueEqual(item("circletalisman").getMaxStackSize(), 16, "uncharged talismans stack");
        final var ground = base.east(4);
        for (int d = 0; d < 3; d++) helper.setBlock(ground.below(d), Blocks.STONE);
        helper.setBlock(ground.below(3), Blocks.WATER);
        final var diviner = item("divinerwater");
        player.setShiftKeyDown(false);
        player.setItemInHand(hand, diviner);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(ground.above())));
        player.setXRot(90);
        diviner.getItem().use(level, player, hand);
        for (int tick = 0; tick < 3; tick++) diviner.getItem().onUseTick(level, player, diviner, 400 - tick);
        helper.assertTrue(player.isUsingItem() && diviner.getDamageValue() == 0, "advance one layer per tick without wear");
        diviner.getItem().onUseTick(level, player, diviner, 397);
        helper.assertTrue(!player.isUsingItem() && diviner.getDamageValue() == 1 && diviner.getMaxDamage() == 50,
            "a source ends divining and spends one point");
        helper.succeed();
    }

    public static void waystonesBindAndFollowCreatures(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var binding = new BlockPos(5, 2, 5);
        final var ring = new BlockPos(15, 2, 15);
        final var destination = new BlockPos(24, 2, 19);
        VeilWaystoneGameTests.placeSupportedRing(helper, binding, VeilWaystoneRules.bindingRing());
        VeilWaystoneGameTests.placeSupportedRing(helper, ring, VeilWaystoneRules.transpositionRing());
        helper.setBlock(destination.below(), Blocks.STONE);
        final var target = helper.spawn(EntityTypes.VILLAGER, destination);
        target.setNoAi(true);
        final var stones = item("ingredient_waystone");
        stones.setCount(10);
        final var extra = VeilWaystoneGameTests.drop(helper, binding, stones);
        final var focus = item("ingredient_waystone_creature_bound");
        SympatheticBinding.from(target).write(focus);
        final var trigger = VeilWaystoneGameTests.drop(helper, ring.north().west(), focus);
        helper.setBlock(destination.west(3).below(), Blocks.STONE);
        helper.runAfterDelay(15, () -> target.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(
            helper.absolutePos(destination.west(3)))));
        final var traveller = helper.spawn(EntityTypes.VILLAGER, ring.east());
        traveller.setNoAi(true);
        helper.runAfterDelay(VeilWaystoneRules.ATTUNEMENT_TICKS + 8, () -> {
            final var center = helper.absolutePos(binding);
            final int count = level.getEntitiesOfClass(ItemEntity.class, new AABB(center).inflate(1.5),
                entity -> WaystoneState.read(entity.getItem()).map(location -> location.position().equals(center)).orElse(false)).size();
            helper.assertTrue(count == 8 && extra.getItem().getCount() == 2, "free binding creates eight distinct stones and leaves two");
            helper.assertTrue(VeilWaystoneRules.bindingRing().stream()
                .allMatch(offset -> level.isEmptyBlock(center.offset(offset))),
                "the completed free binding spends only its eight chalk marks");
            helper.assertTrue(trigger.isRemoved() && traveller.distanceToSqr(target) < 4.0,
                "unpowered travel spends one focus and follows a creature that moved during attunement");
            helper.assertTrue(VeilWaystoneRuntime.ringCenter(level, helper.absolutePos(ring), WaystoneItem.Kind.CREATURE)
                .isPresent(), "the larger travel ring remains for another party");
            helper.succeed();
        });
    }
}
