package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.SignalDoorBlock;
import com.kadamitas.warlockery.block.dreamweaver.DreamWeaverBlock;
import com.kadamitas.warlockery.block.dreamweaver.DreamWeaverMode;
import com.kadamitas.warlockery.block.dreamweaver.DreamWeaverRuntime;
import com.kadamitas.warlockery.item.manual.BiomeBookSelection;
import com.kadamitas.warlockery.item.manual.ManualItem;
import com.kadamitas.warlockery.item.manual.ManualProgress;
import com.kadamitas.warlockery.item.manual.VampireBookUpgradeRecipe;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.transformation.SupernaturalForm;
import com.kadamitas.warlockery.transformation.SupernaturalState;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class BookAndWeaverGameTests {
    private BookAndWeaverGameTests() {}

    public static void tornPagesAndDistantBiomes(final GameTestHelper helper) {
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        ItemStack book = stack("vampirebook");
        final var profile = ((ManualItem) book.getItem()).profile();
        final var page = stack("ingredient_vbook_page");
        final var recipe = new VampireBookUpgradeRecipe();
        for (int i = 0; i < 9; i++) {
            final var result = recipe.assemble(CraftingInput.of(2, 1, List.of(page, book)));
            helper.assertTrue(!result.isEmpty() && ManualProgress.insertedTornPages(profile, result) == i + 1,
                "each prior book accepts exactly one page");
            helper.assertTrue(page.getCount() == 1 && ManualProgress.insertedTornPages(profile, book) == i,
                "crafting preview leaves both inputs intact");
            book = result;
        }
        helper.assertTrue(recipe.assemble(CraftingInput.of(1, 2, List.of(book, page))).isEmpty(),
            "a full book cannot consume another page");
        final var atlas = stack("bookbiomes2");
        final var desert = Identifier.parse("minecraft:desert");
        player.setItemInHand(InteractionHand.MAIN_HAND, atlas);
        helper.assertTrue(BiomeBookSelection.select(player, desert), "a registered biome can be selected by page");
        helper.assertTrue(!BiomeBookSelection.select(player, Identifier.parse("warlockery:missing_test_biome"))
            && BiomeNoteState.read(atlas).filter(desert::equals).isPresent(), "invalid requests preserve prior selection");
        final var copy = new CopyBiomeNoteRecipe();
        final var paper = CraftingInput.of(2, 1, List.of(atlas, new ItemStack(Items.PAPER)));
        helper.assertTrue(BiomeNoteState.read(copy.assemble(paper)).filter(desert::equals).isPresent()
            && BiomeNoteState.read(copy.getRemainingItems(paper).getFirst()).filter(desert::equals).isPresent(),
            "paper receives the chosen biome without consuming the book");
        player.setItemInHand(InteractionHand.MAIN_HAND, stack("ingredient_book_biomes"));
        helper.assertTrue(!BiomeBookSelection.select(player, desert), "the regular book records local biomes only");
        helper.succeed();
    }

    public static void nearbyWeavesStackAndCorrupt(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final BlockPos bed = helper.absolutePos(new BlockPos(7, 3, 7));
        final var weave = ModBlocks.ALL.get("dreamcatcher").get().defaultBlockState();
        final var mode = DreamWeaverBlock.MODE;
        level.setBlockAndUpdate(bed.west(4), weave.setValue(mode, DreamWeaverMode.FLEET_FOOT));
        level.setBlockAndUpdate(bed.east(4), weave.setValue(mode, DreamWeaverMode.IRON_ARM));
        level.setBlockAndUpdate(bed.east(3), weave.setValue(mode, DreamWeaverMode.INTENSITY));
        level.setBlockAndUpdate(bed.north(), weave.setValue(mode, DreamWeaverMode.FASTING));
        DreamWeaverRuntime.reward(level, player, bed);
        helper.assertTrue(player.hasEffect(MobEffects.SPEED) && player.getEffect(MobEffects.SPEED).getDuration() == 7_200
            && player.getEffect(MobEffects.SPEED).getAmplifier() == 0, "Intensity beyond five blocks leaves Fleet Foot alone");
        helper.assertTrue(player.hasEffect(MobEffects.HASTE) && player.getEffect(MobEffects.HASTE).getDuration() == 4_800
            && player.getEffect(MobEffects.HASTE).getAmplifier() == 1, "nearby Intensity strengthens Iron Arm");
        helper.assertTrue(player.hasEffect(MobEffects.SATURATION)
            && player.getEffect(MobEffects.SATURATION).getDuration() == 7_200
            && player.hasEffect(MobEffects.NIGHT_VISION), "Fasting and Intensity both contribute");
        player.removeAllEffects();
        level.setBlockAndUpdate(bed.west(6), weave.setValue(mode, DreamWeaverMode.NIGHTMARES));
        DreamWeaverRuntime.reward(level, player, bed);
        helper.assertTrue(player.hasEffect(MobEffects.SLOWNESS) && !player.hasEffect(MobEffects.SPEED)
            && player.hasEffect(MobEffects.HASTE), "Nightmares beyond the bed still corrupts its nearest weave");
        player.removeAllEffects();
        level.setBlockAndUpdate(bed.west(5), weave.setValue(mode, DreamWeaverMode.NIGHTMARES));
        DreamWeaverRuntime.reward(level, player, bed);
        helper.assertTrue(player.hasEffect(MobEffects.BLINDNESS)
            && player.getEffect(MobEffects.BLINDNESS).getDuration() == 1_200, "a second Nightmare causes blindness");

        final var recipe = new DreamWeaverRecipe();
        final var left = PotionContents.createItemStack(Items.SPLASH_POTION, Potions.SLOWNESS);
        final var right = PotionContents.createItemStack(Items.SPLASH_POTION, Potions.SWIFTNESS);
        final var grid = CraftingInput.of(3, 3, List.of(left, stack("ingredient_diamond_vapour"), right,
            stack("ingredient_fanciful_thread"), new ItemStack(Items.ITEM_FRAME), stack("ingredient_fanciful_thread"),
            new ItemStack(Items.FEATHER), stack("ingredient_tormented_twine"), new ItemStack(Items.FEATHER)));
        helper.assertTrue(recipe.assemble(grid).is(ModItems.ALL.get("dream_weaver_fleet_foot").get()),
            "the mirrored splash recipe selects Fleet Foot");
        helper.succeed();
    }

    public static void coffinRestCompletesAtNight(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final BlockPos foot = helper.absolutePos(new BlockPos(5, 2, 5));
        final BlockPos head = foot.east();
        level.setBlockAndUpdate(foot.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(head.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(foot.west().below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(foot.west().above(3), Blocks.STONE.defaultBlockState());
        player.setPos(Vec3.atBottomCenterOf(foot.west()));
        player.setYRot(Direction.EAST.toYRot());
        SupernaturalState.setForm(player, SupernaturalForm.VAMPIRE);
        com.kadamitas.warlockery.util.GameTestWorldClock.restoreAfterTest(helper);
        helper.setTime(6_000L);
        place(helper, player, foot, "coffin");
        final var open = BlockStateProperties.OPEN;
        final var occupied = BlockStateProperties.OCCUPIED;
        helper.assertTrue(!level.getBlockState(head).getValue(open), "the original coffin places closed");
        use(helper, player, head);
        helper.assertTrue(!level.getBlockState(foot).getValue(occupied), "closed lid prevents rest");
        player.setShiftKeyDown(true);
        use(helper, player, foot);
        player.setShiftKeyDown(false);
        helper.assertTrue(level.getBlockState(head).getValue(open) && level.getBlockState(foot).getValue(open),
            "both halves share lid state");
        final var monster = helper.spawn(net.minecraft.world.entity.EntityTypes.HUSK, new BlockPos(8, 2, 5));
        use(helper, player, head);
        helper.assertTrue(!level.getBlockState(head).getValue(occupied), "a nearby monster prevents rest");
        monster.discard();
        use(helper, player, foot);
        helper.assertTrue(com.kadamitas.warlockery.block.CoffinRest.isResting(player), "rest is visible to other tools");
        helper.assertTrue(com.kadamitas.warlockery.block.CoffinRest.interrupt(player)
            && !level.getBlockState(head).getValue(occupied), "interrupting rest clears the occupied coffin");
        use(helper, player, foot);
        helper.assertTrue(level.getBlockState(head).getValue(occupied) && level.getBlockState(foot).getValue(occupied),
            "daytime use begins rest without instantly skipping to night");
        helper.runAfterDelay(102, () -> {
            helper.assertTrue(!level.getBlockState(head).getValue(occupied)
                && !level.getBlockState(foot).getValue(occupied) && player.hasEffect(MobEffects.REGENERATION)
                && Math.floorMod(level.getOverworldClockTime(), 24_000L) >= 13_000L, "rest ends at night and releases both halves");
            helper.succeed();
        });
    }

    public static void placedDoorsDropKeysAndHoldOnIce(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final BlockPos rowan = helper.absolutePos(new BlockPos(4, 2, 4));
        final BlockPos alder = rowan.east(3);
        final BlockPos ice = alder.east(3);
        level.setBlockAndUpdate(rowan.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(alder.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(ice.below(), ModBlocks.ALL.get("perpetualice").get().defaultBlockState());
        player.setYRot(Direction.NORTH.toYRot());
        player.setPos(Vec3.atBottomCenterOf(rowan.south(2)));
        place(helper, player, rowan, "ingredient_door_rowan");
        final var key = new RowanKeyState.Door(level.dimension().identifier(), rowan);
        helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(rowan).inflate(2)).stream()
            .anyMatch(drop -> RowanKeyState.read(drop.getItem()).opens(key)), "Rowan drops a key bound to this door");
        player.setPos(Vec3.atBottomCenterOf(alder.south(2)));
        place(helper, player, alder, "ingredient_door_alder");
        level.setBlockAndUpdate(alder.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        helper.assertTrue(SignalDoorBlock.emittedSignal(level.getBlockState(alder)) == 0, "external power cannot open Alder");
        use(helper, player, alder);
        helper.assertTrue(SignalDoorBlock.emittedSignal(level.getBlockState(alder)) == 15, "an open Alder emits 15");
        player.setPos(Vec3.atBottomCenterOf(ice.south(2)));
        place(helper, player, ice, "ingredient_door_ice");
        helper.assertTrue(level.getBlockState(ice.above()).is(ModBlocks.ALL.get("icedoor").get()),
            "Perpetual Ice supports the Ice Door");
        helper.succeed();
    }

    private static ItemStack stack(final String id) {
        return new ItemStack(ModItems.ALL.get(id).get());
    }

    private static void place(final GameTestHelper helper, final ServerPlayer player, final BlockPos pos, final String id) {
        final var item = stack(id);
        player.setItemInHand(InteractionHand.MAIN_HAND, item);
        final var floor = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false);
        player.gameMode.useItemOn(player, helper.getLevel(), item, InteractionHand.MAIN_HAND, floor);
        helper.assertTrue(item.isEmpty(), "placement consumes the " + id + " item");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    private static void use(final GameTestHelper helper, final ServerPlayer player, final BlockPos pos) {
        final var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        helper.getLevel().getBlockState(pos).useWithoutItem(helper.getLevel(), player, hit);
    }
}
