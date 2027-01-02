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
import net.minecraft.world.level.portal.TeleportTransition;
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

        player.removeAllEffects();
        player.getFoodData().setFoodLevel(0);
        player.getFoodData().setSaturation(0);
        level.setBlockAndUpdate(bed.east(2), weave.setValue(mode, DreamWeaverMode.FASTING));
        DreamWeaverRuntime.reward(level, player, bed);
        helper.assertTrue(player.hasEffect(MobEffects.HUNGER) && player.hasEffect(MobEffects.SATURATION)
            && player.getFoodData().getFoodLevel() == 12, "a corrupted Fasting weave cannot cancel a healthy meal");

        checkWeaveRecipes(helper);
        checkHangingWeaves(helper, player, bed.south(4));
        helper.succeed();
    }

    private static void checkWeaveRecipes(final GameTestHelper helper) {
        checkWeave(helper, DreamWeaverMode.FLEET_FOOT, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.SWIFTNESS),
            PotionContents.createItemStack(Items.SPLASH_POTION, Potions.SLOWNESS));
        checkWeave(helper, DreamWeaverMode.FLEET_FOOT, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.LONG_SWIFTNESS),
            PotionContents.createItemStack(Items.SPLASH_POTION, Potions.LONG_SLOWNESS));
        checkWeave(helper, DreamWeaverMode.IRON_ARM, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.LONG_STRENGTH),
            PotionContents.createItemStack(Items.SPLASH_POTION, Potions.LONG_WEAKNESS));
        checkWeave(helper, DreamWeaverMode.FASTING, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.STRONG_HEALING),
            stack("ingredient_mellifluous_hunger"));
        checkWeave(helper, DreamWeaverMode.INTENSITY, stack("brew_flowing_spirit"), stack("brew_sleeping"));
        checkWeave(helper, DreamWeaverMode.INTENSITY, stack("brew_flowing_spirit"), stack("ingredient_brew_sleep"));
        checkWeave(helper, DreamWeaverMode.NIGHTMARES, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.LONG_POISON),
            PotionContents.createItemStack(Items.SPLASH_POTION, Potions.LONG_NIGHT_VISION));
    }

    private static void checkWeave(final GameTestHelper helper, final DreamWeaverMode mode,
                                   final ItemStack left, final ItemStack right) {
        final String thread = mode == DreamWeaverMode.NIGHTMARES ? "ingredient_tormented_twine" : "ingredient_fanciful_thread";
        final var recipe = new DreamWeaverRecipe();
        for (final boolean mirror : new boolean[]{false, true}) {
            final var grid = CraftingInput.of(3, 3, List.of(
                mirror ? right : left, stack("ingredient_diamond_vapour"), mirror ? left : right,
                stack(thread), new ItemStack(Items.ITEM_FRAME), stack(thread),
                new ItemStack(Items.FEATHER), stack("ingredient_tormented_twine"), new ItemStack(Items.FEATHER)));
            helper.assertTrue(recipe.assemble(grid).is(ModItems.ALL.get(mode.itemId()).get()),
                "both orientations must craft " + mode.itemId());
        }
    }

    private static void checkHangingWeaves(final GameTestHelper helper, final ServerPlayer player, final BlockPos support) {
        final var level = helper.getLevel();
        final var faces = List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.DOWN, Direction.NORTH);
        final var hand = InteractionHand.MAIN_HAND;
        for (final var mode : DreamWeaverMode.VALUES) {
            final var face = faces.get(mode.ordinal());
            final BlockPos pos = support.relative(face);
            level.setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
            player.setPos(Vec3.atBottomCenterOf(face == Direction.DOWN ? pos.south(2) : pos.relative(face)));
            final var item = stack(mode.itemId());
            player.setItemInHand(hand, item);
            final var hit = new BlockHitResult(Vec3.atCenterOf(support).relative(face, 0.5), face, support, false);
            player.gameMode.useItemOn(player, level, item, hand, hit);
            final var state = level.getBlockState(pos);
            helper.assertTrue(item.isEmpty() && state.getBlock() instanceof DreamWeaverBlock
                && state.getValue(DreamWeaverBlock.MODE) == mode && state.getValue(DreamWeaverBlock.FACING) == face,
                "placement keeps the face and mode of " + mode.itemId());
            helper.assertTrue(state.getCollisionShape(level, pos).isEmpty() && !state.getShape(level, pos).isEmpty()
                && state.getCloneItemStack(level, pos, false).is(ModItems.ALL.get(mode.itemId()).get()),
                "each wall weave can be selected and copied without blocking movement");
            level.setBlockAndUpdate(support, Blocks.AIR.defaultBlockState());
            final var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(0.5));
            helper.assertTrue(level.getBlockState(pos).isAir() && drops.size() == 1
                && drops.getFirst().getItem().is(ModItems.ALL.get(mode.itemId()).get()),
                "removing support returns exactly one " + mode.itemId());
            drops.getFirst().discard();
        }

        level.setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
        final var floor = support.above();
        player.setPos(Vec3.atBottomCenterOf(floor.north(2)));
        place(helper, player, floor, "dreamcatcher");
        final var focus = stack("arcane_focus");
        player.setItemInHand(hand, focus);
        player.gameMode.useItemOn(player, level, focus, hand, new BlockHitResult(Vec3.atCenterOf(floor), Direction.NORTH, floor, false));
        final var changed = level.getBlockState(floor);
        helper.assertTrue(changed.getValue(DreamWeaverBlock.FACING) == Direction.UP
            && changed.getCloneItemStack(level, floor, false).is(ModItems.ALL.get("dream_weaver_fasting").get()),
            "free-standing weaves keep their placement and copy the new gift after focus use");
    }

    public static void coffinRestCompletesAtNight(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final BlockPos foot = helper.absolutePos(new BlockPos(5, 2, 5));
        final BlockPos head = foot.east();
        level.setBlockAndUpdate(foot.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(head.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(foot.west().below(), Blocks.STONE.defaultBlockState());
        for (final var cover : BlockPos.betweenClosed(foot.west().above(3), head.above(3))) {
            level.setBlockAndUpdate(cover, Blocks.STONE.defaultBlockState());
        }
        GameTestMockPlayers.afterShelter(helper, () -> checkCoffinRest(helper, player, foot, head), foot, head);
    }

    private static void checkCoffinRest(final GameTestHelper helper, final ServerPlayer player,
                                        final BlockPos foot, final BlockPos head) {
        final var level = helper.getLevel();
        player.setPos(Vec3.atBottomCenterOf(foot.west()));
        player.setYRot(Direction.EAST.toYRot());
        SupernaturalState.setForm(player, SupernaturalForm.VAMPIRE);
        GameTestMockPlayers.tickWhileSleeping(helper, player);
        place(helper, player, foot, "coffin");
        final var open = BlockStateProperties.OPEN;
        final var occupied = BlockStateProperties.OCCUPIED;
        helper.assertTrue(!level.getBlockState(head).getValue(open), "the original coffin places closed");
        use(helper, player, head);
        helper.assertTrue(!level.getBlockState(foot).getValue(occupied), "closed lid prevents rest");
        player.setShiftKeyDown(true);
        for (final var blocked : List.of(foot, head)) {
            level.setBlockAndUpdate(blocked.above(), Blocks.STONE.defaultBlockState());
            use(helper, player, blocked.equals(foot) ? head : foot);
            helper.assertTrue(!level.getBlockState(foot).getValue(open) && !level.getBlockState(head).getValue(open),
                "a solid underside above either half blocks the whole lid");
            level.removeBlock(blocked.above(), false);
        }
        use(helper, player, foot);
        player.setShiftKeyDown(false);
        helper.assertTrue(level.getBlockState(head).getValue(open) && level.getBlockState(foot).getValue(open),
            "both halves share lid state");
        for (final var part : List.of(foot, head)) {
            final var state = level.getBlockState(part);
            final var item = ModItems.ALL.get("coffin").get();
            final var drops = net.minecraft.world.level.block.Block.getDrops(state, level, part, level.getBlockEntity(part), null, ItemStack.EMPTY);
            helper.assertTrue(state.getCloneItemStack(level, part, false).is(item)
                && drops.size() == 1 && drops.getFirst().is(item) && drops.getFirst().getCount() == 1,
                "opening the traditional coffin preserves its item on pick-block and break from either end");
        }
        final var monster = helper.spawn(net.minecraft.world.entity.EntityTypes.HUSK, new BlockPos(8, 2, 5));
        use(helper, player, head);
        helper.assertTrue(!level.getBlockState(head).getValue(occupied), "a nearby monster prevents rest");
        monster.discard();
        use(helper, player, foot);
        helper.assertTrue(player.isSleeping() && player.getSleepingPos().filter(head::equals).isPresent()
            && com.kadamitas.warlockery.block.CoffinRest.isResting(player), "tools see a real sleeper at the head");
        helper.assertTrue(com.kadamitas.warlockery.block.CoffinRest.interrupt(player) && !player.isSleeping()
            && !level.getBlockState(head).getValue(occupied) && !level.getBlockState(foot).getValue(occupied),
            "interrupting rest wakes the player and releases both halves");
        use(helper, player, foot);
        helper.assertTrue(level.getBlockState(head).getValue(occupied) && level.getBlockState(foot).getValue(occupied),
            "daytime use begins rest without instantly skipping to night");
        helper.runAfterDelay(95, () -> helper.assertTrue(player.isSleeping() && !player.isSleepingLongEnough()
            && level.getOverworldClockTime() < 13_000L, "daylight lasts through the rest interval"));
        helper.runAfterDelay(105, () -> {
            helper.assertTrue(!player.isSleeping() && !level.getBlockState(head).getValue(occupied)
                && !level.getBlockState(foot).getValue(occupied) && player.hasEffect(MobEffects.REGENERATION)
                && Math.floorMod(level.getOverworldClockTime(), 24_000L) >= 13_000L, "rest ends at night and releases both halves");
            final var home = player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING);
            helper.assertTrue(!home.missingRespawnBlock() && home.newLevel() == level && !player.getRespawnConfig().forced()
                && home.position().distanceToSqr(Vec3.atCenterOf(head)) < 6,
                "resting at the foot creates a usable, non-forced home at this coffin");
            checkCoffinSamples(helper, player, foot, head);
            helper.succeed();
        });
    }

    private static void checkCoffinSamples(
        final GameTestHelper helper, final ServerPlayer owner, final BlockPos foot, final BlockPos head
    ) {
        final var level = helper.getLevel();
        final var collector = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        collector.setPos(Vec3.atBottomCenterOf(foot.south()));
        final var hand = InteractionHand.MAIN_HAND;
        final var vial = stack("sympathetic_vial");
        collector.setItemInHand(hand, vial);
        final var hit = new BlockHitResult(Vec3.atCenterOf(foot), Direction.UP, foot, false);
        collector.gameMode.useItemOn(collector, level, vial, hand, hit);
        helper.assertTrue(SympatheticBinding.read(vial).filter(b -> b.targets(owner)).isPresent(),
            "the coffin foot samples the player who claimed the head");
        collector.setShiftKeyDown(true);
        collector.gameMode.useItemOn(collector, level, vial, hand, hit);
        collector.setShiftKeyDown(false);
        helper.assertTrue(SympatheticBinding.read(vial).filter(b -> b.targets(collector)).isPresent(),
            "crouching still takes a self sample");
        final var headHit = new BlockHitResult(Vec3.atCenterOf(head), Direction.UP, head, false);
        level.getBlockState(head).useItemOn(vial, level, collector, hand, headHit);
        helper.assertTrue(SympatheticBinding.read(vial).filter(b -> b.targets(owner)).isPresent(),
            "direct block use respects the same owner lookup");
        owner.setRespawnPosition(null, false);
        final var empty = stack("sympathetic_vial");
        collector.setItemInHand(hand, empty);
        collector.gameMode.useItemOn(collector, level, empty, hand, hit);
        helper.assertTrue(SympatheticBinding.read(empty).isEmpty(),
            "an unclaimed coffin leaves the vial empty");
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
